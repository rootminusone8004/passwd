package com.mhrahmankwoshik.passwd.ui

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import com.mhrahmankwoshik.passwd.databinding.ActivityLockBinding
import com.mhrahmankwoshik.passwd.security.BiometricGate
import com.mhrahmankwoshik.passwd.security.SecretVault
import com.mhrahmankwoshik.passwd.security.Session
import com.mhrahmankwoshik.passwd.security.Unlocker

/** Launcher screen: sends first-time users to setup, everyone else through fingerprint / screen lock. */
class LockActivity : SecureActivity() {

    override val requiresUnlock = false

    private lateinit var binding: ActivityLockBinding
    private lateinit var vault: SecretVault

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vault = SecretVault(this)

        if (!vault.hasSecret()) {
            startActivity(Intent(this, SetupActivity::class.java))
            finish()
            return
        }
        if (Session.isUnlocked) {
            openEntries()
            return
        }

        binding = ActivityLockBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnUnlock.setOnClickListener { unlock() }
        binding.btnSecuritySettings.setOnClickListener {
            startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
        }

        // Ask straight away on launch, not again after the user cancels.
        if (savedInstanceState == null) binding.root.post { unlock() }
    }

    private fun unlock() {
        showMessage(null)
        Unlocker.unlock(
            activity = this,
            onUnlocked = { openEntries() },
            onFailure = { failure ->
                when (failure) {
                    is BiometricGate.Failure.Cancelled -> Unit
                    is BiometricGate.Failure.KeyInvalidated -> {
                        startActivity(
                            Intent(this, SetupActivity::class.java)
                                .putExtra(SetupActivity.EXTRA_MESSAGE, failure.message)
                        )
                        finish()
                    }
                    is BiometricGate.Failure.NoScreenLock -> {
                        showMessage(failure.message)
                        binding.btnSecuritySettings.visibility = View.VISIBLE
                    }
                    else -> showMessage(failure.message)
                }
            }
        )
    }

    private fun showMessage(text: String?) {
        binding.tvLockMessage.text = text
        binding.tvLockMessage.visibility = if (text == null) View.GONE else View.VISIBLE
    }

    private fun openEntries() {
        startActivity(Intent(this, EntriesActivity::class.java))
        finish()
    }
}
