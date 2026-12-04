package com.example.clipprefix

import android.content.Context

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("clipprefix", Context.MODE_PRIVATE)

    fun getPrefix(c: Context): String = sp(c).getString("prefix", "") ?: ""
    fun setPrefix(c: Context, v: String) = sp(c).edit().putString("prefix", v).apply()

    fun isEnabled(c: Context): Boolean = sp(c).getBoolean("enabled", false)
    fun setEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("enabled", v).apply()

    /** File name e invalid character soriye, lomba hole 50 char e kete dey. */
    fun clean(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(50)
            .trim()
}
