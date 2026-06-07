package com.example.loophabit.data.security

import java.security.MessageDigest
import java.util.Locale

object SecurityHash {
    fun sha256Normalized(value: String): String {
        val normalized = value.trim().lowercase(Locale.ROOT)
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    fun matchesNormalized(value: String, hash: String): Boolean {
        return sha256Normalized(value) == hash
    }
}
