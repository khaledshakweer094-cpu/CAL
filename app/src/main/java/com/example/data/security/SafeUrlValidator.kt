package com.example.data.security

import java.net.URI

object SafeUrlValidator {
    private val ipv4Regex = Regex("^\\d{1,3}(?:\\.\\d{1,3}){3}$")
    private val domainRegex = Regex("^[a-zA-Z0-9-]+(?:\\.[a-zA-Z0-9-]+)+$")

    fun isSafeHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.length > 300) return false
        if (trimmed.any { it.isWhitespace() || it.isISOControl() }) return false
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false

        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return false
        val scheme = parsed.scheme ?: return false
        if (!scheme.equals("https", ignoreCase = true)) return false
        if (!parsed.userInfo.isNullOrBlank()) return false

        val host = parsed.host?.lowercase()?.trimEnd('.') ?: return false
        if (host.isBlank() || host == "localhost") return false
        if (ipv4Regex.matches(host) || host.contains(':')) return false
        if (!domainRegex.matches(host)) return false

        return true
    }
}
