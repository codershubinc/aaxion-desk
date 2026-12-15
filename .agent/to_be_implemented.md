# Aaxion Ecosystem — Planned Feature & Upgrade Backlog

Tracks prioritized improvements across **Aaxion Server (`~/Github/aaxion`)**, **AaxionDesk (`~/Github/aaxion-desk`)**, and **AaxionMob (`~/Github/AaxionMob`)** so future sessions can pick the highest-priority open item directly.

---

## 1. AaxionDesk Core Feature Gaps (Priority Order)

- [x] Persist & restore per-video `audio_delay_us` and `subtitle_delay_us` in `VideoMetadataCacheDb` and `VlcjPlayerController`.
- [x] Auto-fetch sibling episodes when launching video playback from `HomeScreen` / `ContinuePlayingSection` so `UpNextOverlay` works anywhere.
- [x] Sidecar subtitle discovery & loading (`.srt`, `.ass`, `.ssa`, `.vtt`, `.sub`) via LibVLC `subpictures().setSubTitleUri(...)`.
- [x] Fullscreen / active-playback HUD auto-hide on inactivity (`3.5s`) waking on pointer movement or control interaction.
- [x] Full Music Queue (`Play All`, `Shuffle`, Next/Previous, Loop/Repeat, auto-advance) + live scrub/artwork/controls in bottom audio bar + Immersive Stage.
- [x] **"Play Now" & "Open in Drive"** actions inside `MediaHubDetailsDialog` when `imdbId` matches a locally indexed `OmdbMediaItem` (`rawPath`).
- [x] **Multi-Select Batch Toolbar in Drive** (`DriveMultiSelectBar` for batch Download, Copy Paths, TV Series/Movies/Normal folder tagging, Select All, Clear Selection).
- [x] **Fallback Tunnel URI & Auto-Failover** (`tunnel_server_uri` input in Network Manager & Settings, ping checker inclusion, automatic LAN -> Tunnel fallback).
- [x] **Share File Modal (Local / Tunnel + QR Code + Copy)** (`/api/v1/share/temp/request` one-time public links and direct download URLs with ZXing QR code & clipboard copy).
- [x] **Track Language Preference Persistence (`TrackPreferenceManager`)**
  - Ported `TrackPreferenceManager` (`english`, `japanese`, `hindi`, etc. normalization + `subtitles_enabled` flag) backed by `PreferencesStore` and integrated into `VideoPlayerController`.
- [ ] **[P1] Remaining Server File Actions (`ApiService` + Drive UI)**
  - Wire `/api/v1/anonymous/token/generate` (drop-box upload URL), `/api/v1/files/unzip`, and file Delete / Rename / Move / Copy routes into `ApiService`, `FileActionModal`, `FileContextMenuPopup`, and `DriveMultiSelectBar` (plus Batch Watch Library mark).
- [ ] **[P1] Rich Markdown & PDF Native Previews (`DesktopViewerModals.kt`)**
  - Add rendered Markdown preview toggle (`README.md`, `CHANGELOG.md`) and native PDF page viewer alongside `CodeAndTextViewerModal`.
- [ ] **[P2] Streaming SSE Feedback for Music Downloads**
  - Upgrade `ApiService.addMusicTrack` / `MusicViewModel.addTrack(...)` to consume `POST /api/v1/music/add?uri={url}&stream=true` Server-Sent Events (`START`, `TRACK_ADDED`, `TRACK_ERROR`, `COMPLETE`) and show live per-track download progress.

---

## 2. UI, Settings & Video Player Polish

- [ ] **[P1] Expand Desktop Settings (`SettingsScreen.kt`)**
  - Default download destination folder picker (stored in `DesktopPreferences`).
  - Watch Library auto-scrobble toggle (`autoScrobbleEnabled`, respected by `VideoPlayerController`).
  - LibVLC hardware acceleration & `--network-caching` (`ms`) presets wired into `VlcOptionsHelper.buildOptions(...)` inside `AaxionMediaEngine`.
  - "Clear Poster, OMDB & Image Cache" storage utility button with cache disk size readout.
- [ ] **[P2] Video Preview Thumbnails & MediaStats Panel in Player**
  - Display stream codec/resolution (`videoWidth x videoHeight`), container, bitrate, and hardware acceleration status inside `FileActionModal` (`VideoActionSection`) and the player HUD.
- [ ] **[P2] External Player Auto-Detection (`DesktopPlatformActions.kt`)**
  - Auto-detect installed desktop players (`vlc`, `mpv`, `celluloid`) on Linux/macOS/Windows for "Open in External Player" instead of relying solely on default URI browser associations.

---

## 3. Packaging, System Integration & Engineering

- [x] **Linux MPRIS (`org.mpris.MediaPlayer2`)** (`LinuxMprisMediaSessionBackend.kt` + `DesktopMediaSessionManager.kt` for OS media keys and GNOME/KDE/Wayland player controls).
- [ ] **[P2] Desktop System Tray (`Tray(...)`) & macOS `.icns` Packaging**
  - Add Compose `Tray(...)` controls (minimize-to-tray, play/pause, active server status) in `Main.kt` and configure `macOS.iconFile` (`.icns`) alongside existing `.deb` / `AppImage` / `.msi` icons in `desktopApp/build.gradle.kts`.
- [ ] **[P2] LibVLC Zero-Copy / Pooled Skia Frame Optimization**
  - Eliminate per-frame `Bitmap()` allocation inside `AaxionMediaEngine.RenderCallback` at 1080p/4K using pooled Skia `Bitmap`/`Pixmap` buffers.

---

## 4. Aaxion Server (`~/Github/aaxion`) & Cross-Device Sync

- [ ] **[P3] Cross-Device Playback & Continue Playing Sync**
  - Add server endpoints (`GET/PUT /api/v1/playback/progress`, `GET/DELETE /api/v1/playback/recent`) keyed by `(user_id, raw_path)` storing `media_type`, `music_track_id`, `position_ms`, `duration_ms`, `updated_at`, and optional `audio_delay_us` / `subtitle_delay_us`.
  - Never persist ephemeral `?tkn=` query strings in server state; clients rebuild stream URLs from `serverUri + raw_path + access_token`.
- [ ] **[P3] Sync Directory Designations & Custom IMDb Mappings**
  - Persist `MediaDirectoryManager` folder types (`MOVIES` / `SERIES`) and manual IMDb ID links on the server so new client devices inherit curated views automatically.
