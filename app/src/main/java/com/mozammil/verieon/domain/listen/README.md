# domain/listen — Listen Together (Stage 4)

Synced shared listening (ARCHITECTURE.md §8), built 30 Nov 2026
against the live Verieon backend (API.md §2).

- `ListenSync.kt` — pure sync math: target position from the
  canonical state + clock offset, drift, resync tolerance.
  Unit-tested on the JVM, no Android, no player.
- `ListenTogetherSession.kt` — the session: WebSocket, canonical
  state, clock-offset estimation, host forwarding (1 s debounce,
  "am syncing" guard), guest apply (seek only outside the 2.5 s
  tolerance), ping (15 s) + position reports (5 s), auto-reconnect
  with backoff and a generation guard so a stale socket can never
  drive the room. Only calls PlayerManager's public API.
- `../data/backend/ListenSocket.kt` — the OkHttp WebSocket wrapper
  + typed frame parser. `../data/backend/VerieonBackend.kt` owns
  the room REST calls (create/join/get) and the shared-playlist,
  charts, events and admin calls.
- `../ui/listen/` — lobby (create / join / rejoin + global charts)
  and the room (members, shared queue, chat, reactions).

No audio flows through the relay — every phone streams its own
copy from YouTube Music. Host-only control is the server's rule
(non-hosts get `error/forbidden`); a guest's stray local change
is pulled back by the next sync/resync. Rooms expire after 6 h
with nobody connected; rejoin tokens live on the device only.
