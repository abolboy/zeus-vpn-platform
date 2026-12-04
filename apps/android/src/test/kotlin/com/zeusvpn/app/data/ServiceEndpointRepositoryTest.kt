package com.zeusvpn.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceEndpointRepositoryTest {
    @Test
    fun acceptsHttpsOrigin() {
        assertTrue(ServiceEndpointRepository.isValidBaseUrl("https://api.zeus.example"))
        assertTrue(ServiceEndpointRepository.isValidBaseUrl("https://api.zeus.example:8443"))
        assertTrue(ServiceEndpointRepository.isValidBaseUrl("https://api.zeus.example/"))
    }

    @Test
    fun acceptsHttpStagingOrigin() {
        assertTrue(ServiceEndpointRepository.isValidBaseUrl("http://3.149.231.32:8080"))
        assertTrue(ServiceEndpointRepository.isValidBaseUrl("http://api.zeus.example"))
        assertTrue(ServiceEndpointRepository.isValidBaseUrl("http://api.zeus.example:8080/"))
    }

    @Test
    fun rejectsUnsafeForms() {
        assertFalse(ServiceEndpointRepository.isValidBaseUrl(""))
        assertFalse(ServiceEndpointRepository.isValidBaseUrl("https://user:pass@api.zeus.example"))
        assertFalse(ServiceEndpointRepository.isValidBaseUrl("http://user:pass@api.zeus.example"))
        assertFalse(ServiceEndpointRepository.isValidBaseUrl("https://api.zeus.example/v1"))
        assertFalse(ServiceEndpointRepository.isValidBaseUrl("https://api.zeus.example?x=1"))
        assertFalse(ServiceEndpointRepository.isValidBaseUrl("ftp://api.zeus.example"))
        assertFalse(ServiceEndpointRepository.isValidBaseUrl("not-a-url"))
    }
}
