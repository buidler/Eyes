package com.example.eyes.ui.main

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.eyes.R
import com.example.eyes.data.bluetooth.ConnectionStatus
import com.example.eyes.domain.usecase.ImageRecognitionUseCase
import com.example.eyes.domain.usecase.SendTakePhotoCommandUseCase
import com.example.eyes.utils.TextToSpeechManager
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 图像识别模块的 ViewModel。
 * 负责：
 * - 与 UseCase 层交互，执行图像采集与识别；
 * - 管理 UI 层的数据状态（图像、识别结果、错误信息、加载状态）；
 * - 控制语音播报；
 * - 处理蓝牙连接状态异常。
 */
class ImageRecognitionViewModel(
    application: Application,
    private val imageRecognitionUseCase: ImageRecognitionUseCase,
    private val sendTakePhotoCommandUseCase: SendTakePhotoCommandUseCase
) : AndroidViewModel(application) {

    private val _receivedImage = MutableStateFlow<Bitmap?>(null)
    val receivedImage: StateFlow<Bitmap?> = _receivedImage.asStateFlow()

    private val _recognitionResult = MutableSharedFlow<String>()
    val recognitionResult: SharedFlow<String> = _recognitionResult.asSharedFlow()

    private val _error = MutableSharedFlow<String>()
    val error: SharedFlow<String> = _error.asSharedFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val ttsManager = TextToSpeechManager(application)

    private val processingMutex = Mutex()

    init {
        viewModelScope.launch {
            // 监听蓝牙连接状态
            imageRecognitionUseCase.connectionStatus.collect { status ->
                when (status) {
                    is ConnectionStatus.Disconnected -> {
                        _error.emit(
                            getApplication<Application>().getString(R.string.error_bluetooth_disconnected)
                        )
                        _isLoading.value = false
                    }
                    is ConnectionStatus.BluetoothDisabled -> {
                        _error.emit(
                            getApplication<Application>().getString(R.string.error_bluetooth_disabled)
                        )
                        _isLoading.value = false
                    }
                    is ConnectionStatus.Error -> {
                        _error.emit(
                            getApplication<Application>().getString(
                                R.string.error_connection_failed,
                                status.message
                            )
                        )
                        _isLoading.value = false
                    }
                    else -> { /* Connected, Connecting 可忽略或做 UI 提示 */ }
                }
            }
        }
    }

    /**
     * 处理拍照按钮点击事件。
     */
    fun onTakePhotoButtonClicked() {
        viewModelScope.launch {
            if (_isLoading.value) return@launch
            _isLoading.value = true

            processingMutex.withLock {
                try {
                    // ✅ 先发拍照命令
                    sendTakePhotoCommandUseCase()

                    // ✅ 执行图像识别
                    val result = imageRecognitionUseCase.captureAndProcessImage()
                    result.fold(
                        onSuccess = { (text, imageBytes) ->
                            val bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                            if (bitmap != null) {
                                _receivedImage.value = bitmap
                                _recognitionResult.emit(text)
                                ttsManager.speak(text)
                            } else {
                                _error.emit("图像解码失败")
                            }
                        },
                        onFailure = { e ->
                            _error.emit(
                                getApplication<Application>().getString(
                                    R.string.error_recognition_failed,
                                    e.message ?: "未知错误"
                                )
                            )
                        }
                    )
                } catch (e: Exception) {
                    _error.emit(
                        getApplication<Application>().getString(
                            R.string.error_unexpected,
                            e.message ?: "未知错误"
                        )
                    )
                } finally {
                    _isLoading.value = false
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        ttsManager.shutdown()
    }
}
