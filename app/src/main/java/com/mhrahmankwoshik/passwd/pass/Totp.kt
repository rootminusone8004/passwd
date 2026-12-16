package com.mhrahmankwoshik.passwd.pass

import java.net.URLDecoder
import java.nio.ByteBuffer
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** A parsed `otpauth://totp/...` URI (the format pass-otp and authenticator QR codes use). */
data class OtpAuth(
    val issuer: String?,
    val account: String?,
    val secret: ByteArray,
    val digits: Int = 6,
    val period: Int = 30,
    val algorithm: String = "SHA1"
) {
    /** The current code and how many seconds it stays valid, computed on the device. */
    fun codeAt(epochSeconds: Long): Pair<String, Int> {
        val counter = epochSeconds / period
        val remaining = (period - (epochSeconds % period)).toInt()
        return Totp.hotp(secret, counter, digits, algorithm) to remaining
    }

    override fun equals(other: Any?) = other is OtpAuth && issuer == other.issuer &&
        account == other.account && secret.contentEquals(other.secret) &&
        digits == other.digits && period == other.period && algorithm == other.algorithm

    override fun hashCode() = secret.contentHashCode()

    companion object {
        /** Returns null for anything that isn't a usable TOTP URI (HOTP counters can't be advanced from here). */
        fun parse(uri: String): OtpAuth? {
            val text = uri.trim()
            if (!text.startsWith("otpauth://", ignoreCase = true)) return null
            val rest = text.substring("otpauth://".length)
            val type = rest.substringBefore('/').lowercase()
            if (type != "totp") return null

            val label = decode(rest.substringAfter('/', "").substringBefore('?'))
            val params = rest.substringAfter('?', "")
                .split('&')
                .filter { '=' in it }
                .associate { decode(it.substringBefore('=')).lowercase() to decode(it.substringAfter('=')) }

            val secret = params["secret"]?.let { Base32.decode(it) } ?: return null
            if (secret.isEmpty()) return null
            val digits = params["digits"]?.toIntOrNull()?.takeIf { it in 6..10 } ?: 6
            val period = params["period"]?.toIntOrNull()?.takeIf { it > 0 } ?: 30
            val algorithm = when (params["algorithm"]?.uppercase()) {
                "SHA256" -> "SHA256"
                "SHA512" -> "SHA512"
                else -> "SHA1"
            }
            val labelIssuer = label.substringBefore(':', "").trim().ifEmpty { null }
            val account = label.substringAfter(':').trim().ifEmpty { null }
            return OtpAuth(params["issuer"] ?: labelIssuer, account, secret, digits, period, algorithm)
        }

        private fun decode(s: String): String = try {
            URLDecoder.decode(s.replace("+", "%2B"), "UTF-8")
        } catch (e: IllegalArgumentException) {
            s
        }
    }
}

object Totp {
    private val POWERS = longArrayOf(1, 10, 100, 1_000, 10_000, 100_000, 1_000_000, 10_000_000, 100_000_000, 1_000_000_000, 10_000_000_000)

    /** RFC 4226 HOTP; TOTP (RFC 6238) is HOTP with counter = time / period. */
    fun hotp(secret: ByteArray, counter: Long, digits: Int, algorithm: String = "SHA1"): String {
        val mac = Mac.getInstance("Hmac$algorithm")
        mac.init(SecretKeySpec(secret, "RAW"))
        val hash = mac.doFinal(ByteBuffer.allocate(8).putLong(counter).array())
        val offset = hash[hash.size - 1].toInt() and 0x0f
        val binary = ((hash[offset].toInt() and 0x7f) shl 24) or
            ((hash[offset + 1].toInt() and 0xff) shl 16) or
            ((hash[offset + 2].toInt() and 0xff) shl 8) or
            (hash[offset + 3].toInt() and 0xff)
        val code = binary.toLong() % POWERS[digits]
        return code.toString().padStart(digits, '0')
    }
}

object Base32 {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    /** Lenient RFC 4648 decoding: ignores case, spaces, dashes and padding. Returns null on bad input. */
    fun decode(input: String): ByteArray? {
        val clean = input.uppercase().filterNot { it == ' ' || it == '-' || it == '=' }
        val out = java.io.ByteArrayOutputStream()
        var buffer = 0
        var bits = 0
        for (c in clean) {
            val value = ALPHABET.indexOf(c)
            if (value < 0) return null
            buffer = (buffer shl 5) or value
            bits += 5
            if (bits >= 8) {
                out.write((buffer shr (bits - 8)) and 0xff)
                bits -= 8
            }
        }
        return out.toByteArray()
    }
}
