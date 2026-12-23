package com.example

import com.example.data.RouterDiagnosticsEngine
import com.example.data.RouterWifiApiClient
import com.example.model.WifiSecurityMode
import com.example.util.WifiQrEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun wifiPayloadEscapesSpecialChars() {
        val payload = WifiQrEncoder.buildWifiPayload(
            ssid = "Casa;2.4:Test",
            password = "abc\\def,123\"!",
            security = WifiSecurityMode.WPA2_PSK,
            hidden = true
        )
        assertEquals(
            "WIFI:T:WPA;S:Casa\\;2.4\\:Test;P:abc\\\\def\\,123\\\"!;H:true;;",
            payload
        )
    }

    @Test
    fun wifiPayloadOpenNetworkOmitsPassword() {
        val payload = WifiQrEncoder.buildWifiPayload(
            ssid = "Visitantes",
            password = "ignored",
            security = WifiSecurityMode.OPEN,
            hidden = false
        )
        assertEquals("WIFI:T:nopass;S:Visitantes;;", payload)
    }

    @Test
    fun qrEncoderGeneratesValidDimensionsAndFinderPatterns() {
        val shortMatrix = WifiQrEncoder.encode("WIFI:T:WPA;S:Home;P:12345678;;")
        assertTrue(shortMatrix.size >= 21 && (shortMatrix.size - 17) % 4 == 0)
        // Top-left finder corner (0,0) and center (3,3) must be dark, inner ring (1,1) light
        assertTrue(shortMatrix.get(0, 0))
        assertTrue(shortMatrix.get(3, 3))
        assertFalse(shortMatrix.get(1, 1))
        // Top-right and bottom-left finder corners must be dark
        assertTrue(shortMatrix.get(shortMatrix.size - 1, 0))
        assertTrue(shortMatrix.get(0, shortMatrix.size - 1))

        // Long payload near Version 7/8 boundary
        val longPayload = WifiQrEncoder.buildWifiPayload(
            ssid = "RedePrincipalDoRoteadorCasa5GHz",
            password = "SenhaSuperSeguraComSimbolos!@#1234567890",
            security = WifiSecurityMode.WPA3_PSK,
            hidden = false
        )
        val longMatrix = WifiQrEncoder.encode(longPayload)
        assertTrue(longMatrix.size in 41..49)
    }

    @Test
    fun validatesRouterIpsAndLanRanges() {
        assertTrue(RouterDiagnosticsEngine.isValidHostOrIp("192.168.0.1"))
        assertTrue(RouterDiagnosticsEngine.isValidHostOrIp("router.local"))
        assertFalse(RouterDiagnosticsEngine.isValidHostOrIp("999.999.0.1"))
        assertFalse(RouterDiagnosticsEngine.isValidHostOrIp(""))

        assertTrue(RouterDiagnosticsEngine.isPrivateLanHost("192.168.0.1"))
        assertTrue(RouterDiagnosticsEngine.isPrivateLanHost("10.0.0.1"))
        assertTrue(RouterDiagnosticsEngine.isPrivateLanHost("172.16.5.10"))
        assertFalse(RouterDiagnosticsEngine.isPrivateLanHost("8.8.8.8"))
    }

    @Test
    fun validatesWifiPasswordAndGenerator() {
        assertNull(
            RouterWifiApiClient.validateSsidAndPassword(
                "MinhaRede",
                "12345678",
                WifiSecurityMode.WPA2_PSK
            )
        )
        assertNotNull(
            RouterWifiApiClient.validateSsidAndPassword(
                "MinhaRede",
                "1234",
                WifiSecurityMode.WPA2_PSK
            )
        )
        assertEquals(16, RouterWifiApiClient.generateStrongPassword(16).length)
    }

    @Test
    fun checksUpdateRepoAndVersionComparison() {
        assertTrue(com.example.data.AppUpdateChecker.isValidRepoSlug("usuario/meu-roteador"))
        assertTrue(com.example.data.AppUpdateChecker.isValidRepoSlug("https://github.com/usuario/meu-roteador/"))
        assertFalse(com.example.data.AppUpdateChecker.isValidRepoSlug("usuario/repo/extra"))
        assertFalse(com.example.data.AppUpdateChecker.isValidRepoSlug("so-um-nome"))

        assertTrue(com.example.data.AppUpdateChecker.isVersionNewer("v1.1.0", "1.0"))
        assertTrue(com.example.data.AppUpdateChecker.isVersionNewer("2.0", "1.9.9"))
        assertFalse(com.example.data.AppUpdateChecker.isVersionNewer("v1.0.0", "1.0"))
        assertFalse(com.example.data.AppUpdateChecker.isVersionNewer("0.9.5", "1.0"))
    }

    @Test
    fun defaultsToHttpsAndParsesFullRouterUrls() {
        val defaultConfig = com.example.model.RouterConfig()
        assertEquals("https://192.168.0.1", defaultConfig.baseUrl)
        assertEquals(com.example.model.RouterProtocol.HTTPS, defaultConfig.protocol)

        val httpsParsed = RouterDiagnosticsEngine.parseEndpointInput("https://192.168.0.1/")
        assertNotNull(httpsParsed)
        assertEquals(com.example.model.RouterProtocol.HTTPS, httpsParsed?.protocol)
        assertEquals("192.168.0.1", httpsParsed?.host)
        assertNull(httpsParsed?.port)

        val httpPortParsed = RouterDiagnosticsEngine.parseEndpointInput("http://192.168.0.1:8080/login")
        assertNotNull(httpPortParsed)
        assertEquals(com.example.model.RouterProtocol.HTTP, httpPortParsed?.protocol)
        assertEquals("192.168.0.1", httpPortParsed?.host)
        assertEquals(8080, httpPortParsed?.port)

        assertNull(RouterDiagnosticsEngine.parseEndpointInput("https://999.999.0.1"))
    }
}
