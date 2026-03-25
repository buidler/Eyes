package com.example.eyes.data.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import java.util.UUID
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.RequiresPermission
import java.util.Collections

/**
 * 蓝牙服务类 BluetoothService：
 * 负责处理 BLE（Bluetooth Low Energy）设备的连接、通信、图像数据接收、命令发送等。
 * 支持 GATT 协议通信，利用特征值特性接收图像、发送拍照命令。
 */
class BluetoothService(
    private val context: Context
) {
    // 获取系统蓝牙管理器和适配器实例（BluetoothAdapter）
    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager.adapter

    // 蓝牙 GATT 客户端连接对象，用于管理与 BLE 设备的通信
    private var bluetoothGatt: BluetoothGatt? = null

    // 接收图像数据时使用的字节缓冲区（线程安全）
    private val imageBuffer = Collections.synchronizedList(mutableListOf<Byte>())

    // 控制图像数据接收超时处理的 Runnable 和主线程 Handler
    private var imageTimeoutRunnable: Runnable? = null
    private val handler = Handler(Looper.getMainLooper())

    // Kotlin Flow，用于将接收到的完整图像（ByteArray）异步传递给订阅者
    private val _receivedImageFlow = MutableSharedFlow<ByteArray>(replay = 0)
    val receivedImageFlow: SharedFlow<ByteArray> = _receivedImageFlow

    // 当前蓝牙状态（包括断开、已连接、错误等）
    private val _connectionStatus = MutableSharedFlow<ConnectionStatus>(replay = 1)
    val connectionStatus: SharedFlow<ConnectionStatus> = _connectionStatus

    // 广播接收器（监听系统蓝牙状态变化）
    private var bluetoothReceiver: BluetoothStateReceiver? = null
    private var isReceiverRegistered = false

    companion object {
        // BLE 通信中使用的服务 UUID（对应设备定义的服务）
        val SERVICE_UUID: UUID = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")

        // 图像数据传输用的特征值 UUID（必须和设备端一致）
        val IMAGE_CHARACTERISTIC_UUID: UUID =
            UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")

        // 用于启用特征通知的描述符 UUID（标准值）
        val CCC_DESCRIPTOR_UUID: UUID =
            UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }

    /**
     * 判断应用是否具有 BLE 所需权限。
     */
    private fun hasBluetoothPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.BLUETOOTH_CONNECT
                    ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH
            ) == PackageManager.PERMISSION_GRANTED &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.BLUETOOTH_ADMIN
                    ) == PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * 判断系统蓝牙是否可用（适配器非空且已开启）
     */
    private fun isBluetoothEnabled(): Boolean {
        return bluetoothAdapter?.isEnabled == true
    }

    /**
     * 连接指定的蓝牙设备。
     */
    @SuppressLint("MissingPermission")
    fun connectToDevice(device: BluetoothDevice): Result<Unit> {
        return try {
            if (!hasBluetoothPermissions()) {
                return Result.failure(SecurityException("缺少蓝牙权限"))
            }
            if (!isBluetoothEnabled()) {
                return Result.failure(IllegalStateException("蓝牙未启用"))
            }
            if (bluetoothGatt != null) {
                disconnect()
            }
            bluetoothGatt = device.connectGatt(context, false, gattCallback)
            CoroutineScope(Dispatchers.Main).launch {
                _connectionStatus.emit(ConnectionStatus.Connecting)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("BluetoothService", "连接失败: ${e.message}")
            CoroutineScope(Dispatchers.Main).launch {
                _connectionStatus.emit(ConnectionStatus.Error("连接失败: ${e.message}"))
            }
            Result.failure(e)
        }
    }

    /**
     * 主动断开蓝牙连接，清理相关资源。
     */
    @SuppressLint("MissingPermission")
    fun disconnect(): Result<Unit> {
        return try {
            if (!hasBluetoothPermissions()) {
                return Result.failure(SecurityException("缺少蓝牙权限"))
            }
            imageTimeoutRunnable?.let { handler.removeCallbacks(it) }
            imageBuffer.clear()
            bluetoothGatt?.disconnect()
            bluetoothGatt?.close()
            bluetoothGatt = null
            CoroutineScope(Dispatchers.Main).launch {
                _connectionStatus.emit(ConnectionStatus.Disconnected)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("BluetoothService", "断开失败: ${e.message}")
            CoroutineScope(Dispatchers.Main).launch {
                _connectionStatus.emit(ConnectionStatus.Error("断开失败: ${e.message}"))
            }
            Result.failure(e)
        }
    }

    /**
     * 当前是否已建立 GATT 连接。
     */
    fun isConnected(): Boolean {
        return bluetoothGatt != null
    }

    /**
     * 向设备发送拍照命令。
     */
    @SuppressLint("MissingPermission")
    fun sendTakePhotoCommand(): Result<Unit> {
        return try {
            if (!hasBluetoothPermissions()) {
                return Result.failure(SecurityException("缺少蓝牙权限"))
            }
            if (bluetoothGatt == null) {
                return Result.failure(IllegalStateException("未连接设备"))
            }
            val service = bluetoothGatt?.getService(SERVICE_UUID)
            val characteristic = service?.getCharacteristic(IMAGE_CHARACTERISTIC_UUID)
            if (characteristic != null) {
                characteristic.value = "TAKE_PHOTO".toByteArray()
                bluetoothGatt?.writeCharacteristic(characteristic)
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("未找到特征值"))
            }
        } catch (e: Exception) {
            Log.e("BluetoothService", "发送命令失败: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * GATT 连接回调接口
     */
    private val gattCallback = object : BluetoothGattCallback() {
        @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    Log.d("BluetoothService", "GATT 已连接")
                    CoroutineScope(Dispatchers.Main).launch {
                        _connectionStatus.emit(ConnectionStatus.Connected(gatt.device?.name))
                    }
                    if (hasBluetoothPermissions()) {
                        gatt.discoverServices()
                    } else {
                        CoroutineScope(Dispatchers.Main).launch {
                            _connectionStatus.emit(ConnectionStatus.Error("缺少权限，无法发现服务"))
                        }
                        safeDisconnect(gatt)
                    }
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    Log.d("BluetoothService", "GATT 已断开")
                    CoroutineScope(Dispatchers.Main).launch {
                        _connectionStatus.emit(ConnectionStatus.Disconnected)
                    }
                    imageBuffer.clear()
                    imageTimeoutRunnable?.let { handler.removeCallbacks(it) }
                }
            }
        }

        @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val service = gatt.getService(SERVICE_UUID)
                val characteristic = service?.getCharacteristic(IMAGE_CHARACTERISTIC_UUID)
                if (characteristic != null) {
                    gatt.setCharacteristicNotification(characteristic, true)
                    val descriptor = characteristic.getDescriptor(CCC_DESCRIPTOR_UUID)
                    descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    gatt.writeDescriptor(descriptor)
                    Log.d("BluetoothService", "已启用图像特征通知")
                } else {
                    CoroutineScope(Dispatchers.Main).launch {
                        _connectionStatus.emit(ConnectionStatus.Error("未找到图像特征"))
                    }
                }
            } else {
                CoroutineScope(Dispatchers.Main).launch {
                    _connectionStatus.emit(ConnectionStatus.Error("服务发现失败: $status"))
                }
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt?,
            characteristic: BluetoothGattCharacteristic?
        ) {
            if (characteristic?.uuid == IMAGE_CHARACTERISTIC_UUID) {
                val data = characteristic.value
                synchronized(imageBuffer) {
                    imageBuffer.addAll(data.toList())
                }
                resetImageTimeout()
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt?,
            descriptor: BluetoothGattDescriptor?,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                Log.d("BluetoothService", "描述符写入成功")
            } else {
                Log.e("BluetoothService", "描述符写入失败: $status")
            }
        }
    }

    /**
     * 重置接收图像数据的超时时间。
     */
    private fun resetImageTimeout() {
        imageTimeoutRunnable?.let { handler.removeCallbacks(it) }
        imageTimeoutRunnable = Runnable {
            synchronized(imageBuffer) {
                val fullImage = imageBuffer.toByteArray()
                imageBuffer.clear()
                CoroutineScope(Dispatchers.IO).launch {
                    if (fullImage.isNotEmpty() && isValidJpeg(fullImage)) {
                        _receivedImageFlow.emit(fullImage)
                    } else {
                        _receivedImageFlow.emit(byteArrayOf())
                        CoroutineScope(Dispatchers.Main).launch {
                            _connectionStatus.emit(ConnectionStatus.Error("接收到的不是有效 JPEG 图像"))
                        }
                    }
                }
            }
        }
        val timeout = when {
            imageBuffer.size > 2 * 1024 * 1024 -> 1500L
            imageBuffer.size > 1024 * 1024 -> 1000L
            else -> 500L
        }
        handler.postDelayed(imageTimeoutRunnable!!, timeout)
    }

    private fun isValidJpeg(data: ByteArray): Boolean {
        if (data.size < 4) return false
        return data[0] == 0xFF.toByte() && data[1] == 0xD8.toByte() &&
                data[data.size - 2] == 0xFF.toByte() && data[data.size - 1] == 0xD9.toByte()
    }

    @SuppressLint("MissingPermission")
    private fun safeDisconnect(gatt: BluetoothGatt?) {
        if (hasBluetoothPermissions()) {
            try {
                gatt?.disconnect()
            } catch (e: SecurityException) {
                Log.e("BluetoothService", "断开失败: ${e.message}")
            }
        }
    }

    /**
     * 注册蓝牙状态变化广播接收器
     */
    fun registerBluetoothStateReceiver() {
        if (!isReceiverRegistered) {
            bluetoothReceiver = BluetoothStateReceiver { isEnabled ->
                CoroutineScope(Dispatchers.Main).launch {
                    if (!isEnabled) {
                        _connectionStatus.emit(ConnectionStatus.BluetoothDisabled)
                    } else {
                        _connectionStatus.emit(ConnectionStatus.Disconnected)
                    }
                }
            }
            val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
            context.registerReceiver(bluetoothReceiver, filter)
            isReceiverRegistered = true
        }
    }

    fun unregisterBluetoothStateReceiver() {
        if (isReceiverRegistered) {
            context.unregisterReceiver(bluetoothReceiver)
            bluetoothReceiver = null
            isReceiverRegistered = false
        }
    }
}
