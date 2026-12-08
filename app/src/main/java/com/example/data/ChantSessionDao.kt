package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ChantSessionDao {
    @Query("SELECT * FROM chant_sessions ORDER BY timestamp DESC")
    fun getAllSessions(): Flow<List<ChantSession>>

    @Query("SELECT * FROM chant_sessions WHERE dateString = :dateString ORDER BY timestamp DESC")
    fun getSessionsForDate(dateString: String): Flow<List<ChantSession>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ChantSession)

    @Delete
    suspend fun deleteSession(session: ChantSession)

    @Query("DELETE FROM chant_sessions")
    suspend fun deleteAllSessions()
}
