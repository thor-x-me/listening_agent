package com.example.listening_agent.database

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class UploadStatus {
    RECORDING,
    PENDING_UPLOAD,
    UPLOADING,
    UPLOADED,
    FAILED,
}

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val fileName: String,
    val filePath: String?, // null if file was deleted post-upload
    val createdAt: Long, // timestamp ms
    val durationMs: Long,
    val fileSizeBytes: Long,
    val status: UploadStatus,
    val uploadedAt: Long? = null,
    val deletedAt: Long? = null,
    val uploadErrorMessage: String? = null,
    val sampleRate: Int = 16000,
    val channels: Int = 1,
    val encoding: String = "WAV_PCM_16BIT",
    val filtersApplied: String = "None",
)
