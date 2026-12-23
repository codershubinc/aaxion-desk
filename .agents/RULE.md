# AaxionDesk Project Rules & Engineering Guardrails (`.agents/RULE.md`)

All AI agents and contributors working in **AaxionDesk** must follow these rules strictly across Compose Desktop UI, `:core` architecture, global state management, networking, playback telemetry, and Git commits.

---

## 1. Visual Design & Theming (`ui/theme/` & `ui/components/`)

AaxionDesk follows the **Aaxion Obsidian Flagship Design System** (1:1 visual parity with AaxionMob). Also see [theming.md](file:///home/swap/Github/aaxion-desk/.agent/rules/theming.md) and [theme.md](file:///home/swap/Github/aaxion-desk/.agent/theme.md).

### 1.1 Mandatory Color, Shape & Typography Tokens
- **Canvas & Surfaces:**
  - Always use `AaxionBg` (`#000000` AMOLED true black) for root windows, scaffolds, and overlays — zero white flashes on transitions or modal opens/closes.
  - Use `Surface1`, `Surface2`, `Surface3`, `SurfaceSheetSolid`, `SurfaceModalOled`, `GlassSurfaceHigh`, and `GlassBrushes.glassSurface(...)` / `GlassBrushes.elevatedPopupSurface(...)`.
  - Borders & Dividers: use `GlassBrushes.specularBorder(...)`, `GlassBrushes.modalTopLitBorder()`, and `GlassHairline` (`GlassDividerSubtle`).
- **Active Theme Accent:**
  - Always read **`LocalAccentColor.current`** (or `AaxionTheme.accent`) for buttons, active sidebar/tab highlights, toggles, sliders, progress bars, queue active indicators, and hovered/selected menu rows so every screen follows the user's selected Accent Theme.
  - **Artwork Palette Rule:** Extracted album-art palettes (`ArtworkColorExtractor`) are strictly for decorative ambient background auras or passive artwork glow rings — **never** on interactive buttons, top bar toggles, popup menus, dialogs, or transport controls.
- **Zero Hardcoded Literals Outside `ui/theme/`:**
  - **NEVER** hardcode `Color(0x...)` inside `desktopApp/src/main/kotlin` outside `ui/theme/Color.kt`.
  - **NEVER** hardcode `RoundedCornerShape(<n>.dp)` or `RoundedCornerShape(50)` outside `ui/theme/Shape.kt`; always use `CircleShape` or `CornerRadius*` constants (`CornerRadiusMicro`, `CornerRadiusBar`, `CornerRadiusTiny`, `CornerRadiusBadge`, `CornerRadiusCompact`, `CornerRadiusSmall`, `CornerRadiusBadgeMedium`, `CornerRadiusChip`, `CornerRadiusPill`, `CornerRadiusCardCompact`, `CornerRadiusMedium`, `CornerRadiusHero`, `CornerRadiusCard`, `CornerRadiusSearchPill`, `CornerRadiusModal`, `CornerRadiusIsland`, `CornerRadiusSheetLarge`).
- **Typography:**
  - UI titles, labels, navigation, and menus: `ModernSans` (`TextPrimary`, `TextSlateLight`, `TextOverviewLight`, `TextSecondary`, `TextTertiary`, `MusicTextMuted`, `MusicTextSecondary`).
  - Telemetry, timestamps, latencies, IPs, ports, audio/video specs, file sizes: `JetBrainsMono` with `fontFeatureSettings = "tnum"`.

### 1.2 Mandatory Design System Components (`ui/components/GlassComponents.kt`)
Never invent off-theme buttons, raw white Material3 popups, or unstyled back/action buttons:
- **Buttons:** Always reuse `GlassButton` / `GlassTonalButton` (`accentColor = LocalAccentColor.current`) and `GlassPillIconButton` — consistently across Drive, Music, MediaHub, Network Manager, Settings, and Dialogs.
- **Menus:** Always use `GlassContextMenu(...)` + `GlassMenuDivider()` — **never** raw Material3 `DropdownMenu` or unstyled dividers.
- **Cards, Dialogs & Headers:** Always use `GlassCard` / `AaxionCard` / `InsetGroupedGlassCard` + `InsetGlassDivider`, `GlassDialog`, and `SectionHeader`.

### 1.3 Custom Branding & Artwork Cropping
- **No Stock / Fallback Icons:** Use Aaxion's custom dynamic `A` icon with cuts ([AaxionBrandIcon.kt](file:///home/swap/Github/aaxion-desk/desktopApp/src/main/kotlin/com/codershubinc/aaxion_desk/ui/components/AaxionBrandIcon.kt)) and dynamic header text ([AaxionBrandHeader.kt](file:///home/swap/Github/aaxion-desk/desktopApp/src/main/kotlin/com/codershubinc/aaxion_desk/ui/components/AaxionBrandHeader.kt)) per active route (with the music note badge at bottom-right for music).
- **Uniform Artwork Aspect Ratio:** Use `1.0f` consistently for square music artwork across track grids, spotlights, mini-player, Top Tracks, and immersive views.

---

## 2. Responsive Layout, Animations & Immersive Player UX

- **Responsive Multi-Pane & Queue Presentation:**
  - Wide / desktop window stages in [MusicImmersiveOverlay.kt](file:///home/swap/Github/aaxion-desk/desktopApp/src/main/kotlin/com/codershubinc/aaxion_desk/feature/music/immersive/MusicImmersiveOverlay.kt) (and any remote player viewer) display [ImmersiveQueueDrawer.kt](file:///home/swap/Github/aaxion-desk/desktopApp/src/main/kotlin/com/codershubinc/aaxion_desk/feature/music/immersive/ImmersiveQueueDrawer.kt) smoothly **on the right side** alongside the hero stage (`expandHorizontally` + `slideInHorizontally` + `fadeIn`), scaling hero artwork smoothly; compact/narrow windows adapt responsively with vertical scrolling and a slide-up sheet/overlay (`Esc` closes overlay/queue cleanly).
- **Apple Music-Style Pure Text Lyrics ([ImmersiveLyricsStrip.kt](file:///home/swap/Github/aaxion-desk/desktopApp/src/main/kotlin/com/codershubinc/aaxion_desk/feature/music/immersive/ImmersiveLyricsStrip.kt)):**
  - Render synced lyrics cleanly below artwork & track metadata as pure typography (smaller muted previous line, larger bright active line, muted next line, tap-to-seek, long-press/context options on Lyrics toggle).
  - **NEVER** wrap lyrics in a colored box/card/container div, **NEVER** shrink artwork when lyrics open, and **NEVER** push or shift surrounding controls (keep a fixed slot with fade transitions).
- **Scrubber & Controls:** Place timestamps cleanly above both ends of the waveform scrubber; house secondary actions inside a themed menu; animate container additions/removals smoothly; never leave idle `rememberInfiniteTransition` loops running on resting UI; show skeleton loaders on initial loads and explicit refreshes.
- **Synchronous Pre-Open State:** Pass persistent toggle states (like queue visibility) synchronously via `collectAsState(initial = ...)` on frame 1 so overlays never flash defaults or trigger unwanted hide animations.

---

## 3. Architecture, `:core` Separation & Global State

- **Strict `:core` vs `:desktopApp` Boundary:**
  - Keep `:core` free of Compose UI dependencies; keep `AaxionMob` and `aaxion-desk` DTOs, endpoints, URL builders, and DB schemas 1:1 aligned.
  - Keep `JmDnsServerDiscovery.kt`, `LanServerResolver.kt`, `NetworkManager`, `ServerPingHelper`, `Fetcher`, `ApiEndpoints`, and `AaxionUrlBuilder` inside `core/network/`.
  - Keep `DesktopAppPaths`, `TokenManager`, `PreferencesStore`, `MusicStatsDb`, `VideoMetadataCacheDb`, `OmdbMetadataCacheDb`, `PosterCacheManager`, and `StatsBackupManager` inside `core/data/`.
  - Keep global music/playback repositories (`MusicLibraryRepository`, `MusicSubtitlesRepository`, `MusicSessionTracker`, `RecentPlaybackManager`) and `StatsSyncManager` / `LiveStatsWsClient` as shared in-memory `StateFlow` state rather than polling SQLite from UI composables.
- **Server Discovery & LAN Verification:**
  - Rank LAN routes strictly by `priority` from mDNS `routes` TXT (`0` Ethernet -> `1` Wi-Fi 6GHz -> `2` 5GHz -> `3` 2.4GHz; drop `< 0` Docker/virtual `-1` and loopback `-2`), falling back to reachability & lowest latency, with seamless failover/upgrade between LAN and configured fallback `tunnelUri`.
  - Store server `device_id` cleanly; prompt re-authentication if legacy session info lacks verification fields.
- **Modular Large Files:** Keep screens split cleanly into focused components (`HomeScreen`, `Drive`, `Music`, `Settings`, `NetworkManager`).

---

## 4. Networking, URL Safety, Telemetry & Offline Rules

- **Zero Persisted `?tkn=` or Host URLs:** NEVER persist tokenized (`?tkn=`) URLs or hardcoded server base URLs in SQLite, backups, or sync payloads. Always store `rawPath` / `songKey` / `trackId` and reconstruct URLs dynamically using active server URI + `TokenManager`.
- **Playback Telemetry & Sync (`MusicStatsDb`, `StatsSyncManager`, `LiveStatsWsClient`):**
  - Preserve `stats_device_id` and local stats DB across accidental/normal logouts unless the user explicitly opts to wipe local history.
  - Track listen duration via active `Playing` wall-clock stopwatch (`MusicSessionTracker`, never position subtraction across seeks, never paused intervals, clamped, fresh UUID `sessionId` per start & Repeat-1 loop).
  - Keep REST/WS frames lightweight: chunked events (`<= 75`), chunked playback progress (`<= 50`), zero base64 artwork in JSON/WS (lazy `<= 512x512` JPEG upload only on `missingArtworkSongIds` / `ARTWORK_NEEDED`), incremental `sinceMs` watermarks, live WebSocket hydration (`HELLO_SNAPSHOT`, `NOW_PLAYING`, `STATS_UPDATED`, `QUEUE_UPDATED`), `prefsDirty` tracking, and graceful `404`/`501` pre-upgrade tolerance without losing `dirty = 1` rows.
  - Audio Queue Sync (`/api/v1/playback/queue`, `QUEUE_REPLACE`, `QUEUE_CURSOR`): never hijack an actively playing local device queue from remote updates — show a `"Resume queue from <device>"` prompt instead.

---

## 5. Git Commits & Verification

- **Commit Only When Requested:** Never run `git commit` or `git push` unless explicitly asked by the user.
- **Date-First, Feature-Second Splitting:**
  - Group working-tree changes primarily by file modification date (`mtime`, chronological oldest -> newest), then split within each date by logical feature/scope using Conventional Commits (`<type>(<scope>): <imperative summary>`).
  - Exclude pure local `.idea/` IDE churn unless explicitly requested.
- **Mandatory Post-Edit Audit:**
  ```bash
  rg -n "Color\(0x|RoundedCornerShape\([0-9]|DropdownMenu\(" desktopApp/src/main/kotlin --glob '!**/ui/theme/**'
  ./gradlew :core:test :desktopApp:test --no-configuration-cache
  ```
  Report only directly observed test XML counts, command outputs, and build status.
