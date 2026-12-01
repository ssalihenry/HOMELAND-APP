package com.homeland.app

import android.content.Context
import android.os.Environment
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
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            // 1. Find the USB Drive
            val externalDirs = applicationContext.getExternalFilesDirs(Environment.DIRECTORY_MOVIES)
            
            // Index 1 is usually the USB drive if it exists
            val usbDir = if (externalDirs.size > 1 && externalDirs[1] != null) externalDirs[1] else return@withContext Result.failure()
            
            val downloadFolder = File(usbDir, "HomelandDownloads")
            if (!downloadFolder.exists()) downloadFolder.mkdirs()

            // 2. Fetch the latest 5 movies from Firestore
            val db = FirebaseFirestore.getInstance()
            val snapshot = db.collection("homeland_movies")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(5)
                .get().await()

            // 3. Download them directly to the USB
            for (doc in snapshot.documents) {
                val title = doc.getString("title") ?: "Unknown"
                val videoUrl = doc.getString("videoUrl") ?: continue
                
                // Clean title for filename
                val safeTitle = title.replace("[^a-zA-Z0-9]".toRegex(), "_")
                val file = File(downloadFolder, "$safeTitle.mp4")
                
                if (!file.exists()) {
                    try {
                        val url = URL(videoUrl)
                        val connection = url.openConnection() as HttpURLConnection
                        connection.connectTimeout = 15000
                        connection.readTimeout = 15000
                        connection.connect()
                        
                        if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                            val inputStream = connection.inputStream
                            val outputStream = FileOutputStream(file)
                            
                            val buffer = ByteArray(8192)
                            var bytesRead: Int
                            while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                                outputStream.write(buffer, 0, bytesRead)
                            }
                            
                            outputStream.close()
                            inputStream.close()
                        }
                        connection.disconnect()
                    } catch (e: Exception) {
                        // Ignore individual movie download failures and continue to next
                    }
                }
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
