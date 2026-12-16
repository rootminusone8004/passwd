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

    const val EXIT_CURL_MISSING = 4
    const val EXIT_NO_ICON = 5

    /**
     * Downloads a site's icon and prints it as base64: the apple-touch icon, then the icons the home
     * page declares, then /favicon.ico. HTTPS only, small files only, and only files that start like
     * a PNG, ICO, GIF, JPEG or WebP. Passwd has no network access of its own; Termux does this, and
     * only when asked. Args: host name (checked by the caller).
     */
    val FAVICON = """
        export PATH="/data/data/com.termux/files/usr/bin:${'$'}PATH"
        command -v curl >/dev/null 2>&1 || { echo "curl is not installed in Termux. Run: pkg install curl" >&2; exit $EXIT_CURL_MISSING; }
        set -f
        site="${'$'}1"
        tmp="${'$'}(mktemp)" || exit 1
        trap 'rm -f "${'$'}tmp" "${'$'}tmp.html"' EXIT
        fetch() {
          curl -fsSL --proto '=https' --proto-redir '=https' --max-time 10 --max-redirs 5 \
            --max-filesize "${'$'}2" -A 'Mozilla/5.0 (Linux; Android) Passwd' -o "${'$'}3" -- "${'$'}1" 2>/dev/null
        }
        try_icon() {
          fetch "${'$'}1" 60000 "${'$'}tmp" && [ -s "${'$'}tmp" ] || return 1
          case "${'$'}(head -c 4 "${'$'}tmp" | od -An -tx1 | tr -d ' \n')" in
            89504e47*|00000100*|47494638*|ffd8ff*|52494646*) base64 -w0 "${'$'}tmp"; exit 0 ;;
          esac
          return 1
        }
        try_icon "https://${'$'}site/apple-touch-icon.png"
        try_icon "https://${'$'}site/apple-touch-icon-precomposed.png"
        if fetch "https://${'$'}site/" 1048576 "${'$'}tmp.html"; then
          hrefs="${'$'}(grep -io '<link[^>]*>' "${'$'}tmp.html" | grep -iE 'rel=["'"'"']?[^>]*icon' |
            grep -ioE 'href=["'"'"'][^"'"'"']*' | sed -E 's/^[hH][rR][eE][fF]=.//; s/&amp;/\&/g' | head -n 6)"
          for href in ${'$'}hrefs; do
            case "${'$'}href" in
              https://*) url="${'$'}href" ;;
              //*) url="https:${'$'}href" ;;
              /*) url="https://${'$'}site${'$'}href" ;;
              http:*|data:*|*:*) continue ;;
              *) url="https://${'$'}site/${'$'}href" ;;
            esac
            try_icon "${'$'}url"
          done
        fi
        try_icon "https://${'$'}site/favicon.ico"
        echo "No icon found on ${'$'}site" >&2
        exit $EXIT_NO_ICON
    """.trimIndent()
}
