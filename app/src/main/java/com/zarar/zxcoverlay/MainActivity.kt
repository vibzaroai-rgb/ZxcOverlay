package com.zarar.zxcoverlay

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var tvPermission: TextView
    private lateinit var tvStatus: TextView

    // Notification permission (Android 13+) so the foreground notification is visible.
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* optional */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvPermission = findViewById(R.id.tvPermission)
        tvStatus = findViewById(R.id.tvStatus)

        findViewById<Button>(R.id.btnStart).setOnClickListener { onStartClicked() }
        findViewById<Button>(R.id.btnStop).setOnClickListener {
            stopService(Intent(this, OverlayService::class.java))
            tvStatus.setText(R.string.status_stopped)
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
    }

    private fun onStartClicked() {
        if (!Settings.canDrawOverlays(this)) {
            // Send the user to the "Display over other apps" screen for this app.
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
            Toast.makeText(this, R.string.permission_needed, Toast.LENGTH_LONG).show()
            return
        }

        ContextCompat.startForegroundService(this, Intent(this, OverlayService::class.java))
        tvStatus.setText(R.string.status_running)
        // Send the app to the background so the floating bubble is visible.
        moveTaskToBack(true)
    }

    private fun refreshUi() {
        val granted = Settings.canDrawOverlays(this)
        tvPermission.setText(if (granted) R.string.permission_granted else R.string.permission_needed)
        tvPermission.setTextColor(
            ContextCompat.getColor(this, if (granted) R.color.green else R.color.danger)
        )
        tvStatus.setText(
            if (OverlayService.isRunning) R.string.status_running else R.string.status_stopped
        )
    }
}
