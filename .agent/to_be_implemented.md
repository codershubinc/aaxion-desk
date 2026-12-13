# Aaxion Ecosystem — Planned Feature & Upgrade Backlog

Tracks prioritized improvements across **Aaxion Server (`~/Github/aaxion`)**, **AaxionDesk (`~/Github/aaxion-desk`)**, and **AaxionMob (`~/Github/AaxionMob`)** so future sessions can pick them up directly.

---

## 1. Aaxion Server (`~/Github/aaxion`) & Client Sync

- [ ] **Cross-Device Playback & Continue Playing Sync**
  - Add server endpoints (`GET/PUT /api/v1/playback/progress`, `GET/DELETE /api/v1/playback/recent`) keyed by `(user_id, raw_path)` storing `media_type`, `music_track_id`, `position_ms`, `duration_ms`, `updated_at`, and optional `audio_delay_us` / `subtitle_delay_us`.
  - Never persist ephemeral `?tkn=` query strings in server state; clients rebuild stream URLs from `serverUri + raw_path + access_token`.
  - See [local-playback-storage.md](/home/swap/Github/aaxion/.agent/local-playback-storage.md) for current client storage schemas & thresholds.
- [ ] **Sync Directory Designations & Custom IMDb Mappings**
  - Persist `MediaDirectoryManager` folder types (`MOVIES` / `SERIES`) and manual IMDb ID links on the server so new client devices inherit curated views automatically.
- [ ] **Streaming SSE Feedback for Music Downloads**
  - Upgrade `MusicViewModel.addTrack(...)` to consume `POST /api/v1/music/add?uri={url}&stream=true` Server-Sent Events (`START`, `TRACK_ADDED`, `TRACK_ERROR`, `COMPLETE`) and show live per-track download progress.
- [ ] **Expose Existing Server File Actions in Clients**
  - Wire `/api/v1/share/temp/request` (one-time public share link), `/api/v1/anonymous/token/generate` (drop-box upload URL), and `/api/v1/files/unzip` into `ApiService`, `FileActionModal`, and `FileContextMenuPopup`.
  - Add file Delete / Rename / Move server endpoints (if not yet exposed on server REST API) and desktop multi-select batch confirmation.

---

## 2. AaxionDesk Core Feature Gaps

- [x] Persist & restore per-video `audio_delay_us` and `subtitle_delay_us` in `VideoMetadataCacheDb` and `VlcjPlayerController`.
- [x] Auto-fetch sibling episodes when launching video playback from `HomeScreen` / `ContinuePlayingSection` so `UpNextOverlay` works anywhere.
- [x] Sidecar subtitle discovery & loading (`.srt`, `.ass`, `.ssa`, `.vtt`, `.sub`) via LibVLC `subpictures().setSubTitleUri(...)`.
- [x] Fullscreen / active-playback HUD auto-hide on inactivity (`3.5s`) waking on pointer movement or control interaction.
- [x] Full Music Queue (`Play All`, `Shuffle`, Next/Previous, Loop/Repeat, auto-advance) + live scrub/artwork/controls in bottom audio bar.
- [x] **"Play Now" & "Open in Drive"** actions inside `MediaHubDetailsDialog` when `imdbId` matches a locally indexed `OmdbMediaItem` (`rawPath`).
- [ ] **Multi-Select Batch Toolbar in Drive**
  - Surface a sticky floating action bar when `uiState.selectedPaths.isNotEmpty()` for batch Download (to selected directory), Batch Watch Library mark, and Clear Selection.
- [ ] **Track Language Preference Persistence (`TrackPreferenceManager`)**
  - Port `TrackPreferenceManager` (`english`, `japanese`, `hindi`, etc. normalization + `subtitles_enabled` flag) so audio/subtitle track preferences apply automatically across episodes in `VlcjPlayerController`.
- [ ] **Server Delete / Rename / Unzip UI Integration**
  - Add rename/delete/unzip modal actions once corresponding routes are confirmed on `ApiService`.

---

## 3. UI & Visual Polish

- [ ] **Rich Markdown & PDF Native Previews (`DesktopViewerModals.kt`)**
  - Add rendered Markdown preview toggle (`README.md`, `CHANGELOG.md`) and native PDF page viewer alongside syntax-highlighted code view.
- [ ] **Video Preview Thumbnails & MediaStats Panel in Player**
  - Display stream codec/resolution (`videoWidth x videoHeight`), container, bitrate, and hardware acceleration status inside `FileActionModal` ("Video Stats & Media Info") and player info overlay.
- [ ] **Expand Desktop Settings (`SettingsScreen.kt`)**
  - Default download destination folder picker (stored in `DesktopPreferences`).
  - Watch Library auto-scrobble toggle (`autoScrobbleEnabled`, respected by `VlcjPlayerController`).
  - LibVLC hardware acceleration & network caching (`ms`) presets wired into `VlcOptionsHelper.buildOptions(...)`.
  - "Clear Poster & OMDB Cache" storage utility button with cache disk size readout.
- [ ] **Drag-and-Drop Visual Polish & External Player Detection**
  - Auto-detect installed desktop players (`vlc`, `mpv`, `celluloid`) on Linux/macOS/Windows for "Open in External Player" fallback instead of relying solely on system URI associations.

---

## 4. Packaging, System Integration & Engineering

- [ ] **Linux MPRIS (`org.mpris.MediaPlayer2`) & System Tray**
  - Expose desktop media playback over Linux D-Bus MPRIS so hardware media keys (`XF86AudioPlay`, `XF86AudioNext`) and GNOME/KDE/Wayland notification applets control AaxionDesk music and video.
- [ ] **Native Installers (`jpackage`)**
  - Configure icons, desktop entry metadata, and CI/local build targets for `.deb`, `AppImage`, `.dmg`, and `.msi` via `:desktopApp:packageDeb` / `:desktopApp:packageAppImage`.
- [ ] **LibVLC Zero-Copy Frame Optimization**
  - Profile Skia `Bitmap` allocations in `VlcjPlayerController.RenderCallback` at 1080p/4K and minimize per-frame GC churn using pooled Skia `Pixmap` / `Surface` buffers.
