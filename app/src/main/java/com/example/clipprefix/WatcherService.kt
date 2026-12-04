package com.example.clipprefix

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.database.ContentObserver
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.util.concurrent.Executors

class WatcherService : Service() {

    private val tag = "ClipPrefix"
    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val renamed = HashSet<String>()

    private val imgUri: Uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    private val vidUri: Uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI

    private var ready = false
    private var lastImg = 0L
    private var lastVid = 0L

    private val scanTask = Runnable { worker.execute { scanAll() } }

    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            handler.removeCallbacks(scanTask)
            handler.postDelayed(scanTask, 1500)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("watch", "Watcher", NotificationManager.IMPORTANCE_MIN)
        )
        val n = Notification.Builder(this, "watch")
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle("Clip Prefix chalche")
            .setContentText("Notun screenshot/recording er naam e prefix boshbe")
            .build()
        startForeground(1, n)

        contentResolver.registerContentObserver(imgUri, true, observer)
        contentResolver.registerContentObserver(vidUri, true, observer)
        worker.execute { initIds() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        contentResolver.unregisterContentObserver(observer)
        handler.removeCallbacks(scanTask)
        worker.shutdown()
        super.onDestroy()
    }

    // ---- logic ----

    private fun initIds(): Boolean {
        return try {
            lastImg = maxId(imgUri)
            lastVid = maxId(vidUri)
            ready = true
            true
        } catch (e: Exception) {
            Log.w(tag, "init failed (permission?)", e)
            false
        }
    }

    private fun maxId(uri: Uri): Long {
        contentResolver.query(
            uri, arrayOf(MediaStore.MediaColumns._ID), null, null,
            "${MediaStore.MediaColumns._ID} DESC"
        )?.use { c -> if (c.moveToFirst()) return c.getLong(0) }
        return 0L
    }

    private fun scanAll() {
        // permission na thakle purano sob file rename hoye jete pare, tai init na hole kichu korbo na
        if (!ready && !initIds()) return
        try {
            lastImg = process(imgUri, lastImg)
            lastVid = process(vidUri, lastVid)
        } catch (e: Exception) {
            Log.w(tag, "scan failed", e)
        }
    }

    @Suppress("DEPRECATION")
    private fun process(uri: Uri, lastId: Long): Long {
        var maxSeen = lastId
        val found = ArrayList<String>()
        contentResolver.query(
            uri,
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATA),
            "${MediaStore.MediaColumns._ID} > ?",
            arrayOf(lastId.toString()),
            "${MediaStore.MediaColumns._ID} ASC"
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                if (id > maxSeen) maxSeen = id
                c.getString(1)?.let { found.add(it) }
            }
        }
        for (p in found) handle(p)
        return maxSeen
    }

    private fun handle(path: String) {
        val lower = path.lowercase()
        if (!(lower.contains("/screenshots/") || lower.contains("screenrecord"))) return
        if (path in renamed) return

        val prefix = Prefs.getPrefix(this)
        if (prefix.isEmpty()) return

        val f = File(path)
        if (!f.exists()) return
        if (f.name.startsWith("$prefix - ")) return

        waitStable(f)

        val dest = File(f.parentFile, "$prefix - ${f.name}")
        if (dest.exists()) return
        if (f.renameTo(dest)) {
            renamed.add(dest.path)
            MediaScannerConnection.scanFile(this, arrayOf(f.path, dest.path), null, null)
            Log.i(tag, "renamed -> ${dest.name}")
        } else {
            Log.w(tag, "rename failed: $path (All files access on ache?)")
        }
    }

    /** Video record cholle file size barte thake; size stable hole rename kori. */
    private fun waitStable(f: File) {
        var last = -1L
        var same = 0
        var tries = 0
        while (tries < 120 && same < 2) {
            val s = f.length()
            if (s == last && s > 0) same++ else same = 0
            last = s
            tries++
            Thread.sleep(500)
        }
    }
}
