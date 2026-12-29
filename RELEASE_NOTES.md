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
