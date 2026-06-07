package com.example.loophabit.data.supabase.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Data Transfer Object representing a Habit in Supabase.
 * Matches the 'habits' table structure.
 *
 * UUID / Instant fields are stored as ISO-8601 strings to avoid pulling in
 * kotlinx-serialization contextual serializers for java.util.UUID / java.time.*.
 * Conversion happens in the mappers.
 */
@Serializable
data class HabitDto(
    @SerialName("id") val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("title") val title: String,
    @SerialName("color_hex") val colorHex: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("target_days_per_week") val targetDaysPerWeek: Int,
    @SerialName("is_numerical") val isNumerical: Boolean = false,
    @SerialName("numerical_goal") val numericalGoal: Double = 0.0,
    @SerialName("numerical_unit") val numericalUnit: String = "",
    @SerialName("days_of_week_pattern") val daysOfWeekPattern: String = "1111111",
    @SerialName("updated_at") val updatedAt: String
) {
    companion object {
        fun create(
            id: String,
            userId: String,
            title: String,
            colorHex: String,
            targetDaysPerWeek: Int = 7,
            isNumerical: Boolean = false,
            numericalGoal: Double = 0.0,
            numericalUnit: String = "",
            daysOfWeekPattern: String = "1111111"
        ): HabitDto {
            val now = java.time.Instant.now().toString()
            return HabitDto(
                id = id,
                userId = userId,
                title = title,
                colorHex = colorHex,
                createdAt = now,
                targetDaysPerWeek = targetDaysPerWeek,
                isNumerical = isNumerical,
                numericalGoal = numericalGoal,
                numericalUnit = numericalUnit,
                daysOfWeekPattern = daysOfWeekPattern,
                updatedAt = now
            )
        }
    }
}
