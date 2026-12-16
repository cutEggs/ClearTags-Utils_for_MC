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

All options are configured via a native 4-tab GUI (`K`) with zero external UI dependencies.

### Nametags
- **2D Nametags** — Full-range HUD projection with auto-scaling (`15%–300%`), AntiBot, and Freecam/F5 self-tag support.
- **Gear & Stats** — 6-slot equipment with enchant tags, gamemode, ping, and color-graded HP.
- **Status Tints** — Light-blue for friends; muted gray / gray-blue for invisible players.

### Visuals
- **Player ESP & Tracers** — `Skeleton`, `Hitbox`, `Hitbox Filled`, `Outline`, `Outline Filled`, plus distance-gradient & friend tracers.
- **SelfShader & Gamma** — First-person hand/item outline+fill shader and live fullbright slider (`Default–1500%`).
- **Dropped Item ESP** — Hitbox or silhouette outline/fill (`1px–4px`), item-sampled colors, and optional name labels.
- **Break Indicator** — Red→Green mining progress, optional through-walls view, and `0.2s` post-break fade-out.

### Social & Utilities
- **Friends & Tab** — Middle-Click Friend (`MCF`), Friend List UI, and Tab list highlighting (light-blue friends + Chroma self).
- **Chat & Screenshots** — Chat mention/whisper reminder, `Alt + Click` copy, Infinite Chat, and F2 auto-copy to clipboard.
- **Command Shortcuts** — 12-slot grid (`G`) and sector radial wheel (`X`) with stop-move protection and Chroma chat feedback.
- **Discord RPC** — Built-in pure-Java Windows Rich Presence with auto server icon, dimension, and play timer.

### QoLs
- **Zero-Packet Guards** — Protects immature crops, farmland, melon/pumpkin stems, logs, grass paths, and copper (`Shift` to bypass).
- **Fish Reminder & Auto Sprint** — Bobber-synced bite alert and Freecam-safe auto sprint.
- **Particle Block ESP** — Highlights particle blocks (fertilized farmland, custom ores, ceiling drips) with an `All / Client / Server` blacklist.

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
