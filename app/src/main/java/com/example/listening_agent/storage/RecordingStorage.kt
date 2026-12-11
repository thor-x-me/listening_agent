package com.example.listening_agent.storage

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Central definition of the on-disk layout for recorded audio chunks and their transcripts,
 * shared between the recording service and the deferred processing worker.
 *
 * - pending/  recorded, not yet transcribed
 * - outbox/   transcribed but not yet confirmed sent to Discord (so a network failure never
 *             forces re-running Whisper inference on retry)
 * - done/     fully processed; kept forever (recordings are never auto-deleted), with the
 *             .txt sidecar doubling as a local transcript archive independent of Discord
 */
object RecordingStorage {
    private const val ROOT_DIR_NAME = "recordings"

    fun pendingDir(context: Context): File = subDir(context, "pending")
    fun outboxDir(context: Context): File = subDir(context, "outbox")
    fun doneDir(context: Context): File = subDir(context, "done")

    /** Base filename (no extension) for a new chunk, unique to the second it was started. */
    fun newChunkBaseName(): String =
        "chunk_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}"

    private fun subDir(context: Context, name: String): File =
        File(rootDir(context), name).apply { mkdirs() }

    private fun rootDir(context: Context): File {
        // App-private external storage: no runtime storage permission needed (scoped to this
        // app), survives app updates, and doesn't count against the small internal-storage
        // quota some devices enforce. Falls back to internal storage if external is ever
        // unavailable (e.g. no SD card / storage not mounted).
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, ROOT_DIR_NAME)
    }
}
