# domain/listen — Listen Together (Stage 4)

Reserved for synced shared listening (ARCHITECTURE.md §8).

Planned contents:
- `ListenTogetherSession.kt` — session model (code, members, shared queue,
  playback state, host clock).
- `ListenTransport.kt` — relay transport interface (Cloudflare Workers
  WebSocket relay; local-Wi-Fi NSD as a later alternative behind the same
  interface).

Design: the host broadcasts state frames; guests apply them with latency
compensation. No audio flows through the relay — every device streams its
own copy from YouTube Music. Nothing here yet — Slice 2.1 only reserves
the package shape.
