package org.linphone.utils

import java.io.InputStream
import java.io.OutputStream

/**
 * Hides credentials in log text. The logs are sent to support and attached to crash reports, so no
 * SIP password or token may reach them (ADO 38254). Matches the web client's log-redaction.ts.
 */
object LogRedaction {
    private const val REDACTED = "[REDACTED]"

    private const val SECRET_NAMES =
        "sipPassword|password|access_token|refresh_token|id_token|token|jwt|authorization_jwt|" +
            "authorization|ha1|code_verifier|client_secret"

    private val patterns = listOf(
        // A JSON property with a string value. JSON nested in a string has its quotes escaped, so the
        // value ends at the next quote escaped the same way as the name's.
        Regex(
            "((\\\\*)\"(?:$SECRET_NAMES)\\2\"\\s*:\\s*\\2\")(?!\\2\").+?(?<!\\\\)(?=\\2\")",
            RegexOption.IGNORE_CASE
        ),
        Regex("\\b((?:access_token|refresh_token|id_token|token)=)[^&\\s\"'\\\\]+", RegexOption.IGNORE_CASE),
        Regex("\\b(Bearer )[^\\s\"']+", RegexOption.IGNORE_CASE),
        // The answer to a SIP digest challenge, from which a weak password could be worked out
        Regex("\\b(response=\\\\*\")[0-9a-f]{32,}", RegexOption.IGNORE_CASE),
        // Lines written by versions that logged tokens in words
        Regex("\\b(refresh token: )\\S+", RegexOption.IGNORE_CASE),
        Regex("((?:token|FlexiAPI) \\[)[^\\]]+", RegexOption.IGNORE_CASE)
    )
    private val jsonWebToken = Regex("\\beyJ[\\w-]+\\.[\\w-]+\\.[\\w-]*")

    // Every pattern needs one of these, which is far quicker to look for in a large log
    private val hints = listOf("token", "password", "authorization", "jwt", "ha1", "code_verifier", "client_secret", "bearer", "response=", "FlexiAPI", "eyJ")

    fun redact(text: String): String {
        if (hints.none { text.contains(it, ignoreCase = true) }) return text

        val redacted = patterns.fold(text) { current, pattern ->
            pattern.replace(current) { "${it.groupValues[1]}$REDACTED" }
        }
        return jsonWebToken.replace(redacted, REDACTED)
    }

    /** Copies a log a line at a time, hiding credentials. Latin-1 keeps every other byte as it was. */
    fun copyRedacted(input: InputStream, output: OutputStream) {
        val writer = output.bufferedWriter(Charsets.ISO_8859_1)
        input.bufferedReader(Charsets.ISO_8859_1).forEachLine { line ->
            writer.write(redact(line))
            writer.write("\n")
        }
        writer.flush()
    }
}
