package com.example.rvcelogin

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import com.example.rvce_autologin.LogViewActivity
import com.example.rvce_autologin.R
import com.example.rvce_autologin.RVCEAutoLoginWorker
import com.example.rvce_autologin.utils.Logger
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {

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

        saveCredentialsButton.setOnClickListener {
            saveCredentials()
        }

        startLoginButton.setOnClickListener {
            startAutoLogin()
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
}