package com.anantyan.wavault.feature.analytics

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject

interface ModelDownloadNotifier {
    fun showMlKitDownloading()
    fun showMlKitCompleted()
    fun dismissMlKit()
    fun showGeminiNanoDownloading(downloadedBytes: Long, totalBytes: Long)
    fun showGeminiNanoCompleted()
    fun showGeminiNanoCancelled()
    fun showGeminiNanoFailed(reason: String?)
    fun dismissGeminiNano()
}

fun ensureModelDownloadNotificationChannel(context: Context) {
    runCatching { AndroidModelDownloadNotifier.ensureChannel(context) }
}

internal object GeminiNanoDownloadCancellationBus {
    private val _cancelEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val cancelEvents: SharedFlow<Unit> = _cancelEvents.asSharedFlow()

    fun requestCancel() {
        _cancelEvents.tryEmit(Unit)
    }
}

class GeminiNanoCancelDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        if (intent?.action == ACTION_CANCEL_GEMINI_NANO_DOWNLOAD) {
            GeminiNanoDownloadCancellationBus.requestCancel()
            AndroidModelDownloadNotifier.postGeminiNanoCancelled(context)
        }
    }

    companion object {
        const val ACTION_CANCEL_GEMINI_NANO_DOWNLOAD =
            "com.anantyan.wavault.action.CANCEL_GEMINI_NANO_DOWNLOAD"
    }
}

internal class AndroidModelDownloadNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ModelDownloadNotifier {

    override fun showMlKitDownloading() {
        if (!canPostNotifications(context)) {
            Log.i(TAG, "Skip ML Kit downloading notif: POST_NOTIFICATIONS denied")
            return
        }
        runCatching {
            val manager = ensureChannel(context) ?: return
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("Mengunduh model ML Kit")
                .setContentText("Menyiapkan model ekstraksi Info Penting (~12 MB)...")
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setProgress(0, 0, true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            manager.notify(NOTIFICATION_ID_MLKIT, notification)
            Log.i(TAG, "Posted ML Kit downloading notif")
        }
    }

    override fun showMlKitCompleted() {
        if (!canPostNotifications(context)) return
        runCatching {
            val manager = ensureChannel(context) ?: return
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Model ML Kit siap")
                .setContentText("Pemindaian Info Penting kini berjalan 100% lokal di perangkat.")
                .setOngoing(false)
                .setAutoCancel(true)
                .setSilent(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setProgress(0, 0, false)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            manager.notify(NOTIFICATION_ID_MLKIT, notification)
            Log.i(TAG, "Posted ML Kit completed notif")
        }
    }

    override fun dismissMlKit() {
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID_MLKIT)
        }
    }

    override fun showGeminiNanoDownloading(downloadedBytes: Long, totalBytes: Long) {
        if (!canPostNotifications(context)) {
            Log.i(TAG, "Skip Gemini Nano downloading notif: POST_NOTIFICATIONS denied")
            return
        }
        runCatching {
            val manager = ensureChannel(context) ?: return
            val cancelIntent = Intent(context, GeminiNanoCancelDownloadReceiver::class.java).apply {
                action = GeminiNanoCancelDownloadReceiver.ACTION_CANCEL_GEMINI_NANO_DOWNLOAD
            }
            val cancelPendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_CANCEL_GEMINI,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("Mengunduh model Gemini Nano")
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Batalkan",
                    cancelPendingIntent,
                )

            if (totalBytes > 0L) {
                val percent = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                builder
                    .setContentText("${formatDownloadMb(downloadedBytes)} / ${formatDownloadMb(totalBytes)} ($percent%)")
                    .setProgress(100, percent, false)
            } else {
                builder
                    .setContentText("Mengunduh model Gemini Nano di perangkat...")
                    .setProgress(0, 0, true)
            }

            manager.notify(NOTIFICATION_ID_GEMINI_NANO, builder.build())
            Log.i(TAG, "Posted Gemini Nano downloading notif (bytes=$downloadedBytes/$totalBytes)")
        }
    }

    override fun showGeminiNanoCompleted() {
        if (!canPostNotifications(context)) return
        runCatching {
            val manager = ensureChannel(context) ?: return
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Model Gemini Nano siap")
                .setContentText("Ringkasan chat kini menggunakan Gemini Nano di perangkat.")
                .setOngoing(false)
                .setAutoCancel(true)
                .setSilent(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setProgress(0, 0, false)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            manager.notify(NOTIFICATION_ID_GEMINI_NANO, notification)
            Log.i(TAG, "Posted Gemini Nano completed notif")
        }
    }

    override fun showGeminiNanoCancelled() {
        postGeminiNanoCancelled(context)
    }

    override fun showGeminiNanoFailed(reason: String?) {
        if (!canPostNotifications(context)) return
        runCatching {
            val manager = ensureChannel(context) ?: return
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle("Unduhan Gemini Nano gagal")
                .setContentText(reason ?: "Tidak dapat mengunduh model Gemini Nano.")
                .setOngoing(false)
                .setAutoCancel(true)
                .setSilent(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setProgress(0, 0, false)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            manager.notify(NOTIFICATION_ID_GEMINI_NANO, notification)
            Log.i(TAG, "Posted Gemini Nano failed notif")
        }
    }

    override fun dismissGeminiNano() {
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID_GEMINI_NANO)
        }
    }

    companion object {
        private const val TAG = "WaVaultModelNotif"
        private const val CHANNEL_ID = "wavault_model_downloads_v2"
        private const val CHANNEL_NAME = "Unduhan Model AI"
        private const val NOTIFICATION_ID_MLKIT = 2001
        private const val NOTIFICATION_ID_GEMINI_NANO = 2002
        private const val REQUEST_CODE_CANCEL_GEMINI = 2102

        private fun canPostNotifications(context: Context): Boolean {
            return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
        }

        internal fun ensureChannel(context: Context): NotificationManager? {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return null
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    setSound(null, null)
                    enableVibration(false)
                }
                manager.createNotificationChannel(channel)
                Log.i(TAG, "Created notification channel $CHANNEL_ID (IMPORTANCE_DEFAULT, silent)")
            }
            return manager
        }

        internal fun postGeminiNanoCancelled(context: Context) {
            if (!canPostNotifications(context)) return
            runCatching {
                val manager = ensureChannel(context) ?: return
                val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_menu_close_clear_cancel)
                    .setContentTitle("Unduhan Gemini Nano dibatalkan")
                    .setContentText("Ringkasan chat tetap tersedia memakai mesin lokal.")
                    .setOngoing(false)
                    .setAutoCancel(true)
                    .setSilent(true)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setProgress(0, 0, false)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .build()
                manager.notify(NOTIFICATION_ID_GEMINI_NANO, notification)
                Log.i(TAG, "Posted Gemini Nano cancelled notif")
            }
        }
    }
}

internal fun formatDownloadMb(bytes: Long): String {
    val mb = bytes.coerceAtLeast(0L) / (1024.0 * 1024.0)
    return String.format(indonesianLocale, "%.1f MB", mb)
}
