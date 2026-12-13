# Aaxion Server API Endpoints & Network Contract

All paths are defined relative to the user's configured `serverUri` (trailing slash trimmed).

---

## 1. Endpoints Inventory (`ApiEndpoints.kt`)

### Health & System
| Method | Route | Query / Body | Notes |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/ping` | — | Unauthenticated latency check (use fast `pingClient`) |
| `GET` | `/api/v1/system/info` | — | Host system info |
| `GET` | `/api/v1/system/root-path` | — | Returns `{ "root_path": "..." }` |
| `GET` | `/api/v1/system/storage` | — | Returns host disk stats + `external_devices[]` |

### Authentication
| Method | Route | Headers / Body | Notes |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/login` | JSON `{ username, password }` *(map)* | Unauthenticated; returns `masterToken`, `accessToken`, `deviceInfo` |
| `POST` | `/api/v1/auth/token/generate` | `Authorization: Bearer <masterToken>` | Generates fresh short-lived `accessToken` (`{ "token": "..." }`) |
| `POST` | `/api/v1/auth/logout` | `Authorization: Bearer <accessToken>` | Invalidates active session |
| `POST` | `/api/v1/auth/register` | — | Unauthenticated registration path |

### Files, Directories & Media Streaming
| Method | Route | Query / Body | Notes |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/files/view` | `?dir=<path>` | Returns `List<FileItem>` |
| `POST` | `/api/v1/files/directory/create` | `?path=<full_dir_path>` | Creates directory |
| `POST` | `/api/v1/files/upload` | `?dir=<target_dir>`, Multipart part `"file"` | Direct upload (LAN or unknown size) |
| `POST` | `/api/v1/files/upload/chunk/start` | `?filename=<url_encoded>` | Step 1 of 3-step chunked upload |
| `POST` | `/api/v1/files/upload/chunk` | `?filename=<url_encoded>&chunk_index=<0..n>`, raw `application/octet-stream` body | Step 2 (50 MB chunks: `50 * 1024 * 1024` bytes) |
| `POST` | `/api/v1/files/upload/chunk/complete` | `?filename=<url_encoded>&dir=<url_encoded_target_dir>` | Step 3: merges chunks into `target_dir` |
| `GET` | `/api/v1/files/download` | `?path=<url_encoded_rawPath>&tkn=<token>` | Direct file download URL |
| `GET` | `/api/v1/files/stream` | `?path=<url_encoded_rawPath>&tkn=<token>` | Byte-range media streaming URL |
| `POST/DELETE` | `/api/v1/files/delete` | — | File/directory delete route |
| `POST` | `/api/v1/files/rename` | — | Rename route |
| `POST` | `/api/v1/files/move` | — | Move route |
| `POST` | `/api/v1/files/copy` | — | Copy route |
| `POST` | `/api/v1/files/unzip` | — | Archive extraction route |
| `GET` | `/api/v1/files/search` | — | Server-side search route |

### Images & Temporary Sharing
| Method | Route | Query | Notes |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/images/thumb` | `?path=<url_encoded_rawPath>&tkn=<token>` *(tkn optional)* | Grid/list thumbnail (`AaxionUrlBuilder.buildThumbUrl`) |
| `GET` | `/api/v1/images/thumbnail` | — | Alternate thumbnail route constant (`IMAGES.THUMBNAIL`) |
| `GET` | `/api/v1/images/view` | `?path=<url_encoded_rawPath>&tkn=<token>` *(tkn optional)* | Full-res image & music artwork |
| `POST` | `/api/v1/share/temp/request` | — | Request temporary share link |
| `GET` | `/api/v1/share/temp` | — | Temporary share download |

### Music
| Method | Route | Query / Body | Notes |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/music` | — | Returns `List<MusicTrack>` |
| `GET` | `/api/v1/music/get` | `?id=<long>` | Single `MusicTrack` |
| `GET` | `/api/v1/music/search` | `?title=<query>` | Returns `List<MusicTrack>` |
| `POST` | `/api/v1/music/add` | `?uri=<media_uri>` | Downloads/adds track; returns `AddTrackResponse` |
| `PUT` | `/api/v1/music/update` | JSON `UpdateTrackRequest` | Returns updated `MusicTrack` |
| `GET` | `/api/v1/music/stream` | `?id=<trackId>&tkn=<token>` | Audio stream URL (`AaxionUrlBuilder.buildMusicStreamUrl`) |

### Anonymous Guest Tokens & Uploads
- `/api/v1/anonymous/token/generate`
- `/api/v1/anonymous/token/revoke`
- `/api/v1/anonymous/tokens`
- `/api/v1/anonymous/token/info`
- `/api/v1/anonymous/token/validate`
- `/api/v1/anonymous/upload`
- `/api/v1/anonymous/upload/chunk/start`
- `/api/v1/anonymous/upload/chunk`
- `/api/v1/anonymous/upload/chunk/complete`

---

## 2. Authentication, Refresh & Security Rules

- **Header Normalization (`AuthInterceptor`)**:
  - Attaches `Authorization: Bearer <accessToken>` to Aaxion Server requests.
  - Skips unauthenticated paths: `/api/v1/auth/login`, `/api/v1/auth/register`, `/api/v1/ping`, `/api/v1/auth/token/generate`.
  - **NEVER** attaches Aaxion Bearer tokens to external hosts: `omdbapi.com`, `media-amazon.com`, `imdb.com`, `jsdelivr.net`, `cloudfront.net` (plus `api.github.com` for app update checks).
- **401 Token Refresh (`TokenRefreshAuthenticator`)**:
  - Guards infinite retries with `X-Retry-Auth` header (`responseCount < 2`).
  - Synchronizes refresh across concurrent requests (`refreshLock`), compares token before/after lock, calls `POST /api/v1/auth/token/generate` using `masterToken`, and retries once with the new `accessToken`.
  - Background scheduled/proactive refresh interval: `4 hours` (`4 * 60 * 60 * 1000L` ms).

---

## 3. HTTP Client Profiles & Timeouts (`HttpClientFactory`)

| Profile | Connect | Read | Write | Call Timeout | Other |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Standard REST (`apiClient`)** | `15s` | `30s` | `30s` | — | Auth + Refresh + Selective Logging |
| **Upload (`uploadClient`)** | `30s` | `5m` | `5m` | Unlimited (`0`) | Extended timeouts for multi-GB transfers |
| **Ping (`pingClient`)** | `1500ms` | `1500ms` | `1500ms` | `2000ms` | `retryOnConnectionFailure = false` |
| **Pool / Concurrency** | 10 idle connections, 5 min keep-alive, `maxRequests = 64`, `maxRequestsPerHost = 16` |

---

## 4. Upload Routing Logic (`UploadRepository`)

1. Detect local server via `NetworkManager.isLocalConnection(serverUri)`:
   - Matches `localhost`, `127.0.0.1`, `192.168.*`, `10.*`, or `172.16.*`–`172.31.*` (supports IPv4, bracketed IPv6, with/without port).
2. **Routing rule**:
   - **Local IP or unknown file size (`<= 0`)**: Use `uploadDirect` (single multipart `POST /api/v1/files/upload?dir=...`).
   - **Remote / tunnel URL (e.g. Cloudflare/Tailscale/reverse proxy) with known size `> 0`**: Use 3-step `uploadChunked` with **50 MB** (`50 * 1024 * 1024L`) chunks to stay under proxy body size limits (`start` -> `upload` with `chunk_index` -> `complete` with `filename` and `dir`).

---

## 5. LAN Discovery & Ping (`ServerDiscovery` / `NetworkManager`)

- **mDNS / DNS-SD Service Type**: `_aaxion._tcp`
- Resolve IPv4 address first if available, strip zone suffix `%...`, bracket IPv6 hosts `[...]`, and form `http://<host>:<port>`.
- **Default Ping Interval**: `30_000L` ms (30 seconds).

---

## 6. JSON DTO Schemas

### `FileItem`
```json
{
  "name": "Movie.2025.mkv",
  "is_dir": false,
  "size": 1234567890,
  "path": "/Movies/Movie.2025.mkv",
  "raw_path": "/run/media/swap/HDD/Movies/Movie.2025.mkv"
}
```

### `StorageInfoResponse`
```json
{
  "total": 1000000000000,
  "used": 400000000000,
  "available": 600000000000,
  "usage_percentage": 40.0,
  "external_devices": [
    {
      "device": "/dev/sdb1",
      "mount_point": "/run/media/swap/HDD",
      "filesystem_type": "ext4",
      "total": 2000000000000,
      "used": 1000000000000,
      "available": 1000000000000,
      "usage_percentage": 50.0
    }
  ]
}
```
*External Drive Display Name*: Derive from last non-empty segment of `mount_point` (e.g. `/run/media/swap/HDD` -> `HDD`), falling back to last segment of `device`, then `"External Drive"`.

### `MusicTrack`
```json
{
  "id": 1,
  "title": "Track Name",
  "artist": "Artist",
  "album": "Album",
  "duration": 215.5,
  "releaseYear": 2025,
  "filePath": "/music/track.mp3",
  "ytUri": "https://...",
  "imagePath": "/music/cover.jpg",
  "size": 8392011,
  "createdAt": "2026-01-01T00:00:00Z"
}
```

### `LoginResponse` / `TokenGenerateResponse` / `RootPathResponse` / `PingResponse`
- `LoginResponse`: `token` (`masterToken`), `access_token` (`accessToken`), `device_info` (`{ id, name }`)
- `TokenGenerateResponse`: `token`
- `RootPathResponse`: `root_path`
- `PingResponse`: `status`, `message`, `timestamp`
