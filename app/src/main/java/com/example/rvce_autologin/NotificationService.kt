package com.example.rvce_autologin

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.rvce_autologin.utils.Logger
import com.example.rvcelogin.MainActivity

class NotificationService : Service() {
    
    private lateinit var notificationManager: NotificationManager
    
    companion object {
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "rvce_login_channel"
        private const val CHANNEL_NAME = "RVCE Auto Login"
        const val ACTION_LOGIN = "com.example.rvce_autologin.ACTION_LOGIN"
        const val ACTION_STOP_SERVICE = "com.example.rvce_autologin.ACTION_STOP_SERVICE"
        
        fun startService(context: Context) {
            val intent = Intent(context, NotificationService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                Logger.i("NotificationService", "Service start requested")
            } catch (e: Exception) {
                Logger.e("NotificationService", "Failed to start service", e)
            }
        }
        
        fun stopService(context: Context) {
            val intent = Intent(context, NotificationService::class.java)
            context.stopService(intent)
            Logger.i("NotificationService", "Service stop requested")
        }
    }

    override fun onCreate() {
        super.onCreate()
        Logger.i("NotificationService", "Service created")
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createNotificationChannel()
        
        try {
            startForeground(NOTIFICATION_ID, buildNotification("Ready"))
            Logger.i("NotificationService", "Successfully started foreground service")
        } catch (e: Exception) {
            Logger.e("NotificationService", "Failed to start foreground service", e)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_LOGIN -> {
                Logger.i("NotificationService", "Login action received")
                updateNotification("Logging in...")
                performLogin()
                return START_STICKY
            }
            ACTION_STOP_SERVICE -> {
                Logger.i("NotificationService", "Stop service action received")
                stopForeground(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) Service.STOP_FOREGROUND_REMOVE else 1)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        
        try {
            startForeground(NOTIFICATION_ID, buildNotification("Auto login active"))
        } catch (e: Exception) {
            Logger.e("NotificationService", "Error in onStartCommand", e)
        }
        
        return START_STICKY
    }
    
    private fun buildNotification(status: String): android.app.Notification {
        // Create an intent for launching the app
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        // Create an intent for the login action
        val loginIntent = Intent(this, NotificationService::class.java).apply {
            action = ACTION_LOGIN
        }
        val loginPendingIntent = PendingIntent.getService(
            this,
            1,
            loginIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        // Create an intent for stopping the service
        val stopIntent = Intent(this, NotificationService::class.java).apply {
            action = ACTION_STOP_SERVICE
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("RVCE Auto Login")
            .setContentText("Status: $status")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setColor(Color.BLUE)
            .setPriority(NotificationCompat.PRIORITY_HIGH) // Use HIGH priority
            .setContentIntent(contentIntent)
            .addAction(android.R.drawable.ic_menu_send, "Login", loginPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPendingIntent)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }
    
    private fun updateNotification(status: String) {
        try {
            val notification = buildNotification(status)
            notificationManager.notify(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Logger.e("NotificationService", "Error updating notification", e)
        }
    }
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH // Use HIGH importance to ensure visibility
            ).apply {
                description = "RVCE Auto Login notifications"
                setShowBadge(true)
                enableLights(true)
                lightColor = Color.BLUE
                enableVibration(true)
            }
            
            notificationManager.createNotificationChannel(channel)
            Logger.d("NotificationService", "Notification channel created")
        }
    }
    
    private fun performLogin() {
        // Start a one-time worker to perform login
        RVCEAutoLoginWorker.enqueueUniqueWork(applicationContext)
        Logger.i("NotificationService", "Manual login initiated")
        
        // Update notification with login status
        updateNotification("Login initiated")
        
        // Schedule another notification update after a delay
        android.os.Handler().postDelayed({
            updateNotification("Login completed")
        }, 5000) // Update after 5 seconds
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }
    
    override fun onDestroy() {
        super.onDestroy()
        Logger.i("NotificationService", "Service destroyed")
    }
}
