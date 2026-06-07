package com.example.loophabit.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "pending_deletions",
    indices = [
        Index(value = ["tableName", "remoteId"], unique = true)
    ]
)
data class PendingDeletion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tableName: String,
    val remoteId: String,
    val createdAt: Long = System.currentTimeMillis()
)
