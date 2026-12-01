package com.zeusvpn.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceEndpointRepositoryTest {
    @Test
    fun acceptsHttpsOrigin() {
        assertTrue(ServiceEndpointRepository.isValidHttpsBaseUrl("https://api.zeus.example"))
        assertTrue(ServiceEndpointRepository.isValidHttpsBaseUrl("https://api.zeus.example:8443"))
        assertTrue(ServiceEndpointRepository.isValidHttpsBaseUrl("https://api.zeus.example/"))
    }

    @Test
    fun rejectsNonHttpsOrUnsafeForms() {
        assertFalse(ServiceEndpointRepository.isValidHttpsBaseUrl(""))
        assertFalse(ServiceEndpointRepository.isValidHttpsBaseUrl("http://api.zeus.example"))
        assertFalse(ServiceEndpointRepository.isValidHttpsBaseUrl("https://user:pass@api.zeus.example"))
        assertFalse(ServiceEndpointRepository.isValidHttpsBaseUrl("https://api.zeus.example/v1"))
        assertFalse(ServiceEndpointRepository.isValidHttpsBaseUrl("https://api.zeus.example?x=1"))
        assertFalse(ServiceEndpointRepository.isValidHttpsBaseUrl("not-a-url"))
    }
}
