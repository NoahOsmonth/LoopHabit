package com.example.loophabit.data.supabase.mappers

import com.example.loophabit.data.Habit
import com.example.loophabit.data.supabase.dto.HabitDto

/**
 * Mapper for converting between Habit (Room) and HabitDto (Supabase).
 */
object HabitMapper : EntityDtoMapper<Habit, HabitDto> {

    fun toDto(entity: Habit, remoteUserId: String): HabitDto {
        val remoteHabitId = requireNotNull(entity.remoteId) {
            "Habit.remoteId must be assigned before syncing"
        }
        return HabitDto(
            id = remoteHabitId,
            userId = remoteUserId,
            title = entity.title,
            colorHex = entity.colorHex,
            createdAt = java.time.Instant.ofEpochMilli(entity.createdAt).toString(),
            targetDaysPerWeek = entity.targetDaysPerWeek,
            isNumerical = entity.isNumerical,
            numericalGoal = entity.numericalGoal,
            numericalUnit = entity.numericalUnit,
            daysOfWeekPattern = entity.daysOfWeekPattern,
            updatedAt = java.time.Instant.now().toString()
        )
    }

    fun toEntity(dto: HabitDto, localUserId: Long, localId: Long = 0): Habit {
        return Habit(
            id = localId,
            userId = localUserId,
            title = dto.title,
            colorHex = dto.colorHex,
            createdAt = java.time.Instant.parse(dto.createdAt).toEpochMilli(),
            targetDaysPerWeek = dto.targetDaysPerWeek,
            isNumerical = dto.isNumerical,
            numericalGoal = dto.numericalGoal,
            numericalUnit = dto.numericalUnit,
            daysOfWeekPattern = dto.daysOfWeekPattern,
            remoteId = dto.id
        )
    }

    override fun toDto(entity: Habit): HabitDto {
        error("Use toDto(entity, remoteUserId) so UUID ownership is explicit")
    }

    override fun toEntity(dto: HabitDto): Habit {
        return toEntity(dto, 0)
    }

    override fun toInsertDto(entity: Habit): HabitDto {
        error("Use toDto(entity, remoteUserId) so UUID ownership is explicit")
    }

}
