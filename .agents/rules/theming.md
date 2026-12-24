---
description: AaxionDesk Obsidian Flagship theming, tokens, design system components, and UI compactness rules.
---

# AaxionDesk UI & Theming Guardrails

All UI components added or modified in `desktopApp/src/main/kotlin/com/codershubinc/aaxion_desk/` **must** strictly follow the **Aaxion Obsidian Flagship Design System** defined in `ui/theme/` and `ui/components/GlassComponents.kt`. Do **not** invent ad-hoc button styles, raw Material3 popups, hardcoded colors, hardcoded corner radii, or scattered magic spacing literals.

---

## 1. Mandatory Theme Tokens (`ui/theme/`)

- **Background Canvas (`Color.kt`):** Always use `AaxionBg` (`#000000` AMOLED true black) for root windows, scaffolds, and overlays — zero white flashes on navigation transitions or modals.
- **Surfaces (`Color.kt`):**
  - Primary cards & containers: `Surface1`, `GlassCard`, or `GlassBrushes.glassSurface(...)`
  - Interactive pills, inputs, icon buttons, popup menus: `Surface2` / `GlassBrushes.elevatedPopupSurface(...)`
  - Modals, drawers, overlays: `SurfaceSheetSolid`, `SurfaceModalOled`, `Surface3`, `GlassSurfaceHigh`
- **Borders & Dividers:** Always use `GlassBrushes.specularBorder(...)`, `GlassBrushes.modalTopLitBorder()`, and `GlassHairline` (`GlassDividerSubtle`).
- **Active Accent Color (`Theme.kt`):**
  - Always read **`LocalAccentColor.current`** (or `AaxionTheme.accent`) for buttons, active sidebar/tab highlights, toggles, sliders, progress bars, and hovered/selected menu rows.
  - **Artwork Palette Rule:** Extracted album-art palettes (`ArtworkColorExtractor`) are strictly for decorative ambient radial glows and passive artwork rings — **never** on interactive buttons, top bar toggles, popup menus, dialogs, or transport controls.
- **Semantic Status Colors:** Use `AccentPrimary` / `AaxionPrimary`, `AccentEmerald` / `AaxionSuccess`, `AccentAmber` / `AaxionWarning`, `AccentViolet` / `AaxionViolet`, `AaxionDanger`, `ImdbGold`, `MediaRatingGold`, `BadgePurpleText`, `InfoBlueSoft`, `SuccessGreenSoft`, `ToastWarmCoral`, `FilePalette`, and `SyntaxPalette`.
- **No Magic Literals Outside `ui/theme/`:**
  - **NEVER** hardcode `Color(0x...)` inside `desktopApp/src/main/kotlin` outside `ui/theme/Color.kt`.
  - **NEVER** hardcode `RoundedCornerShape(X.dp)` or `RoundedCornerShape(50)` outside `ui/theme/Shape.kt`; always use `CircleShape` or `CornerRadius*` constants (`CornerRadiusMicro`, `CornerRadiusBar`, `CornerRadiusTiny`, `CornerRadiusBadge`, `CornerRadiusCompact`, `CornerRadiusSmall`, `CornerRadiusBadgeMedium`, `CornerRadiusChip`, `CornerRadiusPill`, `CornerRadiusCardCompact`, `CornerRadiusMedium`, `CornerRadiusHero`, `CornerRadiusCard`, `CornerRadiusLarge`, `CornerRadiusSearchPill`, `CornerRadiusModal`, `CornerRadiusIsland`, `CornerRadiusSheetLarge`).
  - **Tokenize Spacing:** Group repeated paddings, gaps, border widths, and compact control sizes into screen/module spacing constants rather than scattering magic `dp` literals.
- **Typography (`Type.kt`):** `ModernSans` for UI headings, labels, navigation, and menus; `JetBrainsMono` with `fontFeatureSettings = "tnum"` for telemetry, latencies, IPs, ports, timestamps, audio/video specs, and file sizes.

---

## 2. Mandatory Design System Components (`ui/components/GlassComponents.kt`)

| UI Element | Required Component / Pattern | Forbidden Pattern |
|---|---|---|
| **Cards & Sections** | `GlassCard` / `AaxionCard` / `InsetGroupedGlassCard` + `InsetGlassDivider` | Plain `Card` / arbitrary hardcoded dark grays |
| **Buttons** | `GlassButton` / `GlassTonalButton` (`accentColor = LocalAccentColor.current`) | Unstyled Material3 `Button`, `OutlinedButton`, `TextButton`, or ad-hoc `Row`/`Box` buttons |
| **Icon Buttons** | `GlassPillIconButton` (`CornerRadiusPill`, `GlassBrushes.specularBorder`) | Ad-hoc mismatched icon containers |
| **Popup Menus** | `GlassContextMenu(...)` + `GlassMenuDivider()` | Default white/unstyled M3 `DropdownMenu` |
| **Dialogs** | `GlassDialog(...)` with `GlassButton` actions | Raw `AlertDialog(...)` |
| **Section Headers** | `SectionHeader(...)` | Inconsistent ad-hoc uppercase section titles |

---

## 3. Popups, Options Menus & Submenus (`Obsidian Flagship` Pattern)

### 3.1 Popups, Player Overlays & Nested Spec Lists
- **Opaque OLED Modal Surface:** Never rely on translucent gradients (`GlassBrushes.elevatedPopupSurface` starts at `10%` alpha over live frames) for popups or dialogs floating over video/artwork. Always use opaque **`SurfaceModalOled`** with `CornerRadiusModal` (or `CornerRadiusMedium` for compact popups) and **`GlassBrushes.modalTopLitBorder()`** (or `GlassBrushes.specularBorder(accentColor)` for active callouts).
- **Standard Popup Header:** Use a `28.dp` tinted icon badge (`CornerRadiusSmall`, `accentColor.copy(alpha = 0.14f)` bg + `0.35f` border), `TextPrimary` `ModernSans` SemiBold title, and `GlassPillIconButton(tint = TextSlateLight)` + `.pointerHand()` for closing.
- **Spec Lists Instead of Mini-Boxes:** Group key-value metadata/telemetry rows inside **`InsetGroupedGlassCard(cornerRadius = CornerRadiusMedium)`** separated by **`InsetGlassDivider(startIndent = 12.dp)`** (`ModernSans` `TextSecondary` labels, `JetBrainsMono` `TextPrimary`/`TextSlateLight` values). Wrap tag/codec pills in **`FlowRow`** so narrow windows never clip horizontally.
- **Space-Aware Drawer/Sheet Cards:** In constrained side drawers/sheets, size movie/media list cards compactly for the viewport rather than reusing full-bleed wall poster dimensions.

### 3.2 How to Build Options Menus & Expandable Submenus
- **Lightweight Context Menus:** Always use **`GlassContextMenu(...)`** + **`GlassMenuDivider()`** (`Surface2` + `GlassBrushes.specularBorder(...)` + `CornerRadiusPill`, every clickable item with `.pointerHand()`). Never use raw Material3 `DropdownMenu`.
- **Rich Options Modals & Submenus:**
  - Host inside `SurfaceModalOled` + `GlassBrushes.modalTopLitBorder()` + `CornerRadiusModal` (`GlassDialog` or anchored modal box).
  - Group menu actions inside **`InsetGroupedGlassCard`** / `ActionSectionCard` separated by **`InsetGlassDivider`** (`startIndent = 12.dp–14.dp`), with leading tinted icon badges, `TextPrimary` `ModernSans` labels, optional `TextSecondary` subtitles, and `.pointerHand()`.
  - Trigger expandable inline submenus cleanly from a grouped row (leading icon + label + live `JetBrainsMono` status pill + trailing `ExpandLess`/`ExpandMore` chevron), revealing submenu controls inside the **same card** below an `InsetGlassDivider` via `AnimatedVisibility`, or opening a focused `GlassDialog` for multi-field forms (e.g., custom IMDb ID, manual server/tunnel URL).
  - Use **`GlassButton` / `GlassTonalButton`** (`accentColor = LocalAccentColor.current`) for submenu actions — never bespoke clickable boxes.

---

## 4. UI Simplification, Branding & Artwork Discipline

- **Eliminate Visual Clutter & Repetition:** Do not repeat server-name prefixes across every route/endpoint row; fold related routes cleanly (e.g., Fallback Tunnel row inside Endpoints & Routes with a Settings dialog trigger) and move infrequent manual URL / tunnel editing inputs into `GlassDialog` popups instead of permanently occupying screen height.
- **Zero Idle Infinite Animations:** Never leave `rememberInfiniteTransition` running on idle cards, waveforms, or resting chrome (transient loaders/shimmers only).
- **Custom Branding & Artwork Ratio:** Use `AaxionBrandIcon` (custom dynamic `A` icon with cuts) and `AaxionBrandHeader` (route-contextual branding with music note badge for music), and apply `1.0f` consistently for square music artwork across grids, spotlights, mini-player, Top Tracks, and immersive views.
