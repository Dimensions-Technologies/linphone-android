package org.linphone.utils

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogRedactionTest {
    private val jwt = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ1c2VyLTEifQ.c2lnbmF0dXJl_-x"

    @Test
    fun `hides the password in a devices response and keeps the rest`() {
        val redacted = LogRedaction.redact(
            """[{"deviceId":"d1","sipUsername":"1040","sipPassword":"sip-secret","sipRealm":"realm.test"}]"""
        )
        assertEquals(
            """[{"deviceId":"d1","sipUsername":"1040","sipPassword":"[REDACTED]","sipRealm":"realm.test"}]""",
            redacted
        )
    }

    @Test
    fun `hides the whole of a password containing quotes and backslashes, also in nested JSON`() {
        val inner = """{"sipPassword":"first\"second\\third","model":"UCM"}"""
        val nested = "{\"payload\":\"" + inner.replace("\\", "\\\\").replace("\"", "\\\"") + "\"}"
        for (text in listOf(inner, nested)) {
            val redacted = LogRedaction.redact(text)
            assertFalse(redacted, Regex("first|second|third").containsMatchIn(redacted))
            assertTrue(redacted, redacted.contains("UCM"))
        }
    }

    @Test
    fun `hides tokens in URLs, headers and on their own`() {
        assertEquals(
            "wss://host/hub?id=7&access_token=[REDACTED]&x=1",
            LogRedaction.redact("wss://host/hub?id=7&access_token=opaque123&x=1")
        )
        assertEquals("Authorization: Bearer [REDACTED]", LogRedaction.redact("Authorization: Bearer opaque123"))
        assertEquals("AUTH access token: [REDACTED] exp:5", LogRedaction.redact("AUTH access token: $jwt exp:5"))
    }

    @Test
    fun `hides tokens in lines left behind by older versions`() {
        assertEquals("AUTH Using refresh token: [REDACTED]", LogRedaction.redact("AUTH Using refresh token: A1B2C3"))
    }

    @Test
    fun `hides the SIP digest response`() {
        assertEquals(
            "Authorization: Digest username=\"1040\", response=\"[REDACTED]\"",
            LogRedaction.redact("Authorization: Digest username=\"1040\", response=\"${"a".repeat(32)}\"")
        )
    }

    @Test
    fun `leaves ordinary text and empty passwords alone`() {
        for (text in listOf(
            "RegisterSipAccount: We have a push token, setting contact",
            """{"sipUsername":"1040","sipPassword":"","sipRealm":"realm.test"}""",
            "[Context] Account [sip:1040@realm.test] registration state changed [Ok]"
        )) {
            assertEquals(text, LogRedaction.redact(text))
        }
    }

    @Test
    fun `copies a log with its credentials hidden and other bytes unchanged`() {
        val output = ByteArrayOutputStream()
        LogRedaction.copyRedacted("Zoë rang\naccess token: $jwt\n".byteInputStream(), output)
        assertEquals("Zoë rang\naccess token: [REDACTED]\n", output.toString("UTF-8"))
    }
}
