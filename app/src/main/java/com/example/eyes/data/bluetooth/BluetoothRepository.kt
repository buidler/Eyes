package com.example.eyes.data.bluetooth

import android.bluetooth.BluetoothDevice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.map

/**
 * 蓝牙仓库类，封装 [BluetoothService] 的底层功能，作为 ViewModel 或 UseCase 与蓝牙通信的桥梁。
 * 提供图像数据流、连接状态流，以及常用的蓝牙操作方法（连接、断开、发送命令）。
 */
class BluetoothRepository(
    private val bluetoothService: BluetoothService // 注入底层蓝牙服务类
) {

    /**
     * 图像数据流：上层通过此流订阅接收到的图像字节数组。
     * 每当蓝牙收到 JPEG 图像数据时，该流会发出一个 ImageData 对象（成功或失败）。
     */
    val receivedImageFlow: Flow<ImageData> = bluetoothService.receivedImageFlow.map { data ->
        if (data.isNotEmpty()) ImageData.Success(data) // 如果数据非空，视为成功
        else ImageData.Failure("Invalid or empty JPEG image") // 否则视为失败
    }

    /**
     * 蓝牙连接状态流：共享流（SharedFlow），用于广播蓝牙连接状态的变化。
     * 发出 ConnectionStatus 对象（Connected, Disconnected, Error, BluetoothDisabled）。
     */
    val connectionStatus: SharedFlow<ConnectionStatus> = bluetoothService.connectionStatus

    /**
     * 将 ConnectionStatus 映射为更简化的状态流（可选，视需求而定）。
     * @return 实时连接状态的流（Connected 或 Disconnected）。
     */
    fun connectionStatus(): Flow<ConnectionStatus> {
        return connectionStatus // 直接返回 connectionStatus，因为已经是 ConnectionStatus 类型
    }

    /**
     * 主动连接到指定的蓝牙设备。
     * @param device 目标蓝牙设备对象。
     * @return 操作结果，如果成功为 Result.success(Unit)，否则为 Result.failure(Throwable)。
     */
    fun connect(device: BluetoothDevice): Result<Unit> {
        return bluetoothService.connectToDevice(device)
    }

    /**
     * 向外围设备发送“拍照”命令（通常用于远程控制摄像模块拍照）。
     * @return 操作结果，如果成功为 Result.success(Unit)，否则为 Result.failure(Throwable)。
     */
    fun sendTakePhotoCommand(): Result<Unit> {
        return bluetoothService.sendTakePhotoCommand()
    }

    /**
     * 主动断开当前蓝牙连接。
     * @return 操作结果，如果成功为 Result.success(Unit)，否则为 Result.failure(Throwable)。
     */
    fun disconnect(): Result<Unit> {
        return bluetoothService.disconnect()
    }
}

/**
 * 表示接收到的图像数据状态。
 * 可为成功（包含图像字节数组）或失败（包含错误信息）。
 */
sealed class ImageData {
    /**
     * 表示图像数据接收成功，包含有效的 JPEG 字节数组。
     */
    data class Success(val data: ByteArray) : ImageData() {
        override fun equals(other: Any?): Boolean {
            return other is Success && data.contentEquals(other.data)
        }

        override fun hashCode(): Int {
            return data.contentHashCode()
        }
    }

    /**
     * 表示图像接收失败，包含错误信息字符串。
     */
    data class Failure(val error: String) : ImageData()
}