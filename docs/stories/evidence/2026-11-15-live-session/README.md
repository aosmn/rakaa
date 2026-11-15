# Live watch session, 2026-11-15 ~15:12–15:28 (partial log)

`watch_rakaa_detection.log` is the debug `RakaaDetection` log (every 0.5 s window's posture and confidence, plus events, epoch timestamps) from a normal watch prayer session left running during the m7-12 recordings. The session ended at 11 rakaa · 23 sajda.

**Partial:** the watch's logcat buffer had already dropped everything before 15:18:23 (by then the session was at rakaa 7). What remains holds 8 `SajdaDetected` events and covers the second Dhuhr (`20261115_152044_591`) and the last Fajr (`20261115_152216_853`). Those two can be compared window by window against their TraceRecorder replays to investigate the live-vs-replay difference noted in m7-12's last addendum. Window timestamps are elapsed-realtime nanos on the same clock as those traces' accel samples.
