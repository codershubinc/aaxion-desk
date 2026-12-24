# AaxionDesk — Agent Instructions (`AGENT.md`)

All AI coding agents working in this repository **must** read and follow the rules in **`.agents/`** before designing, writing, or modifying any code.

## Binding Project Rules (`.agents/`)

Read these files in order at the start of any task:

1. **[`.agents/RULE.md`](.agents/RULE.md)** — Master project guardrails covering Obsidian Flagship UI rules, Compose Desktop UX, `:core` separation, playback telemetry, and Git conventions.
2. **[`.agents/rules/theming.md`](.agents/rules/theming.md)** — Obsidian Flagship theme tokens (`AaxionBg`, `Surface1`/`Surface2`/`SurfaceModalOled`, `CornerRadius*`, `ModernSans`/`JetBrainsMono`, `LocalAccentColor`), reusable design-system components (`GlassButton`, `GlassTonalButton`, `GlassPillIconButton`, `InsetGroupedGlassCard`, `InsetGlassDivider`, `GlassContextMenu`, `GlassDialog`), `.pointerHand()` affordances, and strict rules for **popups, options menus, and expandable submenus**.
3. **[`.agents/rules/architecture-and-state.md`](.agents/rules/architecture-and-state.md)** — Strict `:core` vs `:desktopApp` boundaries, JmDNS/LAN route discovery, shared in-memory `StateFlow` state, responsive multi-pane player layouts, and modularization.
4. **[`.agents/rules/networking-and-telemetry.md`](.agents/rules/networking-and-telemetry.md)** — Server route ranking, URL/token safety (never persist `?tkn=` or host URLs), offline cache, elapsed playback telemetry, and lightweight chunked REST/WS sync.

> **Ignore Scratch / Plan / Todo Files:** Do **not** treat temporary todo lists, update logs, or plan scratchpads (`*todo*`, `*to_be_implemented*`, `*plan*`, `*update*`, `.agents/scratch/`, `.agents/tmp/`) as active project rules; only `.agents/RULE.md` and `.agents/rules/*.md` are authoritative.

## Mandatory Pre-Completion Audit

Before finishing any code or UI task, run:

```bash
rg -n "Color\(0x|RoundedCornerShape\([0-9]|DropdownMenu\(" desktopApp/src/main/kotlin --glob '!**/ui/theme/**' --glob '!**/ui/components/**'
./gradlew :core:test :desktopApp:test --no-configuration-cache
```
