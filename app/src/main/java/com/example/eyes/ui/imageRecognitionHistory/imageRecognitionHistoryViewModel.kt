package com.example.eyes.ui.imageRecognitionHistory

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.example.eyes.R
import com.example.eyes.data.local.RecognitionResultEntity
import com.example.eyes.domain.usecase.ImageGetRecognitionResultsUseCase
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/**
 * 图像识别历史记录的 ViewModel。
 * 负责：
 * - 通过分页方式加载图像识别结果；
 * - 管理加载状态和错误信息；
 * - 提供数据流供 UI 层订阅。
 *
 * @param application 应用程序实例，提供 Android 上下文。
 * @param getRecognitionResultsUseCase 获取图像识别结果的用例，负责从数据层加载分页数据。
 */
class ImageRecognitionHistoryViewModel(
    application: Application,
    private val getRecognitionResultsUseCase: ImageGetRecognitionResultsUseCase
) : AndroidViewModel(application) {

    /**
     * 分页加载的图像识别结果数据流。
     * 使用 [Pager] 配置分页参数，加载 [RecognitionResultEntity] 数据，并缓存以优化性能。
     */
    val recognitionResults: Flow<PagingData<RecognitionResultEntity>> = Pager(
        PagingConfig(
            pageSize = 20, // 每页加载 20 条记录
            enablePlaceholders = false, // 禁用占位符以避免空项显示
            prefetchDistance = 5, // 提前 5 项预加载数据
            initialLoadSize = 20 // 首次加载 20 条记录
        )
    ) {
        getRecognitionResultsUseCase() // ✅ 通过 UseCase 获取分页数据源
    }.flow.cachedIn(viewModelScope)

    /**
     * 加载状态，指示数据是否正在加载。
     * 使用 MutableStateFlow 管理，供 UI 订阅。
     */
    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    /**
     * 错误信息流，用于向 UI 推送一次性错误消息。
     * 使用 MutableSharedFlow 管理，供 UI 订阅。
     */
    private val _error = MutableSharedFlow<String>()
    val error: SharedFlow<String> = _error.asSharedFlow()

    /**
     * 设置数据加载状态。
     * @param isLoading 是否正在加载数据。
     */
    fun setLoadingState(isLoading: Boolean) {
        _isLoading.value = isLoading
    }

    /**
     * 报告错误信息。
     * 将异常信息格式化为用户友好的错误消息，并通过错误流推送。
     * @param e 异常对象，包含错误详情。
     */
    fun reportError(e: Throwable) {
        viewModelScope.launch {
            val errorMessage = getApplication<Application>()
                .getString(R.string.error_history_load_failed, e.message ?: "未知错误")
            _error.emit(errorMessage)
        }
    }
}
