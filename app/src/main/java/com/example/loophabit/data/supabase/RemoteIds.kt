package com.example.loophabit.data.supabase

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.UUID

object RemoteIds {
    fun newUuid(): String = UUID.randomUUID().toString()

    fun completion(userId: String, habitId: String, date: String): String =
        deterministicUuid("loophabit:completion:$userId:$habitId:$date")

    private fun deterministicUuid(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .copyOf(16)
        bytes[6] = ((bytes[6].toInt() and 0x0f) or 0x50).toByte()
        bytes[8] = ((bytes[8].toInt() and 0x3f) or 0x80).toByte()
        val buffer = ByteBuffer.wrap(bytes)
        return UUID(buffer.long, buffer.long).toString()
    }
}
