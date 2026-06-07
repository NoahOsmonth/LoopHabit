package com.example.loophabit.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "users",
    indices = [
        Index(value = ["email"], unique = true),
        Index(value = ["remoteId"], unique = true)
    ]
)
data class User(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val username: String,
    val email: String,
    val password: String = "", // Supabase Auth owns passwords; this is retained only for old local rows.
    val securityQuestion: String,
    val securityAnswer: String = "", // SHA-256 hash of the normalized answer when present.
    val remoteId: String? = null
)
