package com.mhrahmankwoshik.passwd.pass

import android.content.Context
import com.mhrahmankwoshik.passwd.termux.PassError
import com.mhrahmankwoshik.passwd.termux.TermuxRunner
import com.mhrahmankwoshik.passwd.termux.TermuxScripts
import com.mhrahmankwoshik.passwd.util.Prefs

sealed class PassResult<out T> {
    data class Success<T>(val value: T) : PassResult<T>()
    data class Failure(val error: PassError) : PassResult<Nothing>()
}

/** `pass` in Termux, as Passwd uses it. */
class PassClient(context: Context) {

    private val runner = TermuxRunner(context)
    private val prefs = Prefs(context)

    suspend fun list(storeDir: String = prefs.storeDir): PassResult<List<String>> {
        val result = runner.run(TermuxScripts.LIST, listOf(storeDir))
        return if (result.isSuccess) PassResult.Success(StoreListing.parse(result.stdout))
        else PassResult.Failure(PassError.from(result))
    }

    suspend fun show(entry: String, passphrase: String): PassResult<String> {
        val result = runner.run(TermuxScripts.SHOW, listOf(prefs.storeDir, entry), stdin = passphrase + "\n")
        return if (result.isSuccess) PassResult.Success(result.stdout)
        else PassResult.Failure(PassError.from(result))
    }

    /** Decrypts [entry] with [passphrase], bypassing gpg-agent's cache, to prove the passphrase is right. */
    suspend fun verify(storeDir: String, entry: String, passphrase: String): PassResult<Unit> {
        val result = runner.run(TermuxScripts.VERIFY, listOf(storeDir, entry), stdin = passphrase + "\n")
        return if (result.isSuccess) PassResult.Success(Unit)
        else PassResult.Failure(PassError.from(result))
    }
}
