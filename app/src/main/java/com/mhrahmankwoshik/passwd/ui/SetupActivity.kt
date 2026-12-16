package com.mhrahmankwoshik.passwd.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mhrahmankwoshik.passwd.R
import com.mhrahmankwoshik.passwd.databinding.ActivitySetupBinding
import com.mhrahmankwoshik.passwd.databinding.ViewCommandRowBinding
import com.mhrahmankwoshik.passwd.databinding.ViewStatusChipBinding
import com.mhrahmankwoshik.passwd.pass.PassClient
import com.mhrahmankwoshik.passwd.pass.PassResult
import com.mhrahmankwoshik.passwd.security.BiometricGate
import com.mhrahmankwoshik.passwd.security.SecretVault
import com.mhrahmankwoshik.passwd.security.Session
import com.mhrahmankwoshik.passwd.termux.PassError
import com.mhrahmankwoshik.passwd.util.Prefs
import com.mhrahmankwoshik.passwd.util.TermuxUtils
import kotlinx.coroutines.launch
import java.util.Arrays

/** First-time setup, and "change master passphrase" from Settings. */
class SetupActivity : SecureActivity() {

    override val requiresUnlock = false

    private lateinit var binding: ActivitySetupBinding
    private lateinit var prefs: Prefs
    private lateinit var vault: SecretVault
    private lateinit var pass: PassClient
    private var busy = false

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) TermuxUtils.openAppPermissionSettings(this)
        refreshStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySetupBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = Prefs(this)
        vault = SecretVault(this)
        pass = PassClient(this)

        if (intent.getBooleanExtra(EXTRA_FROM_SETTINGS, false)) {
            binding.btnBack.visibility = View.VISIBLE
            binding.btnBack.setOnClickListener { finish() }
        }
        intent.getStringExtra(EXTRA_MESSAGE)?.let { message ->
            MaterialAlertDialogBuilder(this).setMessage(message).setPositiveButton(android.R.string.ok, null).show()
        }

        bindCommand(binding.cmdInstall, TermuxUtils.INSTALL_COMMAND)
        bindCommand(binding.cmdAllowApps, TermuxUtils.ALLOW_EXTERNAL_APPS_COMMAND)
        binding.etStore.setText(prefs.storeDir)

        binding.btnTermux.setOnClickListener { TermuxUtils.openOrInstallTermux(this) }
        binding.btnGrant.setOnClickListener { permissionLauncher.launch(TermuxUtils.PERMISSION_RUN_COMMAND) }
        binding.btnTest.setOnClickListener { testConnection() }
        binding.btnSave.setOnClickListener { verifyAndSecure() }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun refreshStatus() {
        val termux = TermuxUtils.isTermuxInstalled(this)
        setStatus(binding.statusTermux, termux, if (termux) "Termux installed" else "Termux not installed")
        binding.btnTermux.setText(if (termux) R.string.setup_open_termux else R.string.setup_get_termux)

        val permission = TermuxUtils.hasRunCommandPermission(this)
        setStatus(binding.statusPermission, permission, if (permission) "Allowed" else if (termux) "Not allowed yet" else "Install Termux first")
        binding.btnGrant.visibility = if (permission || !termux) View.GONE else View.VISIBLE
    }

    private fun testConnection() {
        if (busy) return
        val store = storePath()
        setBusy(true)
        binding.tvStoreResult.setTextColor(color(R.color.textSecondary))
        binding.tvStoreResult.text = "Asking Termux…"
        lifecycleScope.launch {
            when (val result = pass.list(store)) {
                is PassResult.Success -> {
                    prefs.storeDir = store
                    binding.tvStoreResult.setTextColor(color(R.color.status_green))
                    binding.tvStoreResult.text = "Found ${result.value.size} passwords"
                }
                is PassResult.Failure -> {
                    binding.tvStoreResult.setTextColor(color(R.color.status_red))
                    binding.tvStoreResult.text = result.error.message
                }
            }
            setBusy(false)
        }
    }

    private fun verifyAndSecure() {
        if (busy) return
        val editable = binding.etPassphrase.text
        if (editable.isNullOrEmpty()) {
            binding.tilPassphrase.error = "Enter your GPG passphrase"
            return
        }
        binding.tilPassphrase.error = null
        val passphrase = CharArray(editable.length).also { editable.getChars(0, editable.length, it, 0) }
        val store = storePath()
        showPassphraseError(null)
        setBusy(true)

        lifecycleScope.launch {
            // 1. The store must be reachable and hold at least one entry to test the passphrase on.
            val entries = when (val list = pass.list(store)) {
                is PassResult.Success -> list.value
                is PassResult.Failure -> return@launch fail(passphrase, list.error.message)
            }
            if (entries.isEmpty()) {
                return@launch fail(passphrase, "The password store is empty, so the passphrase can't be checked. Add a password with `pass insert` first.")
            }
            prefs.storeDir = store

            // 2. GPG must accept the passphrase.
            when (val check = pass.verify(store, entries.first(), String(passphrase))) {
                is PassResult.Success -> Unit
                is PassResult.Failure -> {
                    val message = if (check.error.kind == PassError.Kind.BAD_PASSPHRASE) "Wrong passphrase: GPG couldn't decrypt ${entries.first()}." else check.error.message
                    return@launch fail(passphrase, message)
                }
            }

            // 3. Lock it with a fresh keystore key behind fingerprint / screen lock.
            setBusy(false)
            BiometricGate.authenticate(
                activity = this@SetupActivity,
                title = getString(R.string.setup_secure_prompt_title),
                subtitle = getString(R.string.setup_secure_prompt_subtitle),
                cipher = { vault.newEncryptCipher() },
                onSuccess = { cipher ->
                    try {
                        vault.store(cipher, passphrase)
                        Session.unlock(passphrase)
                        Session.entries = entries
                        binding.etPassphrase.text?.clear()
                        startActivity(
                            Intent(this@SetupActivity, EntriesActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        )
                        finish()
                    } catch (e: Exception) {
                        fail(passphrase, "Could not save the passphrase: ${e.message}")
                    }
                },
                onFailure = { failure ->
                    if (failure !is BiometricGate.Failure.Cancelled) fail(passphrase, failure.message)
                    else Arrays.fill(passphrase, '\u0000')
                }
            )
        }
    }

    private fun fail(passphrase: CharArray, message: String) {
        Arrays.fill(passphrase, '\u0000')
        setBusy(false)
        showPassphraseError(message)
    }

    private fun showPassphraseError(message: String?) {
        binding.tvPassphraseResult.text = message
        binding.tvPassphraseResult.visibility = if (message == null) View.GONE else View.VISIBLE
    }

    private fun setBusy(value: Boolean) {
        busy = value
        binding.progress.visibility = if (value) View.VISIBLE else View.GONE
        binding.btnSave.isEnabled = !value
        binding.btnTest.isEnabled = !value
    }

    private fun storePath() = binding.etStore.text?.toString()?.trim().orEmpty().ifEmpty { Prefs.DEFAULT_STORE_DIR }

    private fun bindCommand(row: ViewCommandRowBinding, command: String) {
        row.tvCommand.text = command
        row.btnCopy.setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Termux command", command))
            Toast.makeText(this, "Command copied: paste it in Termux", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setStatus(chip: ViewStatusChipBinding, ok: Boolean, text: String) {
        chip.vDot.backgroundTintList = ContextCompat.getColorStateList(this, if (ok) R.color.status_green else R.color.status_red)
        chip.tvStatus.text = text
    }

    private fun color(id: Int) = ContextCompat.getColor(this, id)

    companion object {
        const val EXTRA_FROM_SETTINGS = "from_settings"
        const val EXTRA_MESSAGE = "message"
    }
}
