package com.example.aisports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

class BackendConfigurationTest {
    @Test
    fun mobileApiUsesDirectHttpsEndpoint() {
        val endpoint = URI(BuildConfig.MOBILE_API_BASE_URL)

        assertEquals("https", endpoint.scheme)
        assertEquals("backend-aisports.azhihui.top", endpoint.host)
        assertTrue(endpoint.path.endsWith('/'))
    }
}
