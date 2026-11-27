package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AnalysisDao {
    @Query("SELECT * FROM analyses ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<AnalysisEntity>>

    @Query("SELECT * FROM analyses WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AnalysisEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AnalysisEntity)

    @Query("UPDATE analyses SET chatMessagesJson = :chatJson WHERE id = :id")
    suspend fun updateChatMessages(id: String, chatJson: String)

    @Query("DELETE FROM analyses WHERE id = :id")
    suspend fun deleteById(id: String)
}
