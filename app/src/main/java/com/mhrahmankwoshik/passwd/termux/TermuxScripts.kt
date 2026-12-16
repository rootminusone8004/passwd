package com.mhrahmankwoshik.passwd.termux

/**
 * The bash scripts Passwd runs in Termux. User data (store path, entry name) is never pasted into
 * a script: it's passed as positional arguments ($1, $2), so names with quotes, spaces or `$(...)`
 * can't inject commands. The master passphrase is never an argument either: it arrives on stdin,
 * which `gpg --passphrase-fd 0` reads, so it never appears in `ps` or in the shell history.
 */
object TermuxScripts {

    const val EXIT_PASS_MISSING = 127
    const val EXIT_STORE_MISSING = 3

    // $1 = store path, which may start with "~"
    private val PRELUDE = """
        export PATH="/data/data/com.termux/files/usr/bin:${'$'}PATH"
        store="${'$'}1"
        case "${'$'}store" in
          "~") store="${'$'}HOME" ;;
          "~/"*) store="${'$'}HOME/${'$'}{store#"~/"}" ;;
        esac
        command -v pass >/dev/null 2>&1 || { echo "pass is not installed in Termux" >&2; exit $EXIT_PASS_MISSING; }
        [ -d "${'$'}store" ] || { echo "No password store at ${'$'}store" >&2; exit $EXIT_STORE_MISSING; }
        export PASSWORD_STORE_DIR="${'$'}store"
    """.trimIndent()

    private const val GPG_OPTS = "--batch --pinentry-mode loopback --passphrase-fd 0"

    /** Lists every entry (`./folder/name.gpg`). Needs no passphrase. Args: store. */
    val LIST = """
        $PRELUDE
        cd "${'$'}store" && find -L . -name .git -prune -o -type f -name '*.gpg' -print
    """.trimIndent()

    /** Decrypts one entry with the passphrase from stdin. Args: store, entry. */
    val SHOW = """
        $PRELUDE
        export PASSWORD_STORE_GPG_OPTS="$GPG_OPTS"
        exec pass show -- "${'$'}2"
    """.trimIndent()

    /**
     * Checks the passphrase by decrypting one entry and throwing the output away. gpg-agent's cache
     * is flushed first, or a passphrase cached from an earlier terminal session would make any
     * passphrase look right. Args: store, entry.
     */
    val VERIFY = """
        $PRELUDE
        gpgconf --reload gpg-agent </dev/null >/dev/null 2>&1
        export PASSWORD_STORE_GPG_OPTS="$GPG_OPTS"
        pass show -- "${'$'}2" >/dev/null
    """.trimIndent()
}
