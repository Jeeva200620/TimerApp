package com.example.japatracker.service

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ACTION_STOP_ALARM) {
            AlarmSoundPlayer.stop(context)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(AndroidTimerPlatformHooks.NOTIFICATION_COMPLETED_ID)
        }
    }

    companion object {
        const val ACTION_STOP_ALARM = "com.example.japatracker.ACTION_STOP_ALARM"
    }
}
