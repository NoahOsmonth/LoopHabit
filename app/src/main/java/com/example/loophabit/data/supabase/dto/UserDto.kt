package com.example.loophabit.data.supabase.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Data Transfer Object representing a User profile in Supabase.
 * This is for the custom 'profiles' table (not auth.users which is managed by Supabase Auth).
 *
 * UUID / Instant fields stored as ISO-8601 strings; conversion in mappers.
 */
@Serializable
data class UserDto(
    @SerialName("id") val id: String,
    @SerialName("email") val email: String,
    @SerialName("username") val username: String,
    @SerialName("security_question") val securityQuestion: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String
) {
    companion object {
        fun create(
            id: String,
            email: String,
            username: String,
            securityQuestion: String?
        ): UserDto {
            val now = java.time.Instant.now().toString()
            return UserDto(
                id = id,
                email = email,
                username = username,
                securityQuestion = securityQuestion,
                createdAt = now,
                updatedAt = now
            )
        }
    }
}
