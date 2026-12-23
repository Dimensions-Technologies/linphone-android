package org.linphone.services

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpLoggingTest {
    @Test
    fun `logs API calls without the SIP password or access token`() {
        val logged = mutableListOf<String>()
        val body = """[{"deviceId":"d1","sipUsername":"1040","sipPassword":"sip-secret"}]"""
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody(body))
            val client = OkHttpClient.Builder().addInterceptor(credentialSafeHttpLogging { logged.add(it) }).build()
            val request = Request.Builder().url(server.url("/users/me/devices"))
                .header("Authorization", "Bearer opaque-token").build()

            // The app itself still gets the real response
            client.newCall(request).execute().use { assertTrue(it.body!!.string().contains("sip-secret")) }
        }

        val text = logged.joinToString("\n")
        assertFalse(text, text.contains("sip-secret"))
        assertFalse(text, text.contains("opaque-token"))
        assertTrue(text, text.contains("1040"))
        assertTrue(text, text.contains("/users/me/devices"))
    }
}
