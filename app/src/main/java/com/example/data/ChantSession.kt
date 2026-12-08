package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chant_sessions")
data class ChantSession(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val dateString: String, // e.g., "2026-07-05"
    val timestamp: Long = System.currentTimeMillis(),
    val durationSeconds: Int,
    val countCompleted: Int,
    val targetCount: Int = 1048,
    val notes: String = ""
)
