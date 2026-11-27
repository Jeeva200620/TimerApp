package com.example.japatracker.service

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Vibrator
import android.os.VibratorManager
import com.example.japatracker.R

object AlarmSoundPlayer {
    private const val AUTO_STOP_MS = 15_000L
    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var autoStopRunnable: Runnable? = null

    fun play(context: Context) {
        val appContext = context.applicationContext
        synchronized(lock) {
            stopAudioLocked()
            runCatching {
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    appContext.resources.openRawResourceFd(R.raw.timer_alarm).use { afd ->
                        setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    }
                    isLooping = true
                    prepare()
                    start()
                }
                mediaPlayer = player
                val stopTask = Runnable { stop(appContext) }
                autoStopRunnable = stopTask
                mainHandler.postDelayed(stopTask, AUTO_STOP_MS)
            }
        }
    }

    fun stop(context: Context? = null) {
        synchronized(lock) {
            stopAudioLocked()
        }
        context?.let { cancelVibration(it.applicationContext) }
    }

    private fun stopAudioLocked() {
        autoStopRunnable?.let { mainHandler.removeCallbacks(it) }
        autoStopRunnable = null
        mediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) {
                    player.stop()
                }
            }
            runCatching { player.release() }
        }
        mediaPlayer = null
    }

    private fun cancelVibration(context: Context) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                manager.defaultVibrator.cancel()
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                vibrator.cancel()
            }
        }
    }
}
