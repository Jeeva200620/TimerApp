package com.example.japatracker.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.example.japatracker.MainActivity
import com.example.japatracker.R
import com.example.japatracker.data.TimerStatus
import com.example.japatracker.domain.JapaCalculator
import com.example.japatracker.service.AlarmSoundPlayer
import com.example.japatracker.service.TimerCoordinator

class JapaWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val coordinator = TimerCoordinator.getInstance(context)
        when (intent.action) {
            ACTION_WIDGET_TOGGLE -> {
                AlarmSoundPlayer.stop(context)
                coordinator.completeIfDue()
                coordinator.toggleStartPauseResume()
            }
            ACTION_WIDGET_RESET -> {
                AlarmSoundPlayer.stop(context)
                coordinator.reset()
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_TOGGLE = "com.example.japatracker.ACTION_WIDGET_TOGGLE"
        const val ACTION_WIDGET_RESET = "com.example.japatracker.ACTION_WIDGET_RESET"

        fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(
                ComponentName(appContext, JapaWidgetProvider::class.java)
            )
            for (id in ids) {
                updateWidget(appContext, manager, id)
            }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val coordinator = TimerCoordinator.getInstance(context)
            coordinator.refreshSnapshot()
            val snapshot = coordinator.snapshot.value
            val state = snapshot.timerState
            val remainingMs = coordinator.getRemainingMs()

            val views = RemoteViews(context.packageName, R.layout.widget_japa)
            val totalFormatted = JapaCalculator.formatNumber(snapshot.totalRepetitions)
            val targetFormatted = JapaCalculator.formatNumber(JapaCalculator.LIFETIME_TARGET)
            views.setTextViewText(R.id.widget_lifetime, "$totalFormatted / $targetFormatted")
            views.setTextViewText(
                R.id.widget_today,
                "Today: ${JapaCalculator.formatNumber(snapshot.todayRepetitions)}"
            )
            views.setTextViewText(
                R.id.widget_estimate,
                "+${state.estimatedRepetitions} reps"
            )

            if (state.status == TimerStatus.RUNNING && remainingMs > 0L) {
                views.setViewVisibility(R.id.widget_chronometer, View.VISIBLE)
                views.setViewVisibility(R.id.widget_timer_text, View.GONE)
                views.setChronometerCountDown(R.id.widget_chronometer, true)
                views.setChronometer(
                    R.id.widget_chronometer,
                    SystemClock.elapsedRealtime() + remainingMs,
                    null,
                    true
                )
            } else {
                views.setViewVisibility(R.id.widget_chronometer, View.GONE)
                views.setViewVisibility(R.id.widget_timer_text, View.VISIBLE)
                views.setChronometer(R.id.widget_chronometer, SystemClock.elapsedRealtime(), null, false)
                views.setTextViewText(
                    R.id.widget_timer_text,
                    JapaCalculator.formatMillis(remainingMs)
                )
            }

            val toggleLabel = when (state.status) {
                TimerStatus.IDLE -> "Start"
                TimerStatus.RUNNING -> "Pause"
                TimerStatus.PAUSED -> "Resume"
            }
            views.setTextViewText(R.id.widget_btn_toggle, toggleLabel)

            val openAppPending = PendingIntent.getActivity(
                context,
                1,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_header, openAppPending)
            views.setOnClickPendingIntent(R.id.widget_lifetime, openAppPending)

            val togglePending = PendingIntent.getBroadcast(
                context,
                2,
                Intent(context, JapaWidgetProvider::class.java).apply {
                    action = ACTION_WIDGET_TOGGLE
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_toggle, togglePending)

            val resetPending = PendingIntent.getBroadcast(
                context,
                3,
                Intent(context, JapaWidgetProvider::class.java).apply {
                    action = ACTION_WIDGET_RESET
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_reset, resetPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
