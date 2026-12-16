package com.mhrahmankwoshik.passwd

import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.mhrahmankwoshik.passwd.security.Session
import com.mhrahmankwoshik.passwd.util.Prefs

class PasswdApp : Application() {

    private val handler = Handler(Looper.getMainLooper())
    private val lockTask = Runnable { Session.lock() }

    override fun onCreate() {
        super.onCreate()
        // Lock once Passwd has been out of sight (other app, home screen, screen off) for the auto-lock time.
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                handler.removeCallbacks(lockTask)
            }

            override fun onStop(owner: LifecycleOwner) {
                val seconds = Prefs(this@PasswdApp).autoLockSeconds
                if (seconds <= 0) Session.lock() else handler.postDelayed(lockTask, seconds * 1000L)
            }
        })
    }
}
