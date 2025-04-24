package com.shogun.rvce_autologin

import android.content.Context
import androidx.work.*
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.shogun.rvce_autologin.utils.Logger
import com.shogun.rvcelogin.MainActivity
import okhttp3.*
import java.io.IOException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.regex.Pattern
import javax.net.ssl.*

class RVCEAutoLoginWorker(
    context: Context,
    workerParams: WorkerParameters
) : Worker(context, workerParams) {

    companion object {
        private const val TAG = "RVCEAutoLoginWorker"
        private const val UNIQUE_WORK_NAME = "rvce_auto_login_work"
        
        /**
         * Enqueues the RVCEAutoLoginWorker with uniqueness constraints
         * to ensure only one instance runs at a time.
         * 
         * @param context The application context
         * @return Operation if work was enqueued, or null if credentials are missing
         */
        fun enqueueUniqueWork(context: Context): Operation? {
            if (!hasValidCredentials(context)) {
                Logger.w(TAG, "Cannot enqueue work - credentials missing")
                return null
            }
            
            Logger.i(TAG, "Enqueueing unique work with name $UNIQUE_WORK_NAME")
            
            val workRequest = OneTimeWorkRequestBuilder<RVCEAutoLoginWorker>()
                .build()
                
            // This will ignore new work requests if one with the same name is already pending or running
            return WorkManager.getInstance(context)
                .enqueueUniqueWork(
                    UNIQUE_WORK_NAME,
                    ExistingWorkPolicy.KEEP,
                    workRequest
                )
        }
        
        /**
         * Checks if valid credentials exist in shared preferences
         */
        fun hasValidCredentials(context: Context): Boolean {
            val sharedPreferences = context.getSharedPreferences(
                MainActivity.PREFS_NAME,
                Context.MODE_PRIVATE
            )
            val username = sharedPreferences.getString(MainActivity.USERNAME_KEY, "") ?: ""
            val password = sharedPreferences.getString(MainActivity.PASSWORD_KEY, "") ?: ""
            return username.isNotEmpty() && password.isNotEmpty()
        }
    }

    // Create a trust manager that doesn't validate certificate chains
    private val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
        override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
    })

    // Install the all-trusting trust manager
    private val sslContext = SSLContext.getInstance("TLS").apply {
        init(null, trustAllCerts, SecureRandom())
    }
    
    // Create all-trusting host name verifier
    private val hostnameVerifier = HostnameVerifier { _, _ -> true }

    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .sslSocketFactory(sslContext.socketFactory, trustAllCerts[0] as X509TrustManager)
        .hostnameVerifier(hostnameVerifier)
        .build()

    override fun doWork(): Result {
        Logger.i(TAG, "Starting auto login process...")
        
        // Get saved credentials
        val sharedPreferences = applicationContext.getSharedPreferences(
            MainActivity.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        
        val username = sharedPreferences.getString(MainActivity.USERNAME_KEY, "") ?: ""
        val password = sharedPreferences.getString(MainActivity.PASSWORD_KEY, "") ?: ""
        
        if (username.isEmpty() || password.isEmpty()) {
            Logger.e(TAG, "No credentials found, cannot proceed with login")
            return Result.failure()
        }
        
        try {
            performLogin(username, password)
            return Result.success()
        } catch (e: Exception) {
            Logger.e(TAG, "Login failed", e)
            return Result.retry()
        }
    }
    
    private fun performLogin(username: String, password: String) {
        Logger.d(TAG, "Checking network connection...")
        
        // Check if already connected
        val checkRequest = Request.Builder()
            .url("http://rvce.edu.in")
            .get()
            .build()
            
        client.newCall(checkRequest).execute().use { response ->
            val responseBody = response.body?.string() ?: ""
            
            // Log response details
            Logger.d(TAG, "Check connection response code: ${response.code}")
            Logger.d(TAG, "Check connection response body: ${responseBody}")
            
            // Update the logging
            if (response.code == 200 && !responseBody.contains("fgtauth")) {
                Logger.i(TAG, "Already connected to the network")
                return
            }
            
            Logger.i(TAG, "Connection needed, attempting to log in...")
            
            // Extract login URL and token
            val linkPattern = Pattern.compile("window.location=\"([^\"]+)\"")
            val linkMatcher = linkPattern.matcher(responseBody)
            
            val tokenPattern = Pattern.compile("fgtauth\\?([a-zA-Z0-9=_-]+)")
            val tokenMatcher = tokenPattern.matcher(responseBody)
            
            if (!linkMatcher.find()) {
                Logger.e(TAG, "Couldn't find redirect link in response")
                throw IOException("Login page not detected")
            }
            
            val link = linkMatcher.group(1)
            Logger.d(TAG, "Link: $link")
            
            if (tokenMatcher.find()) {
                val token = tokenMatcher.group(1)
                Logger.d(TAG, "Token: $token")
            }
            
            // Request the login page
            val loginPageRequest = Request.Builder()
                .url(link)
                .get()
                .build()
                
            client.newCall(loginPageRequest).execute().use { loginPageResponse ->
                val loginPageBody = loginPageResponse.body?.string() ?: ""
                
                // Log login page response
                Logger.d(TAG, "Login page response code: ${loginPageResponse.code}")
                Logger.d(TAG, "Login page response body: ${loginPageBody}")
                
                // Extract form values
                val redirPattern = Pattern.compile("<input type=\"hidden\" name=\"4Tredir\" value=\"([^\"]+)\"")
                val redirMatcher = redirPattern.matcher(loginPageBody)
                
                val magicPattern = Pattern.compile("<input type=\"hidden\" name=\"magic\" value=\"([^\"]+)\"")
                val magicMatcher = magicPattern.matcher(loginPageBody)
                
                if (!redirMatcher.find() || !magicMatcher.find()) {
                    Logger.e(TAG, "Couldn't find required form values")
                    throw IOException("Login form values not found")
                }
                
                val redirValue = redirMatcher.group(1)
                val magicValue = magicMatcher.group(1)
                
                Logger.d(TAG, "4Tredir value: $redirValue")
                Logger.d(TAG, "Magic value: $magicValue")
                
                // Build form data
                val formBody = FormBody.Builder()
                    .add("4Tredir", redirValue)
                    .add("magic", magicValue)
                    .add("username", username)
                    .add("password", password)
                    .build()
                
                // Submit login form
                val loginSubmitRequest = Request.Builder()
                    .url("https://172.16.0.2:1003/")
                    .post(formBody)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.7")
                    .header("Cache-Control", "max-age=0")
                    .header("Connection", "keep-alive")
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .header("Host", "172.16.0.2:1003")
                    .header("Origin", "https://172.16.0.2:1003")
                    .header("Referer", link)
                    .header("Upgrade-Insecure-Requests", "1")
                    .header("User-Agent", "Mozilla/5.0 (Android) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Mobile Safari/537.36")
                    .build()
                
                client.newCall(loginSubmitRequest).execute().use { loginSubmitResponse ->
                    val loginResponseBody = loginSubmitResponse.body?.string() ?: ""
                    Logger.d(TAG, "Login response code: ${loginSubmitResponse.code}")
                    Logger.d(TAG, "Login response body: ${loginResponseBody}")
                    Logger.d(TAG, "Login attempt completed")
                }
            }
        }
    }
}
