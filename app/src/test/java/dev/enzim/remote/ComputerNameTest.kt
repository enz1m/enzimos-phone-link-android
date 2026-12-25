package dev.enzim.remote

import dev.enzim.remote.pairing.DeviceStore
import org.junit.Assert.assertEquals
import org.junit.Test

class ComputerNameTest {
    @Test
    fun `a computer's new name replaces its old one but not a name given on the phone`() {
        val paired = DeviceStore.PairedHost("id", "Desk", "token").withReportedName("Desk")

        assertEquals("Studio", paired.withReportedName("Studio").name)
        assertEquals("Mine", paired.copy(name = "Mine").withReportedName("Studio").name)
    }
}
