## Pixel Player V52

### Account Backup Stats, Edge-Bleed Fix & Widget Polish
- **Live Cloud Backup Bar**: Replaced redundant sync text in Settings with live counts (`X playlists • Y offline • Z history`) plus green/amber sync dot.
- **Suggestions & Queue Edge Fix**: Added solid black backing behind the scaled Now Playing sheet so the Home screen never peeks on the left/right edges.
- **Widget Offline & Duration Fix**: Fixed `OFFLINE` badge / checkmark detection using `SavedOfflineStore` + local file check, and prevented `0:00 / 0:00` duration flash while switching tracks.
