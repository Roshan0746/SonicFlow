## V74 (Clean) — Animated Refresh Pill, Airy Play/Pause & Zero-Jerk AutoMix Handoff
- **Zero-Jerk Equal-Power Handoff (`PlaybackService.kt`)**: Fixed the end-of-crossfade audible jerk by eliminating the abrupt `targetG → 1.0f` loudness jump (now glides smoothly over `450ms`), tightening drift re-alignment (`180ms → 90ms` with post-seek `STATE_READY` wait), adding `+40ms` latency lookahead, and upgrading the micro-crossfade to equal-power `sin/cos` over `240ms` (`16×15ms`).
- **Compile Fix (`HomeScreen.kt`)**: Added missing `import androidx.compose.animation.core.animateFloat` for the continuous Refresh pill spin.
- **Animated Suggestions Refresh (`HomeScreen.kt`)**: Replaced the static `"Quick pick"` pill on `"Suggestions for you"` with a compact M3 Expressive **`Refresh`** pill featuring a bouncy `360°` additive spring spin on tap, continuous spin & color transition while `suggestionsLoading`, haptic tick, and smooth `AnimatedContent` fade + scale swap on the `2×3` suggestions grid.
- **Airy Play/Pause Transport Fix (`NowPlayingSheet.kt`, `PixelExpressiveComponents.kt`)**: Resized Play/Pause (`61.dp → 54.dp`, icon `27.dp → 24.dp`, `playingCorner 24.dp → 20.dp`, `playingWidthBonus 6.dp → 4.dp`) and tightened breathing halo (`8.5.dp → 5.dp`, alpha `0.28f → 0.20f`) so it never touches the top or bottom lines of the transport dock pill.
- **Clean V73 Base**: Zero experimental whole-app visualizer overlays — keeps V73's crisp Dark/Light mode, Settings alignment, 2-Hour Session Radio Brain, and AutoMix intact.

## V73
- **2-Hour Non-Stop Session Radio Brain (`MainViewModel.kt`, `QueueManager.kt`)**:
  - 3-song rolling seed window (`55%` current, `30%` previous, `15%` 3rd-back) keeps vibe consistent without single-song jumps.
  - Always-filled **2-track lookahead buffer** keeps Autoplay queued ahead even through tunnels/signal drops.
  - `sessionPlayedIds` anti-repeat guard (zero repeats over 2–3 hr sessions), **artist cooldown**, and **live session mood steering** (`>=80%` listen boosts, early skip cools down for the current session only).
  - Seamless offline fallback over Downloads + Device music.
- **Settings Dark Mode Row Alignment (`PixelSettingsScreen.kt`)**: Matched `Dark Mode` toggle row to `SettingsNavItem` padding (`15.dp`), `38.dp` `DarkMode` icon badge, and right-aligned `Switch`.
- **Crisp Library Pills (`LibraryScreen.kt`)**: Zero fade/squeeze on `Spotify` & `+ New` buttons (`36.dp` height, solid container + `1.dp` border).

## V72
- **Zero-Jerk Audio Crossfade Handoff (`PlaybackService.kt`)**: Kept `xfPlayer` audible while `exoPlayer` seeks & prepares until `STATE_READY && isPlaying`, re-aligned drift > `180ms`, then performed a silky `120ms` micro-crossfade before stopping `xf` — eliminates the end-of-mix audio gap/jerk.
- **Refined Play/Pause Button (`NowPlayingSheet.kt`)**: Scaled down ~5% (`64.dp -> 61.dp`, icon `29.dp -> 27.dp`, width bonus `8.dp -> 6.dp`) with softer squircle corner (`20.dp -> 24.dp`).
- **Crisp Library Pills (`LibraryScreen.kt`)**: Standardized `Spotify` & `+ New` pills to `36.dp` height with solid `surfaceContainerHigh` + `1.dp` border and tighter spacing so there's zero fade or squeeze next to the DP avatar.

## V71
- **Trip-Proof Offline AutoMix Brain (`AutoMixClient.kt`, `DownloadWorker.kt`, `PlaybackService.kt`)**:
  - Scans tracks **at download time** while online `http/https` stream URLs are live — stores profiles permanently in BOTH **AWS EC2 `automix_cache.db`** AND **on-device `SharedPreferences` JSON cache**.
  - Added 0ms `buildLocalPlan()` lookup in `PlaybackService` Phase 1 so intro/outro silence trim, `-14 dB` loudness matching, and adaptive crossfade work **100% offline in airplane mode** across app restarts and reboots.

## V70
- **Live AWS EC2 AutoMix Brain Integration (`AutoMixClient.kt`, `PlaybackService.kt`)**: Connects to `/automix/analyze` & `/automix/pair` on port `8000` with short timeouts and full offline fallback. Trims dead intro/outro silence, applies `-14 dB` loudness matching (`gainOut`/`gainIn`), and picks adaptive fade durations (`dreamy_blend`, `smooth_mix`, `tight_handoff`).
- **Settings Hub Redesign (`PixelSettingsScreen.kt`, `MinimalPulseAppRoot.kt`)**: Moved `Log Out` into a dedicated subtle red card at the bottom (zero accidental taps), added an inline `Dark Mode` quick toggle under `PREFERENCES`, added `Replay App Tour` under `SYSTEM`, and added an inline version pill on `About Pixel Player`.

## V69
- **Zero-Jump End-of-Crossfade Fix (`NowPlayingSheet.kt`)**: Replaced `animateFloatAsState` with a one-way `Animatable(0f)` that snaps to `0f` instantaneously on `track.id` handoff (eliminates the 160ms reverse zoom/flash jump), added `nextArtUrl != track.artworkUrl` continuity guard, and added smooth `AnimatedContent` fade on `track.artist` so `"Mixing in • Up next"` dissolves cleanly into the new artist name.

## V68
- **Hotfix (`NowPlayingSheet.kt`)**: Hoisted `isCrossfading`, `isMixingTitle`, and `smoothXfState` into outer `NowPlayingSheet` Box scope so all artwork, ambient backdrop, top pill, and title/artist crossfade references compile cleanly.
- **Unified 120Hz Expanding Tab Floating Glass Dock (`MinimalPulseAppRoot.kt`)**: Upgraded the bottom dock (`Home`, `Library`, `Search`) to the `04 Expanding Tab` pattern — single frosted pill where the active tab smoothly expands to show icon + label (`animateContentSize` + `expandHorizontally`/`shrinkHorizontally` spring) while inactive tabs collapse to crisp icon-only circles.

## V67
- **120Hz Liquid Focus Morph Crossfade (`NowPlayingSheet.kt`)**: Completely restructured crossfade animation inside a single clipped `26.dp` floating square frame — zero overhang, zero per-frame `RenderEffect` blur churn, GPU-only `graphicsLayer` transforms (`smoothXfState`), static optical bloom veil, synced ambient backdrop, synced Title/Artist glide, and amber `"Mixing → <Title>"` glass pill.
- **Pixel-Exact Measured Spotlight Tour (`TourTargets.kt`, `AppTourOverlay.kt`, `HomeScreen.kt`, `MinimalPulseAppRoot.kt`)**: Replaced hardcoded screen fractions with real `boundsInRoot()` anchors (`account_avatar`, `made_for_you`, `search_bar`, `quick_picks`, `mini_player`, `bottom_dock`), smooth spring cutout morphing, and non-overlapping smart tooltip placement.

## Pixel Player V66
- **Square Rounded Art + Ambient Blurred Blend**: Now Playing displays a crisp `1:1` (`26dp` rounded) floating album art card over a full-bleed `62dp` blurred ambient backdrop — zero cropped movie poster text, razor-sharp status bar icons in Light & Dark mode, and smooth breathing play/pause animation.
- **100% Fixed Autoplay-Crossfade Engine**: Dedicated non-blocking `xfPlayer` media factory (eliminates `SimpleCache` lock contention), monitor starts on `onCreate()`, live `"Crossfading → <Song>"` status pill, dual-art morph & ambient backdrop color glide, and **automatic suggestion pre-queue ~20s early** when Queue is empty so crossfade fires even at `0 queued`.
- **First-Launch 7-Step Spotlight App Tour**: Interactive dimmed cutout walkthrough pointing to Account/DP, Made for you, Search, Suggestions Quick Picks, Floating Mini Player, Dock, and **Step 7 (`Check App Updates`)**.

## Pixel Player V65
- **Now Playing Status Bar Fix**: Theme-aware top protective fade scrim (`bgColor` `90% → 62% → 16% → 0%`) keeps status bar icons razor-sharp over busy movie posters in both Light and Dark modes.
- **Sharper Top Glass Pills**: Stronger frosted pill backdrop (`62%` black + `22dp` blur) behind collapse, `Saving offline…`, and Queue buttons so text never bleeds through.
- **Settings Hero Card Google DP**: Displays the real Google profile picture (`AccountSettingsAvatar`, `46dp`) inside Settings Hero Card too, matching Home, Search & Library.
- **JWT `id_token` Picture Fallback**: Extracts `"picture"` directly from Google's `id_token` payload if `profilePictureUri` is ever null on any Android ROM.

## Pixel Player V64 (Antigravity Audit Fix Pass)
- **Fixed V63 Compile Break (F-01)**: Switched `AccountSettingsAvatar` to Coil 3 (`coil3.*`) and `ui.components.bouncyPress`.
- **Fixed Crossfade & Sleep Timer Engine (F-02, F-03, F-07, F-23)**: Monitor stays alive across track transitions and scrub-backs, respects Sleep Timer `End`, gates fade on `STATE_READY` with error safety, and avoids volume fade race on pause.
- **Fixed `WavySeekbar` Stale Duration (F-04)**: Uses `rememberUpdatedState` inside `pointerInput(Unit)`.
- **Fixed Back Navigation Stack (F-05, F-10)**: Unified LIFO-safe `BackHandler` in Settings Hub (sub-pages return to Hub first) + added `BackHandler` to `AlbumDetailSheet` and `LibraryScreen` playlists.
- **Fixed Process Death & Quick Settings Tile (F-06, F-08)**: Rebuilds queue from live service in `syncFromPlayer()`, API 34+ safe `startActivityAndCollapse(PendingIntent)` for QS Tile.
- **Fixed Settings Blur, Drag Scrim, Sync & Polish (F-09, F-12, F-13, F-14, F-16, F-17, F-18, F-19, F-22)**: Dedicated `settingsHazeState`, per-page scroll reset + `108dp` bottom clearance, removed opaque black scrim behind `NowPlayingSheet`, deduped Home `Suggestions for you`, safe Google offline/404 sync guards, shuffle-aware Autoplay, automatic storage cap cleanup in `DownloadWorker`, `collectLatest` + preserved filter in Search, and `dp.toPx()` MiniPlayerBar drag thresholds.

## Pixel Player V63
- **Google Profile Picture Avatar**: Top-right Account / Settings circle on **Home, Search, and Library** now displays the user's real **Google profile photo** (cached via Coil for offline viewing) straight from `GoogleIdTokenCredential.profilePictureUri` — zero backend or OAuth scope changes.
- **Clean Fallback Chain**: Logged in + photo → **Google DP**, photo missing/offline → **first uppercase letter**, logged out → **Person icon**.

## Pixel Player V62
- **Unified Frosted Mini Player Everywhere**: One consistent Library-style floating frosted `MiniPlayerBar` now stays visible across **Home, Search, Library, and Settings** (smoothly glides to `14dp` above the gesture bar inside Settings, with extra scroll padding).
- **Home 2-Column Suggestions Grid**: Removed the duplicate inline player card from Home and replaced it with a compact **2×3 `Suggestions for you` quick-pick grid** (`46dp` artwork, active highlight, 1-tap play).
- **Persistent Top-Right Account / Settings Button**: Shared `AccountSettingsAvatar` now sits in the top-right corner of **Home, Search, and Library** — shows a clean **Person icon** when logged out (no hardcoded `"R"`), and the user's **first initial** after login.

## Pixel Player V61
- **YT Badge & 3-Dot Contrast Fix**: Dark frosted pill scrim (`66%` black + subtle `1dp` light border) on `YT` badges and matching border on 3-dot cover buttons so bright white album covers stay razor-sharp.
- **Settings Hub Horizontal Slide Nav**: Buttery `220ms` slide + fade transition (`AnimatedContent`) moving forward/back between Settings Hub and sub-pages.
- **Home Card Hairline Depth**: Subtle `1dp` outline borders on `Downloads` and `Queue` tonal shortcut cards for crisp separation.
- **M4 Dock Adaptive Contrast**: Slightly stronger frosted pill tint and idle tab contrast so `Library` and `Search` stay legible over bright covers in Light & Dark modes.
- **Clean `Your Replay` Empty State**: Centered M3 card with `GraphicEq` icon badge, `"Your Replay awaits"` message, and `"Back to Settings"` button when play history is empty.

## Pixel Player V60
- **Redesigned Settings Hub (M3 Expressive Drill-Down)**: Clean Hub with Google Sync Hero Card, compact Your Replay banner, Preferences (`Appearance`, `Playback & Crossfade`, `Downloads & Storage`), **App Updates directly on the Hub**, and System (`Server & Backup`, `About Pixel Player`).
- **New About Page**: App icon, live version badge, creator credit (`Roshan Sagvekar`), GitHub repo & bug-report links, 1-line Privacy note, and Open-Source Stack chips.
- **Removed Home Mood Chips**: Cleaner Home screen matching user preference.
- **All V59 upgrades retained**: Apple-Music-grade equal-power crossfade, 3-dot Sleep Timer (`Off`/`End`/`15m–60m`), exact resume timestamp, Your Replay stats, and Android Quick Settings Tile.
