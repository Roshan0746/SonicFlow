# Copy-Paste Master Prompt for Gemini

Paste the block below into Gemini to generate or extend any part of this app cleanly:

```text
Act as a Principal Android Engineer. Build a minimal, ultra-smooth, zero-bloat Online + Offline Music Player in Kotlin + Jetpack Compose.

STRICT RULES:
- NO lyrics screen, NO podcasts, NO social feed, NO ads, NO heavy blur/glass effects that drop frames.
- Focus 100% on 3 core features:
  1. Hybrid Fuzzy Search (prefix + substring + token-order-independent + typo-tolerant Damerau-Levenshtein across local, downloaded, and online tracks, debounced 140ms on Dispatchers.Default).
  2. Live Queue Management (playNow, playNext, addToQueue, drag-to-reorder, swipe/tap remove, clear queue keeping current track, synced 1:1 with Media3 ExoPlayer).
  3. Reliable Offline Download (WorkManager CoroutineWorker + OkHttp streaming into app-private filesDir/downloads/, foreground progress notification, pause/cancel/delete, offline-first playback via Track.playableUri).

TECH STACK (LATEST STABLE):
- Kotlin 2.1 + Coroutines + StateFlow
- Jetpack Compose + Material 3 (OLED dark palette #0A0A0C bg, #141418 surface, #6EE7B7 mint accent)
- AndroidX Media3 (ExoPlayer + MediaSessionService + MediaController)
- Hilt DI (KSP)
- Room DB (tracks + recent_searches) + MediaStore LocalAudioScanner
- Retrofit + OkHttp + Kotlinx Serialization (pluggable REST API)
- Coil 3 for artwork

ARCHITECTURE:
com.minimalpulse.music/
├── core/ (permission/AudioPermissionManager, search/FuzzySearchEngine)
├── domain/ (model/Track, QueueItem, DownloadStatus, PlayerUiState)
├── data/ (local/Room + LocalAudioScanner, remote/Retrofit + DTO, download/DownloadWorker + OfflineDownloadManager, repository/MusicRepository)
├── playback/ (PlaybackService, QueueManager)
├── di/ (AppModule)
└── ui/ (theme, components, navigation/MinimalPulseAppRoot, screens/home, search, library)

UI, ANIMATIONS & UX:
- Edge-to-edge dark system bars (`enableEdgeToEdge`).
- Floating MiniPlayer with hairline progress bar and spring slide-in/out.
- Expandable full-screen NowPlayingSheet with spring album art scale (1.0 playing / 0.88 paused), swipe-down to collapse, and zero clutter.
- Subtle haptic feedback on Add to Queue and Download actions.
- Proper `animateItem()` transitions inside QueueBottomSheet.

PERMISSIONS & BACK GESTURE:
- Handle API 33+ (`READ_MEDIA_AUDIO`, `POST_NOTIFICATIONS`) and API <= 32 (`READ_EXTERNAL_STORAGE`) with an "Open App Settings" fallback.
- Enable `android:enableOnBackInvokedCallback="true"`.
- Proper nested `BackHandler` order: Queue Sheet -> Full Player -> Clear Search Query -> Return to Home Tab -> Exit.

Deliver complete, compiling Kotlin files with clean separation of concerns and zero TODO placeholders for core logic.
```
