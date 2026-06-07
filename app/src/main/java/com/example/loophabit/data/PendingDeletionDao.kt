package com.example.loophabit.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface PendingDeletionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pendingDeletion: PendingDeletion): Long

    @Query("SELECT * FROM pending_deletions ORDER BY createdAt ASC")
    suspend fun getAll(): List<PendingDeletion>

    @Query("DELETE FROM pending_deletions WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}
