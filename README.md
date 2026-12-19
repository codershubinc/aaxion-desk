# AaxionDesk

Compose for Desktop (Kotlin/JVM 21) client for **Aaxion Server**, providing cloud drive browsing, media playback (LibVLC video & hi-res music with synced lyrics), LAN mDNS discovery with tunnel failover, Watch Library tracking, and GitHub Releases updates.

## Build & Run

```bash
./build.sh            # Run tests and build :core + :desktopApp
./build.sh --run      # Build, test, and launch desktop app
./install.sh --build  # Build app image and install to ~/.local + desktop entry
./gradlew test build  # Direct Gradle check
```

## Project Structure

The repository is split into two Gradle modules under `com.codershubinc.aaxion_desk`:

### 1. `:core` (`core/src/main/kotlin/com/codershubinc/aaxion_desk/core/`)
Pure Kotlin/JVM business logic, networking, persistence, and domain models with **zero Compose or desktop-toolkit dependencies**:
- `AppConstants.kt`: Minimal app identity & release metadata (`APP_NAME`, `VERSION_NAME`, `APP_ID`, etc.). Feature-specific constants live alongside their owning classes (`ServerPingHelper`, `TokenManager`, `UploadRepository`).
- `data/`: Session & metadata storage (`AuthRepository`, `TokenManager`, `PreferencesStore`, SQLite caches `OmdbMetadataCacheDb` / `VideoMetadataCacheDb`, `PosterCacheManager`, `UploadRepository`).
- `download/`: Server file download streaming (`DesktopDownloadManager`, `DownloadResult`).
- `external/watchlibrary/`: Watch Library / Scrobbler REST client and sync manager.
- `file/`: Drive/file path normalization, parent/ancestor helpers, and breadcrumb segments (`DrivePathHelper`).
- `fileclassifier/`: Pure extension-to-Devicon URL resolver (`DeviconHelper`).
- `media/`: Media directory classification, title parsing, `RecentPlaybackManager` (`recent_playback.json` video history & `saved_audio_queue_session.json`), MPRIS2 session abstractions (`mediasession/`), and pure music state/queue/lyrics parsing & repositories (`media/music/`).
- `model/`: Immutable network and domain DTOs (`FileItem`, `MusicModels`, `SystemModels`, `FileShareModels`, `AuthModels`, `AppPreferences`).
- `network/`: Retrofit/OkHttp clients, `ApiEndpoints`, `AaxionUrlBuilder`, mDNS `_aaxion._tcp` discovery & IP ranking (`JmDnsServerDiscovery`, `LanServerResolver`, `AaxionNetworkManager`), OMDB client, and ping probes.
- `update/`: GitHub Releases update checker & asset downloader (`AppUpdateManager`).
- `upload/`: Chunked/multipart upload queue manager.
- `util/`: Cross-cutting pure JVM utilities (`QrCodeMatrixEncoder`, `system/`, `text/`).

### 2. `:desktopApp` (`desktopApp/src/main/kotlin/com/codershubinc/aaxion_desk/`)
Compose Desktop UI, LibVLC media engine bindings, and OS integration:
- `Main.kt`: Desktop `Window` entrypoint, top-level navigation shell, keyboard shortcuts, and dependency wiring.
- `platform/`: Desktop OS integration (`DesktopPlatformActions`), LibVLC engine (`platform/media/engine/AaxionMediaEngine`), and active playback controllers (`platform/media/music/MusicPlayerController`, `platform/media/video/VideoPlayerController`).
- `ui/theme/`: AMOLED Obsidian design system tokens (`Color.kt`, `Type.kt`, `Shape.kt`, `Theme.kt`).
- `ui/components/`: Shared Compose design primitives, icons, badges, branding (`AaxionBrandHeader`, `AaxionBrandIcon`, `FileIconBadge`, `FileStyleResolver`), glass buttons/cards (`GlassComponents`), toast overlay (`AaxionToast`), and bounded image loader (`RemoteImage`).
- `feature/<feature_name>/`: Feature-first packages containing each feature's Compose screens, ViewModels/state holders, modals, and feature-local components (`auth`, `drive`, `home`, `mediahub`, `music`, `network`, `settings`, `storage`, `viewer`).

### Rules for Adding New Code
1. Put UI-independent APIs, repositories, models, and parsers in `:core`.
2. Add new UI features under `desktopApp/src/main/kotlin/com/codershubinc/aaxion_desk/feature/<feature_name>/` (screen + ViewModel + feature components together).
3. Reuse design tokens from `ui/theme/` and shared widgets from `ui/components/` rather than duplicating styles or creating new top-level `core/` packages inside `:desktopApp`.
4. Mirror every main package path under `core/src/test/kotlin/` or `desktopApp/src/test/kotlin/`.
