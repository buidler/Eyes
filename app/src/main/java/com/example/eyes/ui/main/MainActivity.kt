package com.example.eyes.ui.main

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.example.eyes.R
import com.example.eyes.data.bluetooth.BluetoothRepository
import com.example.eyes.data.bluetooth.BluetoothService
import com.example.eyes.data.bluetooth.ConnectionStatus
import com.example.eyes.data.local.AppDatabase
import com.example.eyes.data.local.RecognitionRepository
import com.example.eyes.domain.usecase.ImageRecognitionUseCase
import com.example.eyes.domain.usecase.SaveRecognitionResultUseCase
import com.example.eyes.domain.usecase.SendTakePhotoCommandUseCase
import com.example.eyes.ui.imageRecognitionHistory.ImageRecognitionHistoryActivity
import com.example.eyes.utils.ImageUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 图像识别主界面 Activity。
 * 负责：
 * - 请求蓝牙和相关权限；
 * - 初始化 PyTorch 模型；
 * - 初始化 ViewModel 并绑定 UI 数据；
 * - 监听蓝牙连接状态；
 * - 处理“拍照”和“历史记录”按钮交互；
 * - 展示图像识别结果和错误信息。
 */
class MainActivity : AppCompatActivity() {

    // ViewModel 实例，用于管理图像识别逻辑和数据
    private lateinit var viewModel: ImageRecognitionViewModel

    // UI 控件引用
    private lateinit var imageView: ImageView // 显示接收到的图像
    private lateinit var resultTextView: TextView // 显示识别结果
    private lateinit var takePhotoButton: Button // 触发拍照的按钮
    private lateinit var historyButton: Button // 跳转到历史记录页面的按钮
    private lateinit var progressBar: ProgressBar // 显示加载状态
    private lateinit var errorTextView: TextView // 显示错误信息

    // 协程任务引用，用于在页面销毁时取消任务
    private var viewModelJob: Job? = null

    // 蓝牙服务实例，用于管理蓝牙连接
    private lateinit var bluetoothService: BluetoothService

    // 动态权限申请列表，根据 Android 系统版本选择蓝牙权限
    companion object {
        private val BLUETOOTH_PERMISSIONS = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN, // Android 12+ 蓝牙扫描权限
                Manifest.permission.BLUETOOTH_CONNECT // Android 12+ 蓝牙连接权限
            )
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH, // 旧版蓝牙权限
                Manifest.permission.BLUETOOTH_ADMIN // 旧版蓝牙管理权限
            )
        }
    }

    // 注册权限申请回调，处理用户授权结果
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        // 检查是否有权限被拒绝
        val denied = permissions.filter { !it.value }.map { it.key }
        if (denied.isEmpty()) {
            initializeModel() // 权限全部授予，初始化模型
        } else {
            // 显示权限拒绝错误，禁用拍照按钮
            showError(getString(R.string.error_permissions_denied, denied.joinToString()))
            takePhotoButton.isEnabled = false
        }
    }

    /**
     * Activity 创建时的生命周期方法。
     * 初始化布局、UI 控件并请求蓝牙权限。
     * @param savedInstanceState Activity 保存的状态
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_image_recognition) // 设置布局
        initializeViews() // 初始化 UI 控件
        requestPermissionLauncher.launch(BLUETOOTH_PERMISSIONS) // 发起蓝牙权限请求
    }

    /**
     * 初始化 UI 控件并设置相关属性。
     * 配置错误文本的点击重试逻辑。
     */
    private fun initializeViews() {
        imageView = findViewById(R.id.imageView)
        resultTextView = findViewById(R.id.resultText)
        takePhotoButton = findViewById(R.id.takePhotoButton)
        historyButton = findViewById(R.id.historyButton)
        progressBar = findViewById(R.id.progressBar)
        errorTextView = findViewById<TextView>(R.id.errorText).apply {
            contentDescription = getString(R.string.error_desc, "") // 设置无障碍描述
            setOnClickListener {
                // 点击错误提示重试模型初始化（仅限模型初始化失败的情况）
                if (text.contains(getString(R.string.error_model_failed, ""))) {
                    visibility = View.GONE
                    takePhotoButton.isEnabled = true
                    progressBar.visibility = View.VISIBLE
                    initializeModel()
                }
            }
        }
    }

    /**
     * 初始化 PyTorch 图像识别模型。
     * 使用协程异步加载模型，成功后初始化 ViewModel，失败则显示错误。
     */
    private fun initializeModel() {
        lifecycleScope.launch {
            ImageUtils.initModel(this@MainActivity).fold(
                onSuccess = { setupViewModel() }, // 模型加载成功，初始化 ViewModel
                onFailure = { exception -> // 模型加载失败，显示错误
                    showError(getString(R.string.error_model_failed, exception.message ?: "未知错误"))
                    takePhotoButton.isEnabled = false
                    progressBar.visibility = View.GONE
                }
            )
        }
    }

    /**
     * 初始化蓝牙服务、数据库、UseCase 和 ViewModel。
     * 设置 UI 数据绑定，监听状态流（图像、加载状态、识别结果、错误、蓝牙状态）。
     */
    private fun setupViewModel() {
        // 初始化蓝牙服务并注册状态广播接收器
        bluetoothService = BluetoothService(this)
        bluetoothService.registerBluetoothStateReceiver()

        // 初始化数据层组件
        val bluetoothRepository = BluetoothRepository(bluetoothService)
        val database = AppDatabase.getDatabase(this)
        val recognitionRepository = RecognitionRepository(database.recognitionResultDao())

        // 初始化 UseCase
        val imageRecognitionUseCase = ImageRecognitionUseCase(
            bluetoothRepository = bluetoothRepository,
            saveRecognitionResultUseCase = SaveRecognitionResultUseCase(recognitionRepository),
            sendTakePhotoCommandUseCase = SendTakePhotoCommandUseCase(bluetoothRepository)
        )

        // 创建 ViewModel 工厂
        val factory = ImageRecognitionViewModelFactory(
            application = this.application,
            imageRecognitionUseCase = imageRecognitionUseCase,
            sendTakePhotoCommandUseCase = SendTakePhotoCommandUseCase(bluetoothRepository)
        )

        // 初始化 ViewModel
        viewModel = ViewModelProvider(this, factory)[ImageRecognitionViewModel::class.java]

        // 启动协程，监听 ViewModel 的状态流
        viewModelJob = lifecycleScope.launch {
            // 监听接收到的图像
            launch {
                viewModel.receivedImage.collect { bitmap ->
                    progressBar.visibility = View.GONE
                    bitmap?.let { imageView.setImageBitmap(it) }
                }
            }
            // 监听加载状态
            launch {
                viewModel.isLoading.collect { isLoading ->
                    progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
                }
            }
            // 监听识别结果
            launch {
                viewModel.recognitionResult.collect { result ->
                    progressBar.visibility = View.GONE
                    if (result.startsWith("Error") || result.contains("失败")) {
                        showError(result)
                    } else {
                        resultTextView.text = result
                        resultTextView.contentDescription = getString(R.string.result_desc, result)
                        errorTextView.visibility = View.GONE
                    }
                }
            }
            // 监听错误信息
            launch {
                viewModel.error.collect { error ->
                    showError(error)
                }
            }
            // 监听蓝牙连接状态
            launch {
                bluetoothService.connectionStatus.collect { status ->
                    when (status) {
                        is ConnectionStatus.BluetoothDisabled -> {
                            showError(getString(R.string.error_bluetooth_disabled))
                            takePhotoButton.isEnabled = false
                        }
                        is ConnectionStatus.Disconnected -> {
                            showError(getString(R.string.error_bluetooth_disconnected))
                            takePhotoButton.isEnabled = false
                        }
                        is ConnectionStatus.Connected -> {
                            errorTextView.visibility = View.GONE
                            takePhotoButton.isEnabled = true
                        }
                        is ConnectionStatus.Error -> {
                            showError(getString(R.string.error_bluetooth_general, status.message))
                            takePhotoButton.isEnabled = false
                        }
                        else -> {}
                    }
                }
            }
        }

        // 设置“拍照”按钮点击事件
        takePhotoButton.setOnClickListener {
            if (bluetoothService.isConnected()) {
                progressBar.visibility = View.VISIBLE
                errorTextView.visibility = View.GONE
                viewModel.onTakePhotoButtonClicked() // 触发拍照命令
            } else {
                showError(getString(R.string.error_bluetooth_disconnected))
            }
        }

        // 设置“历史记录”按钮点击事件
        historyButton.setOnClickListener {
            startActivity(Intent(this, ImageRecognitionHistoryActivity::class.java))
        }
    }

    /**
     * 在 UI 上显示错误信息，并设置无障碍描述。
     * @param message 错误信息内容
     */
    private fun showError(message: String) {
        errorTextView.text = message
        errorTextView.contentDescription = getString(R.string.error_desc, message)
        errorTextView.visibility = View.VISIBLE
    }

    /**
     * Activity 销毁时的生命周期方法。
     * 取消协程任务、注销蓝牙广播接收器并释放模型资源。
     */
    override fun onDestroy() {
        super.onDestroy()
        viewModelJob?.cancel() // 取消协程任务
        bluetoothService.unregisterBluetoothStateReceiver() // 注销蓝牙状态接收器
        ImageUtils.destroyModel() // 释放 PyTorch 模型资源
    }
}