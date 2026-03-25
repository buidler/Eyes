package com.example.eyes.ui.imageRecognitionHistory

import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.paging.LoadState
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.eyes.R
import com.example.eyes.data.local.AppDatabase
import com.example.eyes.data.local.RecognitionRepository
import com.example.eyes.domain.usecase.ImageGetRecognitionResultsUseCase
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle

/**
 * 图像识别历史记录页面的 Activity。
 * 负责：
 * - 从数据库分页加载图像识别结果；
 * - 配置 RecyclerView 和适配器以显示历史记录；
 * - 管理加载状态、错误信息和空数据提示；
 * - 支持错误重试功能。
 */
class ImageRecognitionHistoryActivity : ComponentActivity() {
    // UI 控件声明
    private lateinit var recyclerView: RecyclerView // 显示历史记录的 RecyclerView
    private lateinit var adapter: RecognitionHistoryAdapter // 分页适配器
    private lateinit var viewModel: ImageRecognitionHistoryViewModel // 数据管理 ViewModel
    private lateinit var titleText: TextView // 页面标题视图
    private lateinit var emptyView: TextView // 空数据提示视图
    private lateinit var errorView: TextView // 错误提示视图
    private lateinit var progressBar: ProgressBar // 加载进度条

    /**
     * Activity 创建时的生命周期方法。
     * 初始化布局、控件、ViewModel 和数据流绑定。
     *
     * @param savedInstanceState 保存的状态数据，可能为 null。
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_image_recognition_history) // 设置页面布局

        // 步骤 1：绑定布局中的控件并设置无障碍描述
        titleText = findViewById<TextView>(R.id.title_text).apply {
            contentDescription = getString(R.string.history_title_desc)
        }
        recyclerView = findViewById(R.id.history_recycler_view)
        emptyView = findViewById<TextView>(R.id.empty_view).apply {
            contentDescription = getString(R.string.empty_history_desc)
        }
        errorView = findViewById<TextView>(R.id.error_view).apply {
            contentDescription = getString(R.string.error_history_desc)
        }
        progressBar = findViewById<ProgressBar>(R.id.progress_bar).apply {
            contentDescription = getString(R.string.loading_desc)
        }

        // 步骤 2：初始化 RecyclerView 和适配器
        adapter = RecognitionHistoryAdapter() // 创建分页适配器
        recyclerView.layoutManager = LinearLayoutManager(this) // 设置线性布局管理器
        recyclerView.adapter = adapter // 绑定适配器

        // 步骤 3：创建 ViewModel
        viewModel = try {
            // 初始化数据库、仓库和用例
            val dao = AppDatabase.getDatabase(this).recognitionResultDao()
            val repository = RecognitionRepository(dao)
            val useCase = ImageGetRecognitionResultsUseCase(repository)
            val factory = ImageRecognitionHistoryViewModelFactory(application, useCase)
            // 通过工厂获取 ViewModel 实例
            ViewModelProvider(this, factory)[ImageRecognitionHistoryViewModel::class.java]
        } catch (e: Exception) {
            // ViewModel 初始化失败，显示错误并终止初始化
            showError(getString(R.string.error_history_load_failed, e.message ?: "未知错误"))
            return
        }

        // 步骤 4：绑定 ViewModel 的状态流和数据流
        lifecycleScope.launch {
            // 在 STARTED 生命周期内收集数据，确保 UI 更新安全
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // 监听加载状态，控制进度条显示
                launch {
                    viewModel.isLoading.collect { isLoading ->
                        progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
                    }
                }

                // 收集分页数据并提交到适配器
                launch {
                    viewModel.recognitionResults.collectLatest { pagingData ->
                        adapter.submitData(pagingData)
                    }
                }

                // 监听分页加载状态，更新 UI 显示（错误、空数据、正常）
                launch {
                    adapter.loadStateFlow.collect { loadStates ->
                        val isError = loadStates.refresh is LoadState.Error // 是否有加载错误
                        val isEmpty = loadStates.refresh is LoadState.NotLoading &&
                                loadStates.append.endOfPaginationReached &&
                                adapter.snapshot().isEmpty() // 是否为空数据

                        // 根据加载状态切换视图显示
                        when {
                            isError -> {
                                errorView.visibility = View.VISIBLE
                                emptyView.visibility = View.GONE
                                recyclerView.visibility = View.GONE
                            }
                            isEmpty -> {
                                errorView.visibility = View.GONE
                                emptyView.visibility = View.VISIBLE
                                recyclerView.visibility = View.GONE
                            }
                            else -> {
                                errorView.visibility = View.GONE
                                emptyView.visibility = View.GONE
                                recyclerView.visibility = View.VISIBLE
                            }
                        }

                        // 更新 ViewModel 的加载状态
                        viewModel.setLoadingState(loadStates.refresh is LoadState.Loading)

                        // 如果有错误，通知 ViewModel 报告错误
                        (loadStates.refresh as? LoadState.Error)?.let {
                            viewModel.reportError(it.error)
                        }
                    }
                }

                // 监听 ViewModel 的错误信息并显示
                launch {
                    viewModel.error.collect { error ->
                        showError(error)
                    }
                }
            }
        }

        // 步骤 5：设置错误视图的点击重试功能
        errorView.setOnClickListener {
            adapter.retry() // 触发分页数据的重试加载
        }
    }

    /**
     * 显示错误信息，隐藏其他无关视图。
     * @param message 错误信息内容。
     */
    private fun showError(message: String) {
        errorView.text = message
        errorView.visibility = View.VISIBLE
        recyclerView.visibility = View.GONE
        emptyView.visibility = View.GONE
        progressBar.visibility = View.GONE
    }
}