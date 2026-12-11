package com.example.listening_agent.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordingDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: RecordingEntity): Long

    @Update
    suspend fun update(entity: RecordingEntity): Int

    @Query("SELECT * FROM recordings WHERE id = :id")
    suspend fun getById(id: Long): RecordingEntity?

    @Query("SELECT * FROM recordings ORDER BY createdAt DESC")
    fun getAllFlow(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings ORDER BY createdAt DESC")
    suspend fun getAll(): List<RecordingEntity>

    @Query("SELECT * FROM recordings WHERE status IN ('PENDING_UPLOAD', 'FAILED') ORDER BY createdAt ASC")
    suspend fun getPendingUploads(): List<RecordingEntity>

    @Query("SELECT * FROM recordings WHERE status = 'UPLOADING' LIMIT 1")
    fun getActiveUploadFlow(): Flow<List<RecordingEntity>>

    @Query("SELECT COUNT(*) FROM recordings WHERE status = 'UPLOADED' AND uploadedAt >= :sinceTimestamp")
    suspend fun getUploadedCountSince(sinceTimestamp: Long): Int

    @Query("SELECT * FROM recordings WHERE status = 'UPLOADED' AND uploadedAt >= :sinceTimestamp ORDER BY uploadedAt DESC")
    suspend fun getUploadedSince(sinceTimestamp: Long): List<RecordingEntity>

    @Query("SELECT * FROM recordings WHERE status = 'UPLOADED' AND filePath IS NOT NULL AND uploadedAt <= :maxUploadedTimestamp")
    suspend fun getExpiredUploadedRecordings(maxUploadedTimestamp: Long): List<RecordingEntity>

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}
