package com.example.loophabit.data.supabase.mappers

import com.example.loophabit.data.HabitCompletion
import com.example.loophabit.data.supabase.RemoteIds
import com.example.loophabit.data.supabase.dto.HabitCompletionDto

/**
 * Mapper for converting between HabitCompletion (Room) and HabitCompletionDto (Supabase).
 */
object HabitCompletionMapper : EntityDtoMapper<HabitCompletion, HabitCompletionDto> {

    fun toDto(entity: HabitCompletion, remoteUserId: String, remoteHabitId: String): HabitCompletionDto {
        val remoteCompletionId = entity.remoteId ?: remoteId(remoteUserId, remoteHabitId, entity.date)
        val now = java.time.Instant.now().toString()
        return HabitCompletionDto(
            id = remoteCompletionId,
            userId = remoteUserId,
            habitId = remoteHabitId,
            date = entity.date,
            notes = entity.notes,
            value = entity.value,
            createdAt = now,
            updatedAt = now
        )
    }

    fun toEntity(dto: HabitCompletionDto, localHabitId: Long, localId: Long = 0): HabitCompletion {
        return HabitCompletion(
            id = localId,
            habitId = localHabitId,
            date = dto.date,
            notes = dto.notes,
            value = dto.value,
            remoteId = dto.id
        )
    }

    override fun toDto(entity: HabitCompletion): HabitCompletionDto {
        error("Use toDto(entity, remoteUserId, remoteHabitId) so UUID ownership is explicit")
    }

    override fun toEntity(dto: HabitCompletionDto): HabitCompletion {
        return toEntity(dto, 0)
    }

    override fun toInsertDto(entity: HabitCompletion): HabitCompletionDto {
        error("Use toDto(entity, remoteUserId, remoteHabitId) so UUID ownership is explicit")
    }

    fun remoteId(remoteUserId: String, remoteHabitId: String, date: String): String =
        RemoteIds.completion(remoteUserId, remoteHabitId, date)
}
