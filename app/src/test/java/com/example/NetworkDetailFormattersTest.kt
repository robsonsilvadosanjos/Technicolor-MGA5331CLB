package com.example

import com.example.model.NetworkDetailFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NetworkDetailFormattersTest {

    @Test
    fun prefixToSubnetMask_returnsExpectedMasks() {
        assertEquals("255.255.255.0", NetworkDetailFormatters.prefixToSubnetMask(24))
        assertEquals("255.255.255.128", NetworkDetailFormatters.prefixToSubnetMask(25))
        assertEquals("255.255.0.0", NetworkDetailFormatters.prefixToSubnetMask(16))
        assertEquals("255.0.0.0", NetworkDetailFormatters.prefixToSubnetMask(8))
        assertEquals("0.0.0.0", NetworkDetailFormatters.prefixToSubnetMask(0))
        assertEquals("255.255.255.255", NetworkDetailFormatters.prefixToSubnetMask(32))
        assertNull(NetworkDetailFormatters.prefixToSubnetMask(null))
        assertNull(NetworkDetailFormatters.prefixToSubnetMask(33))
        assertNull(NetworkDetailFormatters.prefixToSubnetMask(-1))
    }

    @Test
    fun computeBroadcastAddress_returnsExpectedBroadcast() {
        assertEquals(
            "192.168.0.255",
            NetworkDetailFormatters.computeBroadcastAddress("192.168.0.15", 24)
        )
        assertEquals(
            "10.0.255.255",
            NetworkDetailFormatters.computeBroadcastAddress("10.0.12.34", 16)
        )
        assertEquals(
            "192.168.1.127",
            NetworkDetailFormatters.computeBroadcastAddress("192.168.1.5", 25)
        )
        assertNull(NetworkDetailFormatters.computeBroadcastAddress("invalid", 24))
        assertNull(NetworkDetailFormatters.computeBroadcastAddress("192.168.0.1", null))
    }

    @Test
    fun frequencyToChannel_maps24_5_and6Ghz() {
        assertEquals(1, NetworkDetailFormatters.frequencyToChannel(2412))
        assertEquals(6, NetworkDetailFormatters.frequencyToChannel(2437))
        assertEquals(13, NetworkDetailFormatters.frequencyToChannel(2472))
        assertEquals(14, NetworkDetailFormatters.frequencyToChannel(2484))
        assertEquals(36, NetworkDetailFormatters.frequencyToChannel(5180))
        assertEquals(149, NetworkDetailFormatters.frequencyToChannel(5745))
        assertEquals(1, NetworkDetailFormatters.frequencyToChannel(5955))
        assertNull(NetworkDetailFormatters.frequencyToChannel(null))
        assertNull(NetworkDetailFormatters.frequencyToChannel(900))
    }

    @Test
    fun formatBitRate_formatsUnitsCorrectly() {
        assertEquals("0 b/s", NetworkDetailFormatters.formatBitRate(0L))
        assertEquals("512 b/s", NetworkDetailFormatters.formatBitRate(512L))
        assertEquals("0 b/s", NetworkDetailFormatters.formatBitRate(-10L))
        assertEquals("1,5 Kb/s", NetworkDetailFormatters.formatBitRate(1_500L))
        assertEquals("2,50 Mb/s", NetworkDetailFormatters.formatBitRate(2_500_000L))
        assertEquals("1,25 Gb/s", NetworkDetailFormatters.formatBitRate(1_250_000_000L))
    }
}
