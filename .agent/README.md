# AaxionDesk Agent Context (`.agent/`)

Welcome to **AaxionDesk** — the Kotlin **Compose Multiplatform (JVM Desktop)** client for **Aaxion Server**, built as an independent sister repository to **AaxionMob**.

Read these context documents before writing any UI, networking, media, or integration code:

1. **[theme.md](theme.md)** — Complete AMOLED Obsidian Glassmorphism palette, all 7 `AccentTheme` presets, 4 `IconPackTheme` presets, `Shape.kt` border radius scale, `Type.kt` typography, `GlassBrushes` gradients, file badge rules, and `2:3` poster/folder grid specs.
2. **[api-endpoints.md](api-endpoints.md)** — Full Aaxion Server REST routes, URL builder conventions, auth & token-refresh rules, HTTP timeouts, direct vs. 50 MB chunked upload routing, LAN discovery (`_aaxion._tcp`), and JSON DTO schemas.
3. **[integrations-and-constants.md](integrations-and-constants.md)** — App constants, Watch Library API & scrobbler payloads, OMDB metadata & `MediaTitleParser` rules, Devicon SVG CDN URLs, external mount display names, and Linux mount breadcrumb collapsing.
4. **[architecture.md](architecture.md)** — Compose Desktop multi-module structure (`:core` + `:desktopApp`), cross-repo sync strategy with `AaxionMob`, `vlcj` (LibVLC) video playback, desktop drag-and-drop / tray / keyboard ergonomics, and unit testing rules.

## Core Project Rules
- **Standalone Isolation**: `aaxion-desk` is a separate Gradle repository. **Never modify files inside `/home/swap/Github/AaxionMob`** when building desktop features.
- **Theme Parity**: Always reference Compose design tokens (`Surface1`, `Surface2`, `SurfaceModalOled`, `GlassHairline`, `CornerRadius*`, `Accent*`); never scatter hardcoded hex colors or corner radii in feature views.
- **No Unauthenticated Token Leaks**: Never attach the Aaxion Server `Authorization: Bearer` header to external hosts (`omdbapi.com`, `media-amazon.com`, `imdb.com`, `jsdelivr.net`, `cloudfront.net`, `api.github.com`, or Watch Library URLs unless configured for Watch Library).
- **Local vs. Tunnel Routing**: Direct streaming multipart uploads on LAN/loopback; 3-step 50 MB chunked uploads on remote/tunnel endpoints.
- **Pure Kotlin Core**: Keep `core/` free of `android.*` imports (`Context`, `Uri`, `SharedPreferences`, `SQLiteOpenHelper`, `NsdManager`, `MimeTypeMap`) and replace them cleanly with JVM/desktop equivalents (Java NIO `Path`, `java.util.prefs` / JSON config under XDG config dirs, SQLite JDBC / Xerial or Exposed, `JmDNS`, `HttpURLConnection`/OkHttp, Skiko/Coil3).
