package com.example.eyes.domain.usecase

import android.graphics.BitmapFactory
import com.example.eyes.data.bluetooth.BluetoothRepository
import com.example.eyes.data.bluetooth.ConnectionStatus
import com.example.eyes.data.bluetooth.ImageData
import com.example.eyes.utils.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * 图像识别用例类，用于管理整个“拍照 → 接收图像 → 识别 → 保存结果”的完整业务流程。
 *
 * 主要职责：
 * 1. 检查蓝牙连接状态；
 * 2. 发送拍照命令；
 * 3. 监听图像接收流，获取图像数据；
 * 4. 解码图像并执行 PyTorch 模型识别；
 * 5. 保存识别结果；
 * 6. 返回识别结果与图像字节数据。
 *
 * @param bluetoothRepository 蓝牙仓库，用于通信与图像数据流管理
 * @param saveRecognitionResultUseCase 用于保存识别结果的用例类
 * @param sendTakePhotoCommandUseCase 用于发送拍照命令的用例类
 */
class ImageRecognitionUseCase(
    private val bluetoothRepository: BluetoothRepository,
    private val saveRecognitionResultUseCase: SaveRecognitionResultUseCase,
    private val sendTakePhotoCommandUseCase: SendTakePhotoCommandUseCase
) {

    // 对外暴露的图像流，供 UI 层订阅监听
    val receivedImageFlow: Flow<ImageData> = bluetoothRepository.receivedImageFlow

    // ✅ 对外暴露蓝牙连接状态流（属性形式）
    val connectionStatus: Flow<ConnectionStatus> = bluetoothRepository.connectionStatus()

    /**
     * 主业务函数：发送拍照命令并处理图像识别
     *
     * @return 成功：返回识别文本与图像字节对；失败：封装异常
     */
    suspend fun captureAndProcessImage(): Result<Pair<String, ByteArray>> {
        return try {
            // 1. 判断是否连接蓝牙设备
            val status = connectionStatus.first()
            if (status !is ConnectionStatus.Connected) {
                return Result.failure(IllegalStateException("设备未连接"))
            }

            // 2. 尝试发送拍照命令（通过 UseCase 封装）
            val commandResult = sendTakePhotoCommandUseCase()
            if (commandResult.isFailure) {
                return Result.failure(commandResult.exceptionOrNull() ?: Exception("拍照命令失败"))
            }

            // 3. 等待接收图像数据（可能阻塞，切换到 IO 线程）
            val imageData = withContext(Dispatchers.IO) {
                receivedImageFlow.first()  // 取第一个图像数据
            }

            // 4. 判断接收结果类型
            val imageBytes = when (imageData) {
                is ImageData.Success -> imageData.data
                is ImageData.Failure -> return Result.failure(IllegalStateException(imageData.error))
            }

            if (imageBytes.isEmpty()) {
                return Result.failure(IllegalStateException("接收到空图像数据"))
            }

            // 5. 解码图像字节为 Bitmap
            val bitmap = withContext(Dispatchers.IO) {
                BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
            } ?: return Result.failure(IllegalStateException("图像解码失败"))

            // 6. 调用 PyTorch 模型进行图像识别
            val result = ImageUtils.runPytorchModel(bitmap)
            if (result.isFailure) {
                return Result.failure(result.exceptionOrNull() ?: Exception("模型识别失败"))
            }

            val recognitionResult = result.getOrNull()
                ?: return Result.failure(Exception("识别结果为空"))

            // 7. 成功识别后保存结果
            saveRecognitionResultUseCase(recognitionResult)

            // 8. 返回结果
            Result.success(Pair(recognitionResult, imageBytes))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
