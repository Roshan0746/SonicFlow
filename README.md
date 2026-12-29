# MinimalPulse — Online + Offline Minimal Music Player (Android)

Zero-bloat, high-performance Android music player built with **Kotlin + Jetpack Compose + Media3**.
No lyrics, no social feed, no heavy overlays.

## Core Focus
1. **Fuzzy Search** (`core/search/FuzzySearchEngine.kt`) — Exact + Prefix + Substring + Token-order-independent + Typo-tolerant Damerau-Levenshtein scoring.
2. **Smart Queue** (`playback/QueueManager.kt`) — `playTrack`, `playNext`, `addToQueue`, `moveQueueItem`, `removeFromQueue`, `clearQueue`, shuffle & repeat synced directly to Media3 ExoPlayer.
3. **Offline Download** (`data/download/DownloadWorker.kt` + `OfflineDownloadManager.kt`) — WorkManager + OkHttp background download into app-private storage (`filesDir/downloads/`) with foreground progress notification and automatic offline-first playback.

## Tech Stack
- **Language:** Kotlin 2.1.0 + Coroutines + Flow
- **UI:** Jetpack Compose + Material 3 (OLED dark minimal theme, spring animations, haptics)
- **Audio Engine:** AndroidX Media3 (`ExoPlayer` + `MediaSessionService` + `MediaController`)
- **DI:** Hilt (KSP)
- **Local DB:** Room (`tracks`, `recent_searches`) + MediaStore scanner
- **Downloads:** WorkManager (`CoroutineWorker` + Foreground `DATA_SYNC`)
- **Networking:** Retrofit + OkHttp + Kotlinx Serialization (pluggable backend API)
- **Images:** Coil 3 (memory + disk cache)

## Permissions Matrix
| Permission | API Level | Why |
|---|---|---|
| `INTERNET` / `ACCESS_NETWORK_STATE` | All | Online streaming & offline downloads |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | All / 34+ | Background playback |
| `FOREGROUND_SERVICE_DATA_SYNC` | 34+ | Offline download worker |
| `POST_NOTIFICATIONS` | 33+ | Playback & download progress notifications |
| `READ_MEDIA_AUDIO` | 33+ | Scan device local songs |
| `READ_EXTERNAL_STORAGE` | ≤ 32 | Scan device local songs (legacy) |

## Back Gesture Hierarchy
1. If **Queue Bottom Sheet** is open → close sheet.
2. If **Full Now Playing** sheet is open → collapse smoothly to MiniPlayer (`BackHandler`).
3. If **Search** has an active query → clear query (`BackHandler`).
4. If on **Search** or **Offline** tab → navigate back to **Listen (Home)** tab (`BackHandler`).
5. Otherwise → exit app cleanly (`android:enableOnBackInvokedCallback="true"`).

## Plug In Your Online API
Open `app/build.gradle.kts` and replace:
```kotlin
buildConfigField("String", "API_BASE_URL", "\"https://api.example.com/\"")
```
And map your JSON fields inside `data/remote/dto/RemoteTrackDto.kt` and endpoints inside `data/remote/MusicApiService.kt` (works great with self-hosted **Navidrome / Subsonic**, **Jamendo**, or any custom REST catalog).
