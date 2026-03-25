package com.example.eyes.ui.imageRecognitionHistory

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.eyes.domain.usecase.ImageGetRecognitionResultsUseCase

/**
 * 用于创建 [ImageRecognitionHistoryViewModel] 的工厂类。
 * Android 默认的 ViewModelProvider 不支持带参数的 ViewModel 构造函数，
 * 因此通过实现自定义 Factory，提供依赖注入以初始化 ViewModel。
 *
 * @param application 应用程序实例，传递给 AndroidViewModel 以提供上下文。
 * @param useCase 获取图像识别结果的用例，负责从数据层加载历史记录。
 */
class ImageRecognitionHistoryViewModelFactory(
    private val application: Application,
    private val useCase: ImageGetRecognitionResultsUseCase
) : ViewModelProvider.Factory {

    /**
     * 创建指定类型的 ViewModel 实例。
     * 当通过 ViewModelProvider 请求 ViewModel 时调用此方法。
     *
     * @param modelClass 请求的 ViewModel 类类型。
     * @return 创建的 ViewModel 实例。
     * @throws IllegalArgumentException 如果请求的类不是 [ImageRecognitionHistoryViewModel]。
     */
    @Suppress("UNCHECKED_CAST") // 抑制强制类型转换的警告
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ImageRecognitionHistoryViewModel::class.java)) {
            // 创建并返回 ImageRecognitionHistoryViewModel 实例，注入所需参数
            return ImageRecognitionHistoryViewModel(application, useCase) as T
        }
        // 抛出异常：请求了不支持的 ViewModel 类型
        throw IllegalArgumentException("未知的 ViewModel 类: ${modelClass.name}")
    }
}