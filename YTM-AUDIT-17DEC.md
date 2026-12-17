# YT Music vs Verieon (YTM skin) audit — 17 Dec 2026

Present: mood chips, Song mixes + Play all, shelves (Made for you /
Fresh / hot), charts, search, library, mini-player, player
(like/dislike, lyrics, share pills, Song/Video/Flow tabs, queue
full-up with chips, drag-reorder, swipe-delete), download,
add to playlist/queue, play next, ringtone, EQ, flirty notifs,
in-app update.

Missing -> added in v1.4.5:
- Related recommendations in Popular/Discover/Deep cuts/Romance
  chips (real YTM radio page for playing song; tap plays list).
- Start radio + Share in song overflow menu.
- Sleep timer reachable in YTM player top bar.
- Player grey top / Home green wash fixed (ytmAmbientArgb +
  hue-bucket extraction + red fallback).

Still missing / honest limits:
- Cast: toast only (no Cast SDK; DLNA exists elsewhere).
- Comments: no comments backend; pill opens Lyrics.
- Podcasts playback depth, YTM Premium features (background
  already free here), synced lyrics exist via lyrics sheet.
- Go to artist/album from player title (no artist page route
  wired from player yet).
