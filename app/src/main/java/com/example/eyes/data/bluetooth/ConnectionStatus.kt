package com.example.eyes.data.bluetooth

/**
 * 表示蓝牙连接状态。
 */
sealed class ConnectionStatus {
    /** 蓝牙未连接 */
    object Disconnected : ConnectionStatus()

    /** 正在连接 */
    object Connecting : ConnectionStatus()

    /** 已连接，包含设备名称 */
    data class Connected(val deviceName: String?) : ConnectionStatus()

    /** 连接错误，包含错误信息 */
    data class Error(val message: String) : ConnectionStatus()

    /** 蓝牙功能已关闭 */
    object BluetoothDisabled : ConnectionStatus()

}