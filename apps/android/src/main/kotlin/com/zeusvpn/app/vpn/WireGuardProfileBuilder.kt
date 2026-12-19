package com.zeusvpn.app.vpn

/**
 * Builds the client profile from server-assigned public connection details and a
 * private key that was generated locally on this device.
 */
object WireGuardProfileBuilder {
    fun build(
        clientPrivateKey: String,
        clientIPv4: String,
        clientIPv6: String,
        serverPublicKey: String,
        endpointHost: String,
        endpointPort: Int,
    ): String {
        val privateKey = clientPrivateKey.trim()
        val ipv4 = clientIPv4.trim().substringBefore('/')
        val ipv6 = clientIPv6.trim().substringBefore('/')
        val serverKey = serverPublicKey.trim()
        val host = endpointHost.trim()

        require(privateKey.isNotBlank()) { "Client private key is invalid" }
        require(serverKey.isNotBlank()) { "Server public key is invalid" }
        require(ipv4.isNotBlank()) { "Client IPv4 is invalid" }
        require(host.isNotBlank() && host.length <= 253) { "Endpoint host is invalid" }
        require(!host.any { it.isWhitespace() } && !host.contains('/')) {
            "Endpoint host is invalid"
        }
        require(endpointPort in 1..65535) { "Endpoint port is invalid" }

        val formattedHost = if (host.contains(':') && !host.startsWith("[")) {
            "[$host]"
        } else {
            host
        }

        // Prefer dual-stack when IPv6 is present; otherwise IPv4-only (more reliable on some networks).
        val addressLine = if (ipv6.isNotBlank()) {
            "$ipv4/32, $ipv6/128"
        } else {
            "$ipv4/32"
        }

        val profile = """
            [Interface]
            PrivateKey = $privateKey
            Address = $addressLine
            DNS = 1.1.1.1, 1.0.0.1
            MTU = 1280
            Jc = 4
            Jmin = 40
            Jmax = 70
            S1 = 47
            S2 = 150
            H1 = 1123456781
            H2 = 1123456782
            H3 = 1123456783
            H4 = 1123456784

            [Peer]
            PublicKey = $serverKey
            AllowedIPs = 0.0.0.0/0, ::/0
            Endpoint = $formattedHost:$endpointPort
            PersistentKeepalive = 25
        """.trimIndent() + "\n"

        WireGuardProfileValidator.parse(profile)
        return profile
    }
}
