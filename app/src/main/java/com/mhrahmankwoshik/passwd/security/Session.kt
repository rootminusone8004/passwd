package com.mhrahmankwoshik.passwd.security

import java.util.Arrays

/**
 * The unlocked state, held in memory only. The passphrase is decrypted once per unlock and wiped
 * when Passwd locks (lock button, or after it has been in the background for the auto-lock time).
 */
object Session {

    @Volatile
    private var passphrase: CharArray? = null

    /** The entry list, kept while unlocked so going back doesn't ask Termux again. */
    @Volatile
    var entries: List<String>? = null

    val isUnlocked: Boolean get() = passphrase != null

    @Synchronized
    fun unlock(secret: CharArray) {
        passphrase?.let { Arrays.fill(it, '\u0000') }
        passphrase = secret
    }

    /** A copy for one Termux call (an Intent extra has to be a String). */
    fun passphrase(): String? = passphrase?.let { String(it) }

    @Synchronized
    fun lock() {
        passphrase?.let { Arrays.fill(it, '\u0000') }
        passphrase = null
        entries = null
    }
}
