package com.example.japatracker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.japatracker.data.TimerStatus
import com.example.japatracker.widget.JapaWidgetProvider

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED) {
            return
        }

        val coordinator = TimerCoordinator.getInstance(context)
        val state = coordinator.currentState()
        if (state.status == TimerStatus.RUNNING) {
            val remaining = coordinator.getRemainingMs()
            if (remaining <= 0L) {
                coordinator.completeIfDue()
            } else {
                AndroidTimerPlatformHooks(context.applicationContext)
                    .onTimerStartedOrResumed(state.targetEndWallMs)
            }
        }
        coordinator.refreshSnapshot()
        JapaWidgetProvider.updateAllWidgets(context)
    }
}
