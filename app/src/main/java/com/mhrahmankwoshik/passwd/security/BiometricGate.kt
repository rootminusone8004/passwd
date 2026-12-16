package com.mhrahmankwoshik.passwd.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import javax.crypto.Cipher

/**
 * Asks for a fingerprint/face, or the screen lock (PIN, pattern, password) as a fallback, and
 * hands back a keystore [Cipher] that this check has unlocked.
 */
object BiometricGate {

    sealed class Failure(val message: String) {
        /** The user backed out; stay quiet. */
        class Cancelled : Failure("Cancelled")
        /** The key was destroyed because the screen lock or enrolled fingerprints changed. */
        class KeyInvalidated : Failure("Your screen lock or fingerprints changed, so the saved passphrase can no longer be unlocked. Enter it once more.")
        class NoScreenLock : Failure("Set a screen lock (PIN, pattern or password) or a fingerprint in Android Settings first.")
        class Error(message: String) : Failure(message)
    }

    // Android 9-10 can't combine strong biometrics with the screen lock; the key there is time-bound instead.
    private val authenticators: Int
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) BIOMETRIC_STRONG or DEVICE_CREDENTIAL
        else BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    fun isAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    /**
     * @param cipher creates the keystore cipher to unlock. On Android 11+ it's created up front and
     *   bound to this prompt; on older versions it's created right after the check succeeds.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        cipher: () -> Cipher,
        onSuccess: (Cipher) -> Unit,
        onFailure: (Failure) -> Unit
    ) {
        if (!isAvailable(activity)) {
            onFailure(Failure.NoScreenLock())
            return
        }
        val boundToPrompt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val upFront: Cipher? = if (boundToPrompt) {
            try {
                cipher()
            } catch (e: Exception) {
                onFailure(toFailure(e))
                return
            }
        } else null

        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                try {
                    val unlocked = if (boundToPrompt) result.cryptoObject?.cipher ?: upFront!! else cipher()
                    onSuccess(unlocked)
                } catch (e: Exception) {
                    onFailure(toFailure(e))
                }
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                when (errorCode) {
                    BiometricPrompt.ERROR_USER_CANCELED,
                    BiometricPrompt.ERROR_CANCELED,
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON -> onFailure(Failure.Cancelled())
                    BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
                    BiometricPrompt.ERROR_NO_BIOMETRICS -> onFailure(Failure.NoScreenLock())
                    else -> onFailure(Failure.Error(errString.toString()))
                }
            }
            // onAuthenticationFailed (a finger that didn't match) is shown by the prompt itself.
        })

        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(authenticators)
            .setConfirmationRequired(false)
            .build()

        if (upFront != null) prompt.authenticate(info, BiometricPrompt.CryptoObject(upFront))
        else prompt.authenticate(info)
    }

    private fun toFailure(e: Exception): Failure = when (e) {
        is KeyPermanentlyInvalidatedException -> Failure.KeyInvalidated()
        else -> Failure.Error("${e.javaClass.simpleName}: ${e.message}")
    }
}
