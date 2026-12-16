package com.mhrahmankwoshik.passwd

import com.mhrahmankwoshik.passwd.termux.CommandResult
import com.mhrahmankwoshik.passwd.termux.PassError
import com.mhrahmankwoshik.passwd.termux.TermuxScripts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PassErrorTest {

    @Test
    fun `classifies gpg and termux failures`() {
        fun kind(stderr: String, code: Int = 2) = PassError.from(CommandResult("", stderr, code)).kind
        assertEquals(PassError.Kind.BAD_PASSPHRASE, kind("gpg: public key decryption failed: Bad passphrase\ngpg: decryption failed: No secret key"))
        assertEquals(PassError.Kind.NO_SECRET_KEY, kind("gpg: decryption failed: No secret key"))
        assertEquals(PassError.Kind.ENTRY_MISSING, kind("Error: foo is not in the password store.", 1))
        assertEquals(PassError.Kind.PASS_MISSING, kind("", TermuxScripts.EXIT_PASS_MISSING))
        assertEquals(PassError.Kind.STORE_MISSING, kind("No password store at /x", TermuxScripts.EXIT_STORE_MISSING))
        assertEquals(
            PassError.Kind.TERMUX_BLOCKED,
            PassError.from(CommandResult.failure("RUN_COMMAND requires allow-external-apps property to be set to true")).kind
        )
    }

    @Test
    fun `scripts never embed user data and read the passphrase from stdin`() {
        for (script in listOf(TermuxScripts.SHOW, TermuxScripts.VERIFY)) {
            assertTrue(script.contains("--passphrase-fd 0"))
            assertTrue(script.contains("pass show -- \"\$2\""))
        }
        assertTrue(TermuxScripts.VERIFY.contains("gpgconf --reload gpg-agent"))
        assertFalse(TermuxScripts.LIST.contains("passphrase"))
    }
}
