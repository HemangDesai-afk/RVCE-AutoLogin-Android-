package com.example.rvce_autologin

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.rvce_autologin.utils.Logger
import com.google.android.material.floatingactionbutton.FloatingActionButton

class LogViewActivity : AppCompatActivity() {

    private lateinit var logRecyclerView: RecyclerView
    private lateinit var logAdapter: LogAdapter
    private lateinit var clearLogsButton: FloatingActionButton
    private lateinit var refreshLogsButton: FloatingActionButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_log_view)
        
        // Set up the toolbar
        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        
        // Initialize views
        logRecyclerView = findViewById(R.id.logRecyclerView)
        clearLogsButton = findViewById(R.id.clearLogsButton)
        refreshLogsButton = findViewById(R.id.refreshLogsButton)
        
        // Set up the RecyclerView
        logRecyclerView.layoutManager = LinearLayoutManager(this)
        logAdapter = LogAdapter(Logger.getAllLogs())
        logRecyclerView.adapter = logAdapter
        
        // Set up button clicks
        clearLogsButton.setOnClickListener {
            Logger.clearLogs()
            Logger.deleteLogFile(this)
            refreshLogs()
            Toast.makeText(this, "Logs cleared", Toast.LENGTH_SHORT).show()
        }
        
        refreshLogsButton.setOnClickListener {
            refreshLogs()
            Toast.makeText(this, "Logs refreshed", Toast.LENGTH_SHORT).show()
        }
    }
    
    override fun onResume() {
        super.onResume()
        refreshLogs()
    }
    
    private fun refreshLogs() {
        logAdapter.updateLogs(Logger.getAllLogs())
    }
    
    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.log_menu, menu)
        return true
    }
    
    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_share_logs -> {
                shareLogs()
                true
            }
            android.R.id.home -> {
                finish()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
    
    private fun shareLogs() {
        val logText = Logger.getLogsAsText()
        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, logText)
            type = "text/plain"
        }
        startActivity(Intent.createChooser(sendIntent, "Share logs via"))
    }
}
