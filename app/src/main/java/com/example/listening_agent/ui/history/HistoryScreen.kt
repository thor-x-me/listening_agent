package com.example.listening_agent.ui.history

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.listening_agent.audio.AudioPlayerManager
import com.example.listening_agent.database.AppDatabase
import com.example.listening_agent.database.RecordingEntity
import com.example.listening_agent.database.UploadStatus
import com.example.listening_agent.upload.UploadWorker
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class StatusFilter { ALL, PENDING, UPLOADING, UPLOADED, FAILED, DELETED }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val recordings by db.recordingDao().getAllFlow().collectAsState(initial = emptyList())
    val audioPlayer = remember { AudioPlayerManager(context) }

    DisposableEffect(Unit) {
        onDispose { audioPlayer.stop() }
    }

    var selectedFilter by remember { mutableStateOf(StatusFilter.ALL) }
    var selectedRecordingForDetails by remember { mutableStateOf<RecordingEntity?>(null) }

    val filteredRecordings = remember(recordings, selectedFilter) {
        when (selectedFilter) {
            StatusFilter.ALL -> recordings
            StatusFilter.PENDING -> recordings.filter { it.status == UploadStatus.PENDING_UPLOAD }
            StatusFilter.UPLOADING -> recordings.filter { it.status == UploadStatus.UPLOADING }
            StatusFilter.UPLOADED -> recordings.filter { it.status == UploadStatus.UPLOADED && it.filePath != null }
            StatusFilter.FAILED -> recordings.filter { it.status == UploadStatus.FAILED }
            StatusFilter.DELETED -> recordings.filter { it.filePath == null || it.deletedAt != null }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Recording History") },
                actions = {
                    IconButton(onClick = { UploadWorker.enqueueUpload(context, immediate = true) }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Retry Uploads")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            // Filter Chips Bar
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(StatusFilter.entries.toTypedArray()) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }

            if (filteredRecordings.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No recordings found.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(filteredRecordings, key = { it.id }) { item ->
                        RecordingCard(
                            recording = item,
                            audioPlayer = audioPlayer,
                            onShowDetails = { selectedRecordingForDetails = item },
                            onRetryUpload = { UploadWorker.enqueueUpload(context, immediate = true) },
                        )
                    }
                }
            }
        }

        selectedRecordingForDetails?.let { recording ->
            RecordingDetailsDialog(
                recording = recording,
                onDismiss = { selectedRecordingForDetails = null },
            )
        }
    }
}

@Composable
private fun RecordingCard(
    recording: RecordingEntity,
    audioPlayer: AudioPlayerManager,
    onShowDetails: () -> Unit,
    onRetryUpload: () -> Unit,
) {
    val playingPath by audioPlayer.currentlyPlayingFilePath.collectAsState()
    val isPlaying by audioPlayer.isPlaying.collectAsState()
    val currentPositionMs by audioPlayer.currentPositionMs.collectAsState()
    val durationMs by audioPlayer.durationMs.collectAsState()

    val isThisPlaying = playingPath == recording.filePath
    val fileExists = recording.filePath?.let { File(it).exists() } == true

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.AudioFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = recording.fileName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = formatTimestamp(recording.createdAt),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                StatusBadge(recording = recording)
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Duration: ${formatDuration(recording.durationMs)} • Size: ${formatFileSize(recording.fileSizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                )
                IconButton(onClick = onShowDetails) {
                    Icon(Icons.Filled.Info, contentDescription = "Metadata Details")
                }
            }

            // Inline Audio Player Controls (if file exists)
            if (fileExists && recording.filePath != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { audioPlayer.play(recording.filePath) }) {
                        Icon(
                            imageVector = if (isThisPlaying && isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isThisPlaying && isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }

                    if (isThisPlaying) {
                        Slider(
                            value = currentPositionMs.toFloat(),
                            onValueChange = { audioPlayer.seekTo(it.toLong()) },
                            valueRange = 0f..(if (durationMs > 0) durationMs.toFloat() else 1f),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${formatDuration(currentPositionMs)} / ${formatDuration(durationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    } else {
                        Text(
                            text = "Tap play to listen",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            } else if (recording.deletedAt != null) {
                Text(
                    text = "Audio file deleted on ${formatTimestamp(recording.deletedAt)} per retention schedule",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }

            // Error Message Banner if Failed
            if (recording.status == UploadStatus.FAILED && !recording.uploadErrorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Error: ${recording.uploadErrorMessage}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onRetryUpload) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Retry Upload",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(recording: RecordingEntity) {
    val (label, containerColor, textColor) = when {
        recording.filePath == null || recording.deletedAt != null ->
            Triple("Deleted", Color.Gray.copy(alpha = 0.2f), Color.DarkGray)
        recording.status == UploadStatus.UPLOADED ->
            Triple("Uploaded", Color(0xFFD1E7DD), Color(0xFF0F5132))
        recording.status == UploadStatus.UPLOADING ->
            Triple("Uploading…", Color(0xFFCFE2FF), Color(0xFF084298))
        recording.status == UploadStatus.PENDING_UPLOAD ->
            Triple("Pending", Color(0xFFFFF3CD), Color(0xFF664D03))
        recording.status == UploadStatus.FAILED ->
            Triple("Failed", Color(0xFFF8D7DA), Color(0xFF842029))
        else -> Triple(recording.status.name, Color.LightGray, Color.Black)
    }

    Box(
        modifier = Modifier
            .background(containerColor, shape = RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = textColor,
        )
    }
}

@Composable
private fun RecordingDetailsDialog(
    recording: RecordingEntity,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Recording Metadata") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailRow("File Name", recording.fileName)
                DetailRow("Status", recording.status.name)
                DetailRow("Created At", formatTimestamp(recording.createdAt))
                recording.uploadedAt?.let { DetailRow("Uploaded At", formatTimestamp(it)) }
                recording.deletedAt?.let { DetailRow("Deleted At", formatTimestamp(it)) }
                DetailRow("Duration", formatDuration(recording.durationMs))
                DetailRow("File Size", formatFileSize(recording.fileSizeBytes))
                DetailRow("Sample Rate", "${recording.sampleRate} Hz")
                DetailRow("Channels", if (recording.channels == 1) "Mono" else "Stereo")
                DetailRow("Encoding", recording.encoding)
                DetailRow("Audio Filters", recording.filtersApplied)
                recording.uploadErrorMessage?.let { DetailRow("Error Log", it) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
        Text(text = value, style = MaterialTheme.typography.bodySmall)
    }
}

private fun formatTimestamp(ms: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(ms))

private fun formatDuration(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

private fun formatFileSize(bytes: Long): String {
    return when {
        bytes >= 1024 * 1024 -> "%.2f MB".format(bytes.toDouble() / (1024 * 1024))
        bytes >= 1024 -> "%.1f KB".format(bytes.toDouble() / 1024)
        else -> "$bytes B"
    }
}
