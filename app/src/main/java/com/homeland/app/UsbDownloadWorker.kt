package com.homeland.app

import android.content.Context
import android.os.Environment
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class UsbDownloadWorker(appContext: Context, workerParams: WorkerParameters) : CoroutineWorker(appContext, workerParams) {

    private val TAG = "USB_DOWNLOAD"

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val externalDirs = applicationContext.getExternalFilesDirs(Environment.DIRECTORY_MOVIES)

            if (externalDirs.size < 2 || externalDirs[1] == null) {
                Log.w(TAG, "No removable storage found — externalDirs has only ${externalDirs.size} entry. Cannot download.")
                // Retry so the user can plug in a USB drive and it fires later
                return@withContext Result.retry()
            }

            val usbDir = externalDirs[1]!!
            Log.d(TAG, "USB target dir: ${usbDir.absolutePath}")

            val downloadFolder = File(usbDir, "HomelandDownloads")
            if (!downloadFolder.exists() && !downloadFolder.mkdirs()) {
                Log.e(TAG, "Failed to create ${downloadFolder.absolutePath} — is the USB read-only?")
                return@withContext Result.failure()
            }

            // Clean up leftover .tmp files from previous crashed runs
            downloadFolder.listFiles()
                ?.filter { it.name.endsWith(".mp4.tmp") }
                ?.forEach { stale ->
                    Log.d(TAG, "Deleting stale temp file: ${stale.name}")
                    stale.delete()
                }

            val db = FirebaseFirestore.getInstance()
            val snapshot = db.collection("homeland_movies")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(5)
                .get().await()

            Log.d(TAG, "Fetched ${snapshot.size()} movies to download")

            var successCount = 0
            var skipCount = 0
            var failCount = 0

            for (doc in snapshot.documents) {
                if (isStopped) {
                    Log.d(TAG, "Worker stopped by user — aborting")
                    return@withContext Result.failure()
                }

                val title = doc.getString("title") ?: "Unknown"
                val videoUrl = doc.getString("videoUrl") ?: ""
                if (videoUrl.isBlank()) {
                    Log.w(TAG, "Skipping '$title' — empty videoUrl")
                    skipCount++
                    continue
                }

                // 🔥 Skip HLS/DASH playlists — cannot be downloaded via plain HTTP GET
                val lowerUrl = videoUrl.lowercase()
                if (lowerUrl.contains(".m3u8") || lowerUrl.contains(".mpd") || lowerUrl.contains("/hls/") || lowerUrl.contains("/dash/")) {
                    Log.w(TAG, "Skipping '$title' — HLS/DASH stream cannot be direct-downloaded: $videoUrl")
                    skipCount++
                    continue
                }

                val safeTitle = title.replace("[^a-zA-Z0-9]".toRegex(), "_").take(80)
                if (safeTitle.isBlank()) {
                    Log.w(TAG, "Skipping — title becomes empty after sanitizing")
                    skipCount++
                    continue
                }
                val finalFile = File(downloadFolder, "$safeTitle.mp4")
                val tempFile = File(downloadFolder, "$safeTitle.mp4.tmp")

                if (finalFile.exists() && finalFile.length() > 1024) {
                    Log.d(TAG, "Already downloaded: ${finalFile.name} (${finalFile.length()} bytes)")
                    skipCount++
                    continue
                }
                // If final file exists but is tiny/corrupt, delete and re-download
                if (finalFile.exists()) {
                    Log.w(TAG, "Deleting corrupt small file: ${finalFile.name} (${finalFile.length()} bytes)")
                    finalFile.delete()
                }

                try {
                    Log.d(TAG, "Downloading '$title' from $videoUrl")
                    val url = URL(videoUrl)
                    val connection = url.openConnection() as HttpURLConnection
                    connection.connectTimeout = 30_000
                    connection.readTimeout = 60_000
                    connection.instanceFollowRedirects = true
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13; HomelandApp)")
                    connection.connect()

                    val code = connection.responseCode
                    if (code != HttpURLConnection.HTTP_OK) {
                        Log.e(TAG, "HTTP $code for '$title' ($videoUrl)")
                        connection.disconnect()
                        failCount++
                        continue
                    }

                    val contentLength = connection.contentLengthLong
                    Log.d(TAG, "Content-Length for '$title': $contentLength bytes")

                    val inputStream = connection.inputStream
                    val outputStream = FileOutputStream(tempFile)

                    val buffer = ByteArray(16 * 1024)
                    var bytesRead: Int
                    var totalRead = 0L
                    while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                        outputStream.write(buffer, 0, bytesRead)
                        totalRead += bytesRead
                        if (isStopped) {
                            Log.d(TAG, "Stopped mid-download — cleaning up '$title'")
                            outputStream.close()
                            inputStream.close()
                            connection.disconnect()
                            tempFile.delete()
                            return@withContext Result.failure()
                        }
                    }

                    outputStream.flush()
                    outputStream.close()
                    inputStream.close()
                    connection.disconnect()

                    // Verify size matched (when server sent Content-Length)
                    if (contentLength > 0 && totalRead < contentLength * 0.95) {
                        Log.e(TAG, "Size mismatch for '$title': expected ~$contentLength, got $totalRead — discarding")
                        tempFile.delete()
                        failCount++
                        continue
                    }

                    if (totalRead < 1024) {
                        Log.e(TAG, "Downloaded file too small for '$title' ($totalRead bytes) — discarding")
                        tempFile.delete()
                        failCount++
                        continue
                    }

                    // Atomic rename — file is only "visible" once fully downloaded
                    if (!tempFile.renameTo(finalFile)) {
                        Log.e(TAG, "Rename failed for '$title'")
                        tempFile.delete()
                        failCount++
                        continue
                    }

                    Log.d(TAG, "✅ Downloaded '$title' ($totalRead bytes)")
                    successCount++

                } catch (e: Exception) {
                    Log.e(TAG, "Download failed for '$title': ${e.message}", e)
                    tempFile.delete()
                    failCount++
                }
            }

            Log.d(TAG, "USB download complete — success=$successCount skip=$skipCount fail=$failCount")

            // Success as long as at least one worked, or everything was already there
            return@withContext if (failCount > 0 && successCount == 0 && skipCount == 0) {
                Result.retry()
            } else {
                Result.success()
            }

        } catch (e: Exception) {
            Log.e(TAG, "USB worker crashed: ${e.message}", e)
            Result.retry()
        }
    }
}
