package com.example.japatracker.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.japatracker.MainActivity
import com.example.japatracker.R
import com.example.japatracker.widget.JapaWidgetProvider

class AndroidTimerPlatformHooks(private val context: Context) : TimerPlatformHooks {

    override fun onTimerStartedOrResumed(targetEndWallMs: Long) {
        scheduleExactAlarm(targetEndWallMs)
        val serviceIntent = Intent(context, TimerForegroundService::class.java)
        runCatching {
            ContextCompat.startForegroundService(context, serviceIntent)
        }
    }

    override fun onTimerStoppedOrPaused() {
        cancelAlarm()
        context.stopService(Intent(context, TimerForegroundService::class.java))
    }

    override fun onSessionCompleted(repetitionsAdded: Int, soundEnabled: Boolean) {
        ensureNotificationChannels(context)
        if (soundEnabled) {
            playGentleChime()
        }
        vibrateGently()
        postCompletionNotification(repetitionsAdded)
    }

    override fun onStateUpdated() {
        JapaWidgetProvider.updateAllWidgets(context)
    }

    private fun scheduleExactAlarm(targetEndWallMs: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = alarmPendingIntent()
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                targetEndWallMs,
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                targetEndWallMs,
                pendingIntent
            )
        }
    }

    private fun cancelAlarm() {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(alarmPendingIntent())
    }

    private fun alarmPendingIntent(): PendingIntent {
        val intent = Intent(context, TimerAlarmReceiver::class.java).apply {
            action = ACTION_TIMER_EXPIRED
        }
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun playGentleChime() {
        AlarmSoundPlayer.play(context)
    }

    private fun vibrateGently() {
        runCatching {
            val effect = VibrationEffect.createWaveform(longArrayOf(0L, 180L, 90L, 220L), -1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                manager.defaultVibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                vibrator.vibrate(effect)
            }
        }
    }

    private fun postCompletionNotification(repetitionsAdded: Int) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openIntent = PendingIntent.getActivity(
            context,
            100,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopAlarmIntent = PendingIntent.getBroadcast(
            context,
            101,
            Intent(context, AlarmActionReceiver::class.java).apply {
                action = AlarmActionReceiver.ACTION_STOP_ALARM
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_COMPLETED)
            .setSmallIcon(R.drawable.ic_japa_timer)
            .setContentTitle("Japa Session Complete")
            .setContentText("Added +$repetitionsAdded repetitions to your count.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .setDeleteIntent(stopAlarmIntent)
            .addAction(0, "Stop Alarm", stopAlarmIntent)
            .build()
        manager.notify(NOTIFICATION_COMPLETED_ID, notification)
    }

    companion object {
        const val ACTION_TIMER_EXPIRED = "com.example.japatracker.ACTION_TIMER_EXPIRED"
        const val CHANNEL_ONGOING = "japa_timer_ongoing"
        const val CHANNEL_COMPLETED = "japa_timer_completed"
        const val NOTIFICATION_ONGOING_ID = 1001
        const val NOTIFICATION_COMPLETED_ID = 1002
        private const val ALARM_REQUEST_CODE = 2001

        fun ensureNotificationChannels(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ongoing = NotificationChannel(
                CHANNEL_ONGOING,
                "Active Japa Timer",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows remaining time while a Japa session is running."
                setSound(null, null)
                enableVibration(false)
            }

            val completed = NotificationChannel(
                CHANNEL_COMPLETED,
                "Session Completion",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifies when a timed Japa session finishes."
                setSound(null, AudioAttributes.Builder().build())
                enableVibration(false)
            }

            manager.createNotificationChannel(ongoing)
            manager.createNotificationChannel(completed)
        }
    }
}
