package dev.snag.app.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import dev.snag.app.Naming
import dev.snag.app.SnagApplication
import dev.snag.app.userMessage
import androidx.work.workDataOf
import dev.snag.app.MainActivity
import dev.snag.core.DownloadException
import dev.snag.core.DownloadObserver
import dev.snag.core.downloadToFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Downloads one progressive media URL with Rust, then publishes it to
 * MediaStore (Download/Snag). Runs as WorkManager foreground work so it
 * survives the app being backgrounded, with progress in the notification.
 */
class DownloadWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    private val cancelled = AtomicBoolean(false)

    override suspend fun doWork(): Result {
        val url = inputData.getString(KEY_URL)
            ?: return Result.failure(workDataOf(KEY_ERROR to "Missing URL"))
        val displayName = inputData.getString(KEY_NAME) ?: "snag-download"
        val mime = inputData.getString(KEY_MIME) ?: "application/octet-stream"

        val cacheDir = File(applicationContext.cacheDir, "downloads").apply { mkdirs() }
        val tempFile = File(cacheDir, "$displayName.part")

        try {
            setForeground(buildForegroundInfo(displayName, -1))
        } catch (_: Exception) {
            // Foreground may be refused (e.g. notifications denied); still attempt the download.
        }

        return coroutineScope {
            // WorkManager cancels the worker's coroutine when the work is stopped.
            // CoroutineWorker.onStopped is final, so observe cancellation here.
            coroutineContext[Job]?.invokeOnCompletion { cause ->
                if (cause != null) cancelled.set(true)
            }
            val downloaded = AtomicLong(0)
            val total = AtomicLong(-1)
            val observer = object : DownloadObserver {
                override fun onProgress(downloadedBytes: ULong, totalBytes: ULong?) {
                    downloaded.set(downloadedBytes.toLong())
                    total.set(totalBytes?.toLong() ?: -1L)
                }

                override fun isCancelled(): Boolean = cancelled.get()
            }

            val ticker = launch {
                while (isActive) {
                    delay(300)
                    val d = downloaded.get()
                    val t = total.get()
                    val percent = if (t > 0) ((d * 100) / t).toInt().coerceIn(0, 100) else -1
                    setProgress(workDataOf("downloaded" to d, "total" to t, "percent" to percent))
                    try {
                        setForeground(buildForegroundInfo(displayName, percent))
                    } catch (_: Exception) {
                    }
                }
            }

            try {
                val result = downloadToFile(url, tempFile.absolutePath, observer)
                ticker.cancel()

                val savedName = uniqueName(displayName)
                val uri = saveToDownloads(tempFile, savedName, mime)
                tempFile.delete()
                if (uri == null) {
                    Result.failure(workDataOf(KEY_ERROR to "Couldn't save to Downloads"))
                } else {
                    Result.success(
                        workDataOf(
                            KEY_SAVED_NAME to savedName,
                            KEY_URI to uri.toString(),
                            "bytes" to result.bytes.toLong(),
                        ),
                    )
                }
            } catch (e: Exception) {
                ticker.cancel()
                tempFile.delete()
                val raw = e.message.orEmpty()
                if (cancelled.get() || e is DownloadException.Cancelled || raw.contains("cancel", ignoreCase = true)) {
                    Result.failure(workDataOf(KEY_ERROR to "Cancelled"))
                } else {
                    val message = e.userMessage() ?: raw.takeIf { it.isNotBlank() } ?: "Download failed"
                    Result.failure(workDataOf(KEY_ERROR to message))
                }
            }
        }
    }

    private fun buildForegroundInfo(displayName: String, percent: Int): ForegroundInfo {
        ensureChannel()
        val cancelIntent = PendingIntent.getBroadcast(
            applicationContext,
            0,
            Intent(applicationContext, CancelReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val openIntent = PendingIntent.getActivity(
            applicationContext,
            0,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = when {
            percent < 0 -> displayName
            percent >= 100 -> "$displayName · 100%"
            else -> "$displayName · $percent%"
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Goat Downloader")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .setProgress(100, if (percent < 0) 0 else percent, percent <= 0)
            .addAction(0, "Cancel", cancelIntent)
            .build()
        return ForegroundInfo(
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    private fun ensureChannel() {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Downloads", NotificationManager.IMPORTANCE_LOW),
            )
        }
    }

    private fun uniqueName(name: String): String {
        val folder = targetFolder()
        val resolver = applicationContext.contentResolver
        val selection =
            "${MediaStore.Downloads.DISPLAY_NAME} = ? AND ${MediaStore.Downloads.RELATIVE_PATH} LIKE ?"
        var exists = false
        resolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Downloads.DISPLAY_NAME),
            selection,
            arrayOf(name, "Download/$folder%"),
            null,
        )?.use { cursor -> exists = cursor.moveToFirst() }
        if (!exists) return name
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        return "$stem-${System.currentTimeMillis() / 1000}$ext"
    }

    private suspend fun saveToDownloads(file: File, displayName: String, mime: String): Uri? =
        withContext(Dispatchers.IO) {
            val resolver = applicationContext.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/${targetFolder()}")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext null
            try {
                val out = resolver.openOutputStream(uri) ?: return@withContext null
                out.use { stream ->
                    file.inputStream().use { input -> input.copyTo(stream) }
                }
                val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
                uri
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                null
            }
        }

    private fun targetFolder(): String =
        Naming.sanitizeFolder(
            (applicationContext as SnagApplication).settings.state.value.downloadFolder,
        )

    companion object {
        const val UNIQUE_NAME = "snag-download"
        const val CHANNEL_ID = "snag-downloads"
        const val NOTIFICATION_ID = 4201
        const val KEY_URL = "url"
        const val KEY_NAME = "displayName"
        const val KEY_MIME = "mime"
        const val KEY_ERROR = "error"
        const val KEY_SAVED_NAME = "savedName"
        const val KEY_URI = "uri"
    }
}
