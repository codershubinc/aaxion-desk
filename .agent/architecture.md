# AaxionDesk Architecture & Compose Desktop Modularization Guide

**Stack**: Kotlin + **Compose Multiplatform (JVM Desktop / Skiko)** + **OkHttp / Retrofit / Gson** + **Coil 3 (Desktop)** + **`vlcj` (Desktop LibVLC)** + **SQLite (JDBC)** + **JmDNS (`_aaxion._tcp`)**.

---

## 1. Managing `AaxionMob` and `aaxion-desk` Safely

- **Separate Repositories**: Keep `/home/swap/Github/AaxionMob` (Android) and `/home/swap/Github/aaxion-desk` (Desktop) as **two independent Git & Gradle repositories**.
- **Why**: `AaxionMob` uses Android Gradle Plugin, ProGuard/R8, `release.jks`, LibVLC AARs, and Android APIs (`Context`, `MediaSession`, `ForegroundService`). Keeping `aaxion-desk` isolated ensures desktop experiments **never** break Android builds or releases.
- **Clean `:core` Separation Inside `aaxion-desk`**:
  - Split `aaxion-desk` into `:core` (pure Kotlin/JVM business logic, API DTOs, parsers, upload/network routing) and `:desktopApp` (Compose Desktop UI, windowing, `vlcj` video player, OS tray/drag-and-drop).
  - Pure classes ported from `AaxionMob` (`ApiEndpoints`, `AuthModels`, `SystemModels`, `MusicModels`, `FileItem`, `MediaTitleParser`, `DrivePathHelper`, `WatchLibraryModels`, `Color.kt`, `Shape.kt`, `Type.kt`) stay **1:1 compatible** with `AaxionMob` so diffs/updates between the two repos are straightforward.

---

## 2. Gradle Module & Package Layout

```
aaxion-desk/
├── .agent/                      # Agent context docs (this folder)
├── gradle/libs.versions.toml
├── build.gradle.kts / settings.gradle.kts
├── core/                        # Pure Kotlin/JVM module (no UI dependencies)
│   └── src/main/kotlin/com/codershubinc/aaxion_desk/core/
│       ├── AppConstants.kt
│       ├── model/               # FileItem, AuthModels, SystemModels, MusicModels, Preferences
│       ├── network/             # ApiEndpoints, ApiService, AaxionUrlBuilder, HttpClientFactory,
│       │                        # AuthInterceptor, TokenRefreshAuthenticator, NetworkManager,
│       │                        # OmdbClient, JmDnsServerDiscovery, ServerPingHelper
│       ├── data/                # AuthRepository, UploadRepository, TokenManager, DesktopPaths,
│       │                        # PreferencesStore, OmdbCacheDb, VideoProgressDb, PosterCache
│       ├── external/            # WatchLibraryApi, WatchLibraryManager, WatchLibraryModels
│       ├── media/               # MediaTitleParser, DirectoryMediaManager, RecentPlaybackManager
│       ├── upload/              # UploadManager, UploadQueueWorker, UploadModels
│       └── util/                # DrivePathHelper, DownloadHelper, TextContentOptimizer, StringFormatters
└── desktopApp/                  # Compose Multiplatform Desktop UI + vlcj + OS integration
    └── src/main/kotlin/com/codershubinc/aaxion_desk/
        ├── Main.kt              # Desktop Window, Tray, Global Shortcuts, Theme setup
        ├── core/fileclassifier/ # Compose ImageVector FileStyleResolver + DeviconHelper
        ├── core/media/          # VlcjVideoPlayerController (LibVLC desktop) & AudioPlayer
        ├── feature/
        │   ├── auth/            # Login & saved server switcher
        │   ├── drive/
        │   │   ├── components/  # DriveFilesView, DriveTopBar, InteractiveBreadcrumbs, FileGridItem, FileListItem, Sidebar
        │   │   ├── modals/      # FileActionModal, CreateFolderModal, ShareDialog
        │   │   ├── fileactions/ # ActionSectionCard + Video/Audio/Document/Directory/Footer/WatchLibrary/IMDb sections
        │   │   ├── state/       # DriveUiState, FileCategory, SortField
        │   │   └── util/        # SeriesContinueHelper
        │   ├── mediahub/        # Watch Library MediaHub grid & full-bleed details modal
        │   ├── storage/         # Storage volumes & sidebar external devices
        │   ├── music/           # Music library & persistent bottom playback bar
        │   ├── viewer/          # Integrated Code, Markdown, Text, Image (SVG/GIF), PDF, and vlcj Video Viewers
        │   └── settings/        # AccentTheme, IconPackTheme, OMDB/Watch Library config, Server profiles, About
        └── ui/
            ├── theme/           # Color.kt, Shape.kt, Type.kt, Theme.kt
            └── designsystem/    # GlassComponents, FileIconBadge, AaxionToast
```

---

## 3. Android -> Desktop API Replacement Map

When porting classes from `AaxionMob`, map Android platform APIs cleanly:

| Android (`AaxionMob`) | Desktop JVM (`aaxion-desk`) |
| :--- | :--- |
| `android.content.Context` / `filesDir` | `DesktopAppPaths` using XDG (`~/.config/aaxion-desk`, `~/.cache/aaxion-desk`, `~/.local/share/aaxion-desk`) on Linux + AppData/Application Support on Win/macOS |
| `DataStore` / `SharedPreferences` | Atomic JSON settings file / Java Preferences wrapped in `StateFlow` |
| `android.database.sqlite.SQLiteOpenHelper` | `sqlite-jdbc` (same table schemas as `OmdbMetadataCacheDb` and `VideoMetadataCacheDb`) |
| `android.net.Uri` + `ContentResolver` | `java.nio.file.Path` / `java.io.File` (much simpler streaming & real file sizes for drag-and-drop uploads) |
| `android.net.nsd.NsdManager` | `org.jmdns:jmdns` browsing `_aaxion._tcp.local.` |
| `android.webkit.MimeTypeMap` | `Files.probeContentType(path)` + static extension table |
| `org.videolan.android:libvlc-all` | `uk.co.caprica:vlcj` using system `libvlc` (`vlc` package on Arch Linux) or bundled VLC libs |
| `coil-compose` (2.x) | `io.coil-kt.coil3:coil-compose` + `coil-network-okhttp` + `coil-svg` + `coil-gif` |

---

## 4. Desktop UX & Invariants

1. **Multi-Pane Desktop Window**:
   - Docked left sidebar (`256.dp`–`280.dp`) with Storage Volumes, Navigation (`Drive`, `Music`, `MediaHub` when configured), Upload Queue status, and Live Server Latency badge.
   - Main pane with `InteractiveBreadcrumbs`, instant search (`Ctrl+F`), sort/category chips, and `Grid` / `List` toggle.
   - Drag-and-drop local files (`onExternalDrag` / AWT `DropTarget`) directly into any folder, routing through `UploadRepository` (direct on LAN vs. 50 MB chunked on remote tunnels).
2. **Embedded Video (`vlcj`)**:
   - `vlcj` renders video frames into Compose Desktop (`ImageBitmap` callback or Swing/AWT `EmbeddedMediaPlayerComponent` inside `SwingPanel`) with full hardware decoding, audio/subtitle track switching, resume saving, and 50% Watch Library auto-scrobbling.
   - Requires `vlc` / `libvlc` installed on Linux (`sudo pacman -S vlc` on Arch).
3. **Keyboard & Modal Ergonomics**:
   - `Esc` closes modals/viewers, `Ctrl+F` focuses search, `Ctrl+R` refreshes, `Alt+Left` / `Backspace` navigates up, double-click opens directories/media, right-click opens `FileActionModal` / context menu.
4. **Tests**:
   - Mirror `core/` and `feature/` package trees under `src/test/kotlin/` (`DriveNavigationTest`, `FileStyleResolverTest`, `NetworkArchitectureTest`, `UploadRoutingTest`, `WatchLibraryApiTest`, `MediaTitleParserTest`).
