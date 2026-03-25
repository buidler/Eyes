package com.example.eyes.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * 定义应用程序的本地Room数据库类。
 * 包含 [RecognitionResultEntity] 用于存储图像识别结果。
 * 提供 [RecognitionResultDao] 用于数据操作。
 */
@Database(entities = [RecognitionResultEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {

    /**
     * 提供对 [RecognitionResultDao] 的访问，用于执行数据库操作。
     * @return [RecognitionResultDao] 数据访问对象。
     */
    abstract fun recognitionResultDao(): RecognitionResultDao

    companion object {
        // 数据库名称常量
        private const val DATABASE_NAME = "eyes_database"

        // 单例数据库实例，使用 @Volatile 确保线程安全
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * 获取数据库的单例实例。
         * 使用线程安全的双重检查锁定机制进行初始化。
         * @param context 应用程序上下文。
         * @return [AppDatabase] 数据库实例。
         * @throws RuntimeException 如果数据库初始化失败。
         */
        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: run {
                    try {
                        Room.databaseBuilder(
                            context.applicationContext,
                            AppDatabase::class.java,
                            DATABASE_NAME
                        )
                            .fallbackToDestructiveMigration() // TODO: 在生产环境中替换为适当的迁移策略
                            .build()
                            .also { INSTANCE = it }
                    } catch (e: Exception) {
                        throw RuntimeException("数据库初始化失败: ${e.message}", e)
                    }
                }
            }
        }
    }
}