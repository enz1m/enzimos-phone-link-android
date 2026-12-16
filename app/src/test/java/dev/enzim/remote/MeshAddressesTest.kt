package dev.enzim.remote

import dev.enzim.remote.connection.MeshAddresses
import dev.enzim.remote.pairing.DeviceStore
import dev.enzim.remote.signaling.HostMessage
import dev.enzim.remote.signaling.parseHostMessage
import org.junit.Assert.assertEquals
import org.junit.Test

class MeshAddressesTest {
    @Test
    fun helloAckCarriesPrivateNetworkAddresses() {
        val message = parseHostMessage(
            """{"type":"hello_ack","v":1,"host_id":"0123456789abcdef0123456789abcdef","mesh_addrs":["100.101.102.103"]}""",
        )
        val hello = (message as HostMessage.HelloAck).msg
        assertEquals(listOf("100.101.102.103"), hello.meshAddrs)
        val older = parseHostMessage("""{"type":"hello_ack","v":1}""") as HostMessage.HelloAck
        assertEquals(emptyList<String>(), older.msg.meshAddrs)
    }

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
