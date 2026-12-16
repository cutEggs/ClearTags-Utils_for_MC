<p align="center">
  <img src="mod.png" alt="ClearTags Logo" width="112" />
</p>

<h1 align="center">ClearTags</h1>

<p align="center">
  A lightweight, zero-dependency client-side utility & visual mod for <strong>Minecraft 26.3 (Fabric)</strong>.<br/>
  <sub>by Shinto</sub>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-26.3-52a535?style=flat-square" alt="Minecraft 26.3" />
  <img src="https://img.shields.io/badge/Loader-Fabric-dbd0b4?style=flat-square" alt="Fabric" />
  <img src="https://img.shields.io/badge/Java-25-ed8b00?style=flat-square" alt="Java 25" />
  <img src="https://img.shields.io/badge/License-MIT-blue?style=flat-square" alt="MIT License" />
</p>

---

## Features

All settings live in a native 4-tab GUI (`K`) with zero external UI dependencies.

### Nametags
- **2D Projected Nametags** — Crisp HUD nametags across full entity tracking range, replacing vanilla player tags cleanly.
- **Equipment & Enchants** — Fixed 6-slot gear display (`offhand / armor / main`) with durability bars and compact enchant abbreviations (`P4`, `S5`, `M`, etc.).
- **Player Info** — Toggleable gamemode tag, ping, and dynamic color-graded HP (with absorption).
- **Smart Scaling** — GUI-scale normalized & FOV-compensated auto-scaling with independent near/far sliders (`15%–300%`).
- **Status Awareness** — AntiBot NPC filtering, self-nametag support in Freecam / F5, and muted gray / gray-blue tinting for invisible players.

### Visuals
- **Player ESP** — 5 modes (`Skeleton`, `Hitbox`, `Hitbox Filled`, `Outline`, `Outline Filled`) with wall-piercing rendering, friend highlighting, and invisible player tinting.
- **Tracers** — Smooth distance-gradient tracers (`Red → Yellow → Green`) plus optional light-blue Friend Tracers.
- **SelfShader** — Custom outline / outline+fill shader for first-person hands and held items.
- **Gamma** — Live brightness slider from vanilla `Default` up to `1500%` fullbright without touching `options.txt`.
- **Dropped Item ESP** — Hitbox or custom silhouette outline/fill (`1px–4px`), vivid item-sampled colors, and optional name/count labels.
- **Break Indicator** — Red→Yellow→Green mining progress (`Only Others / Only Self / All`), optional through-walls HUD mode, and a `0.2s` post-break fade-out.

### Social & Utilities
- **Friends System** — Middle-Click Friend (`MCF`), paginated Friend List editor, light-blue nametags/ESP, and Tab list highlighting (light-blue friends + animated Chroma self).
- **Chat Tools** — Chat Reminder (self-ID highlight + bell ding on mentions/whispers), `Alt + Click` copy message, and Infinite Chat (`100,000` lines).
- **F2 Auto-Copy** — Automatically copies screenshots to your system clipboard.
- **Command Shortcuts & Radial Wheel** — 12-slot customizable shortcut grid (`G`) and sleek sector radial wheel (`X`, full movement kept while open) with per-slot stop-move protection and animated Chroma `[ClearTags]` chat feedback.
- **Discord Rich Presence** — Built-in pure-Java Windows RPC showing server/world status, player & dimension, auto server icon, play timer, and customizable App settings.

### QoLs
- **Tool & Crop Protections** — Zero-packet client-side guards against breaking immature crops, hoe-breaking farmland, hoe-tilling, shovel-flattening, axe-stripping logs, axe-scraping/dewaxing copper, and axe-breaking melon/pumpkin stems (plus stem farmland). Hold `Shift` to bypass.
- **Fish Reminder** — Bobber-synced bite alert (bell ding + floating indicator above the hook).
- **Auto Sprint** — Smooth automatic sprint toggle (Freecam-friendly without camera sprint dust).
- **Particle Block ESP** — Highlights particle-emitting blocks (including server fertilizer farmland, custom ores, and ceiling water/lava drips) with color blending, `2s` fade-out, visual particle/block guide, and an `All / Client / Server` wildcard blacklist.

---

## Default Keybinds

| Key | Action |
| :---: | :--- |
| **`K`** | Open ClearTags Settings |
| **`G`** | Open 4×3 Command Shortcuts Grid |
| **`X`** *(Hold)* | Open Command Shortcut Radial Wheel |

Config is saved automatically at `.minecraft/config/cleartags.json`.

---

## Requirements

- **Minecraft**: `26.3`
- **Fabric Loader**: `>= 0.20.1`
- **Fabric API**: `26.3` compatible build
- **Java**: **JDK 25**

---

## Building from Source

```bash
./gradlew build
```

Output jar: `build/libs/cleartags-<version>.jar`

---

## License

MIT License
