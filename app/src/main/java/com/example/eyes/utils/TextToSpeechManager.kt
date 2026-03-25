package com.example.eyes.utils

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.*

/**
 * 文本转语音管理类，用于初始化和管理 Android 的 TextToSpeech 功能。
 * 提供文本朗读和资源清理的方法。
 */
class TextToSpeechManager(context: Context) {
    // 私有变量，用于存储 TextToSpeech 实例
    private var tts: TextToSpeech? = null

    /**
     * 初始化块，在对象创建时初始化 TextToSpeech。
     * @param context 应用程序上下文，用于初始化 TextToSpeech
     */
    init {
        // 创建 TextToSpeech 实例，并设置初始化监听器
        tts = TextToSpeech(context) { status ->
            // 检查 TextToSpeech 初始化是否成功
            if (status == TextToSpeech.SUCCESS) {
                // 设置语言为系统默认语言
                tts?.language = Locale.getDefault()
            }
        }
    }

    /**
     * 朗读指定的文本。
     * @param text 要朗读的文本内容
     */
    fun speak(text: String) {
        // 使用 QUEUE_FLUSH 模式立即朗读文本，替换当前队列中的内容
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, null)
    }

    /**
     * 停止朗读并释放 TextToSpeech 资源。
     * 应在不再需要 TTS 时调用，以避免资源泄漏。
     */
    fun shutdown() {
        // 停止当前朗读
        tts?.stop()
        // 释放 TextToSpeech 资源
        tts?.shutdown()
    }
}