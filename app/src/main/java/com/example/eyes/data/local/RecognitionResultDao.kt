package com.example.eyes.data.local

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

/**
 * 用于操作 recognition_results 表的 Room DAO 接口。
 * 提供插入和查询识别结果的方法。
 */
@Dao
interface RecognitionResultDao {

    /**
     * 插入单条图像识别结果记录。
     * @param result 要插入的 [RecognitionResultEntity] 实体。
     */
    @Insert
    suspend fun insertResult(result: RecognitionResultEntity)

    /**
     * 查询所有识别结果以支持分页，按时间戳降序排序。
     * @return [PagingSource<Int, RecognitionResultEntity>] 用于 Paging 3 库的分页数据源。
     */
    @Query("SELECT * FROM recognition_results ORDER BY timestamp DESC")
    fun getAllResultsPaged(): PagingSource<Int, RecognitionResultEntity>
}