package com.example.eyes.data.local

import androidx.paging.PagingSource

/**
 * 图像识别结果的本地数据库仓储类。
 * 封装 [RecognitionResultDao] 的操作，供 UseCase 层使用。
 */
class RecognitionRepository(
    private val dao: RecognitionResultDao
) {

    /**
     * 将图像识别结果保存到数据库。
     * @param result 识别结果字符串（例如“Cat”或“Dog”）。
     * @throws DatabaseException 如果结果为空或插入失败。
     */
    suspend fun saveResult(result: String) {
        if (result.isBlank()) {
            throw DatabaseException("识别结果不能为空")
        }
        try {
            dao.insertResult(
                RecognitionResultEntity(
                    result = result,
                    timestamp = System.currentTimeMillis()
                )
            )
        } catch (e: Exception) {
            throw DatabaseException("保存识别结果失败: ${e.message}", e)
        }
    }

    /**
     * 提供分页的识别结果数据源，按时间戳降序排序。
     * @return [PagingSource<Int, RecognitionResultEntity>] 用于 Paging 库的分页数据源。
     */
    fun getAllResultsPaged(): PagingSource<Int, RecognitionResultEntity> {
        return dao.getAllResultsPaged()
    }
}