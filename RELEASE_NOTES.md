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
