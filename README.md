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
- **2D Nametags** — Detailed Player INFO Shows on Nametags.
                    Shows armor, items, ping, gamemode, HP and more......
### Visuals
- **Better Player Rendering & SelfShaders** — Looks Cool!
- **Gamma** — From 0% default to 1500% fullbright. 
- **Dropped Item Redering** — Cool Shader on items with item-sampled colors, and optional name labels.
- **Break Indicator** — Red→Green mining progress is much more visible!

### Social & Utilities
- **Friends & Tab** — Friend List UI, and Tab list highlighting.
- **Chat & Screenshots** — Chat mention/whisper reminder, `Alt + Click` copy message, Infinite Chat, and F2 Screenshot auto-copy.
- **Command Shortcuts** — 12-slot grid (`G`) and sector radial wheel (`X`) to use commands faster!
- **Discord RPC** — "Just DC RPC"

### QoLs
- **Zero-Packet Guards** — Protects immature crops, farmland, melon/pumpkin stems, logs, grass paths, and copper.
- **Fish Reminder** — Bobber-synced bite alert.
- **Auto Sprint** — Free your sprint Keybind!!!
- **Particle Block ESP** — Highlights particle blocks (fertilized farmland, custom ores, ceiling drips) with an `All / Client / Server` blacklist.

---

## Default Keybinds

| Key | Action |
| :---: | :--- |
| **`K`** | Open ClearTags Settings |
| **`G`** | Open 4×3 Command Shortcuts Grid |
| **`X`** *(Hold)* | Open Command Shortcut Radial Wheel |

Config `.minecraft/config/cleartags.json`.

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
