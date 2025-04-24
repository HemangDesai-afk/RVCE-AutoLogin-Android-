package com.shogun.rvce_autologin

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textview.MaterialTextView
import com.google.android.material.appbar.MaterialToolbar
import com.shogun.rvce_autologin.LogViewActivity
import com.shogun.rvce_autologin.NotificationService
import com.shogun.rvce_autologin.R
import com.shogun.rvce_autologin.RVCEAutoLoginWorker
import com.shogun.rvce_autologin.utils.Logger
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var usernameEditText: TextInputEditText
    private lateinit var passwordEditText: TextInputEditText
    private lateinit var saveCredentialsButton: MaterialButton
    private lateinit var startLoginButton: MaterialButton
    private lateinit var statusTextView: MaterialTextView
    private lateinit var topAppBar: MaterialToolbar
    private lateinit var sharedPreferences: SharedPreferences
    
    companion object {
        const val PREFS_NAME = "RVCE_CREDENTIALS"
        const val USERNAME_KEY = "USERNAME"
        const val PASSWORD_KEY = "PASSWORD"
        const val WORK_TAG = "RVCE_LOGIN_WORK"
        const val AUTO_LOGIN_ENABLED_KEY = "AUTO_LOGIN_ENABLED"
        const val FIRST_TIME_KEY = "FIRST_TIME"
        const val NOTIFICATION_SERVICE_RUNNING_KEY = "NOTIFICATION_SERVICE_RUNNING"
        const val NOTIFICATION_PERMISSION_REQUESTED_KEY = "NOTIFICATION_PERMISSION_REQUESTED"
        private const val NOTIFICATION_PERMISSION_REQUEST_CODE = 100
        private const val FGS_PERMISSION_REQUEST_CODE = 101
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.main_activity)

        // Initialize the logger
        Logger.init(applicationContext)
        Logger.i("MainActivity", "Application started")
        
        // Only do minimal setup for showing dialog
        setupMinimalViews()
        
        // Setup toolbar with title and subtitle
        setSupportActionBar(topAppBar)
        supportActionBar?.title = "RVCE Auto Login"
        supportActionBar?.subtitle = "By shogun05"
        
        // Reset notification permission requested flag on app start
        with(sharedPreferences.edit()) {
            putBoolean(NOTIFICATION_PERMISSION_REQUESTED_KEY, false)
            apply()
        }
        
        // Always show instructions dialog first
        showAppUsageDialog()
    }
    
    private fun setupMinimalViews() {
        topAppBar = findViewById(R.id.topAppBar)
        sharedPreferences = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    
    private fun setupViews() {
        usernameEditText = findViewById(R.id.usernameEditText)
        passwordEditText = findViewById(R.id.passwordEditText)
        saveCredentialsButton = findViewById(R.id.saveCredentialsButton)
        startLoginButton = findViewById(R.id.startLoginButton)
        statusTextView = findViewById(R.id.statusTextView)
    }
    
    private fun completeInitialization() {
        // Set up the rest of the views
        setupViews()
        
        // Load saved credentials
        loadCredentials()
        
        // Update button state based on credentials availability
        updateStartLoginButtonState()
        
        // Check if auto login was previously enabled
        if (sharedPreferences.getBoolean(AUTO_LOGIN_ENABLED_KEY, false)) {
            updateButtonState(true)
            startAutoLogin()
            // Note: Not requesting notification permission here anymore
        }

        // Setup button click listeners
        setupClickListeners()
        
        Logger.i("MainActivity", "MainActivity initialization completed")
    }
    
    private fun setupClickListeners() {
        saveCredentialsButton.setOnClickListener {
            saveCredentials()
            updateStartLoginButtonState()
        }

        startLoginButton.setOnClickListener {
            if (!hasValidCredentials()) {
                showMissingCredentialsDialog()
                return@setOnClickListener
            }
            
            val isEnabled = !sharedPreferences.getBoolean(AUTO_LOGIN_ENABLED_KEY, false)
            
            if (isEnabled) {
                startAutoLogin()
                // Always request notification permission when starting auto login
                // Resetting the flag to ensure it shows every time
                with(sharedPreferences.edit()) {
                    putBoolean(NOTIFICATION_PERMISSION_REQUESTED_KEY, false)
                    apply()
                }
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
    }
    
    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }
    
    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_view_logs -> {
                startActivity(Intent(this, LogViewActivity::class.java))
                true
            }
            R.id.action_help -> {
                showHelpDialog() // Use dedicated help dialog without initialization
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
    
    private fun showAppUsageDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_app_usage, null)
        
        MaterialAlertDialogBuilder(this)
            .setTitle(android.text.SpannableString("Welcome to RVCE Auto Login").apply {
            setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 
                   0, this.length, android.text.Spannable.SPAN_INCLUSIVE_INCLUSIVE)
            })
            .setView(dialogView)
            .setPositiveButton("OK") { _, _ ->
            // Complete initialization only after dialog is dismissed
            completeInitialization()
            }
            .setCancelable(false) // User must acknowledge instructions
            .show()
        // Update first time flag if needed
        if (sharedPreferences.getBoolean(FIRST_TIME_KEY, true)) {
            with(sharedPreferences.edit()) {
                putBoolean(FIRST_TIME_KEY, false)
                apply()
            }
        }
    }
    
    private fun showHelpDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_app_usage, null)
        
        MaterialAlertDialogBuilder(this)
            .setTitle("RVCE Auto Login Help")
            .setView(dialogView)
            .setPositiveButton("OK", null) // Just dismiss the dialog, no initialization
            .show()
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

        // Easter egg check
        if (username == "hshrikardesai.cs23" && password == "cse@1331") {
            MaterialAlertDialogBuilder(this)
                .setTitle("Nice try bozo")
                .setMessage("Go ahead and use your og credentials")
                .setPositiveButton("Accept failure", null)
                .show()
            Logger.i("MainActivity", "Easter egg triggered")
            return
        }

        with(sharedPreferences.edit()) {
            putString(USERNAME_KEY, username)
            putString(PASSWORD_KEY, password)
            apply()
        }
        Logger.i("MainActivity", "Credentials saved")
        statusTextView.text = "Status: Credentials Saved"
    }
    
    /**
     * Checks if valid credentials exist in shared preferences
     */
    private fun hasValidCredentials(): Boolean {
        val username = sharedPreferences.getString(USERNAME_KEY, "") ?: ""
        val password = sharedPreferences.getString(PASSWORD_KEY, "") ?: ""
        return username.isNotEmpty() && password.isNotEmpty()
    }
    
    /**
     * Shows a dialog informing the user that credentials are required
     */
    private fun showMissingCredentialsDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Credentials Required")
            .setMessage("Please enter your username and password, then save them before enabling auto login.")
            .setPositiveButton("OK", null)
            .show()
    }
    
    /**
     * Updates the state of the Start Auto Login button based on credential presence
     */
    private fun updateStartLoginButtonState() {
        val isAutoLoginEnabled = sharedPreferences.getBoolean(AUTO_LOGIN_ENABLED_KEY, false)
        val hasCredentials = hasValidCredentials()
        
        startLoginButton.isEnabled = hasCredentials || isAutoLoginEnabled
        
        if (!hasCredentials && !isAutoLoginEnabled) {
            startLoginButton.alpha = 0.5f
            statusTextView.text = "Status: Enter and save credentials first"
        } else {
            startLoginButton.alpha = 1.0f
            if (!isAutoLoginEnabled) {
                statusTextView.text = "Status: Ready"
            }
        }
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
        // Prevent multiple requests in the same session
        if (sharedPreferences.getBoolean(NOTIFICATION_PERMISSION_REQUESTED_KEY, false)) {
            Logger.d("MainActivity", "Notification permission already requested this session")
            
            // If we already have notification permission, proceed to check FGS
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && 
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == 
                PackageManager.PERMISSION_GRANTED) {
                checkForegroundServicePermission()
            } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                // For older Android versions, check FGS permission
                checkForegroundServicePermission()
            }
            return
        }
        
        // First time request - mark as requested
        with(sharedPreferences.edit()) {
            putBoolean(NOTIFICATION_PERMISSION_REQUESTED_KEY, true)
            apply()
        }
        
        // First check for notification permission for Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            when {
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == 
                        PackageManager.PERMISSION_GRANTED -> {
                    // Notification permission granted, now check for FGS permission
                    Logger.d("MainActivity", "Notification permission already granted")
                    checkForegroundServicePermission()
                }
                ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.POST_NOTIFICATIONS) -> {
                    // Show rationale and then request
                    showNotificationPermissionDialog()
                }
                else -> {
                    // Show user-friendly dialog first
                    MaterialAlertDialogBuilder(this)
                        .setTitle("Enable Notifications")
                        .setMessage("This app provides a convenient login button in the notification bar. Would you like to enable notifications to use this feature?")
                        .setPositiveButton("Enable") { _, _ ->
                            ActivityCompat.requestPermissions(
                                this,
                                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                                NOTIFICATION_PERMISSION_REQUEST_CODE
                            )
                        }
                        .setNegativeButton("Not Now") { dialog, _ ->
                            dialog.dismiss()
                            Toast.makeText(this, "You can enable notifications later in Settings", Toast.LENGTH_LONG).show()
                        }
                        .setCancelable(false)  // User must make a choice
                        .show()
                    
                    Logger.d("MainActivity", "Showed initial notification permission dialog")
                }
            }
        } else {
            // For older Android versions, check FGS permission
            checkForegroundServicePermission()
        }
    }
    
    private fun showNotificationPermissionDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Permission Required")
            .setMessage("We need notification permission to show the login button in your notification bar. This allows you to log in quickly without opening the app.")
            .setPositiveButton("Grant Permission") { _, _ ->
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    NOTIFICATION_PERMISSION_REQUEST_CODE
                )
            }
            .setNegativeButton("Cancel") { dialog, _ ->
                dialog.dismiss()
                Toast.makeText(this, "Notification features won't work without permission", Toast.LENGTH_LONG).show()
            }
            .show()
    }
    
    private fun checkForegroundServicePermission() {
        // For Android 14+ (API 34+), check for foreground service permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) { // API 34
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.FOREGROUND_SERVICE_DATA_SYNC) == 
                    PackageManager.PERMISSION_GRANTED) {
                // Both permissions granted, start service
                startNotificationService()
            } else {
                // Request FGS permission
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.FOREGROUND_SERVICE_DATA_SYNC),
                    FGS_PERMISSION_REQUEST_CODE
                )
            }
        } else {
            // For Android 13 or lower, no FGS permission needed
            startNotificationService()
        }
    }
    
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        
        when (requestCode) {
            NOTIFICATION_PERMISSION_REQUEST_CODE -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    Logger.i("MainActivity", "Notification permission granted")
                    // Now check for FGS permission
                    checkForegroundServicePermission()
                } else {
                    Logger.w("MainActivity", "Notification permission denied")
                    Toast.makeText(
                        this,
                        "Notification permission denied. Persistent notification won't appear.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            FGS_PERMISSION_REQUEST_CODE -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    Logger.i("MainActivity", "Foreground service permission granted")
                    startNotificationService()
                } else {
                    Logger.w("MainActivity", "Foreground service permission denied")
                    Toast.makeText(
                        this,
                        "Cannot show persistent notification without required permissions.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }
    
    private fun startNotificationService() {
        try {
            // Check if service is already running
            if (!sharedPreferences.getBoolean(NOTIFICATION_SERVICE_RUNNING_KEY, false)) {
                NotificationService.startService(this)
                // Mark the service as running
                with(sharedPreferences.edit()) {
                    putBoolean(NOTIFICATION_SERVICE_RUNNING_KEY, true)
                    apply()
                }
                Logger.i("MainActivity", "Notification service started")
            } else {
                Logger.d("MainActivity", "Notification service already running")
            }
        } catch (e: Exception) {
            Logger.e("MainActivity", "Failed to start notification service", e)
            Toast.makeText(this, "Failed to show notification", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun stopNotificationService() {
        try {
            NotificationService.stopService(this)
            // Mark the service as stopped
            with(sharedPreferences.edit()) {
                putBoolean(NOTIFICATION_SERVICE_RUNNING_KEY, false)
                apply()
            }
            Logger.i("MainActivity", "Notification service stopped")
        } catch (e: Exception) {
            Logger.e("MainActivity", "Failed to stop notification service", e)
        }
    }

    override fun onResume() {
        super.onResume()
        
        // Make sure UI elements are set up
        if (::statusTextView.isInitialized && ::startLoginButton.isInitialized) {
            updateStartLoginButtonState()
            // Not auto-checking notifications on resume anymore
        }
    }
}