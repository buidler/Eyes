package com.example.eyes.ui.main

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.eyes.domain.usecase.ImageRecognitionUseCase
import com.example.eyes.domain.usecase.SendTakePhotoCommandUseCase

/**
 * 用于创建 [ImageRecognitionViewModel] 的工厂类。
 * Android 默认的 ViewModelProvider 不支持带参数的 ViewModel 构造函数，
 * 因此我们实现自定义 Factory，通过手动依赖注入传入需要的 UseCase 实例。
 *
 * @param application Application 实例，用于传递给需要 Android 上下文的 ViewModel。
 * @param imageRecognitionUseCase 图像识别用例，负责协调图像识别逻辑与蓝牙接收数据。
 * @param sendTakePhotoCommandUseCase 拍照命令用例，负责向蓝牙设备发送拍照指令。
 */
class ImageRecognitionViewModelFactory(
    private val application: Application,
    private val imageRecognitionUseCase: ImageRecognitionUseCase,
    private val sendTakePhotoCommandUseCase: SendTakePhotoCommandUseCase
) : ViewModelProvider.Factory {

    /**
     * 创建 ViewModel 实例的方法。
     * 当外部通过 ViewModelProvider 请求 ViewModel 时会调用该方法。
     *
     * @param modelClass 外部请求的 ViewModel 类。
     * @return 创建的 ViewModel 实例。
     * @throws IllegalArgumentException 如果请求的 ViewModel 类不是 ImageRecognitionViewModel。
     */
    @Suppress("UNCHECKED_CAST") // 抑制强制类型转换的警告
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ImageRecognitionViewModel::class.java)) {
            // 创建并返回 ImageRecognitionViewModel 实例，注入所需参数
            return ImageRecognitionViewModel(
                application,
                imageRecognitionUseCase,
                sendTakePhotoCommandUseCase
            ) as T
        }
        // 抛出异常：请求了不支持的 ViewModel 类型
        throw IllegalArgumentException("未知的 ViewModel 类: ${modelClass.name}")
    }
}