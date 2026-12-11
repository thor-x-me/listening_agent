# Listening Agent — Architecture & Implementation Plan

## Product Specification & Goals

**Listening Agent** is an Android app designed for continuous background audio recording, automated endpoint uploading with API Key authentication, strict retention management, audio filtering/quality controls, and a comprehensive Jetpack Compose management UI.

---

## Technical Specifications

### 1. Recording Engine (`recording/`)
- **Configurable Chunk Duration & Overlap**:
  - Default chunk size: **5 minutes**.
  - Default overlap window: **30 seconds**.
  - Overlap mechanism: At $T = (\text{ChunkDuration} - \text{OverlapWindow})$, a new recording file is initialized and receives incoming PCM samples simultaneously with the active chunk until the current chunk reaches full duration.
- **Audio Quality & Filters**:
  - Configurable Sample Rate (16 kHz, 44.1 kHz) & Encoding (WAV PCM 16-bit, AAC/m4a).
  - Hardware/Platform Audio Effects: `NoiseSuppressor` and `AutomaticGainControl` (AGC) attached to the `AudioRecord` audio session ID.
- **Foreground Service**: Continuous audio recording using Android Foreground Service (`RecordingService`).

### 2. Database & Retention Engine (`database/` & `storage/`)
- **Room Database (`RecordingDatabase`)**:
  - Entity `RecordingEntity`:
    - `id`: Long (Auto-increment PK)
    - `fileName`: String
    - `filePath`: String? (null when physical file is deleted)
    - `createdAt`: Long (timestamp ms)
    - `durationMs`: Long
    - `fileSizeBytes`: Long
    - `status`: String (`RECORDING`, `PENDING_UPLOAD`, `UPLOADING`, `UPLOADED`, `FAILED`)
    - `uploadedAt`: Long?
    - `deletedAt`: Long?
    - `uploadErrorMessage`: String?
    - `sampleRate`: Int
    - `channels`: Int
    - `filtersApplied`: String
- **Post-Upload Deletion / Retention Manager (`RetentionManager`)**:
  - Configurable auto-deletion schedule after successful upload: **24 hours** (default), **7 days**, **30 days** (month), or **Never**.
  - Deletes physical file on disk when expired while retaining full DB history metadata.

### 3. Upload Engine & Network Retry Policy (`upload/`)
- **Endpoint & API Key**:
  - Uploads audio files (up to 100 MB max) to user-configured Endpoint URL.
  - Passes API Key in HTTP headers (e.g., `X-API-Key` or `Authorization`).
- **Queue & Retry Policy**:
  - Uploads recordings sequentially (one by one).
  - Failed uploads trigger automatic retry every 2 minutes or on manual "Retry Now" tap.
  - Pause / Resume upload engine controls.
  - Scheduled Upload Window (e.g., specific daily time windows or charging/network constraints).

### 4. Jetpack Compose User Interface (`ui/`)
- **Screen 1: Main Control & History**:
  - Service Start / Stop controls and live recording status.
  - Full Recording History list with status badges (`Uploaded`, `Pending`, `Uploading`, `Failed`, `Deleted`).
  - History Details Dialog: File size, duration, quality metadata, creation/upload/deletion timestamps, error message if failed.
  - Audio Player: In-app playback for recordings that haven't been deleted.
- **Screen 2: Live Upload Monitor & Analytics**:
  - Active upload progress indicator.
  - Pause / Resume / Upload Now buttons.
  - Failure notification card with detailed server error messages.
  - Upload Statistics over $N$ days (selectable window: 1 day, 7 days, 30 days).
- **Screen 3: Settings**:
  - Server Configuration (Endpoint URL, API Key, Header Name, Test Connection button).
  - Recording Configuration (Chunk size, Overlap window duration, Sample rate, Format).
  - Noise Filters (Noise Suppressor toggle, Automatic Gain Control toggle).
  - Upload Schedule & Constraints (Pause/Resume, Upload window hours).
  - Retention Schedule (24 hours, 7 days, 30 days, Never).

---

## Phase Breakdown & Implementation Roadmap

### Phase 1: Database & Core Models
- [ ] Add Room dependencies to `build.gradle.kts`.
- [ ] Create `RecordingEntity`, `RecordingDao`, and `AppDatabase`.
- [ ] Implement `AppSettings` for all user configuration options (Endpoint, API Key, Retention, Chunk size, Overlap, Filters, Upload Schedule).

### Phase 2: Recording Engine with Overlapping Windows & Audio Filters
- [ ] Refactor `RecordingService` to support overlapping chunk windows.
- [ ] Attach `NoiseSuppressor` and `AutomaticGainControl` audio effects to `AudioRecord`.
- [ ] Support recording metadata persistence into Room DB upon chunk completion.

### Phase 3: Upload Engine, Retention & Audio Player
- [ ] Build `UploaderClient` with OkHttp (supporting custom Endpoint, API Key header, chunked/multipart file upload up to 100MB).
- [ ] Build `UploadManager` / `UploadWorker` (sequential upload queue, 2-minute retry loop, pause/resume, scheduled window).
- [ ] Build `RetentionManager` worker/job (sweep uploaded files and delete physical files based on retention policy while updating DB).
- [ ] Implement `AudioPlayerManager` (Android MediaPlayer / ExoPlayer wrapper for in-app history audio playback).

### Phase 4: Jetpack Compose UI Refactoring
- [ ] Build Navigation framework (Bottom Bar / Tabs: Home, History, Upload Monitor, Settings).
- [ ] Implement **Home & Control View**.
- [ ] Implement **History Screen** with metadata inspector, playback sheet, and filtering.
- [ ] Implement **Live Upload Monitor & Statistics View** ($N$-day metrics, active progress, failure error logs).
- [ ] Implement **Settings Screen** (Endpoint, API Key, Overlap, Audio Filters, Retention Schedule).

---

## Action Plan
We will execute Phase 1 through Phase 4 systematically.
