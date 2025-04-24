package com.example.rvce_autologin.utils

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Centralized logging system for the RVCE Auto Login application.
 * Logs messages to both Android LogCat and a file on device storage.
 */
object Logger {
    private const val LOG_FILE_NAME = "rvce_autologin_log.txt"
    private const val MAX_LOG_FILE_SIZE = 1024 * 1024 // 1MB
    private const val MAX_LOGS_IN_MEMORY = 500
    
    private lateinit var logFile: File
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    private val logExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    
    // In-memory logs for displaying in the app
    private val inMemoryLogs = Collections.synchronizedList(mutableListOf<LogEntry>())
    
    /**
     * Initialize the logger with an application context
     */
    fun init(context: Context) {
        logFile = File(context.getExternalFilesDir(null), LOG_FILE_NAME)
        
        // Truncate log file if it exceeds maximum size
        if (logFile.exists() && logFile.length() > MAX_LOG_FILE_SIZE) {
            truncateLogFile()
        }
        
        d("Logger", "Logger initialized. Log file location: ${logFile.absolutePath}")
    }
    
    /**
     * Log a debug message
     */
    fun d(tag: String, message: String) {
        log(LogLevel.DEBUG, tag, message, null)
    }
    
    /**
     * Log an info message
     */
    fun i(tag: String, message: String) {
        log(LogLevel.INFO, tag, message, null)
    }
    
    /**
     * Log a warning message
     */
    fun w(tag: String, message: String) {
        log(LogLevel.WARNING, tag, message, null)
    }
    
    /**
     * Log an error message
     */
    fun e(tag: String, message: String, throwable: Throwable? = null) {
        log(LogLevel.ERROR, tag, message, throwable)
    }
    
    /**
     * Get all in-memory logs as a string
     */
    fun getAllLogs(): List<LogEntry> {
        return inMemoryLogs.toList()
    }
    
    /**
     * Clear all in-memory logs
     */
    fun clearLogs() {
        inMemoryLogs.clear()
    }
    
    /**
     * Get logs as plain text (for sharing)
     */
    fun getLogsAsText(): String {
        return inMemoryLogs.joinToString("\n") { it.toString() }
    }
    
    /**
     * Delete the log file
     */
    fun deleteLogFile(context: Context) {
        logExecutor.execute {
            try {
                logFile = File(context.getExternalFilesDir(null), LOG_FILE_NAME)
                if (logFile.exists()) {
                    logFile.delete()
                    logFile = File(context.getExternalFilesDir(null), LOG_FILE_NAME)
                }
                d("Logger", "Log file deleted")
            } catch (e: Exception) {
                Log.e("Logger", "Error deleting log file", e)
            }
        }
    }
    
    private fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
        val timestamp = dateFormat.format(Date())
        val logMessage = "[$timestamp] $level/$tag: $message"
        
        // Log to LogCat
        when (level) {
            LogLevel.DEBUG -> Log.d(tag, message)
            LogLevel.INFO -> Log.i(tag, message)
            LogLevel.WARNING -> Log.w(tag, message)
            LogLevel.ERROR -> Log.e(tag, message, throwable)
        }
        
        // Save to in-memory log list
        val logEntry = LogEntry(timestamp, level, tag, message, throwable?.message)
        addToInMemoryLogs(logEntry)
        
        // Save to file in background
        logExecutor.execute {
            try {
                if (::logFile.isInitialized) {
                    FileWriter(logFile, true).use { writer ->
                        writer.append(logEntry.toString()).append('\n')
                        if (throwable != null) {
                            val stackTrace = getStackTraceAsString(throwable)
                            writer.append(stackTrace).append('\n')
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("Logger", "Error writing to log file", e)
            }
        }
    }
    
    private fun addToInMemoryLogs(logEntry: LogEntry) {
        synchronized(inMemoryLogs) {
            inMemoryLogs.add(logEntry)
            // Keep the log size manageable
            if (inMemoryLogs.size > MAX_LOGS_IN_MEMORY) {
                inMemoryLogs.removeAt(0)
            }
        }
    }
    
    private fun getStackTraceAsString(throwable: Throwable): String {
        val sw = java.io.StringWriter()
        val pw = PrintWriter(sw)
        throwable.printStackTrace(pw)
        return sw.toString()
    }
    
    private fun truncateLogFile() {
        try {
            // Keep only the last portion of the log file
            val content = logFile.readText()
            val lines = content.lines()
            val linesToKeep = lines.takeLast((lines.size * 0.7).toInt()) // Keep ~70% of the file
            logFile.writeText(linesToKeep.joinToString("\n"))
        } catch (e: Exception) {
            Log.e("Logger", "Error truncating log file", e)
            // If truncation fails, just delete and recreate
            logFile.delete()
        }
    }
    
    enum class LogLevel {
        DEBUG, INFO, WARNING, ERROR;
        
        override fun toString(): String = name.substring(0, 1)
    }
    
    data class LogEntry(
        val timestamp: String,
        val level: LogLevel,
        val tag: String,
        val message: String,
        val errorDetail: String? = null
    ) {
        override fun toString(): String {
            val base = "[$timestamp] ${level.toString()}/$tag: $message"
            return if (errorDetail != null) {
                "$base\nError: $errorDetail"
            } else {
                base
            }
        }
    }
}
