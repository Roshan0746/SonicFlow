## V107
- OTA update alerts now run automatically from GitHub Releases in the background (no server needed)
- Removed dead backend pings to save battery and speed up app startup
- Optional announcements now read cleanly from GitHub ops.json

## V106
- Fixed OTA notification tap cancelling its own update check before opening the popup
- Splash screen now skips on update-notification taps, blocks accidental taps, and never replays on rotation
- Added safety guards for App Icon switching, ProGuard worker keep rule, and clearer Mini Player progress track

## V105
- Added App Icon Switcher in Appearance Settings (Dark, Light, Warm Terracotta, M3 You)
- M3 You icon adapts to phone wallpaper colors on Android 12+ and falls back to Light/Dark automatically
- Clean launcher aliases keep zero duplicate icons
- Upgraded splash screen to GPU graphicsLayer rendering for silky 120Hz smoothness

## V104
- New Seamless Icon Wave splash screen matching the real app icon
- Automatically adapts to System or manual Light/Dark theme with smooth 1.45s pacing

## V103
- Cleaner Mini Player look (reduced muddy blur, crisper surface & smoother fade behind dock)
- Added smooth animated Pixel Player opening splash screen (Light & Dark adaptive)

## V102
- Admin update pushes now show in Android Quick Panel (even when app is closed)
- Tapping an update notification opens the OTA updater box directly
- Check Update now shows a message when you're already on the latest version

## V101
- App now shows admin update popups and announcements directly
- Supports remote feature flags and maintenance notice

## V100
- Fixed mid-song stream stops with OkHttp + auto-retry & fresh URLs
- Tapping update notification now opens the OTA updater popup directly
- Fixed critical artwork fix bug that could wipe saved offline tracks
- Improved Play Next handoff, Light/Dark lyrics contrast, and security

## V99
- Fix artwork & album now replaces old cover art too
- Suggestions and saved offline list update instantly
- Toast now shows exactly what changed

## V98
- Lyrics screen now matches Light and Dark mode automatically

## V97
- Switched backend to permanent HTTPS domain (auto-migrates old URL)
- Fixed Play Next to work even when Shuffle is ON (auto-next & AutoMix)
- Added lightweight background sync ping for live active status

## V96
- Restored Now Playing's 4 separate frosted glass pills (Mix · Queue · Lyrics · Vol%) with luminous vertical glass rim highlights, bouncy spring press (0.91x), animated active Volume% glow border, and spring icon pop

## V95
- Merged Now Playing's 4 dock pills (Mix · Queue · Lyrics · Vol%) into 1 shared frosted glass bar (eliminates 3 live GPU blur passes for smoother 120Hz & better battery)
- Added Offline Listening Stats card (Total plays, Top 5 artists, Top 5 songs — 100% local) in Library Playlists tab
- Added Auto Smart Mixes (Most Played, Recently Added, Forgotten Gems) computed locally with zero DB migrations
- Added 1-tap "Fix artwork & album" action in Track Options when metadata or cover art is missing

## V94
- Restored classic split floating glass navigation dock: Home + Library grouped in one pill with a detached circular Search button

## V93
- Permanently clears failed download statuses in Room DB when tapping "Clear" (never reappears after refresh or restart)
- Compacted Library search bar to a sleek 42dp pill matching the rest of Pixel Player's M3 Expressive UI
- Added status bar inset padding to Queue sheet so Queue / Repeat / Clear sit cleanly below the top system icons

## V92
- Fixed real dual-stack vs IPv4 hedged racing: per-thread OkHttpClient in NewPipeExtractor + IPv6 fallback preserved for NAT64/DNS64
- Hardened HedgedStreamResolver: network-keyed URL cache, atomic circuit breakers, strict total deadline budget, forceRefresh bypass, and 2-strike IPv4 learning/recovery
- Fixed Soft Volume blast bug in Play/Pause fade and Sleep Timer (now respects 10–100% slider & active track loudness gain)
- Fixed openAlbum() race/loop guard, Lyrics 120Hz cached DstIn fade mask, and targeted HTTP error cache invalidation
- Cleared pending Play Next state cleanly when starting new queue/track or clearing queue

## V91
- Industry-grade Stream Network Layer: adaptive per-network IPv4 preference (24h TTL), single-flight dedup, expiry-guarded URL cache, rolling circuit breaker, and 650ms hedged dual-stack/IPv4 parallel race
- Fixed Play Next queue reliability (live player index, dedup-move, and Shuffle-safe immediate next)
- Fixed Track Options sheet Light/Dark adaptive OLED theme and single-sheet in-place "Go to artist" picker
- Fixed Go to album online auto-lookup for YouTube Music / Radio tracks without album tags
- Seamless Apple Music-style synced lyrics fade mask using BlendMode.DstIn offscreen compositing
- Fixed full Activity restart to Home when toggling phone Light/Dark mode (added uiMode configChanges)
- Fixed V90 NowPlayingSheet hazeChild Compose context compile error

## V90
- Apple Music-style Synced Lyrics overlay with blurred album art backdrop, glowing active line, and distance blur depth
- Symmetrical 4-pill frosted glass dock in Now Playing (Mix · Queue · Lyrics · Vol%)

## V89
- AutoMix BPM Match with pitch-safe tempo glide (half/double-time aware ±12% clamp)
- Fine Soft Volume control (10–100% in 2% steps with perceptual x^1.75 curve)
- Upgraded local search with Hinglish phonetic normalization, trigram Dice similarity, and BM25 field boosting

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
