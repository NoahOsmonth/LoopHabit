package com.example.loophabit

import com.example.loophabit.data.Habit
import com.example.loophabit.data.HabitCompletion
import com.example.loophabit.data.User
import com.example.loophabit.data.supabase.RemoteIds
import com.example.loophabit.data.supabase.mappers.HabitCompletionMapper
import com.example.loophabit.data.supabase.mappers.HabitMapper
import com.example.loophabit.data.supabase.mappers.UserMapper
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.util.UUID

class SupabaseMappingTest {
    @Test
    fun profileMappingUsesAuthUserIdAndDoesNotSyncPassword() {
        val remoteUserId = "00000000-0000-0000-0000-000000000123"
        val user = User(
            id = 7,
            username = "sarino",
            email = "sarino@example.com",
            password = "local-password-should-not-sync",
            securityQuestion = "Favorite color?",
            securityAnswer = "local-answer-hash-should-not-sync"
        )

        val dto = UserMapper.toDto(user, remoteUserId)

        assertEquals(remoteUserId, dto.id)
        assertEquals("sarino@example.com", dto.email)
        assertEquals("Favorite color?", dto.securityQuestion)
        val encoded = Json.encodeToString(dto)
        assertFalse(encoded.contains(user.password))
        assertFalse(encoded.contains(user.securityAnswer))
        assertFalse(encoded.contains("local_user_id"))
        assertFalse(encoded.contains("security_answer_hash"))
        assertEquals(
            setOf("id", "email", "username", "security_question", "created_at", "updated_at"),
            Json.parseToJsonElement(encoded).jsonObject.keys
        )
    }

    @Test
    fun habitMappingUsesAssignedRemoteId() {
        val remoteUserId = "00000000-0000-0000-0000-000000000123"
        val remoteHabitId = RemoteIds.newUuid()
        val habit = Habit(
            id = 42,
            userId = 7,
            title = "Drink water",
            colorHex = "#06D6A0",
            createdAt = 1_700_000_000_000,
            targetDaysPerWeek = 5,
            isNumerical = true,
            numericalGoal = 64.0,
            numericalUnit = "oz",
            daysOfWeekPattern = "1111100",
            remoteId = remoteHabitId
        )

        val dto = HabitMapper.toDto(habit, remoteUserId)
        val entity = HabitMapper.toEntity(dto, localUserId = 7, localId = 42)

        assertEquals(remoteHabitId, dto.id)
        assertEquals(remoteUserId, dto.userId)
        assertEquals(true, dto.isNumerical)
        assertEquals(64.0, dto.numericalGoal, 0.0)
        assertEquals("oz", dto.numericalUnit)
        assertEquals("1111100", dto.daysOfWeekPattern)
        assertEquals(habit.copy(userId = 7, remoteId = remoteHabitId), entity)
        assertEquals(
            setOf(
                "id",
                "user_id",
                "title",
                "color_hex",
                "created_at",
                "target_days_per_week",
                "is_numerical",
                "numerical_goal",
                "numerical_unit",
                "days_of_week_pattern",
                "updated_at"
            ),
            Json.parseToJsonElement(Json.encodeToString(dto)).jsonObject.keys
        )
    }

    @Test
    fun habitMappingFailsWithoutAssignedRemoteId() {
        val habit = Habit(
            id = 42,
            userId = 7,
            title = "Drink water",
            colorHex = "#06D6A0"
        )

        val error = runCatching {
            HabitMapper.toDto(habit, "00000000-0000-0000-0000-000000000123")
        }.exceptionOrNull()

        assertEquals("Habit.remoteId must be assigned before syncing", error?.message)
    }

    @Test
    fun newRemoteIdsAreRandomValidUuids() {
        val first = RemoteIds.newUuid()
        val second = RemoteIds.newUuid()

        UUID.fromString(first)
        UUID.fromString(second)
        assertNotEquals(first, second)
    }

    @Test
    fun completionMappingUsesHabitAndDateAsRemoteIdentity() {
        val remoteUserId = "00000000-0000-0000-0000-000000000123"
        val completion = HabitCompletion(
            id = 11,
            habitId = 42,
            date = "2026-06-06",
            notes = "Done after breakfast",
            value = 24.0
        )

        val remoteHabitId = "00000000-0000-0000-0000-000000000456"
        val expectedRemoteCompletionId = RemoteIds.completion(remoteUserId, remoteHabitId, "2026-06-06")
        val dto = HabitCompletionMapper.toDto(completion, remoteUserId, remoteHabitId)
        val entity = HabitCompletionMapper.toEntity(dto, localHabitId = 42, localId = 11)

        assertEquals(expectedRemoteCompletionId, dto.id)
        assertEquals(remoteHabitId, dto.habitId)
        assertEquals(remoteUserId, dto.userId)
        assertEquals(24.0, dto.value, 0.0)
        assertEquals(completion.copy(remoteId = expectedRemoteCompletionId), entity)
        assertEquals(dto.createdAt, dto.updatedAt)
        assertFalse(Json.encodeToString(dto).contains("local"))
        assertEquals(
            setOf("id", "user_id", "habit_id", "date", "notes", "value", "created_at", "updated_at"),
            Json.parseToJsonElement(Json.encodeToString(dto)).jsonObject.keys
        )
    }
}
