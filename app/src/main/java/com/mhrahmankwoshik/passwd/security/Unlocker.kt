package com.mhrahmankwoshik.passwd.security

import androidx.fragment.app.FragmentActivity
import com.mhrahmankwoshik.passwd.R

/** Fingerprint / screen lock → decrypt the saved passphrase → unlock the [Session]. */
object Unlocker {

    /**
     * On [BiometricGate.Failure.KeyInvalidated] the saved passphrase is already forgotten: the
     * caller should send the user to setup.
     */
    fun unlock(
        activity: FragmentActivity,
        onUnlocked: () -> Unit,
        onFailure: (BiometricGate.Failure) -> Unit
    ) {
        val vault = SecretVault(activity)
        if (!vault.hasSecret()) {
            onFailure(BiometricGate.Failure.Error("Open Passwd and finish setup first."))
            return
        }
        BiometricGate.authenticate(
            activity = activity,
            title = activity.getString(R.string.lock_prompt_title),
            subtitle = activity.getString(R.string.lock_prompt_subtitle),
            cipher = { vault.decryptCipher() },
            onSuccess = { cipher ->
                try {
                    Session.unlock(vault.load(cipher))
                    onUnlocked()
                } catch (e: Exception) {
                    onFailure(BiometricGate.Failure.Error("Could not decrypt the saved passphrase: ${e.message}"))
                }
            },
            onFailure = { failure ->
                if (failure is BiometricGate.Failure.KeyInvalidated) vault.clear()
                onFailure(failure)
            }
        )
    }
}
