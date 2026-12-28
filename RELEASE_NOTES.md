## Pixel Player V48

### Compact 2×2 Widget & Expressive Effects
- **Native 2×2 Fit**: Tightened `widget_poster_2x2.xml` spacing, orb, title, and button sizes so the 2×2 widget fits cleanly without stretching to 3×2.
- **Instant Play/Pause Flip**: Tapping Play/Pause on any widget now updates the icon and shape immediately from `PlaybackService` (fixes stuck Play icon).
- **Squircle ↔ Pill Shape Morph**: Widget Play/Pause button swaps between squircle (`11dp`) while playing and full pill (`999dp`) while paused with dynamic album-art tinting.
- **Material `<ripple>` Touch Feedback**: Added tactile ripple drawables to all widget buttons (`Prev`, `Play/Pause`, `Next`, `Save`, `Shuffle`, `Queue`).
- **Live Mini Equalizer & Glow**: Added animated 3-bar `ViewFlipper` EQ badge on 2×2 & 4×2 widgets (active while playing) plus subtle accent glow on the 4×1 progress ring and 4×2 waveform playhead.

### Server Auto-Connect
- **Auto-Ping on Open**: Settings now automatically checks backend health when opened and keeps server status live without tapping `Save & Ping` manually.
