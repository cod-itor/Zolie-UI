package com.zolie.app.feature.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.zolie.app.MainActivity
import com.zolie.app.R
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Android soon freezes an app that goes to the background. While a video uploads, this service keeps
 * the app running and shows the progress as a notification. It does no work of its own.
 */
class UploadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watching: Job? = null
    private var lastStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        createChannel()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        try {
            // Always first, even when the upload is already over: Android requires it after every start.
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(shownPercent(active.value)), type)
        } catch (e: RuntimeException) {
            Log.w(TAG, "The upload goes on without a notification", e)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (watching == null) {
            watching = scope.launch {
                active.map(::shownPercent).distinctUntilChanged().collect { percent ->
                    if (percent == null) {
                        finish()
                    } else {
                        getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification(percent))
                    }
                }
            }
        } else if (active.value.isEmpty()) {
            finish()
        }
        return START_NOT_STICKY
    }

    /** Stopping by id leaves the service running when another upload has just asked for it. */
    private fun finish() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(lastStartId)
    }

    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(percent: Int?): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_zolie)
            .setColor(ContextCompat.getColor(this, R.color.notification_accent))
            .setContentTitle(getString(R.string.video_uploading))
            .setContentText(percent?.let { getString(R.string.video_percent, it) })
            .setProgress(100, percent ?: 0, percent == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL, getString(R.string.video_channel), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    companion object {
        private const val TAG = "UploadService"
        private const val CHANNEL = "uploads"
        private const val NOTIFICATION_ID = 4100

        /** Progress of every running upload. */
        private val active = MutableStateFlow<Map<String, Float>>(emptyMap())

        private fun shownPercent(uploads: Map<String, Float>): Int? =
            uploads.values.takeIf { it.isNotEmpty() }?.average()?.let { percent(it.toFloat()) }

        suspend fun <T> keepRunning(context: Context, block: suspend (report: (Float) -> Unit) -> T): T {
            val id = UUID.randomUUID().toString()
            active.update { it + (id to 0f) }
            try {
                try {
                    ContextCompat.startForegroundService(context, Intent(context, UploadService::class.java))
                } catch (e: IllegalStateException) {
                    // Not allowed from the background; the upload still runs while the app does.
                    Log.w(TAG, "Uploading without the service", e)
                }
                return block { progress -> active.update { if (id in it) it + (id to progress) else it } }
            } finally {
                active.update { it - id }
            }
        }
    }
}
