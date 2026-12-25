package com.speakingcoach.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PracticeSessionDao {
    @Insert
    suspend fun insertSession(session: PracticeSessionEntity): Long

    @Query("SELECT * FROM practice_sessions ORDER BY timestampMs DESC")
    fun getAllSessions(): Flow<List<PracticeSessionEntity>>

    @Query("DELETE FROM practice_sessions")
    suspend fun deleteAll()
}
