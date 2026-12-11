package com.xdustatom.auryxbrowser.services

import android.content.Context
import android.os.Environment
import android.os.Handler
import android.os.Looper
import com.xdustatom.auryxbrowser.models.DownloadItem
import com.xdustatom.auryxbrowser.models.DownloadStatus
import com.xdustatom.auryxbrowser.utils.PreferencesManager
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Real download engine on OkHttp (already a project dependency).
 *
 * - Files land in the app-specific Downloads folder
 *   (getExternalFilesDir(DIRECTORY_DOWNLOADS), internal filesDir as
 *   fallback), openable through the existing FileProvider.
 * - Progress/status are written to PreferencesManager and pushed to
 *   registered listeners on the main thread.
 * - Pause cancels the call and keeps the partial file; resume sends a
 *   Range request and appends on HTTP 206, or restarts cleanly on 200.
 * - Incognito downloads pass record=false: the file is saved but no
 *   record (name/URL) is ever persisted.
 */
object DownloadEngine {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val calls = ConcurrentHashMap<String, Call>()
    private val pausing = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val cancelling = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val unrecorded = ConcurrentHashMap<String, DownloadItem>()
    private val listeners = Collections.newSetFromMap(ConcurrentHashMap<() -> Unit, Boolean>())
    private val mainHandler = Handler(Looper.getMainLooper())

    fun addListener(listener: () -> Unit) { listeners.add(listener) }
    fun removeListener(listener: () -> Unit) { listeners.remove(listener) }

    private fun notifyListeners() {
        mainHandler.post { listeners.forEach { runCatching { it() } } }
    }

    fun isActive(id: String): Boolean = calls.containsKey(id)

    /** Directory downloads are written to (created on demand). */
    fun downloadDir(context: Context): File {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "Downloads")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /** Unique file for [fileName] inside the download directory. */
    fun destinationFile(context: Context, fileName: String): File {
        val safe = fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "download" }
        var candidate = File(downloadDir(context), safe)
        if (!candidate.exists()) return candidate
        val dot = safe.lastIndexOf('.')
        val base = if (dot > 0) safe.substring(0, dot) else safe
        val ext = if (dot > 0) safe.substring(dot) else ""
        var i = 1
        while (candidate.exists()) {
            candidate = File(downloadDir(context), "$base ($i)$ext")
            i++
        }
        return candidate
    }

    /**
     * Start (or resume) [item]. When [record] is true the item is stored
     * in PreferencesManager first if it is not there yet.
     */
    fun start(
        context: Context,
        item: DownloadItem,
        cookie: String? = null,
        userAgent: String? = null,
        record: Boolean = true
    ) {
        val appContext = context.applicationContext
        if (calls.containsKey(item.id)) return
        if (record) {
            val prefs = PreferencesManager(appContext)
            if (prefs.getDownloads().none { it.id == item.id }) prefs.addDownload(item)
        } else {
            unrecorded[item.id] = item
        }

        val file = File(item.filePath)
        file.parentFile?.mkdirs()
        val existing = if (file.exists()) file.length() else 0L
        val resumeFrom = if (item.status == DownloadStatus.PAUSED) existing else 0L
        if (resumeFrom == 0L && file.exists()) file.delete()

        item.status = DownloadStatus.DOWNLOADING
        item.errorMessage = null
        item.downloadedSize = resumeFrom
        persist(appContext, item, record)

        val builder = Request.Builder().url(item.url)
        if (!cookie.isNullOrBlank()) builder.header("Cookie", cookie)
        if (!userAgent.isNullOrBlank()) builder.header("User-Agent", userAgent)
        if (resumeFrom > 0) builder.header("Range", "bytes=$resumeFrom-")

        val call = client.newCall(builder.build())
        calls[item.id] = call
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                calls.remove(item.id)
                when {
                    pausing.remove(item.id) -> {
                        item.status = DownloadStatus.PAUSED
                        item.downloadedSize = File(item.filePath).length()
                    }
                    cancelling.remove(item.id) -> {
                        item.status = DownloadStatus.CANCELLED
                        runCatching { File(item.filePath).delete() }
                        item.downloadedSize = 0
                        item.progress = 0
                    }
                    else -> {
                        item.status = DownloadStatus.FAILED
                        item.errorMessage = e.message
                    }
                }
                persist(appContext, item, record)
                if (!record) unrecorded.remove(item.id)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    if (!response.isSuccessful && response.code != 206) {
                        throw IOException("HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IOException("Risposta vuota")
                    val append = resumeFrom > 0 && response.code == 206
                    val bodyLength = body.contentLength()
                    item.totalSize = when {
                        bodyLength < 0 -> item.totalSize
                        append -> resumeFrom + bodyLength
                        else -> bodyLength
                    }
                    if (!append) item.downloadedSize = 0
                    response.header("Content-Type")?.substringBefore(';')?.trim()
                        ?.takeIf { it.isNotBlank() }?.let { item.mimeType = it }
                    persist(appContext, item, record)

                    var lastNotify = 0L
                    var lastPercent = -1
                    body.byteStream().use { input ->
                        FileOutputStream(file, append).use { output ->
                            val buffer = ByteArray(32 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                item.downloadedSize += read
                                item.progress = if (item.totalSize > 0) {
                                    ((item.downloadedSize * 100) / item.totalSize)
                                        .toInt().coerceIn(0, 100)
                                } else 0
                                val now = System.currentTimeMillis()
                                if (item.progress != lastPercent && now - lastNotify > 300) {
                                    lastPercent = item.progress
                                    lastNotify = now
                                    persist(appContext, item, record)
                                }
                            }
                            output.flush()
                        }
                    }
                    calls.remove(item.id)
                    item.status = DownloadStatus.COMPLETED
                    item.progress = 100
                    if (item.totalSize <= 0) item.totalSize = item.downloadedSize
                    persist(appContext, item, record)
                } catch (e: Exception) {
                    calls.remove(item.id)
                    when {
                        pausing.remove(item.id) -> {
                            item.status = DownloadStatus.PAUSED
                            item.downloadedSize = File(item.filePath).length()
                        }
                        cancelling.remove(item.id) -> {
                            item.status = DownloadStatus.CANCELLED
                            runCatching { File(item.filePath).delete() }
                            item.downloadedSize = 0
                            item.progress = 0
                        }
                        else -> {
                            item.status = DownloadStatus.FAILED
                            item.errorMessage = e.message
                        }
                    }
                    persist(appContext, item, record)
                } finally {
                    response.close()
                    if (!record) unrecorded.remove(item.id)
                }
            }
        })
    }

    /** Pause a running download, keeping the partial file for resume. */
    fun pause(context: Context, item: DownloadItem) {
        val call = calls[item.id]
        if (call == null) {
            if (item.status == DownloadStatus.DOWNLOADING ||
                item.status == DownloadStatus.PENDING
            ) {
                item.status = DownloadStatus.PAUSED
                persist(context.applicationContext, item, isRecorded(context, item))
            }
            return
        }
        pausing.add(item.id)
        call.cancel()
    }

    /** Cancel a download and delete its partial file. */
    fun cancel(context: Context, item: DownloadItem) {
        val call = calls[item.id]
        if (call == null) {
            item.status = DownloadStatus.CANCELLED
            runCatching { File(item.filePath).delete() }
            item.downloadedSize = 0
            item.progress = 0
            persist(context.applicationContext, item, isRecorded(context, item))
            return
        }
        cancelling.add(item.id)
        call.cancel()
    }

    fun pauseAll(context: Context) {
        val prefs = PreferencesManager(context.applicationContext)
        prefs.getDownloads()
            .filter { it.status == DownloadStatus.DOWNLOADING }
            .forEach { pause(context, it) }
    }

    private fun isRecorded(context: Context, item: DownloadItem): Boolean =
        !unrecorded.containsKey(item.id)

    private fun persist(context: Context, item: DownloadItem, record: Boolean) {
        if (record) {
            runCatching { PreferencesManager(context).updateDownload(item) }
        }
        notifyListeners()
    }
}
