package com.example.listening_agent.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.listening_agent.settings.AppSettings
import com.example.listening_agent.upload.AudioUploadClient
import com.example.listening_agent.upload.RetentionWorker
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val settings = remember { AppSettings(context) }
    val scope = rememberCoroutineScope()
    val uploadClient = remember { AudioUploadClient() }

    var endpointUrl by remember { mutableStateOf(settings.endpointUrl.orEmpty()) }
    var apiKey by remember { mutableStateOf(settings.apiKey.orEmpty()) }
    var apiKeyHeader by remember { mutableStateOf(settings.apiKeyHeader) }

    var chunkDurationSec by remember { mutableFloatStateOf(settings.chunkDurationSeconds.toFloat()) }
    var overlapWindowSec by remember { mutableFloatStateOf(settings.overlapWindowSeconds.toFloat()) }

    var sampleRate by remember { mutableIntStateOf(settings.sampleRate) }
    var enableNoiseSuppressor by remember { mutableStateOf(settings.enableNoiseSuppressor) }
    var enableAGC by remember { mutableStateOf(settings.enableAutomaticGainControl) }

    var retentionHours by remember { mutableIntStateOf(settings.retentionPolicyHours) }
    var autoStart by remember { mutableStateOf(settings.autoStartRecordingOnBoot) }

    var testStatus by remember { mutableStateOf<String?>(null) }
    var testingEndpoint by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Upload Endpoint Settings
            Text("Upload Server Endpoint", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            OutlinedTextField(
                value = endpointUrl,
                onValueChange = {
                    endpointUrl = it
                    settings.endpointUrl = it
                    testStatus = null
                },
                label = { Text("Endpoint URL (e.g. https://api.my-server.com/upload)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = apiKey,
                onValueChange = {
                    apiKey = it
                    settings.apiKey = it
                    testStatus = null
                },
                label = { Text("API Key / Bearer Token") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = apiKeyHeader,
                onValueChange = {
                    apiKeyHeader = it
                    settings.apiKeyHeader = it
                },
                label = { Text("API Key Header Name (Default: X-API-Key)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = {
                        testingEndpoint = true
                        testStatus = null
                        scope.launch {
                            try {
                                uploadClient.testEndpointConnection(endpointUrl, apiKey, apiKeyHeader)
                                testStatus = "Success (Endpoint reachable)"
                            } catch (e: Exception) {
                                testStatus = "Failed: ${e.message}"
                            } finally {
                                testingEndpoint = false
                            }
                        }
                    },
                    enabled = endpointUrl.isNotBlank() && !testingEndpoint,
                ) {
                    Text(if (testingEndpoint) "Testing Endpoint…" else "Test Endpoint")
                }
                testStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }

            HorizontalDivider()

            // Recording Chunk & Overlap Settings
            Text("Recording Chunk & Overlap Window", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            Text("Chunk Duration: ${chunkDurationSec.toInt() / 60} min (${chunkDurationSec.toInt()} sec)")
            Slider(
                value = chunkDurationSec,
                onValueChange = { chunkDurationSec = it },
                onValueChangeFinished = { settings.chunkDurationSeconds = chunkDurationSec.toInt() },
                valueRange = 60f..1800f, // 1 min to 30 min
                steps = 28,
            )

            Text("Overlap Window: ${overlapWindowSec.toInt()} seconds")
            Slider(
                value = overlapWindowSec,
                onValueChange = { overlapWindowSec = it },
                onValueChangeFinished = { settings.overlapWindowSeconds = overlapWindowSec.toInt() },
                valueRange = 0f..120f, // 0s to 120s
                steps = 24,
            )

            HorizontalDivider()

            // Audio Quality & Noise Filters
            Text("Audio Quality & Noise Filters", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Sample Rate")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = sampleRate == 16000,
                        onClick = {
                            sampleRate = 16000
                            settings.sampleRate = 16000
                        },
                        label = { Text("16 kHz") },
                    )
                    FilterChip(
                        selected = sampleRate == 44100,
                        onClick = {
                            sampleRate = 44100
                            settings.sampleRate = 44100
                        },
                        label = { Text("44.1 kHz") },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Hardware Noise Suppressor")
                    Text("Reduces background noise during recording", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = enableNoiseSuppressor,
                    onCheckedChange = {
                        enableNoiseSuppressor = it
                        settings.enableNoiseSuppressor = it
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Automatic Gain Control (AGC)")
                    Text("Normalizes voice audio volume dynamically", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = enableAGC,
                    onCheckedChange = {
                        enableAGC = it
                        settings.enableAutomaticGainControl = it
                    },
                )
            }

            HorizontalDivider()

            // Retention & Auto Deletion Schedule
            Text("Post-Upload Retention Schedule", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Select when physical audio files are deleted after successful upload (Metadata history is kept):", style = MaterialTheme.typography.bodySmall)

            val retentionOptions = listOf(
                24 to "24 Hours (Default)",
                168 to "7 Days",
                720 to "30 Days (Month)",
                -1 to "Never Delete",
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                retentionOptions.forEach { (hours, label) ->
                    FilterChip(
                        selected = retentionHours == hours,
                        onClick = {
                            retentionHours = hours
                            settings.retentionPolicyHours = hours
                            RetentionWorker.schedule(context)
                        },
                        label = { Text(label) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            HorizontalDivider()

            // System Options
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Auto-start recording on device boot")
                Switch(
                    checked = autoStart,
                    onCheckedChange = {
                        autoStart = it
                        settings.autoStartRecordingOnBoot = it
                    },
                )
            }
        }
    }
}
