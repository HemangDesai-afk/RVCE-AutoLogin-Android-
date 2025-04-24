package com.example.rvce_autologin

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.rvce_autologin.utils.Logger

class LogAdapter(private var logs: List<Logger.LogEntry>) : 
    RecyclerView.Adapter<LogAdapter.LogViewHolder>() {

    class LogViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val timestampText: TextView = itemView.findViewById(R.id.timestampText)
        val levelText: TextView = itemView.findViewById(R.id.levelText)
        val tagText: TextView = itemView.findViewById(R.id.tagText)
        val messageText: TextView = itemView.findViewById(R.id.messageText)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LogViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_log, parent, false)
        return LogViewHolder(view)
    }

    override fun onBindViewHolder(holder: LogViewHolder, position: Int) {
        val logEntry = logs[logs.size - 1 - position] // Show newest logs first
        
        holder.timestampText.text = logEntry.timestamp
        holder.levelText.text = logEntry.level.toString()
        holder.tagText.text = logEntry.tag
        holder.messageText.text = logEntry.message
        
        // Set text color based on log level
        val textColor = when (logEntry.level) {
            Logger.LogLevel.DEBUG -> Color.GRAY
            Logger.LogLevel.INFO -> Color.BLACK
            Logger.LogLevel.WARNING -> Color.rgb(255, 165, 0) // Orange
            Logger.LogLevel.ERROR -> Color.RED
        }
        holder.levelText.setTextColor(textColor)
    }

    override fun getItemCount() = logs.size

    fun updateLogs(newLogs: List<Logger.LogEntry>) {
        logs = newLogs
        notifyDataSetChanged()
    }
}
