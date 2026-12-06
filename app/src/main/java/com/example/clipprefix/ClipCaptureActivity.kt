package com.example.clipprefix

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast

/**
 * Transparent activity. Android 10+ e clipboard shudhu focus thaka app poRte pare,
 * tai tile tap korle ei activity ek mohurto er jonno khole clipboard poRe, tarpor bondho hoy.
 */
class ClipCaptureActivity : Activity() {
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || done) return
        done = true

        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip
        val text = if (clip != null && clip.itemCount > 0)
            clip.getItemAt(0).coerceToText(this)?.toString().orEmpty()
        else ""
        val clean = Prefs.clean(text)

        if (clean.isEmpty()) {
            Toast.makeText(this, "Clipboard e kono text nei", Toast.LENGTH_SHORT).show()
        } else {
            Prefs.setPrefix(this, clean)
            if (Prefs.isEnabled(this)) {
                getSystemService(android.app.NotificationManager::class.java)
                    .notify(1, WatcherService.buildNotification(this))
            }
            Toast.makeText(this, "Prefix set: $clean", Toast.LENGTH_SHORT).show()
        }
        finish()
        overridePendingTransition(0, 0)
    }
}
