package com.mhrahmankwoshik.passwd.util

import android.content.Context

class Prefs(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    var storeDir: String
        get() = prefs.getString(KEY_STORE_DIR, DEFAULT_STORE_DIR)?.ifBlank { DEFAULT_STORE_DIR } ?: DEFAULT_STORE_DIR
        set(value) = prefs.edit().putString(KEY_STORE_DIR, value.trim().ifEmpty { DEFAULT_STORE_DIR }).apply()

    /** Seconds Passwd may stay in the background before it locks; 0 locks as soon as it's left. */
    var autoLockSeconds: Int
        get() = prefs.getInt(KEY_AUTO_LOCK, 30)
        set(value) = prefs.edit().putInt(KEY_AUTO_LOCK, value).apply()

    /** Seconds before a copied field is wiped from the clipboard; 0 never wipes it. */
    var clipboardClearSeconds: Int
        get() = prefs.getInt(KEY_CLIPBOARD_CLEAR, 45)
        set(value) = prefs.edit().putInt(KEY_CLIPBOARD_CLEAR, value).apply()

    companion object {
        private const val NAME = "passwd_prefs"
        private const val KEY_STORE_DIR = "store_dir"
        private const val KEY_AUTO_LOCK = "auto_lock_seconds"
        private const val KEY_CLIPBOARD_CLEAR = "clipboard_clear_seconds"
        const val DEFAULT_STORE_DIR = "~/.password-store"

        val AUTO_LOCK_CHOICES = intArrayOf(0, 30, 60, 300)
        val CLIPBOARD_CHOICES = intArrayOf(15, 45, 90, 0)

        fun describeSeconds(seconds: Int, zero: String): String = when {
            seconds == 0 -> zero
            seconds % 60 == 0 -> "${seconds / 60} min"
            else -> "$seconds s"
        }
    }
}
