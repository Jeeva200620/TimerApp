package com.example.japatracker

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.example.japatracker.service.AndroidTimerPlatformHooks
import com.example.japatracker.service.TimerCoordinator
import com.example.japatracker.ui.main.MainScreen
import com.example.japatracker.ui.theme.JapaTrackerTheme

class MainActivity : ComponentActivity() {

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AndroidTimerPlatformHooks.ensureNotificationChannels(this)
        requestNotificationPermissionIfNeeded()

        val coordinator = TimerCoordinator.getInstance(this)
        coordinator.completeIfDue()
        coordinator.refreshSnapshot()

        setContent {
            JapaTrackerTheme {
                MainScreen(coordinator = coordinator)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val coordinator = TimerCoordinator.getInstance(this)
        coordinator.completeIfDue()
        coordinator.refreshSnapshot()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
