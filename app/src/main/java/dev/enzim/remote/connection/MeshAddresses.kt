package dev.enzim.remote.connection

/** Private network (Tailscale, NetBird) addresses a host reports in `hello_ack`. */
object MeshAddresses {
    private val ipv4 = Regex("""^(25[0-5]|2[0-4]\d|1?\d?\d)(\.(25[0-5]|2[0-4]\d|1?\d?\d)){3}$""")

    /**
     * Each reported IPv4 address as "host:port", with the signaling port of the address the
     * phone is connected through. Anything that is not a plain IPv4 address is dropped.
     */
    fun withPort(reported: List<String>, connectedAddress: String): List<String> {
        val port = connectedAddress.substringAfterLast(':', "").toIntOrNull()
            ?.takeIf { it in 1..65535 } ?: return emptyList()
        return reported.filter { ipv4.matches(it) }.distinct().take(4).map { "$it:$port" }
    }
}
