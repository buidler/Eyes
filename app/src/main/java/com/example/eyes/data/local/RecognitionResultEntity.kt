package com.example.eyes.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 表示 recognition_results 表的 Room 实体类。
 * 用于存储图像识别结果及其元数据。
 */
@Entity(
    tableName = RecognitionResultEntity.TABLE_NAME,
    indices = [Index(value = ["timestamp"])] // 为 timestamp 字段添加索引以优化排序
)
data class RecognitionResultEntity(
    /**
     * 主键，记录的自动递增 ID。
     * 默认为 0，由 Room 自动分配。
     */
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    /**
     * 图像识别结果字符串。
     * 存储模型输出（例如“Cat”或“Dog”）。
     * 非空，确保数据有效性。
     */
    val result: String,

    /**
     * 识别时间戳（毫秒）。
     * 记录创建的 Unix 时间，用于排序和显示。
     */
    val timestamp: Long
) {
    companion object {
        /** 表名常量 */
        const val TABLE_NAME = "recognition_results"
    }
}