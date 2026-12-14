package com.example.billkeeper.data.repository

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class DownloadResult { STARTED, IN_PROGRESS, ALREADY_DOWNLOADED, FAILED }

internal suspend fun downloadUpdate(context: Context, update: AppUpdate): DownloadResult =
    withContext(Dispatchers.IO) {
        try {
            val manager = context.getSystemService(DownloadManager::class.java)
            manager.findDownload(update)?.let { return@withContext it }

            val request = DownloadManager.Request(Uri.parse(update.downloadUrl))
                .setTitle("小小账本 ${update.tag}")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)

            // Older devices use the system-managed download destination without storage permission.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                request.setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    "BillKeeper-${update.tag}-${System.currentTimeMillis()}.apk"
                )
            }
            if (manager.enqueue(request) > 0) DownloadResult.STARTED else DownloadResult.FAILED
        } catch (_: RuntimeException) {
            // The system download provider can be disabled or unavailable.
            DownloadResult.FAILED
        }
    }

private fun DownloadManager.findDownload(update: AppUpdate): DownloadResult? {
    query(DownloadManager.Query())?.use { cursor ->
        val uriColumn = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_URI)
        val statusColumn = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
        val idColumn = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)
        while (cursor.moveToNext()) {
            if (cursor.getString(uriColumn) != update.downloadUrl) continue
            when (cursor.getInt(statusColumn)) {
                DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PENDING,
                DownloadManager.STATUS_PAUSED -> return DownloadResult.IN_PROGRESS
                DownloadManager.STATUS_SUCCESSFUL -> {
                    // DownloadManager may retain a completed entry after the user deletes its file.
                    try {
                        openDownloadedFile(cursor.getLong(idColumn)).use {
                            if (it.statSize == update.sizeBytes) return DownloadResult.ALREADY_DOWNLOADED
                        }
                    } catch (_: IOException) {
                        continue
                    }
                }
            }
        }
    }
    return null
}
