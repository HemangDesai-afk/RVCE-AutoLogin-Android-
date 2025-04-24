package com.example.rvcelogin

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import com.example.rvce_autologin.LogViewActivity
import com.example.rvce_autologin.NotificationService
import com.example.rvce_autologin.R
import com.example.rvce_autologin.RVCEAutoLoginWorker
import com.example.rvce_autologin.utils.Logger
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var usernameEditText: EditText
    private lateinit var passwordEditText: EditText
    private lateinit var saveCredentialsButton: Button
    private lateinit var startLoginButton: Button
    private lateinit var viewLogsButton: Button
    private lateinit var statusTextView: TextView
    private lateinit var sharedPreferences: SharedPreferences
    
    companion object {
        const val PREFS_NAME = "RVCE_CREDENTIALS"
        const val USERNAME_KEY = "USERNAME"
        const val PASSWORD_KEY = "PASSWORD"
        const val WORK_TAG = "RVCE_LOGIN_WORK"
        const val AUTO_LOGIN_ENABLED_KEY = "AUTO_LOGIN_ENABLED"
        private const val NOTIFICATION_PERMISSION_REQUEST_CODE = 100
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.main_activity)

        // Initialize the logger
        Logger.init(applicationContext)
        Logger.i("MainActivity", "Application started")
        
        usernameEditText = findViewById(R.id.usernameEditText)
        passwordEditText = findViewById(R.id.passwordEditText)
        saveCredentialsButton = findViewById(R.id.saveCredentialsButton)
        startLoginButton = findViewById(R.id.startLoginButton)
        viewLogsButton = findViewById(R.id.viewLogsButton)
        statusTextView = findViewById(R.id.statusTextView)
        sharedPreferences = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // Load saved credentials
        loadCredentials()
        
        // Check if auto login was previously enabled
        if (sharedPreferences.getBoolean(AUTO_LOGIN_ENABLED_KEY, false)) {
            updateButtonState(true)
            startAutoLogin()
            checkNotificationPermission()
        }

        saveCredentialsButton.setOnClickListener {
            saveCredentials()
        }

        startLoginButton.setOnClickListener {
            val isEnabled = !sharedPreferences.getBoolean(AUTO_LOGIN_ENABLED_KEY, false)
            
            if (isEnabled) {
                startAutoLogin()
                checkNotificationPermission()
            } else {
                stopAutoLogin()
                stopNotificationService()
            }
            
            updateButtonState(isEnabled)
            
            with(sharedPreferences.edit()) {
                putBoolean(AUTO_LOGIN_ENABLED_KEY, isEnabled)
                apply()
            }
        }
        
        viewLogsButton.setOnClickListener {
            startActivity(Intent(this, LogViewActivity::class.java))
        }
        
        Logger.i("MainActivity", "MainActivity initialized")
    }

    private fun loadCredentials() {
        val username = sharedPreferences.getString(USERNAME_KEY, "")
        val password = sharedPreferences.getString(PASSWORD_KEY, "")
        usernameEditText.setText(username)
        passwordEditText.setText(password)
        Logger.d("MainActivity", "Credentials loaded from preferences")
    }

    private fun saveCredentials() {
        val username = usernameEditText.text.toString()
        val password = passwordEditText.text.toString()

        with(sharedPreferences.edit()) {
            putString(USERNAME_KEY, username)
            putString(PASSWORD_KEY, password)
            apply()
        }
        Logger.i("MainActivity", "Credentials saved")
        statusTextView.text = "Status: Credentials Saved"
    }

    private fun startAutoLogin() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val loginWorkRequest = PeriodicWorkRequest.Builder(
            RVCEAutoLoginWorker::class.java,
            40, // Repeat interval
            TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .addTag(WORK_TAG)
            .build()

        WorkManager.getInstance(this).enqueue(loginWorkRequest)
        Logger.i("MainActivity", "Auto login scheduled (every 40 minutes)")
        statusTextView.text = "Status: Auto Login Started"
    }
    
    private fun stopAutoLogin() {
        WorkManager.getInstance(this).cancelAllWorkByTag(WORK_TAG)
        Logger.i("MainActivity", "Auto login stopped")
        statusTextView.text = "Status: Auto Login Stopped"
    }
    
    private fun updateButtonState(isEnabled: Boolean) {
        startLoginButton.text = if (isEnabled) "Stop Auto Login" else "Start Auto Login"
    }
    
    private fun checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            when {
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == 
                        PackageManager.PERMISSION_GRANTED -> {
                    // Permission already granted
                    startNotificationService()
                }
                ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.POST_NOTIFICATIONS) -> {
                    // Show rationale and then request
                    showNotificationPermissionDialog()
                }
                else -> {
                    // No rationale needed, request directly
                    ActivityCompat.requestPermissions(
                        this,
                        arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                        NOTIFICATION_PERMISSION_REQUEST_CODE
                    )
                }
            }
        } else {
            // For older Android versions, no runtime permission needed
            startNotificationService()
        }
    }
    
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Logger.i("MainActivity", "Notification permission granted")
                startNotificationService()
            } else {
                Logger.w("MainActivity", "Notification permission denied")
                Toast.makeText(
                    this,
                    "Notification permission denied. Persistent notification won't appear.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
    
    private fun showNotificationPermissionDialog() {
        AlertDialog.Builder(this)
            .setTitle("Notification Permission")
            .setMessage("To show the login button in notification bar, we need notification permission.")
            .setPositiveButton("Grant") { _, _ ->
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    NOTIFICATION_PERMISSION_REQUEST_CODE
                )
            }
            .setNegativeButton("Skip") { _, _ ->
                Toast.makeText(this, "No notification will be shown", Toast.LENGTH_SHORT).show()
            }
            .show()
    }
    
    private fun startNotificationService() {
        try {
            NotificationService.startService(this)
            Logger.i("MainActivity", "Notification service started")
        } catch (e: Exception) {
            Logger.e("MainActivity", "Failed to start notification service", e)
            Toast.makeText(this, "Failed to show notification", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun stopNotificationService() {
        try {
            NotificationService.stopService(this)
            Logger.i("MainActivity", "Notification service stopped")
        } catch (e: Exception) {
            Logger.e("MainActivity", "Failed to stop notification service", e)
        }
    }

    override fun onResume() {
        super.onResume()
        // Refresh notification when app comes to foreground if auto login is enabled
        if (sharedPreferences.getBoolean(AUTO_LOGIN_ENABLED_KEY, false)) {
            checkNotificationPermission()
        }
    }
}