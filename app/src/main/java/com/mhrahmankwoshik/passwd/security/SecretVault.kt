package com.mhrahmankwoshik.passwd.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Keeps the GPG master passphrase encrypted with an AES-256-GCM key in the Android Keystore.
 * The key never leaves the keystore (hardware-backed on most phones) and can only be used right
 * after the user proves who they are with a fingerprint/face or the screen lock (PIN, pattern,
 * password). Only the ciphertext is stored in the app's private preferences.
 */
class SecretVault(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    fun hasSecret(): Boolean = prefs.contains(KEY_CIPHERTEXT) && keyStore.containsAlias(KEY_ALIAS)

    /**
     * Forgets the old passphrase, replaces the key with a fresh one and returns a cipher ready to
     * encrypt (usable after auth on API < 30).
     */
    fun newEncryptCipher(): Cipher {
        clear()
        generateKey()
        return encryptCipher()
    }

    fun encryptCipher(): Cipher =
        Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, secretKey()) }

    /** @throws android.security.keystore.KeyPermanentlyInvalidatedException after the lock screen or fingerprints changed */
    fun decryptCipher(): Cipher {
        val iv = Base64.decode(prefs.getString(KEY_IV, null) ?: error("No saved passphrase"), Base64.NO_WRAP)
        return Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        }
    }

    /** Encrypts [passphrase] with an authenticated [cipher] and saves it. Wipes the plaintext bytes. */
    fun store(cipher: Cipher, passphrase: CharArray) {
        val bytes = toBytes(passphrase)
        try {
            val ciphertext = cipher.doFinal(bytes)
            prefs.edit()
                .putString(KEY_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .putString(KEY_CIPHERTEXT, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
                .apply()
        } finally {
            Arrays.fill(bytes, 0)
        }
    }

    /** Decrypts the saved passphrase with an authenticated [cipher]. The caller wipes the result. */
    fun load(cipher: Cipher): CharArray {
        val ciphertext = Base64.decode(prefs.getString(KEY_CIPHERTEXT, null) ?: error("No saved passphrase"), Base64.NO_WRAP)
        val bytes = cipher.doFinal(ciphertext)
        try {
            val chars = StandardCharsets.UTF_8.decode(ByteBuffer.wrap(bytes))
            val result = CharArray(chars.remaining()).also { chars.get(it) }
            Arrays.fill(chars.array(), '\u0000')
            return result
        } finally {
            Arrays.fill(bytes, 0)
        }
    }

    /** Forgets the passphrase and destroys the key. */
    fun clear() {
        prefs.edit().clear().apply()
        try {
            if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
        } catch (_: Exception) {
        }
    }

    private fun secretKey(): SecretKey = keyStore.getKey(KEY_ALIAS, null) as SecretKey

    private fun generateKey() {
        val builder = KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Every single use needs a fresh fingerprint/face or screen-lock check, tied to this cipher.
            builder.setUserAuthenticationParameters(
                0,
                KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL
            )
        } else {
            // Older Android can't bind screen-lock auth to one cipher: allow use for a few seconds after auth.
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(AUTH_VALIDITY_SECONDS)
        }
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).apply {
            init(builder.build())
            generateKey()
        }
    }

    private fun toBytes(chars: CharArray): ByteArray {
        val buffer = StandardCharsets.UTF_8.encode(CharBuffer.wrap(chars))
        val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
        if (buffer.hasArray()) Arrays.fill(buffer.array(), 0)
        return bytes
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "passwd_master_passphrase_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val AUTH_VALIDITY_SECONDS = 10
        private const val PREFS = "passwd_vault"
        private const val KEY_IV = "iv"
        private const val KEY_CIPHERTEXT = "ciphertext"
    }
}
