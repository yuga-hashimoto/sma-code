package com.yugahashimoto.andcode.transport

/**
 * Endpoint normalization with the exact semantics of the legacy Android
 * `com.yugahashimoto.andcode.core.security.OpenCodeUrl`: a missing scheme becomes HTTP, HTTP is
 * accepted only for localhost, `.local`, loopback, RFC1918, link-local, ULA/loopback IPv6 and
 * Tailscale CGNAT hosts, every other cleartext endpoint is rejected, and the normalized URL gains
 * a trailing slash. Returns a [Result] instead of throwing: constructing transport objects must
 * never throw, invalid endpoints surface as failed requests.
 */
object TransportUrl {
    private val SCHEME_PATTERN = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://")

    fun normalize(raw: String): Result<String> =
        runCatching {
            val trimmed = raw.trim()
            require(trimmed.isNotEmpty()) { "Endpoint is required" }

            val withScheme = if (SCHEME_PATTERN.containsMatchIn(trimmed)) trimmed else "http://$trimmed"

            val schemeSeparator = withScheme.indexOf("://")
            val scheme = withScheme.substring(0, schemeSeparator).lowercase()
            require(scheme == "http" || scheme == "https") { "Only HTTP and HTTPS endpoints are supported" }

            val rest = withScheme.substring(schemeSeparator + 3)
            val suffixStart = rest.indexOfAny(charArrayOf('?', '#')).let { if (it < 0) rest.length else it }
            val authorityAndPath = rest.substring(0, suffixStart)
            val suffix = rest.substring(suffixStart)

            val pathStart = authorityAndPath.indexOf('/')
            val authority = if (pathStart < 0) authorityAndPath else authorityAndPath.substring(0, pathStart)
            var path = if (pathStart < 0) "/" else authorityAndPath.substring(pathStart)

            val hostPort = if ('@' in authority) authority.substringAfterLast('@') else authority
            val userInfo = if ('@' in authority) authority.substringBeforeLast('@') + "@" else ""
            val host: String
            val portText: String
            if (hostPort.startsWith("[")) {
                val closing = hostPort.indexOf(']')
                require(closing > 0) { "Invalid OpenCode endpoint" }
                host = hostPort.substring(0, closing + 1)
                val afterBracket = hostPort.substring(closing + 1)
                require(afterBracket.isEmpty() || afterBracket.startsWith(":")) { "Invalid OpenCode endpoint" }
                portText = afterBracket.removePrefix(":")
            } else {
                host = hostPort.substringBefore(':')
                portText = hostPort.substringAfter(':', "")
            }
            require(host.removeSurrounding("[", "]").isNotBlank()) { "Endpoint host is required" }

            val defaultPort = if (scheme == "https") 443 else 80
            val port =
                if (portText.isEmpty()) {
                    defaultPort
                } else {
                    portText.toIntOrNull()?.takeIf { it in 1..65535 }
                        ?: throw IllegalArgumentException("Invalid OpenCode endpoint")
                }

            if (scheme == "http") {
                require(isTrustedCleartextHost(host)) {
                    "Cleartext HTTP is allowed only for localhost, LAN, .local, and Tailscale addresses"
                }
            }

            if (!path.endsWith('/')) path += "/"

            buildString {
                append(scheme).append("://").append(userInfo).append(host.lowercase())
                if (port != defaultPort) append(':').append(port)
                append(path).append(suffix)
            }
        }

    fun isTrustedCleartextHost(host: String): Boolean {
        val normalized = host.lowercase().removeSurrounding("[", "]")
        if (normalized == "localhost" || normalized.endsWith(".local")) return true
        if (":" in normalized &&
            (normalized == "::1" || normalized.startsWith("fc") || normalized.startsWith("fd"))
        ) {
            return true
        }

        // Every label must itself be a decimal octet. Matching on `mapNotNull` alone would accept
        // hostnames such as `10.0.0.1.attacker.example` as private addresses.
        val labels = normalized.split('.')
        if (labels.size != 4) return false
        val octets =
            labels.map { label ->
                label.takeIf { it.isNotEmpty() && it.length <= 3 && it.all(Char::isDigit) }
                    ?.toIntOrNull()
                    ?: return false
            }
        if (octets.any { it !in 0..255 }) return false

        return when {
            octets[0] == 10 -> true
            octets[0] == 127 -> true
            octets[0] == 169 && octets[1] == 254 -> true
            octets[0] == 172 && octets[1] in 16..31 -> true
            octets[0] == 192 && octets[1] == 168 -> true
            octets[0] == 100 && octets[1] in 64..127 -> true
            else -> false
        }
    }
}
