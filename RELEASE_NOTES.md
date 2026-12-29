## Pixel Player V59 (Built on V57)
- **Apple-Music-Grade Equal-Power Crossfade & Gapless**: Dual-ExoPlayer engine pre-buffers the next track 10s early and mixes using `cos(t·π/2)` / `sin(t·π/2)` constant-loudness curves (zero -3dB dip in the middle), with seamless handoff back to `exoPlayer`.
- **Smart Sleep Timer moved to 3-Dot Menu**: Removed from Settings; now inside Now Playing / track 3-dot sheet with `Off`, `End` (stop after current track), `15m`, `30m`, `45m`, `60m` pills.
- **Resume Exact Timestamp**: Immediately persists `positionMs` on every pause/stop so reopening restores the exact second.
- **Your Replay Audio Stats Card**: Shows total plays, estimated minutes listened, top 5 most played songs, and top 3 artists in Settings.
- **Quick Mood / Vibe Chips on Home**: `Chill`, `Late Night`, `Workout`, `90s Hindi`, `Lo-Fi` pills below `Made for you`.
- **Android Quick Settings Tile**: 1-tap `Pixel Player` tile in the notification shade to toggle/resume playback instantly.
