package com.example.clipprefix

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        status = TextView(this).apply { textSize = 16f }
        root.addView(status)

        fun btn(label: String, action: () -> Unit) {
            root.addView(
                Button(this).apply {
                    text = label
                    isAllCaps = false
                    setOnClickListener { action(); refresh() }
                },
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }

        btn("1. Media + notification permission dao") { requestRuntime() }
        btn("2. All files access on koro") { openAllFiles() }
        btn("3. Watcher chalu koro") {
            Prefs.setEnabled(this, true)
            startForegroundService(Intent(this, WatcherService::class.java))
        }
        btn("Watcher bondho koro") {
            Prefs.setEnabled(this, false)
            stopService(Intent(this, WatcherService::class.java))
        }
        btn("Test: ekhon clipboard theke prefix set koro") {
            startActivity(Intent(this, ClipCaptureActivity::class.java))
        }

        root.addView(TextView(this).apply {
            textSize = 14f
            setPadding(0, pad, 0, 0)
            text = "Kibhabe use korbe:\n" +
                "1) Quick Settings panel e pencil/edit diye \"Clip prefix\" tile ta add koro.\n" +
                "2) Kono text copy koro.\n" +
                "3) Panel namiye tile e ekbar tap koro (prefix set hobe).\n" +
                "4) Screenshot nao / screen record koro. File er naam hobe \"<prefix> - <original>\".\n\n" +
                "MIUI: Settings > Apps > Clip Prefix e Autostart on koro ar Battery saver e \"No restrictions\" dao."
        })

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun hasMediaPerm(): Boolean {
        val perms = if (Build.VERSION.SDK_INT >= 33)
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        return perms.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    }

    private fun hasAllFiles(): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    private fun requestRuntime() {
        val list = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 33) {
            list += Manifest.permission.READ_MEDIA_IMAGES
            list += Manifest.permission.READ_MEDIA_VIDEO
            list += Manifest.permission.POST_NOTIFICATIONS
        } else {
            list += Manifest.permission.READ_EXTERNAL_STORAGE
            if (Build.VERSION.SDK_INT <= 29) list += Manifest.permission.WRITE_EXTERNAL_STORAGE
        }
        requestPermissions(list.toTypedArray(), 1)
    }

    private fun openAllFiles() {
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(code, p, r)
        refresh()
    }

    private fun refresh() {
        fun ok(b: Boolean) = if (b) "OK" else "NOT YET"
        val prefix = Prefs.getPrefix(this)
        status.text = "Current prefix: " + (if (prefix.isEmpty()) "(none)" else prefix) + "\n" +
            "Media permission: ${ok(hasMediaPerm())}\n" +
            "All files access: ${ok(hasAllFiles())}\n" +
            "Watcher: " + (if (Prefs.isEnabled(this)) "ON" else "OFF")
    }
}
