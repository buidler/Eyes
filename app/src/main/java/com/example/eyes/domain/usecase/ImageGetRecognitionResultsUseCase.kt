package com.example.eyes.domain.usecase

import androidx.paging.PagingSource
import com.example.eyes.data.local.RecognitionRepository
import com.example.eyes.data.local.RecognitionResultEntity

/**
 * 用于获取分页图像识别结果的用例类。
 * 封装 [RecognitionRepository] 的数据访问逻辑，避免在 UI 层直接依赖 Repository。
 */
class ImageGetRecognitionResultsUseCase(
    private val repository: RecognitionRepository
) {
    /**
     * 获取所有识别结果的分页数据源。
     * @return [PagingSource] 分页数据源，UI 层可用于构建分页流。
     */
    operator fun invoke(): PagingSource<Int, RecognitionResultEntity> {
        return repository.getAllResultsPaged()
    }
}
