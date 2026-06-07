package com.example.loophabit.data.supabase.mappers

import com.example.loophabit.data.User
import com.example.loophabit.data.supabase.dto.UserDto

/**
 * Mapper for converting between User (Room) and UserDto (Supabase).
 * Note: Supabase Auth manages users separately with UUID IDs.
 * This mapper is for syncing additional user profile data to a custom 'profiles' table.
 */
object UserMapper : EntityDtoMapper<User, UserDto> {

    fun toDto(entity: User, remoteUserId: String): UserDto {
        val now = java.time.Instant.now().toString()
        return UserDto(
            id = remoteUserId,
            email = entity.email,
            username = entity.username,
            securityQuestion = entity.securityQuestion.ifBlank { null },
            createdAt = now,
            updatedAt = now
        )
    }

    override fun toDto(entity: User): UserDto {
        return toDto(
            entity,
            requireNotNull(entity.remoteId) { "User.remoteId must be assigned before syncing" }
        )
    }

    fun toEntity(dto: UserDto, localId: Long): User {
        return User(
            id = localId,
            username = dto.username,
            email = dto.email,
            password = "",
            securityQuestion = dto.securityQuestion.orEmpty(),
            securityAnswer = "",
            remoteId = dto.id
        )
    }

    override fun toEntity(dto: UserDto): User {
        return toEntity(dto, 0)
    }

    override fun toInsertDto(entity: User): UserDto {
        return toDto(entity)
    }
}
