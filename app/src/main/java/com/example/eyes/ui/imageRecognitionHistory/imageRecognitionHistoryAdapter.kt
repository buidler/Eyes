package com.example.eyes.ui.imageRecognitionHistory

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.example.eyes.R
import com.example.eyes.data.local.RecognitionResultEntity
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 用于显示图像识别历史记录的分页适配器。
 * 继承自 [PagingDataAdapter]，支持分页加载 [RecognitionResultEntity] 数据，
 * 并使用 DiffUtil 优化列表更新。
 */
class RecognitionHistoryAdapter :
    PagingDataAdapter<RecognitionResultEntity, RecognitionHistoryAdapter.RecognitionHistoryViewHolder>(ResultDiffCallback) {

    // 线程安全的日期格式化器，格式为 "yyyy-MM-dd HH:mm:ss"
    private val dateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withLocale(Locale.getDefault())

    /**
     * ViewHolder 类，用于绑定和显示单个图像识别结果的视图。
     */
    class RecognitionHistoryViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        // 识别结果文本视图
        private val resultText: TextView = itemView.findViewById(R.id.result_text_view)
        // 时间戳文本视图
        private val timestampText: TextView = itemView.findViewById(R.id.timestamp_text_view)

        /**
         * 将数据绑定到视图。
         * 更新识别结果和时间戳的显示，并设置无障碍描述。
         *
         * @param item 图像识别结果实体，可能为 null。
         * @param dateFormatter 日期格式化器，用于格式化时间戳。
         */
        fun bind(item: RecognitionResultEntity?, dateFormatter: DateTimeFormatter) {
            if (item == null) {
                // 数据为空时，显示默认无结果提示
                val noResultText = itemView.context.getString(R.string.no_result)
                resultText.text = noResultText
                timestampText.text = itemView.context.getString(R.string.invalid_timestamp)

                // 整个 item 的无障碍描述
                itemView.contentDescription = itemView.context.getString(
                    R.string.history_item_desc,
                    noResultText,
                    itemView.context.getString(R.string.invalid_timestamp)
                )
                return
            }

            // 显示识别结果，非空则显示结果，否则显示默认提示
            val resultDisplay = item.result.takeIf { it.isNotBlank() }
                ?: itemView.context.getString(R.string.no_result)
            resultText.text = resultDisplay

            // 格式化时间戳，处理异常
            val formattedTime = try {
                val localDateTime = LocalDateTime.ofInstant(
                    Instant.ofEpochMilli(item.timestamp),
                    ZoneId.systemDefault()
                )
                dateFormatter.format(localDateTime)
            } catch (e: Exception) {
                itemView.context.getString(R.string.invalid_timestamp)
            }
            timestampText.text = formattedTime

            // 设置整个 item 的无障碍描述（更流畅的朗读体验）
            itemView.contentDescription = itemView.context.getString(
                R.string.history_item_desc,
                resultDisplay,
                formattedTime
            )
        }
    }

    /**
     * 创建 ViewHolder 实例，加载 item 布局。
     *
     * @param parent 父视图组。
     * @param viewType 视图类型（未使用）。
     * @return 新创建的 [RecognitionHistoryViewHolder] 实例。
     */
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecognitionHistoryViewHolder {
        // 加载 item_recognition_result 布局
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_recognition_result, parent, false)
        return RecognitionHistoryViewHolder(view)
    }

    /**
     * 将数据绑定到指定位置的 ViewHolder。
     *
     * @param holder ViewHolder 实例。
     * @param position 数据项的位置。
     */
    override fun onBindViewHolder(holder: RecognitionHistoryViewHolder, position: Int) {
        // 获取当前位置的数据并绑定到 ViewHolder
        holder.bind(getItem(position), dateFormatter)
    }

    /**
     * 伴生对象，定义 DiffUtil 回调以优化列表更新。
     */
    companion object {
        // DiffUtil 回调，用于比较数据项以减少不必要的 UI 更新
        private val ResultDiffCallback = object : DiffUtil.ItemCallback<RecognitionResultEntity>() {
            override fun areItemsTheSame(oldItem: RecognitionResultEntity, newItem: RecognitionResultEntity): Boolean {
                return oldItem.id == newItem.id
            }

            override fun areContentsTheSame(oldItem: RecognitionResultEntity, newItem: RecognitionResultEntity): Boolean {
                return oldItem == newItem
            }
        }
    }
}
