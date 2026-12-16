package com.mhrahmankwoshik.passwd.ui

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import com.mhrahmankwoshik.passwd.security.Session

/**
 * Every Passwd screen: no screenshots, screen recording or recents thumbnail, and screens that
 * show secrets go back to the lock screen as soon as the session is locked.
 */
abstract class SecureActivity : AppCompatActivity() {

    /** False only for screens that work while locked (lock screen, first-time setup). */
    protected open val requiresUnlock: Boolean = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onResume() {
        super.onResume()
        if (requiresUnlock && !Session.isUnlocked) goToLockScreen()
    }

    protected fun lockNow() {
        Session.lock()
        goToLockScreen()
    }

    private fun goToLockScreen() {
        startActivity(
            Intent(this, LockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        finish()
    }
}
