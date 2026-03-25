package com.example.eyes.data.bluetooth

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * BluetoothStateReceiver：蓝牙状态广播接收器
 *
 * 该类用于监听系统蓝牙状态变化（开启或关闭），一旦蓝牙状态发生变化，
 * 会通过回调函数通知调用者（如 BluetoothService）进行相应处理。
 *
 * @param onBluetoothStateChanged 回调函数，参数为 Boolean（true 表示蓝牙已开启，false 表示关闭）
 */
class BluetoothStateReceiver(
    private val onBluetoothStateChanged: (Boolean) -> Unit
) : BroadcastReceiver() {

    /**
     * 当广播接收器收到系统蓝牙状态变化的广播时调用
     *
     * @param context 当前上下文（可能为 null）
     * @param intent 携带蓝牙状态的广播意图对象
     */
    override fun onReceive(context: Context?, intent: Intent?) {
        // 只处理蓝牙状态变化的广播
        if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
            // 获取当前蓝牙状态（可能的值有：STATE_ON, STATE_OFF 等）
            val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)

            // 判断蓝牙是否处于开启状态
            val isEnabled = state == BluetoothAdapter.STATE_ON

            // 在主线程中异步回调通知调用方（通常是 BluetoothService）
            CoroutineScope(Dispatchers.Main).launch {
                onBluetoothStateChanged(isEnabled)
            }
        }
    }
}
