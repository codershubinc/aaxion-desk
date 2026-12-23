---
description: AaxionDesk :core vs :desktopApp boundaries, global in-memory StateFlows, responsive overlays, and immersive UX rules.
---

# Architecture, Global State & Responsive UX Rules

---

## 1. `:core` vs `:desktopApp` Boundaries & Global State

- **Strict `:core` vs `:desktopApp` Separation:**
  - Keep `:core` free of Compose UI dependencies; keep `aaxion-desk` and `AaxionMob` DTOs, endpoints, URL builders, and SQLite schemas 1:1 aligned.
  - Keep `JmDnsServerDiscovery.kt`, `LanServerResolver.kt`, `NetworkManager`, `ServerPingHelper`, `Fetcher`, `ApiEndpoints`, and `AaxionUrlBuilder` inside `core/network/`.
  - Keep `DesktopAppPaths`, `TokenManager`, `PreferencesStore`, `MusicStatsDb`, `VideoMetadataCacheDb`, `OmdbMetadataCacheDb`, `PosterCacheManager`, and `StatsBackupManager` inside `core/data/`.
  - Keep music/playback repositories (`MusicLibraryRepository`, `MusicSubtitlesRepository`, `MusicSessionTracker`, `RecentPlaybackManager`) and `StatsSyncManager` / `LiveStatsWsClient` exposed via shared **in-memory `StateFlow`s** instead of polling SQLite from UI composables.
- **In-Memory Runtime State vs DB Persistence:**
  - Hold transient network connectivity, discovery candidates, active queue/player state, and UI state in memory; persist durable configuration and play history (`tunnelUri`, `stats_device_id`, `MusicStatsDb`) cleanly and hydrate into memory on startup.
- **Modular Large Files:** Keep feature screens split into focused sub-composables (`HomeScreen`, `Drive`, `Music`, `Settings`, `NetworkManager`).

---

## 2. Responsive Layout & Motion Rules

- **Wide Desktop vs Compact Window Adaptation:**
  - Wide stages in `MusicImmersiveOverlay` (and any remote player viewer) display `ImmersiveQueueDrawer` smoothly **on the right side** alongside the hero stage (`expandHorizontally` + `slideInHorizontally` + `fadeIn`), scaling hero artwork smoothly.
  - Compact/narrow windows adapt cleanly with vertical scrolling and a slide-up sheet/overlay (`Esc` closes active queue drawer/sheet before dismissing the overlay).
- **Smooth Transitions & Loading Feedback:**
  - Animate appearing/disappearing blocks (`AnimatedVisibility`, `animateContentSize`, `animateDpAsState`, `animateColorAsState`) and show skeleton loaders or themed spinners on initial loads **and** explicit refreshes.
- **Synchronous Modal State Pre-Seeding:**
  - Pass persistent toggle states (such as queue visibility) synchronously via `collectAsState(initial = ...)` on frame 1 so overlays never flash defaults or trigger unwanted hide animations.

---

## 3. Immersive Audio Player & Lyrics Constraints

- **Apple Music-Style Pure-Text Lyrics (`ImmersiveLyricsStrip`):**
  - Render synced lyrics cleanly below artwork & metadata as pure typography (smaller muted previous line, larger bright active line, muted next line, tap-to-seek, context/long-press options on Lyrics toggle).
  - **NEVER** wrap lyrics in a colored box/card/container div, shrink artwork when lyrics open, or shift surrounding transport controls (keep a fixed slot with fade transitions).
- **Minimal Controls & Waveform Scrubber:** Show tabular `JetBrainsMono` elapsed/total timestamps above both ends of the waveform scrubber; house secondary actions inside `GlassContextMenu`.
