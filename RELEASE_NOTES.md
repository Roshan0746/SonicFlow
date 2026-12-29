## V90
- Instant zero-restart Light/Dark theme switching (added uiMode to configChanges)
- Apple Music-style synced Lyrics sheet with blurred album-art backdrop, glowing 28sp active line, blur depth & seamless DstIn fade
- Symmetrical 4-pill frosted glass dock in Now Playing (Mix · Queue · Lyrics · Vol%) with uniform 36dp height
- Adaptive OLED black (#000000) dark + Material 3 expressive light theme in Track Options sheet

## V89
- AutoMix BPM Match: pitch-safe tempo glide via PlaybackParameters (paired with AWS EC2 ffmpeg+numpy BPM analyzer)
- In-app Fine Soft Volume control (10%–100% in 2% micro-steps, perceptual x^1.75 curve) for quiet Bluetooth earbuds
- Elasticsearch-grade local search upgrade: Hinglish phonetic normalization, trigram Dice matching & BM25 field weighting

## V88
- True Ping-Pong Dual-Player AutoMix swap (zero seek, zero AudioTrack reset, zero Bluetooth hiccup)

## V87
- AutoMix zero-hiccup overhaul: pre-seeks next player before crossfade starts, single clean seek, 90ms AudioTrack prime & echo-free 60ms swap (eliminates double-seek jerk & stutter)
- Live Synced Lyrics via free LRCLIB API with scrolling highlight, tap-to-seek, and offline caching (new Lyrics pill in Now Playing)
- Favorites [M-01] lossless fix: stores compact track metadata snapshots so liked online YT/Suggestions songs never vanish from Favorites
- Restored compact Repeat toggle (Off / All / 1) right inside the Queue sheet header
- Added Pixel-Player-to-Pixel-Player offline playlist share codes (PPPL1: GZIP+Base64) with automatic incoming share-intent import

## V86
- Library polish: moved + button below a more compact Search playlists bar as a clean "Add new playlist" card (Create, Spotify & YouTube Music import)
- 2×2 Widget buttons tuned: dimmer translucent glass in Dark mode (no harsh white pill), airy frosted light glass in Light mode
- Real artist portrait photos in Favorite Artists & Artist page via cached free Deezer artist lookup (auto-upgrades followed artists)

## V85
- Fixed CRITICAL widget crash on 640×640 album covers (recycled bitmap guard + safe coroutine catch)
- Added 5s/6s artwork download timeouts & 2-pass memory-safe bitmap downsampling
- Hardened R8 proguard rules for Favorites/Playlists serializers & MusicApiService search
- Fixed live Dark/Light widget theme sync via Application.onConfigurationChanged (removed dead API 26+ manifest broadcast)
- Search safety: length cap in FuzzySearchEngine, clean cancellation propagation, and playing filtered results on tap
- Cleaned unused Repeat imports/callback on Now Playing Like (♥) button and switched widget background to centerCrop

## V84
- Refined 2×2 widget: 80% multi-pass blurred frosted glass, darker Dark mode / brighter Light mode inverse contrast, glowing luminous waveform, compact aligned 30dp/46×30dp/30dp buttons with subtle drop shadow & rim depth
- Added automatic phone Dark/Light theme sync on the 2×2 widget
- Replaced Repeat button in Now Playing dock with animated Like (♥) button synced with Favorites
- Hardened song search against uncaught exceptions, Room cache hiccups & duplicate LazyColumn keys

## V83
- New single flagship 2×2 iOS-Blur Banner Fade widget with Day/Night Light & Dark themes and live glowing waveform (removed 4×2 & 4×1 widgets)
- Added Favorites (♥) with instant Home access, sort/filter chips (Recent, Title A–Z, Artist, Offline Only), and Auto-save Favorites offline toggle
- Added Favorite Artists row on Home and full Artist page with Follow, Play Top, Radio & Save All Offline
- Overhauled Song Action Sheet with grouped layout, instant ♥ toggle, 4 quick-action tiles, and Go to Artist / Go to Album

## V82
- Redesigned all 3 home-screen widgets (4x2 Card, 4x1 Pill, full-art 2x2 Square) in minimal Material 3 Expressive style
- Removed cluttered blur backdrops, fake waveforms, and STREAM badges
- Added persistent widget state & instant Play/Pause live sync
- Cold-start safe widget buttons and lower battery usage (5s throttled progress)

## V81
- Cleaner Library header with a single + menu for New Playlist, Spotify & YouTube Music import
- Fixed singular "1 song" label in playlist cards
- Faster release builds while keeping full security hardening

## V80
- Fixed abrupt sound cut & volume pop at the end of AutoMix crossfade
- Removed post-fade loudness jump for smoother song-to-song transitions
- Locked active crossfade plan against late server updates
- Added read-only stream cache sharing for smoother pre-buffering

## V79
- Hardened app security against tampering & reverse engineering
- OTA updates now verify official APK signature before install
- Disabled ADB app backup and enforced HTTPS globally
- Stripped internal debug logs from release builds

## V78
- OTA updates now deliver via PixelPlayer-Releases
- Improved app privacy & closed-source release pipeline

## V77
- Import public YouTube Music playlists directly (YT button next to Spotify)
- Fast exact track matching with artwork & offline auto-download
- Share YouTube Music playlist links directly to Pixel Player
- Supports background Minimize and double-confirm Stop & Delete
