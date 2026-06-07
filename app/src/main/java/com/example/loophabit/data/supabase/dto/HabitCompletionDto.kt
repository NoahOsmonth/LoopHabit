package com.example.loophabit.data.supabase.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Data Transfer Object representing a Habit Completion in Supabase.
 * Matches the 'habit_completions' table structure.
 *
 * UUID / Instant / LocalDate fields stored as ISO-8601 strings; conversion in mappers.
 */
@Serializable
data class HabitCompletionDto(
    @SerialName("id") val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("habit_id") val habitId: String,
    @SerialName("date") val date: String,
    @SerialName("notes") val notes: String?,
    @SerialName("value") val value: Double = 0.0,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String
) {
    companion object {
        fun create(
            id: String,
            userId: String,
            habitId: String,
            date: String,
            notes: String? = null,
            value: Double = 0.0
        ): HabitCompletionDto {
            val now = java.time.Instant.now().toString()
            return HabitCompletionDto(
                id = id,
                userId = userId,
                habitId = habitId,
                date = date,
                notes = notes,
                value = value,
                createdAt = now,
                updatedAt = now
            )
        }
    }
}
