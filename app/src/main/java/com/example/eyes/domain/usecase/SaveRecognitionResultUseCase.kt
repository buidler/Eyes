package com.example.eyes.domain.usecase

import com.example.eyes.data.local.DatabaseException
import com.example.eyes.data.local.RecognitionRepository

/**
 * 用于将图像识别结果保存到数据库的用例类。
 * 封装 [RecognitionRepository] 的保存逻辑，供上层（如 [ImageRecognitionUseCase] 或 ViewModel）使用。
 */
class SaveRecognitionResultUseCase(
    /**
     * 数据仓储对象，用于访问本地数据库的保存功能。
     */
    private val repository: RecognitionRepository
) {
    /**
     * 保存图像识别结果。
     * @param result 识别结果字符串（例如“Cat”或“Dog”）。
     * @return [kotlin.Result<Unit>] 成功保存时返回 Unit，失败时返回异常。
     * @throws DatabaseException 如果结果为空或保存操作失败。
     */
    suspend operator fun invoke(result: String): kotlin.Result<Unit> {
        return try {
            repository.saveResult(result)
            kotlin.Result.success(Unit)
        } catch (e: DatabaseException) {
            kotlin.Result.failure(e)
        }
    }
}