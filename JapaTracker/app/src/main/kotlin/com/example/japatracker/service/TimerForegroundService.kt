package com.example.japatracker.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.japatracker.MainActivity
import com.example.japatracker.R
import com.example.japatracker.data.TimerStatus
import com.example.japatracker.domain.JapaCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TimerForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        AndroidTimerPlatformHooks.ensureNotificationChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val coordinator = TimerCoordinator.getInstance(this)
        when (intent?.action) {
            ACTION_PAUSE -> {
                coordinator.pause()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_RESET -> {
                coordinator.reset()
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val state = coordinator.currentState()
        if (state.status != TimerStatus.RUNNING) {
            stopSelf()
            return START_NOT_STICKY
        }

        val remainingMs = coordinator.getRemainingMs()
        if (remainingMs <= 0L) {
            coordinator.completeIfDue()
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification(remainingMs, state.estimatedRepetitions)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                AndroidTimerPlatformHooks.NOTIFICATION_ONGOING_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(AndroidTimerPlatformHooks.NOTIFICATION_ONGOING_ID, notification)
        }

        startTickLoop(coordinator)
        return START_STICKY
    }

    private fun startTickLoop(coordinator: TimerCoordinator) {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            while (isActive) {
                val state = coordinator.currentState()
                if (state.status != TimerStatus.RUNNING) {
                    stopSelf()
                    break
                }
                val remaining = coordinator.getRemainingMs()
                if (remaining <= 0L) {
                    coordinator.completeIfDue()
                    stopSelf()
                    break
                }
                manager.notify(
                    AndroidTimerPlatformHooks.NOTIFICATION_ONGOING_ID,
                    buildNotification(remaining, state.estimatedRepetitions)
                )
                delay(1000L)
            }
        }
    }

    private fun buildNotification(remainingMs: Long, estimatedReps: Int): android.app.Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val pauseIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, TimerForegroundService::class.java).apply { action = ACTION_PAUSE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val resetIntent = PendingIntent.getService(
            this,
            12,
            Intent(this, TimerForegroundService::class.java).apply { action = ACTION_RESET },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val formatted = JapaCalculator.formatMillis(remainingMs)
        return NotificationCompat.Builder(this, AndroidTimerPlatformHooks.CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_japa_timer)
            .setContentTitle("Japa Session Running • $formatted")
            .setContentText("Completing adds +$estimatedReps repetitions")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(0, "Pause", pauseIntent)
            .addAction(0, "Reset", resetIntent)
            .build()
    }

    override fun onDestroy() {
        tickJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val ACTION_PAUSE = "com.example.japatracker.ACTION_SERVICE_PAUSE"
        private const val ACTION_RESET = "com.example.japatracker.ACTION_SERVICE_RESET"
    }
}
