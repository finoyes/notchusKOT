package com.notchus.kot.ui

import android.content.res.ColorStateList
import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.notchus.kot.R
import com.notchus.kot.data.NoteEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NotesAdapter(
    private val onComplete: (String, Boolean) -> Unit = { _, _ -> }
) : ListAdapter<NoteEntity, NotesAdapter.NoteViewHolder>(NoteDiff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NoteViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_note, parent, false)
        return NoteViewHolder(view)
    }

    override fun onBindViewHolder(holder: NoteViewHolder, position: Int) {
        holder.bind(getItem(position), onComplete)
    }

    class NoteViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val cbComplete: CheckBox = view.findViewById(R.id.cb_complete)
        private val viewPriority: View = view.findViewById(R.id.view_priority)
        private val tvCategory: TextView = view.findViewById(R.id.tv_category)
        private val tvPriority: TextView = view.findViewById(R.id.tv_priority)
        private val tvEstimated: TextView = view.findViewById(R.id.tv_estimated)
        private val tvTime: TextView = view.findViewById(R.id.tv_time)
        private val tvTask: TextView = view.findViewById(R.id.tv_task)
        private val tvScheduled: TextView = view.findViewById(R.id.tv_scheduled)

        private val timeFormat = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())

        fun bind(note: NoteEntity, onComplete: (String, Boolean) -> Unit) {
            tvCategory.text = note.category
            tvTask.text = note.text
            tvTime.text = timeFormat.format(Date(note.createdAt))

            // Completion checkbox
            cbComplete.setOnCheckedChangeListener(null)
            cbComplete.isChecked = note.isCompleted
            cbComplete.setOnCheckedChangeListener { _, checked -> onComplete(note.id, checked) }

            // Strikethrough for completed
            if (note.isCompleted) {
                tvTask.paintFlags = tvTask.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                tvTask.alpha = 0.5f
            } else {
                tvTask.paintFlags = tvTask.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                tvTask.alpha = 1f
            }

            // Priority indicator
            val ctx = itemView.context
            val priorityColorRes = when (note.priority) {
                "High" -> R.color.priority_high
                "Low" -> R.color.priority_low
                else -> R.color.priority_medium
            }
            viewPriority.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(ctx, priorityColorRes)
            )
            tvPriority.text = note.priority
            tvPriority.setTextColor(ContextCompat.getColor(ctx, priorityColorRes))

            // Estimated time
            if (note.estimatedMinutes != null) {
                tvEstimated.visibility = View.VISIBLE
                tvEstimated.text = "~${note.estimatedMinutes}m"
            } else {
                tvEstimated.visibility = View.GONE
            }

            if (note.scheduledTime != null) {
                tvScheduled.visibility = View.VISIBLE
                tvScheduled.text = "⏰ ${note.scheduledTime}"
            } else {
                tvScheduled.visibility = View.GONE
            }
        }
    }

    private object NoteDiff : DiffUtil.ItemCallback<NoteEntity>() {
        override fun areItemsTheSame(oldItem: NoteEntity, newItem: NoteEntity) =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: NoteEntity, newItem: NoteEntity) =
            oldItem == newItem
    }
}
