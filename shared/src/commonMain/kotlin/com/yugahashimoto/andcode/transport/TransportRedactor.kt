package com.yugahashimoto.andcode.transport

/**
 * Centralized redaction for anything that may reach logs, exceptions or diagnostics. Error
 * snippets mirror the legacy shape (first three non-blank lines joined, bounded to
 * [RedactionPolicy.maxErrorSnippetChars]) and additionally pass through secret redaction, so
 * JSON-quoted, quoted and `key=value` credentials never escape in messages.
 */
object TransportRedactor {
    private val SECRET_KEY_VALUE =
        Regex(
            "(?i)(password|passwd|secret|token|api[-_ ]?key|access[-_ ]?key|authorization|proxy-authorization|cookie)" +
                "\\s*[\"']?\\s*[:=]\\s*[\"']?([^\\s\"',;}\\]]+)",
        )
    private val HEADER_CREDENTIAL = Regex("(?i)\\b(basic|bearer)\\s+[A-Za-z0-9+/=._~-]+")

    fun redact(text: String): String {
        // Header-style credentials first, so the key/value pass cannot consume the scheme word
        // ("Basic"/"Bearer") and leave the credential value behind.
        val headers = HEADER_CREDENTIAL.replace(text) { match -> "${match.groupValues[1]} [REDACTED]" }
        return SECRET_KEY_VALUE.replace(headers) { match -> "${match.groupValues[1]}=[REDACTED]" }
    }

    fun errorSnippet(
        body: String,
        maxChars: Int,
        extraSecrets: List<String> = emptyList(),
    ): String {
        val joined =
            body
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(3)
                .joinToString(" ")
        var redacted = joined
        extraSecrets.forEach { secret ->
            if (secret.isNotEmpty()) redacted = redacted.replace(secret, "[REDACTED]")
        }
        return redact(redacted).take(maxChars)
    }

    /** Legacy suppresses bodies on the auth, provider-auth and OAuth routes, matched on the full path. */
    fun isSensitivePath(path: String): Boolean {
        val normalized = "/" + path.trimStart('/')
        return normalized.startsWith("/auth/") ||
            normalized == "/provider/auth" ||
            normalized.contains("/oauth/")
    }
}
