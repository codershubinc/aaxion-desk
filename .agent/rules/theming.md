# AaxionDesk — Obsidian Flagship Design System Rules

This document is the binding theming contract for all UI code in `desktopApp/src/main/kotlin/com/codershubinc/aaxion_desk/`. Every new screen, modal, widget, and refactor MUST follow these rules.

---

## 1. Source of Truth (`ui/theme/`)

All color, shape, typography, and accent literals live exclusively in:
- `desktopApp/src/main/kotlin/com/codershubinc/aaxion_desk/ui/theme/Color.kt`
- `desktopApp/src/main/kotlin/com/codershubinc/aaxion_desk/ui/theme/Shape.kt`
- `desktopApp/src/main/kotlin/com/codershubinc/aaxion_desk/ui/theme/Type.kt`
- `desktopApp/src/main/kotlin/com/codershubinc/aaxion_desk/ui/theme/Theme.kt`

### A. Surface & Canvas Hierarchy
- `AaxionBg` (`#000000`): True AMOLED black root canvas, scaffolds, empty/root backgrounds.
- `Surface1` (`#0A0D12`): Primary cards, containers, grouped sections, sidebar rails.
- `Surface2` (`#121721`): Nested interactive pills, popup/context menus, icon buttons, inactive toggles.
- `Surface3` (`#121721` @ `88%`): Floating HUD bars, quick action sheets, translucent overlays.
- `SurfaceSheetSolid` (`#0F141C`): Solid modal sheets / drawers.
- `SurfaceModalOled` (`#0D1017`): Deep OLED dialog / modal surfaces.
- `GlassSurfaceHigh` (`#181F2C`): Elevated hover/focus states on desktop clickable cards.
- Feature surface tokens: `MiniPlayerBg`, `MusicSpotlightDark`, `MusicQuickCardBg`, `MusicCardContainerBg`, `MusicSplitTrayBg`, `MediaPosterBg`, `MediaPosterDark`, `MediaScrimBase`, `MediaCardScrim`, `ViewerSurfaceDark`, `VideoHudBg`, `VideoHudOverlayBg`, `FileIconBadgeDark`, `FileGridSurface`, `ScrimDark`.

### B. Borders, Fills & Dividers
- `GlassHairline` / `AaxionBorder` (`White @ 7%`), `AaxionBorderLight` (`White @ 14%`).
- `GlassSurfaceTint` (`White @ 4%`), `GlassTonalFill` (`White @ 7%`), `GlassTonalBorder` (`White @ 10%`), `GlassDividerSubtle` (`White @ 6%`).
- Music tokens: `MusicSearchFill` (`White @ 6%`), `MusicCardBorder` (`White @ 8%`), `MusicBorderSubtle` (`White @ 10%`), `MiniPlayerBorder` (`White @ 12%`).
- Specular brushes: `GlassBrushes.glassSurface(accent, isHighlighted)`, `GlassBrushes.elevatedPopupSurface(accent)`, `GlassBrushes.specularBorder(accent)`, `GlassBrushes.modalTopLitBorder()`.

### C. Active Accent & Semantic Colors
- **Dynamic User Accent:** Always read `LocalAccentColor.current` (or `AaxionTheme.accent`) for primary CTA fills, active tabs/chips, sliders, focus outlines, progress bars, active sidebar highlights, and hovered/selected menu rows.
- **Exception:** Extracted album-art colors (`ArtworkColorExtractor`) are allowed ONLY for decorative ambient radial glows or passive album glow rings — never on interactive buttons, menus, dialogs, or transport controls.
- **Semantic Status Colors (non-accent states only):**
  - `AccentPrimary` / `AaxionPrimary` (`#3B82F6`)
  - `AccentEmerald` / `AaxionSuccess` (`#10B981`)
  - `AccentAmber` / `AaxionWarning` (`#F59E0B`)
  - `AccentViolet` / `AaxionViolet` (`#8B5CF6`)
  - `AaxionDanger` (`#EF4444`)
  - Badges: `ImdbGold`, `MediaRatingGold`, `BadgePurpleText`, `InfoBlueSoft`, `SuccessGreenSoft`, `ToastWarmCoral`.
- Domain palettes: Use `FilePalette` (file/folder classifier icons) and `SyntaxPalette` (code syntax highlighting & language badges).

### D. Text Hierarchy
- `TextPrimary` (`#FFFFFF`), `TextSlateLight` (`#CBD5E1`), `TextOverviewLight` (`#D6DCE5`), `TextSecondary` (`#94A3B8`), `TextTertiary` (`#64748B`), `TextMuted` (`#334155`), `MusicTextMuted` (`White @ 55%`), `MusicTextSecondary` (`White @ 60%`).

### E. Border Radius Scale (`Shape.kt`)
Never write `RoundedCornerShape(<number>.dp)` or `RoundedCornerShape(50)` outside `ui/theme/Shape.kt`. Use `CircleShape` or:
- `CornerRadiusMicro` (`2.dp`), `CornerRadiusBar` (`3.dp`), `CornerRadiusTiny` (`4.dp`), `CornerRadiusBadge` (`5.dp`), `CornerRadiusCompact` (`6.dp`), `CornerRadiusSmall` (`8.dp`), `CornerRadiusBadgeMedium` (`9.dp`), `CornerRadiusChip` (`10.dp`), `CornerRadiusPill` (`12.dp`), `CornerRadiusCardCompact` (`14.dp`), `CornerRadiusMedium` (`16.dp`), `CornerRadiusHero` (`18.dp`), `CornerRadiusCard` / `CornerRadiusLarge` (`20.dp`), `CornerRadiusSearchPill` (`22.dp`), `CornerRadiusModal` (`24.dp`), `CornerRadiusIsland` (`26.dp`), `CornerRadiusSheetLarge` (`28.dp`).

### F. Typography (`Type.kt`)
- `ModernSans` for UI headings, labels, menus, navigation, and cards.
- `JetBrainsMono` paired with `fontFeatureSettings = "tnum"` for durations, counters, IPs, ports, bitrates, audio/video specs, percentages, and file sizes.

---

## 2. Mandatory Design System Components (`ui/components/GlassComponents.kt`)

| Element | Required Component | Strictly Forbidden |
|---|---|---|
| Cards & Sections | `GlassCard` / `AaxionCard` / `InsetGroupedGlassCard` + `InsetGlassDivider` | Raw `Card` / arbitrary hardcoded dark grays |
| Buttons | `GlassButton` / `GlassTonalButton` (`accentColor = LocalAccentColor.current`) | Unstyled Material3 `Button`, `OutlinedButton`, `TextButton` |
| Icon Buttons | `GlassPillIconButton` (`CornerRadiusPill`, `GlassBrushes.specularBorder`) | Arbitrary mismatched `FilledTonalIconButton` borders |
| Popup / Context Menus | `GlassContextMenu` + `GlassMenuDivider` | Default white/unstyled M3 `DropdownMenu` |
| Modals / Dialogs | `GlassDialog` with `GlassButton` actions | Raw `AlertDialog` |
| Section Headers | `SectionHeader` (`11.sp`, `TextTertiary`, `1.0.sp` tracking) | Inconsistent ad-hoc uppercase section titles |

---

## 3. Strict Enforcement Rules

1. **Zero Hardcoded Hex Colors:** Never use `Color(0x...)` outside `ui/theme/Color.kt`.
2. **Zero Hardcoded Corner Radii:** Never use `RoundedCornerShape(<number>.dp)` or `RoundedCornerShape(50)` outside `ui/theme/Shape.kt`.
3. **Tokenized Spacing & Compact Layouts:** Group repeated paddings, gaps, border widths, and compact control sizes into screen/module spacing constants instead of scattering magic `dp` literals; fold related endpoints (like Fallback Tunnel) into the endpoints list and move infrequent URL/tunnel edits into `GlassDialog` popups rather than cluttering cards with permanent inputs.
4. **Zero Idle Infinite Animations:** Never leave `rememberInfiniteTransition` running on idle cards, equalizers, waveforms, or resting chrome. (Transient loading indicators/shimmers only.)
5. **Artwork Aspect Ratio Constant:** Use `1.0f` consistently for square music artwork across grids, spotlights, mini-player, Top Tracks, and Immersive stage.
6. **Pre-Open State Hydration:** Pass persistent toggle states synchronously on initial composition (`collectAsState(initial = ...)`) to prevent layout jumps or flicker.

### 6. Popups, Options Menus & Submenus (`Obsidian Flagship` Pattern)
- **Opaque OLED Popups & Modals:** Never rely on translucent `elevatedPopupSurface` over video/artwork; use solid **`SurfaceModalOled`** + `CornerRadiusModal` + **`GlassBrushes.modalTopLitBorder()`**, an accented `28.dp` `CornerRadiusSmall` header icon badge, and `GlassPillIconButton(tint = TextSlateLight)` + `.pointerHand()`.
- **Spec Lists & Compact Cards:** Put key-value technical/metadata rows inside **`InsetGroupedGlassCard`** with **`InsetGlassDivider`**, wrap pill rows in **`FlowRow`**, and size drawer/sheet media cards compactly for available space.
- **Options Menus & Expandable Submenus:** Use `GlassContextMenu` + `GlassMenuDivider` for quick dropdowns; group rich option items inside **`InsetGroupedGlassCard`** / `ActionSectionCard` with `InsetGlassDivider`; and build submenus as inline `AnimatedVisibility` accordions inside the grouped card (triggered by a row with `JetBrainsMono` status pill + `ExpandLess`/`ExpandMore` chevron) or focused `GlassDialog` forms using `GlassButton` / `GlassTonalButton` actions.

See also modular rules in `.agents/rules/` (`theming.md`, `architecture-and-state.md`, `networking-and-telemetry.md`).

---

## 4. Mandatory Post-Edit Audit Command

Before completing any UI task, run:

```bash
rg -n "Color\(0x|RoundedCornerShape\([0-9]" desktopApp/src/main/kotlin --glob '!**/ui/theme/**'
./gradlew :core:test :desktopApp:test --no-configuration-cache
```

The `rg` check must return **0 hits** and all tests must pass.
