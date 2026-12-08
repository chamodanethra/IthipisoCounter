package com.example.data

import kotlinx.coroutines.flow.Flow

class ChantRepository(private val dao: ChantSessionDao) {
    val allSessions: Flow<List<ChantSession>> = dao.getAllSessions()

    fun getSessionsForDate(dateString: String): Flow<List<ChantSession>> = dao.getSessionsForDate(dateString)

    suspend fun insertSession(session: ChantSession) {
        dao.insertSession(session)
    }

    suspend fun deleteSession(session: ChantSession) {
        dao.deleteSession(session)
    }

    suspend fun deleteAllSessions() {
        dao.deleteAllSessions()
    }
}
