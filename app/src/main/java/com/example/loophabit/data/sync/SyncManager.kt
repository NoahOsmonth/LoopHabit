package com.example.loophabit.data.sync

import com.example.loophabit.data.AppDatabase
import com.example.loophabit.data.Habit
import com.example.loophabit.data.HabitCompletion
import com.example.loophabit.data.PendingDeletion
import com.example.loophabit.data.User
import com.example.loophabit.data.supabase.RemoteIds
import com.example.loophabit.data.supabase.SupabaseClient as AppSupabaseClient
import com.example.loophabit.data.supabase.dto.HabitCompletionDto
import com.example.loophabit.data.supabase.dto.HabitDto
import com.example.loophabit.data.supabase.dto.UserDto
import com.example.loophabit.data.supabase.mappers.HabitCompletionMapper
import com.example.loophabit.data.supabase.mappers.HabitMapper
import com.example.loophabit.data.supabase.mappers.UserMapper
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import java.util.concurrent.atomic.AtomicBoolean

sealed interface SyncState {
    data class Syncing(val progress: Float, val message: String) : SyncState
    object Idle : SyncState
    object Completed : SyncState
    data class Error(val message: String) : SyncState
}

data class SyncResult(
    val pushedCount: Int,
    val pulledCount: Int
)

data class PushResult(val pushedCount: Int)

data class PullResult(val pulledCount: Int)

interface SupabaseSyncClient {
    suspend fun upsertProfile(dto: UserDto): Result<Unit>
    suspend fun upsertHabit(dto: HabitDto): Result<Unit>
    suspend fun upsertCompletion(dto: HabitCompletionDto): Result<Unit>
    suspend fun deleteHabit(remoteHabitId: String): Result<Unit>
    suspend fun deleteCompletion(remoteCompletionId: String): Result<Unit>
    suspend fun selectProfile(remoteUserId: String): Result<List<UserDto>>
    suspend fun selectHabits(remoteUserId: String): Result<List<HabitDto>>
    suspend fun selectCompletions(remoteUserId: String): Result<List<HabitCompletionDto>>
}

object SupabaseSyncClientFactory {
    fun create(): SupabaseSyncClient = RealSupabaseSyncClient()
}

private const val TABLE_HABITS = "habits"
private const val TABLE_HABIT_COMPLETIONS = "habit_completions"

class RealSupabaseSyncClient : SupabaseSyncClient {
    override suspend fun upsertProfile(dto: UserDto): Result<Unit> = runCatching {
        AppSupabaseClient.instance.postgrest.from("profiles").upsert(dto) {
            onConflict = "id"
        }
    }.map { Unit }

    override suspend fun upsertHabit(dto: HabitDto): Result<Unit> = runCatching {
        AppSupabaseClient.instance.postgrest.from("habits").upsert(dto) {
            onConflict = "id"
        }
    }.map { Unit }

    override suspend fun upsertCompletion(dto: HabitCompletionDto): Result<Unit> = runCatching {
        AppSupabaseClient.instance.postgrest.from("habit_completions").upsert(dto) {
            onConflict = "id"
        }
    }.map { Unit }

    override suspend fun deleteHabit(remoteHabitId: String): Result<Unit> = runCatching {
        AppSupabaseClient.instance.postgrest.from("habits").delete {
            filter {
                eq("id", remoteHabitId)
            }
        }
    }.map { Unit }

    override suspend fun deleteCompletion(remoteCompletionId: String): Result<Unit> = runCatching {
        AppSupabaseClient.instance.postgrest.from("habit_completions").delete {
            filter {
                eq("id", remoteCompletionId)
            }
        }
    }.map { Unit }

    override suspend fun selectProfile(remoteUserId: String): Result<List<UserDto>> = runCatching {
        AppSupabaseClient.instance.postgrest.from("profiles").select {
            filter {
                eq("id", remoteUserId)
            }
        }.decodeList<UserDto>()
    }

    override suspend fun selectHabits(remoteUserId: String): Result<List<HabitDto>> = runCatching {
        AppSupabaseClient.instance.postgrest.from("habits").select {
            filter {
                eq("user_id", remoteUserId)
            }
        }.decodeList<HabitDto>()
    }

    override suspend fun selectCompletions(remoteUserId: String): Result<List<HabitCompletionDto>> = runCatching {
        AppSupabaseClient.instance.postgrest.from("habit_completions").select {
            filter {
                eq("user_id", remoteUserId)
            }
        }.decodeList<HabitCompletionDto>()
    }
}

interface AuthStateProvider {
    val isSignedIn: Boolean
    val remoteUserId: String?
    val email: String?
}

class SyncManager(
    private val database: AppDatabase,
    private val authStateProvider: AuthStateProvider,
    private val supabaseSyncClient: SupabaseSyncClient = RealSupabaseSyncClient()
) {
    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    val syncState = _syncState.asStateFlow()

    private val isSyncing = AtomicBoolean(false)

    suspend fun fullSync(): Result<SyncResult> {
        val remoteUserId = authenticatedRemoteUserId()
            ?: return Result.failure(Exception("Not authenticated. Please sign in to sync."))

        if (!isSyncing.compareAndSet(false, true)) {
            return Result.failure(Exception("Sync already in progress"))
        }

        _syncState.value = SyncState.Syncing(progress = 0.0f, message = "Starting sync...")

        return try {
            _syncState.value = SyncState.Syncing(progress = 0.1f, message = "Retrying remote deletes...")
            processPendingDeletions().getOrThrow()

            _syncState.value = SyncState.Syncing(progress = 0.2f, message = "Pushing local changes...")
            val pushResult = pushLocalChanges(remoteUserId).getOrThrow()

            _syncState.value = SyncState.Syncing(progress = 0.6f, message = "Pulling remote changes...")
            val pullResult = pullRemoteChanges(remoteUserId).getOrThrow()

            _syncState.value = SyncState.Completed
            Result.success(SyncResult(pushResult.pushedCount, pullResult.pulledCount))
        } catch (e: Exception) {
            _syncState.value = SyncState.Error(e.message ?: "Sync failed")
            Result.failure(e)
        } finally {
            isSyncing.set(false)
        }
    }

    suspend fun pushLocalChanges(remoteUserId: String = authenticatedRemoteUserId().orEmpty()): Result<PushResult> = runCatching {
        require(remoteUserId.isNotBlank()) { "Missing Supabase user id" }

        val user = currentLocalUser(remoteUserId)
        var totalPushed = 0

        supabaseSyncClient.upsertProfile(UserMapper.toDto(user, remoteUserId)).getOrThrow()
        totalPushed++

        val remoteHabitIdsByLocalId = mutableMapOf<Long, String>()
        val habits = database.habitDao().getAllHabits(user.id).first()
        for (habit in habits) {
            val syncedHabit = ensureHabitRemoteId(habit)
            val remoteHabitId = syncedHabit.remoteId.orEmpty()
            remoteHabitIdsByLocalId[syncedHabit.id] = remoteHabitId
            supabaseSyncClient.upsertHabit(HabitMapper.toDto(syncedHabit, remoteUserId)).getOrThrow()
            totalPushed++
        }

        val completions = database.habitDao().getAllCompletionsForUser(user.id).first()
        for (completion in completions) {
            val habit = database.habitDao().getHabitById(completion.habitId)
                ?: throw IllegalStateException("Completion ${completion.id} references missing habit ${completion.habitId}")
            val syncedHabit = ensureHabitRemoteId(habit)
            val remoteHabitId = remoteHabitIdsByLocalId[syncedHabit.id] ?: syncedHabit.remoteId.orEmpty()
            val syncedCompletion = ensureCompletionRemoteId(remoteUserId, completion, remoteHabitId)
            supabaseSyncClient.upsertCompletion(
                HabitCompletionMapper.toDto(syncedCompletion, remoteUserId, remoteHabitId)
            ).getOrThrow()
            totalPushed++
        }

        PushResult(pushedCount = totalPushed)
    }

    suspend fun pullRemoteChanges(remoteUserId: String = authenticatedRemoteUserId().orEmpty()): Result<PullResult> = runCatching {
        require(remoteUserId.isNotBlank()) { "Missing Supabase user id" }

        var totalPulled = 0
        val profileDto = supabaseSyncClient.selectProfile(remoteUserId).getOrThrow().firstOrNull()
        val localUser = if (profileDto != null) {
            totalPulled++
            upsertLocalProfile(profileDto)
        } else {
            currentLocalUser(remoteUserId)
        }

        val remoteHabitIdsByRemoteId = mutableMapOf<String, Long>()
        val habits = supabaseSyncClient.selectHabits(remoteUserId).getOrThrow()
        for (dto in habits) {
            val existing = database.habitDao().getHabitByRemoteId(dto.id)
            val entity = HabitMapper.toEntity(dto, localUser.id, existing?.id ?: 0)
            val localHabitId = if (existing == null) {
                database.habitDao().insertHabit(entity)
            } else {
                database.habitDao().updateHabit(entity)
                existing.id
            }
            remoteHabitIdsByRemoteId[dto.id] = localHabitId
            totalPulled++
        }

        val completions = supabaseSyncClient.selectCompletions(remoteUserId).getOrThrow()
        for (dto in completions) {
            val localHabitId = remoteHabitIdsByRemoteId[dto.habitId]
                ?: database.habitDao().getHabitByRemoteId(dto.habitId)?.id
                ?: continue
            val existing = database.habitDao().getCompletionByRemoteId(dto.id)
            val entity = HabitCompletionMapper.toEntity(dto, localHabitId, existing?.id ?: 0)
            if (existing == null) {
                database.habitDao().insertCompletion(entity)
            } else {
                database.habitDao().updateCompletion(entity)
            }
            totalPulled++
        }

        PullResult(pulledCount = totalPulled)
    }

    suspend fun deleteRemoteHabit(habit: Habit): Result<Unit> {
        val remoteId = habit.remoteId
        if (authenticatedRemoteUserId().isNullOrBlank() || remoteId.isNullOrBlank()) {
            return Result.success(Unit)
        }
        database.pendingDeletionDao().upsert(PendingDeletion(tableName = TABLE_HABITS, remoteId = remoteId))
        return processPendingDeletions().map { Unit }.also { result ->
            result.exceptionOrNull()?.let { _syncState.value = SyncState.Error(it.message ?: "Remote habit delete failed") }
        }
    }

    suspend fun deleteRemoteCompletion(completion: HabitCompletion?): Result<Unit> {
        val remoteId = completion?.remoteId
        if (authenticatedRemoteUserId().isNullOrBlank() || remoteId.isNullOrBlank()) {
            return Result.success(Unit)
        }
        database.pendingDeletionDao().upsert(
            PendingDeletion(tableName = TABLE_HABIT_COMPLETIONS, remoteId = remoteId)
        )
        return processPendingDeletions().map { Unit }.also { result ->
            result.exceptionOrNull()?.let { _syncState.value = SyncState.Error(it.message ?: "Remote completion delete failed") }
        }
    }

    fun isCurrentlySyncing(): Boolean = isSyncing.get()

    private fun authenticatedRemoteUserId(): String? {
        val remoteUserId = authStateProvider.remoteUserId
        return if (authStateProvider.isSignedIn && !remoteUserId.isNullOrBlank()) remoteUserId else null
    }

    private suspend fun processPendingDeletions(): Result<Int> = runCatching {
        require(!authenticatedRemoteUserId().isNullOrBlank()) { "Not authenticated. Please sign in to sync." }

        var deletedCount = 0
        for (pendingDeletion in database.pendingDeletionDao().getAll()) {
            when (pendingDeletion.tableName) {
                TABLE_HABITS -> supabaseSyncClient.deleteHabit(pendingDeletion.remoteId).getOrThrow()
                TABLE_HABIT_COMPLETIONS -> supabaseSyncClient.deleteCompletion(pendingDeletion.remoteId).getOrThrow()
                else -> error("Unknown pending deletion table ${pendingDeletion.tableName}")
            }
            database.pendingDeletionDao().deleteById(pendingDeletion.id)
            deletedCount++
        }
        deletedCount
    }

    private suspend fun currentLocalUser(remoteUserId: String): User {
        database.userDao().getUserByRemoteId(remoteUserId)?.let { return it }

        val email = authStateProvider.email.orEmpty()
        if (email.isNotBlank()) {
            database.userDao().getUserByEmail(email)?.let { existing ->
                val updated = existing.copy(remoteId = remoteUserId, password = "")
                database.userDao().updateUser(updated)
                return updated
            }
        }

        val fallbackEmail = email.ifBlank { "$remoteUserId@local.loophabit" }
        val user = User(
            username = fallbackEmail.substringBefore("@"),
            email = fallbackEmail,
            password = "",
            securityQuestion = "",
            securityAnswer = "",
            remoteId = remoteUserId
        )
        val localId = database.userDao().insertUser(user)
        return user.copy(id = localId)
    }

    private suspend fun upsertLocalProfile(dto: UserDto): User {
        val existing = database.userDao().getUserByRemoteId(dto.id)
            ?: database.userDao().getUserByEmail(dto.email)
        val entity = UserMapper.toEntity(dto, existing?.id ?: 0)
        return if (existing == null) {
            val localId = database.userDao().insertUser(entity)
            entity.copy(id = localId)
        } else {
            val updated = entity.copy(id = existing.id, securityAnswer = existing.securityAnswer)
            database.userDao().updateUser(updated)
            updated
        }
    }

    private suspend fun ensureHabitRemoteId(habit: Habit): Habit {
        if (!habit.remoteId.isNullOrBlank()) return habit
        val updated = habit.copy(remoteId = RemoteIds.newUuid())
        database.habitDao().updateHabit(updated)
        return updated
    }

    private suspend fun ensureCompletionRemoteId(
        remoteUserId: String,
        completion: HabitCompletion,
        remoteHabitId: String
    ): HabitCompletion {
        if (!completion.remoteId.isNullOrBlank()) return completion
        val updated = completion.copy(
            remoteId = HabitCompletionMapper.remoteId(remoteUserId, remoteHabitId, completion.date)
        )
        database.habitDao().updateCompletion(updated)
        return updated
    }
}
