# Aaxion Obsidian Glassmorphic Design System

Use these exact visual tokens across AaxionDesk so the desktop client shares 1:1 visual parity with AaxionMob. **Do not hardcode ad-hoc hex colors or corner radii in feature components** — define and consume semantic theme tokens.

---

## 1. Color Palette (`Color.kt`)

### Canvas & Elevated Surfaces
| Token | Hex / Value | Alpha | Usage |
| :--- | :--- | :--- | :--- |
| `AaxionBg` | `#000000` | 100% | AMOLED true-black root canvas |
| `Surface1` (`GlassSurfaceLow`, `AaxionCardBg`) | `#0A0D12` | 100% | Primary cards, containers, grid tiles |
| `Surface2` (`GlassSurfaceMedium`, `AaxionCardBgHover`) | `#121721` | 100% | Interactive controls, nested pills, breadcrumb bar, hover states |
| `Surface3` | `#121721` | 88% | Floating toolbars, popovers, action sheets |
| `SurfaceSheetSolid` | `#0F141C` | 100% | Solid sheet backdrops |
| `SurfaceModalOled` | `#0D1017` | 100% | Deep OLED modal container fill (`FileActionModal`) |
| `GlassSurfaceHigh` | `#181F2C` | 100% | High-elevation surfaces / active tiles |

### Hairlines, Overlays & Subtle Glass Fills
| Token | Value | Alpha | Usage |
| :--- | :--- | :--- | :--- |
| `GlassHairline` (`HairlineBorder`, `AaxionBorder`) | `#FFFFFF` | 7% | 1px card/container hairline borders |
| `AaxionBorderLight` | `#FFFFFF` | 14% | Top highlight edge on modals & elevated surfaces |
| `GlassSurfaceTint` | `#FFFFFF` | 4% | Inset glass card (`ActionSectionCard`) background |
| `GlassTonalFill` | `#FFFFFF` | 7% | Tonal secondary buttons & neutral icon circles |
| `GlassTonalBorder` | `#FFFFFF` | 10% | Tonal secondary button borders |
| `GlassDividerSubtle` | `#FFFFFF` | 6% | Internal dividers inside grouped action cards |
| `ScrimDark` | `#000000` | 75% (85% on action modals) | Backdrop scrim behind modals |
| `AaxionBorderNeon` | `#3B82F6` | 35% | Neon accent highlight border |

### Semantic Accents & Feedback
| Token | Hex | Usage |
| :--- | :--- | :--- |
| `AccentPrimary` (`AaxionPrimary`) | `#3B82F6` | Default Electric Blue (System, Folders, Files) |
| `AccentEmerald` (`StreamerGreen`, `AaxionSuccess`) | `#10B981` | Audio, Music, Healthy state, Active scrobble |
| `AccentAmber` (`StreamerOrange`, `AaxionWarning`) | `#F59E0B` | Primary Video CTA, External USB drives, Movies, IMDb Rating, Warnings, `.log` files |
| `AccentViolet` (`StreamerPurple`, `AaxionViolet`) | `#8B5CF6` | TV Series, Season/Episode badges, Metadata |
| `StreamerPink` | `#EC4899` | Images / Photo folders |
| `AaxionDanger` | `#EF4444` | Errors, Critical (>90% storage), Destructive actions (`#F87171` foreground on `#EF4444` at 12% alpha) |

### Text Hierarchy
| Token | Hex | Usage |
| :--- | :--- | :--- |
| `TextPrimary` | `#FFFFFF` | Headings, active titles, primary values |
| `TextSlateLight` | `#CBD5E1` | Neutral utility & metadata icon circle tints |
| `TextSecondary` | `#94A3B8` | Subtitles, inactive breadcrumbs, mount points, free-space storage labels |
| `TextTertiary` | `#64748B` | Captions, section headers (`STORAGE`), years/metadata hints |
| `TextMuted` | `#334155` | Subtle separator chevrons (often at 50% alpha) |

---

## 2. User-Selectable Accent Themes (`AccentTheme`)

| ID | Display Name | Primary Hex | Dark Variant Hex |
| :--- | :--- | :--- | :--- |
| `sapphire_blue` *(default)* | Sapphire Blue | `#3B82F6` | `#1D4ED8` |
| `cyber_purple` | Cyber Purple | `#8B5CF6` | `#6D28D9` |
| `emerald_green` | Emerald Green | `#10B981` | `#047857` |
| `amber_gold` | Amber Gold | `#F59E0B` | `#B45309` |
| `crimson_red` | Crimson Red | `#EF4444` | `#B91C1C` |
| `neon_cyan` | Neon Cyan | `#06B6D4` | `#0E7490` |
| `rose_pink` | Rose Pink | `#EC4899` | `#BE185D` |

---

## 3. Icon Pack Themes (`IconPackTheme`)

| ID | Display Name | Visual Style |
| :--- | :--- | :--- |
| `minimal_rounded` *(default)* | Minimal Rounded | Rounded vector glyphs with subtle outline badges |
| `system_filled` | System Filled | High-visibility solid glyphs |
| `outline` | Outline Vector | Crisp contour borders (`folderEmblem` uses tint instead of dark `#0B0B0F` 88%) |
| `cyber_neon` | Cyber Neon | Vibrant neon tints (`#00E5FF` code, `#FF5252` video, `#00E676` audio, `#FF4081` image, `#38BDF8` folders) |

---

## 4. Border Radius Scale (`Shape.kt`)

| Token | Value | Usage |
| :--- | :--- | :--- |
| `CornerRadiusSmall` | `8px` (`8.dp`) | Small tags, rating/season pills, inner icon boxes |
| `CornerRadiusPill` | `12px` (`12.dp`) | Action buttons, tonal buttons, filter pills, grid tiles |
| `CornerRadiusMedium` | `16px` (`16.dp`) | Inset `ActionSectionCard` groups, `2:3` poster cards, thumbnails |
| `CornerRadiusCard` (`CornerRadiusLarge`) | `20px` (`20.dp`) | Elevated detail cards, Bento containers, storage cards |
| `CornerRadiusModal` | `24px` (`24.dp`) | Dialogs, bottom sheets, `FileActionModal` |

---

## 5. Typography (`Type.kt`)

- **UI Sans**: Geometric Sans-Serif (`ModernSans`) — clean weights (`Normal 400`, `Medium 500`, `SemiBold 600`, `Bold 700`).
- **Monospace**: `JetBrains Mono` (`JetBrainsMono`) — mandatory for server URLs, paths, IP addresses, latencies, version/build pills, and code viewer.
  - `CodeStyle`: 12px / line-height 18px
  - `MonoSmall`: 10px / line-height 14px / weight 500 / tracking `0.2px`
  - `MonoMedium`: 12px / line-height 16px / weight 600 / tracking `0.1px`
- **Core UI Scale**:
  - `displayLarge`: 28px Bold (34px lh, `-0.5px` ls)
  - `titleLarge`: 22px Bold (28px lh, `-0.3px` ls)
  - `titleMedium`: 17px SemiBold (24px lh, `-0.2px` ls)
  - `titleSmall`: 14px Medium (20px lh, `0.1px` ls)
  - `bodyLarge`: 15px (22px lh) / `bodyMedium`: 13px (18px lh) / `bodySmall`: 12px (16px lh)
  - `labelLarge`: 13px SemiBold / `labelMedium`: 11px Medium / `labelSmall`: 10px Medium

---

## 6. Glass Brushes & Component Styling Rules

### Gradient Brushes (`GlassBrushes`)
- **`glassSurface(accent, isHighlighted)`**: Vertical gradient from `accent @ 12%` (if highlighted) or `Surface1 (#0A0D12)` down to `#06080B`.
- **`elevatedPopupSurface(accent)`**: Vertical gradient from `accent @ 10%` or `Surface2 (#121721)` down to `Surface1 (#0A0D12)`.
- **`specularBorder(accent)`**: Vertical gradient from `accent @ 40%` (or `White @ 12%`) down to `White @ 4%`.
- **`modalTopLitBorder()`**: Vertical gradient from `AaxionBorderLight (White @ 14%)` down to `White @ 4%`.
- **`brushForTint(tint)`**: Diagonal gradient from `tint @ 22%` (`0,0`) to `tint @ 6%` (`inf,inf`).

### Action Modal & Card Hierarchy
- **Modal Surface**: `SurfaceModalOled (#0D1017)`, `CornerRadiusModal (24px)`, `1px` `modalTopLitBorder()`, bottom `20px` scroll fade (`Transparent -> SurfaceModalOled`).
- **Grouped Cards (`ActionSectionCard`)**: `GlassSurfaceTint`, `1px` `GlassHairline`, `CornerRadiusMedium (16px)`, `10px` vertical gap between cards, `0.75px` `GlassDividerSubtle` between rows.
- **Visual Focus Hierarchy**:
  - Reserve `AccentAmber (#F59E0B)` for the primary video CTA (`Play Video` / `Resume Video`) and IMDb rating badges (`★ 8.6`).
  - Neutral utility/metadata icons (`Video Stats`, `IMDb Metadata`, `Download`, `Copy Stream URL`, `Copy Path`) sit in `38px` circles with `GlassTonalFill`, `1px` `GlassTonalBorder`, and `TextSlateLight (#CBD5E1)` icon tint.
  - Secondary buttons (`Floating Island`, `External Player`) use tonal `CornerRadiusPill (12px)` surfaces (`GlassTonalFill` + `1px` `GlassTonalBorder`).

### File Classification & Media Grid Rules
- **Shell Scripts (`.sh`, `.bash`, `.zsh`, `.fish`)**: Render with `#34D399` emerald/mint `Terminal` icon — **never** use the dark `bash-original.svg` Devicon on dark backgrounds.
- **`.log` vs `.txt`**: `.log` uses `#F59E0B` amber `ReceiptLong` icon with `"LOG"` badge; `.txt` uses `#94A3B8` slate `Article` icon with `"TXT"` badge; `.hprof` uses `#FB7185` rose `BugReport` icon with `"HEAP"` badge.
- **Extensionless Code Files**: Recognize `Makefile`, `GNUmakefile`, `Dockerfile`, `Containerfile`, `Modelfile`, `Gemfile`, `Procfile`, `Vagrantfile`, `Rakefile`, `Brewfile`, `CMakeLists.txt`.
- **Media Grid Alignment**:
  - Posters always use `2:3` aspect ratio (`aspectRatio(2 / 3)`).
  - When a media item has no poster or image loading fails, render a `2:3` glass/gradient placeholder cover with centered movie/TV icon and wrapped title text.
  - Only render the top-right IMDb rating badge when `rating` is non-blank and `!= "N/A"`.
  - When folders appear in a poster directory (`currentDirType != NONE` or directory contains videos), render folders inside a matching `2:3` glass container with category pill (`MOVIES` / `SERIES`) so rows align vertically.
  - Long non-poster filenames in grid cards must stay on **1 line** with middle ellipsis (`text-overflow: ellipsis` / `MiddleEllipsis`) so the extension stays visible without wrapping at `…`.
