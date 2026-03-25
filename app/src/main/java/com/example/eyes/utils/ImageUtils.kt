package com.example.eyes.utils

import android.content.Context
import android.graphics.Bitmap
import org.pytorch.IValue
import org.pytorch.Module
import org.pytorch.torchvision.TensorImageUtils
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * 工具对象：负责加载 PyTorch 模型并执行图像识别推理。
 * 支持模型初始化、图像预处理和资产文件管理。
 * 使用单例模式（object），确保线程安全。
 */
object ImageUtils {

    // PyTorch 模型对象，存储加载的模型实例（线程安全）
    private var pytorchModel: Module? = null

    // 标记模型是否已初始化，使用 @Volatile 确保线程可见性
    @Volatile
    private var isInitialized = false

    // 默认分类标签列表，可根据实际模型替换
    private val classLabels = listOf(
        "Cat", "Dog", "Car", "Tree", "Unknown" // 示例标签，需替换为实际模型标签
    )

    /**
     * 初始化模型：从 assets 加载 .pt 文件到本地存储并创建 [Module]。
     * 使用 @Synchronized 确保线程安全，防止多次初始化。
     * @param context 用于访问 assets 和文件系统。
     * @param modelPath assets 中的模型文件名，默认为 "model.pt"。
     * @return [Result<Unit>] 表示初始化成功或失败。
     */
    @Synchronized
    fun initModel(context: Context, modelPath: String = "model.pt"): Result<Unit> {
        // 如果模型已初始化，直接返回成功
        if (isInitialized) return Result.success(Unit)
        return try {
            // 从 assets 获取模型文件路径
            val filePath = assetFilePath(context, modelPath)
            // 加载模型
            pytorchModel = Module.load(filePath)
            // 标记初始化完成
            isInitialized = true
            Result.success(Unit)
        } catch (e: IOException) {
            // 文件 I/O 错误
            Result.failure(IOException("模型加载失败: ${e.message}", e))
        } catch (e: Exception) {
            // 其他初始化错误
            Result.failure(Exception("模型初始化错误: ${e.message}", e))
        }
    }

    /**
     * 释放模型资源，清理内存。
     * 使用 @Synchronized 确保线程安全。
     */
    @Synchronized
    fun destroyModel() {
        // 销毁模型实例
        pytorchModel?.destroy()
        // 清空模型引用
        pytorchModel = null
        // 重置初始化状态
        isInitialized = false
    }

    /**
     * 执行图像识别推理。
     * 将输入图像预处理为张量，运行模型推理，并返回分类结果。
     * @param bitmap 输入图像。
     * @return [Result<String>] 包含识别结果（标签和置信度）或错误信息。
     */
    fun runPytorchModel(bitmap: Bitmap): Result<String> {
        // 检查模型是否已初始化
        if (!isInitialized || pytorchModel == null) {
            return Result.failure(IllegalStateException("模型未初始化"))
        }
        return try {
            // 缩放图像到模型输入尺寸（224x224）
            val resizedBitmap = Bitmap.createScaledBitmap(bitmap, 224, 224, true)
            // 转换为张量并归一化（使用 TorchVision 的均值和标准差）
            val inputTensor = TensorImageUtils.bitmapToFloat32Tensor(
                resizedBitmap,
                TensorImageUtils.TORCHVISION_NORM_MEAN_RGB,
                TensorImageUtils.TORCHVISION_NORM_STD_RGB
            )
            // 执行推理，使用 synchronized 确保线程安全
            synchronized(pytorchModel!!) {
                // 运行模型前向传播
                val outputTensor = pytorchModel!!.forward(IValue.from(inputTensor)).toTensor()
                // 获取输出分数
                val scores = outputTensor.dataAsFloatArray
                // 查找最大置信度索引
                val maxScoreIdx = scores.indices.maxByOrNull { scores[it] }
                    ?: return Result.failure(IllegalStateException("无有效分数"))
                // 映射到标签
                val label = if (maxScoreIdx in classLabels.indices) {
                    classLabels[maxScoreIdx]
                } else {
                    "Unknown"
                }
                // 返回标签和置信度
                Result.success("$label (置信度: ${"%.2f".format(scores[maxScoreIdx])})")
            }
        } catch (e: IllegalArgumentException) {
            // 图像处理错误
            Result.failure(IllegalArgumentException("图像处理错误: ${e.message}", e))
        } catch (e: Exception) {
            // 推理过程中其他错误
            Result.failure(Exception("推理错误: ${e.message}", e))
        }
    }

    /**
     * 将 assets 中的模型文件复制到内部存储并返回路径。
     * 如果文件已存在且有效，则直接返回路径；否则从 assets 复制。
     * @param context 上下文对象，用于访问 assets。
     * @param assetName assets 中的文件名。
     * @return 本地文件的绝对路径。
     * @throws IOException 如果文件不存在或复制失败。
     */
    private fun assetFilePath(context: Context, assetName: String): String {
        val file = File(context.filesDir, assetName)
        // 检查文件是否已存在且有效
        if (file.exists() && file.length() > 0) {
            return file.absolutePath
        }

        try {
            // 从 assets 读取文件并写入内部存储
            context.assets.open(assetName).use { inputStream ->
                FileOutputStream(file).use { outputStream ->
                    val buffer = ByteArray(4 * 1024)
                    var read: Int
                    // 逐块读取并写入
                    while (inputStream.read(buffer).also { read = it } != -1) {
                        outputStream.write(buffer, 0, read)
                    }
                    // 确保数据写入完成
                    outputStream.flush()
                }
            }
            return file.absolutePath
        } catch (e: IOException) {
            throw IOException("无法复制资产文件: $assetName", e)
        }
    }
}