package com.example.data.security

import java.security.MessageDigest

object AdminPasscodeHasher {
    private const val SALT = "AlSayedaZainabGoldAdmin_v1:"

    // Precomputed salted SHA-256 digest of the primary administrator passcode
    const val PRIMARY_ADMIN_HASH =
        "1d057dc08c0e1177ae44ebb4d02e681a3092328d1da2a01af34092930f35a824"

    fun hashPasscode(rawPasscode: String): String {
        val normalized = rawPasscode.trim()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((SALT + normalized).toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    fun hashesEqual(hashA: String, hashB: String): Boolean {
        if (hashA.length != hashB.length || hashA.isEmpty()) return false
        return MessageDigest.isEqual(
            hashA.toByteArray(Charsets.US_ASCII),
            hashB.toByteArray(Charsets.US_ASCII)
        )
    }

    fun isPrimaryPasscode(rawPasscode: String): Boolean {
        if (rawPasscode.isBlank()) return false
        return hashesEqual(hashPasscode(rawPasscode), PRIMARY_ADMIN_HASH)
    }
}
