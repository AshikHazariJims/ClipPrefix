package com.example.clipprefix

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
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
            handler.postDelayed(scanTask, 1000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(1, buildNotification(this))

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

    companion object {
        private const val CHANNEL = "watch2"

        /** Notification tap korlei clipboard theke prefix set hoy. */
        fun buildNotification(ctx: Context): Notification {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Watcher", NotificationManager.IMPORTANCE_LOW)
            )
            val pi = PendingIntent.getActivity(
                ctx, 0,
                Intent(ctx, ClipCaptureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE
            )
            val prefix = Prefs.getPrefix(ctx)
            return Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_tile)
                .setContentTitle("Prefix: " + if (prefix.isEmpty()) "(none)" else prefix)
                .setContentText("Tap koro: clipboard er text prefix hishebe set hobe")
                .setContentIntent(pi)
                .setOngoing(true)
                .build()
        }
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
        val found = ArrayList<Pair<Long, String>>()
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
                c.getString(1)?.let { found.add(id to it) }
            }
        }
        for ((id, p) in found) handle(uri, id, p)
        return maxSeen
    }

    private fun handle(collection: Uri, id: Long, path: String) {
        val lower = path.lowercase()
        if (!(lower.contains("/screenshots/") || lower.contains("screenrecord"))) return
        if (path in renamed) return

        val prefix = Prefs.getPrefix(this)
        if (prefix.isEmpty()) return

        val f = File(path)
        if (!f.exists()) return
        if (f.name.startsWith("$prefix - ")) return

        waitStable(f)

        val newName = "$prefix - ${f.name}"
        val dest = File(f.parentFile, newName)
        if (dest.exists()) return

        // 1) Prefered: MediaStore er nijer entry te naam bodlano (Gallery shathe shathe update pay)
        var ok = false
        try {
            val itemUri = ContentUris.withAppendedId(collection, id)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, newName)
            }
            ok = contentResolver.update(itemUri, values, null, null) > 0 && dest.exists()
        } catch (e: Exception) {
            Log.w(tag, "MediaStore rename failed, fallback to file rename", e)
        }

        // 2) Fallback: direct file rename + scan
        if (!ok && f.exists()) {
            ok = f.renameTo(dest)
            if (ok) MediaScannerConnection.scanFile(this, arrayOf(f.path, dest.path), null, null)
        } else if (ok) {
            MediaScannerConnection.scanFile(this, arrayOf(dest.path), null, null)
        }

        if (ok) {
            renamed.add(dest.path)
            Log.i(tag, "renamed -> $newName")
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
