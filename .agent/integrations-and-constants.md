# External Integrations, Parsers & Constants

---

## 1. App & Version Constants (`AppConstants.kt`, `version.properties`)
- **App Name**: `AaxionMob` (Desktop counterpart: `AaxionDesk`)
- **Tagline**: `Personal Cloud Drive & Media Streaming Client`
- **Maintainer**: `CodersHub Inc.` (`github.com/codershubinc`)
- **Mobile Repo & Update API**: `https://api.github.com/repos/codershubinc/Aaxion-Mob-jpc/releases/latest` (auto-check interval: `6 hours`)
- **Current Reference Release**: `v0.0.3`, Build `3`, Codename `Grey Matter` (Ben 10 alien naming scheme).

---

## 2. Watch Library Integration (`core/external/watchlibrary/`)

### Endpoints & Auth
- **Default Base URL**: `http://10.0.2.2:3001` (desktop equivalent will typically be `http://localhost:3001` or user-configured LAN/tunnel URL)
- **Routes (`ApiEndpoints.WATCH_LIBRARY`)**:
  - `GET /api/library?page=1&limit=20&sort=updatedAt&order=desc` *(default page size = 20, limit clamped 1..100)*
  - `GET /api/imdb/{urlEncodedIdOrTitle}` *(404 -> not in library)*
  - `POST /api/webhooks/scrobble`
  - Additional routes defined: `/api/movies`, `/api/series`, `/api/search`, `/api/last-seen`, `/api/stats`, `/api/random`, `/api/library/batch`, `/api/library/export`
- **Headers**: Send **both** `Authorization: Bearer <cleanApiKey>` and `x-api-key: <cleanApiKey>` (strip leading `"Bearer "` if user pasted it).
- **Timeouts**: Connect `10s`, Read `10s–15s`.

### Sort Options (`MediaHubSort`)
- `MODIFIED`: label `"Recent"`, `sort=updatedAt`, `order=desc`
- `CREATED`: label `"Created"`, `sort=createdAt`, `order=desc`
- `RATING`: label `"Top Rated"`, `sort=rating`, `order=desc`
- `TITLE`: label `"A–Z"`, `sort=title`, `order=asc`

### Filters (`MediaHubFilter`) & Statuses
- Filters: `ALL`, `MOVIES`, `SERIES`
- Watch statuses: `"watching"`, `"completed"`, `"plan_to_watch"`, `"on_hold"`, `"dropped"`

### Scrobble Payload (`POST /api/webhooks/scrobble`)
- Common fields: `imdbId`, optional `tmdbId`, optional `title`, `status`
- Series (`type == "series"`): include `season` (default `1`), `episode` (default `1`), default status `"watching"` (auto-scrobbles final episode as `"completed"` at 50% progress)
- Movies (`type == "movie"`): default status `"completed"`, optional `rating` (`> 0.0`)

### Blocklist ("Never Add to Watch Library")
- Stored locally by normalized (`trim().lowercase()`) keys for both `imdbId` (excluding `"NOT_FOUND"`) and `title`.
- Prevents automatic scrobbling during playback; configurable & toggleable per file/folder in the file action modal and player popup.

### Visibility Rule
- Show the **Watch Library** navigation entry only when `WatchLibraryManager.isConfigured()` is `true` (an API key OR an explicit base URL has been set).

---

## 3. OMDB Metadata & Caching (`OmdbClient.kt` & `OmdbMetadataCacheDb.kt`)
- **Default Community Key**: `f6251cd` (if stored key is blank or legacy `b9a5e69d`, fallback to `DEFAULT_OMDB_KEY`)
- **Negative Cache Sentinel**: `imdbId = "NOT_FOUND"` stops redundant failed lookups unless `forceRefresh = true`.
- **Poster Pre-Caching (`PosterCacheManager`)**: Cache OMDB poster URLs locally (never send Aaxion Bearer tokens to `media-amazon.com` or `omdbapi.com`).
- **Eligibility Rules**:
  - Posters apply to **video files** and **series/season folders** inside a directory resolved as `DirectoryMediaType.SERIES` (where folder itself has `explicitType == NONE`).
  - Generic directories and folders inside a `MOVIES` directory do **not** fetch OMDB posters.
  - Scene release folders matching `MEDIA_RELEASE_REGEX` or `DOMAIN_SUFFIX_REGEX` keep standard folder icons instead of category emblems.

---

## 4. Devicon SVG Integration (`DeviconHelper.kt`)
- **CDN Base**: `https://cdn.jsdelivr.net/gh/devicons/devicon@latest/icons`
- **Cache Policy**: Aggressive local HTTP disk cache (`50 MB`) + persistent Coil cache (`50 MB`) ignoring remote short cache headers so SVGs download at most once.
- **High-Contrast Override**: Do **not** map `.sh`, `.bash`, `.zsh`, `.fish` to `bash/bash-original.svg` (it is dark charcoal and illegible on dark surfaces). Render `#34D399` emerald vector `Terminal` icons instead.

---

## 5. Path & Breadcrumb Rules (`DrivePathHelper.kt` & `TextContentOptimizer.kt`)
- **Path Normalization**: Trim whitespace and trailing `/`; `"/"` stays `"/"`.
- **Linux External Mount Collapsing (`buildBreadcrumbSegments`)**:
  - `/run/media/<user>/<volume>(/...)` -> Root chip: `<volume>`, `fullPath = "/run/media/<user>/<volume>"`, `isRoot = true`, `isExternal = true`.
  - `/media/<user>/<volume>(/...)` -> Root chip: `<volume>`, `fullPath = "/media/<user>/<volume>"`, `isRoot = true`, `isExternal = true`.
  - `/mnt/<volume>(/...)` -> Root chip: `<volume>`, `fullPath = "/mnt/<volume>"`, `isRoot = true`, `isExternal = true`.
  - Subfolders follow directly after `<volume>` with exact accumulated `fullPath` values.
- **Text Content Optimizer**: `MAX_SAFE_LINE_LENGTH = 800`, `MAX_FORMAT_FILE_SIZE = 2_000_000` (2 MB limit for auto-formatting).
