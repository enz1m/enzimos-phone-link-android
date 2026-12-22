package dev.enzim.remote

import dev.enzim.remote.connection.MeshAddresses
import dev.enzim.remote.pairing.DeviceStore
import org.junit.Assert.assertEquals
import org.junit.Test

class MeshAddressesTest {
    @Test
    fun addressesTakeTheConnectedPortAndDropAnythingButIpv4() {
        assertEquals(
            listOf("100.101.102.103:9470"),
            MeshAddresses.withPort(listOf("100.101.102.103", "evil.example:1", "fd7a::1", "100.101.102.103"), "192.168.1.4:9470"),
        )
        assertEquals(emptyList<String>(), MeshAddresses.withPort(listOf("100.1.2.3"), "192.168.1.4"))
    }

    @Test
    fun lanAddressesAreTriedBeforePrivateNetworkAddresses() {
        val host = DeviceStore.PairedHost(
            hostId = "h",
            name = "Desk",
            token = "t",
            addresses = listOf("192.168.1.4:9470"),
            meshAddresses = listOf("100.101.102.103:9470", "192.168.1.4:9470"),
        )
        assertEquals(listOf("192.168.1.4:9470", "100.101.102.103:9470"), host.connectAddresses)
    }
}
