package com.example.eyes.domain.usecase

import com.example.eyes.data.bluetooth.BluetoothRepository

/**
 * 用于向蓝牙设备发送拍照命令的用例类。
 * 仅封装 [BluetoothRepository] 的调用逻辑，保证上层调用体验简洁。
 */
class SendTakePhotoCommandUseCase(
    private val repository: BluetoothRepository
) {
    /**
     * 执行拍照命令。
     * 直接返回 [Result]，不再进行多余包装。
     */
    suspend operator fun invoke(): Result<Unit> {
        return repository.sendTakePhotoCommand()
    }
}
