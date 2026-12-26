package com.shiva.vyomplus.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingHostTest {
    @Test fun acceptsHomeNetworkAddresses() {
        listOf("10.0.0.2", "172.16.0.1", "172.31.255.255", "192.168.1.20", "169.254.3.4")
            .forEach { assertTrue(it, Pairing.isPrivateHost(it)) }
    }

    @Test fun rejectsPublicAddressesAndLookAlikeNames() {
        listOf(
            "8.8.8.8", "172.32.0.1", "192.169.1.1", "example.com",
            "192.168.1.1.example.com", "192.168.example.1.1", "10.evil.0.0.1", "192.168.1.+1", "192.168.1", "192.168.1.999",
        ).forEach { assertFalse(it, Pairing.isPrivateHost(it)) }
    }
}
