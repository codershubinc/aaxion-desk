---
description: AaxionDesk LAN priority routing, URL/token safety, playback telemetry, and Git/Gradle verification rules.
---

# Networking, Telemetry, Offline Cache & Verification Rules

---

## 1. LAN Discovery, Routing Priority & Server Verification

- **Interface Priority Ranking (`JmDnsServerDiscovery` & `LanServerResolver`):**
  - Rank routes by server mDNS `routes` TXT `priority` ascending (`0` Ethernet -> `1` Wi-Fi 6GHz -> `2` Wi-Fi 5GHz -> `3` Wi-Fi 2.4GHz), drop negative-priority Docker/VPN/loopback entries (`-1`, `-2`), verify reachability + auth + lowest latency, and allow automatic upgrade from slower Wi-Fi to faster wired Ethernet as well as failover to `tunnelUri`.
- **Server Identity Verification:** Store authenticated `device_id` and `username` so Network Manager compares session ID vs mDNS `device_id` and prompts re-authentication if legacy session info lacks verification fields.

---

## 2. Token Security & Offline Cache

- **Zero Persisted `?tkn=` or Host URLs:** **NEVER** persist `?tkn=` query tokens or hardcoded server base URLs in SQLite, backups, or `/sync` payloads. Store `rawPath` / `songKey` / `trackId` and reconstruct playable/artwork URLs dynamically via active server URI + `TokenManager`.

---

## 3. Playback Telemetry & Live WebSocket Sync (`MusicStatsDb`, `StatsSyncManager`, `LiveStatsWsClient`)

- **Preserve Identity Across Logout:** Clear auth tokens on normal logout while preserving `stats_device_id` and `MusicStatsDb` unless the user explicitly opts to wipe local history.
- **Elapsed Active Stopwatch (`MusicSessionTracker`):** Measure `listened_ms` via active `Playing` wall-clock stopwatch (never position subtraction across seeks, never paused intervals; clamped; fresh UUID `sessionId` per track start & Repeat-1 loop).
- **Lightweight Chunked Sync & WS:**
  - Chunk `/music/stats/sync` (`<= 75` events) and `/playback/sync` (`<= 50` items, tracking `prefsDirty` separately for audio/subtitle preference updates).
  - Never embed base64 artwork in sync JSON or WS `LIVE_TICK`; lazily upload `<= 512x512` JPEG art only on `missingArtworkSongIds` / `ARTWORK_NEEDED`.
  - Treat `404`/`501` sync responses gracefully as pre-upgrade servers without losing `dirty = 1` rows.
  - **Conflict Rule:** Never hijack an actively playing local device queue from remote `QUEUE_UPDATED` updates — show a `"Resume queue from <device>"` prompt instead.

---

## 4. Verification Audit & Git Commits

- **Mandatory Post-Edit Audit:**
  ```bash
  rg -n "Color\(0x|RoundedCornerShape\([0-9]|DropdownMenu\(" desktopApp/src/main/kotlin --glob '!**/ui/theme/**'
  ./gradlew :core:test :desktopApp:test --no-configuration-cache
  ```
  Report only directly observed test XML counts, command outputs, and build status.
- **Git Commits Only When Requested:** Never run `git commit` or `git push` unprompted. When requested, exclude `.idea/` IDE churn and split changes chronologically by `mtime` first and feature/scope second using Conventional Commits (`<type>(<scope>): <summary>`).
