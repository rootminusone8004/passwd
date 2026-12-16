package com.mhrahmankwoshik.passwd.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mhrahmankwoshik.passwd.BuildConfig
import com.mhrahmankwoshik.passwd.R
import com.mhrahmankwoshik.passwd.autofill.AutofillSupport
import com.mhrahmankwoshik.passwd.autofill.RememberedLogins
import com.mhrahmankwoshik.passwd.databinding.ActivitySettingsBinding
import com.mhrahmankwoshik.passwd.security.SecretVault
import com.mhrahmankwoshik.passwd.security.Session
import com.mhrahmankwoshik.passwd.util.Prefs

class SettingsActivity : SecureActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: Prefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = Prefs(this)

        binding.btnBack.setOnClickListener { finish() }
        binding.etStore.setText(prefs.storeDir)
        binding.btnSaveStore.setOnClickListener {
            prefs.storeDir = binding.etStore.text?.toString().orEmpty()
            binding.etStore.setText(prefs.storeDir)
            Session.entries = null // re-list from the new path
            Toast.makeText(this, "Password store path saved", Toast.LENGTH_SHORT).show()
        }

        binding.rowAutoLock.setOnClickListener {
            choose(getString(R.string.settings_auto_lock), Prefs.AUTO_LOCK_CHOICES, prefs.autoLockSeconds, getString(R.string.immediately)) {
                prefs.autoLockSeconds = it
                render()
            }
        }
        binding.rowClipboard.setOnClickListener {
            choose(getString(R.string.settings_clipboard), Prefs.CLIPBOARD_CHOICES, prefs.clipboardClearSeconds, getString(R.string.never)) {
                prefs.clipboardClearSeconds = it
                render()
            }
        }
        binding.rowAutofill.setOnClickListener { AutofillSupport.requestEnable(this) }
        binding.rowRemembered.setOnClickListener { showRemembered() }
        binding.rowChangePassphrase.setOnClickListener {
            startActivity(Intent(this, SetupActivity::class.java).putExtra(SetupActivity.EXTRA_FROM_SETTINGS, true))
        }
        binding.rowForget.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.settings_forget)
                .setMessage(R.string.settings_forget_confirm)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.forget) { _, _ ->
                    SecretVault(this).clear()
                    lockNow()
                }
                .show()
        }
        binding.tvVersion.text = "Passwd ${BuildConfig.VERSION_NAME} · works offline, never touches the network"
        render()
    }

    override fun onResume() {
        super.onResume()
        render() // the autofill service may have been switched in Android Settings
    }

    private fun render() {
        binding.tvAutofill.setText(
            when {
                !AutofillSupport.isSupported -> R.string.settings_autofill_unsupported
                AutofillSupport.isEnabled(this) -> R.string.settings_autofill_on
                else -> R.string.settings_autofill_off
            }
        )
        val remembered = RememberedLogins(this).all().size
        binding.tvRemembered.text = if (remembered == 0) "None yet: they're saved when you autofill" else "$remembered remembered · tap to review"
        binding.tvAutoLock.text = Prefs.describeSeconds(prefs.autoLockSeconds, getString(R.string.immediately))
        binding.tvClipboard.text = Prefs.describeSeconds(prefs.clipboardClearSeconds, getString(R.string.never))
    }

    /** Lists remembered logins; tap one to forget it. */
    private fun showRemembered() {
        val store = RememberedLogins(this)
        val logins = store.all()
        if (logins.isEmpty()) {
            Toast.makeText(this, "Nothing remembered yet", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = logins.map { "${RememberedLogins.describeTarget(it.target)}\n→ ${it.entry} · ${it.mapping.size} boxes" }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.settings_remembered)
            .setItems(labels) { _, which ->
                val login = logins[which]
                MaterialAlertDialogBuilder(this)
                    .setMessage("Forget ${login.entry} for ${RememberedLogins.describeTarget(login.target)}? Next time Passwd asks what goes where again.")
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.forget) { _, _ ->
                        store.forget(login.target, login.entry)
                        render()
                    }
                    .show()
            }
            .setNeutralButton("Forget all") { _, _ ->
                store.clear()
                render()
            }
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun choose(title: String, choices: IntArray, current: Int, zero: String, onPick: (Int) -> Unit) {
        val labels = choices.map { Prefs.describeSeconds(it, zero) }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setSingleChoiceItems(labels, choices.indexOf(current)) { dialog, which ->
                onPick(choices[which])
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
