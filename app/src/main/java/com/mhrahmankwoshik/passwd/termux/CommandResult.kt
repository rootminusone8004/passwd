package com.mhrahmankwoshik.passwd.termux

/** What came back from one Termux command. [error] is set when the command never ran. */
data class CommandResult(
    val stdout: String,
    val stderr: String,
    val exitCode: Int,
    val error: String? = null
) {
    val isSuccess: Boolean get() = error == null && exitCode == 0

    companion object {
        fun failure(message: String) = CommandResult("", "", -1, message)
    }
}

/** Why a `pass` call failed, in words a person can act on. */
data class PassError(val kind: Kind, val message: String) {
    enum class Kind { TERMUX_BLOCKED, NO_PERMISSION, TIMEOUT, PASS_MISSING, STORE_MISSING, BAD_PASSPHRASE, NO_SECRET_KEY, ENTRY_MISSING, OTHER }

    companion object {
        const val ALLOW_EXTERNAL_APPS_COMMAND =
            "mkdir -p ~/.termux && echo 'allow-external-apps = true' >> ~/.termux/termux.properties && termux-reload-settings"

        fun from(result: CommandResult): PassError {
            val err = result.error
            if (err != null) {
                return when {
                    err.contains("allow-external-apps", ignoreCase = true) -> PassError(
                        Kind.TERMUX_BLOCKED,
                        "Termux doesn't accept commands from other apps yet. Run this in Termux:\n$ALLOW_EXTERNAL_APPS_COMMAND"
                    )
                    err.startsWith(TermuxRunner.NO_PERMISSION_PREFIX) -> PassError(Kind.NO_PERMISSION, err)
                    err.startsWith(TermuxRunner.TIMEOUT_PREFIX) -> PassError(Kind.TIMEOUT, err)
                    else -> PassError(Kind.OTHER, err)
                }
            }
            val stderr = result.stderr.trim()
            return when {
                result.exitCode == TermuxScripts.EXIT_PASS_MISSING ->
                    PassError(Kind.PASS_MISSING, "pass is not installed in Termux. Run: pkg install pass")
                result.exitCode == TermuxScripts.EXIT_STORE_MISSING ->
                    PassError(Kind.STORE_MISSING, "$stderr. Check the password store path in Settings.")
                stderr.contains("Bad passphrase", ignoreCase = true) ||
                    stderr.contains("bad passphrase", ignoreCase = true) ->
                    PassError(Kind.BAD_PASSPHRASE, "The saved master passphrase was rejected by GPG.")
                stderr.contains("No secret key", ignoreCase = true) ->
                    PassError(Kind.NO_SECRET_KEY, "Termux's GPG keyring doesn't have the private key for this entry. Import it with: gpg --import")
                stderr.contains("is not in the password store", ignoreCase = true) ->
                    PassError(Kind.ENTRY_MISSING, "This entry no longer exists. Refresh the list.")
                stderr.isNotEmpty() -> PassError(Kind.OTHER, stderr)
                else -> PassError(Kind.OTHER, "pass exited with code ${result.exitCode}")
            }
        }
    }
}
