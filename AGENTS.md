# ClearTags (Minecraft 26.3 Fabric Client Mod) — Agent Project Guide

This document provides persistent context for AI agents working in this repository.

## 1. Environment & Build Toolchain
- **Minecraft Version**: `26.3` (unobfuscated official Mojang mappings natively — no Yarn mappings)
- **Mod Loader**: Fabric Loader `0.20.1` (`>=0.20.1`), Fabric API `0.169.0+26.3`, Fabric Loom `1.19-SNAPSHOT` (`net.fabricmc.fabric-loom`)
- **Gradle**: Gradle `9.8.2` wrapper (`./gradlew.bat`)
- **Java Version**: **Java 25** (`sourceCompatibility` / `targetCompatibility` / Mixin `compatibilityLevel: JAVA_25`)
  - On this Windows machine, the system `PATH` Java shim may point to JDK 27, so always set `JAVA_HOME` to JDK 25 when building:
    ```powershell
    $env:JAVA_HOME = "C:\Program Files\Java\jdk-25.0.2"
    $env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
    .\gradlew.bat --no-daemon build
    ```
- **Output Artifact**: `build/libs/cleartags-1.0.3.jar` (pure client-side mod, `"environment": "client"` in `fabric.mod.json`)
- **Source Layout**: Split environment source sets (`src/client/java`, `src/client/resources`, `src/main/resources`). All mod Java code lives under `src/client/java/com/cleartags/client/`.

## 2. Critical Minecraft 26.3 API Notes (Avoid Stale 1.20/1.21 APIs!)
Minecraft 26.x introduced major breaking changes compared to 1.21.4 and earlier:
- **No Obfuscation / Mojmap Native**: Use `implementation` (not `modImplementation`) in `build.gradle`.
- **Resource Identifiers**: `net.minecraft.resources.Identifier` (`Identifier.fromNamespaceAndPath(...)`, `Identifier.tryParse(...)`), replacing `ResourceLocation`.
- **SDL3 Input Constants**:
  - `org.lwjgl.glfw.GLFW` is NOT on the classpath. Use `com.mojang.blaze3d.platform.InputConstants` (`InputConstants.Type.KEYBOARD`, `InputConstants.KEY_N`, `InputConstants.isKeyDown(int)`).
  - **CRITICAL**: Mouse button codes follow SDL3 (`MOUSE_BUTTON_LEFT = 1`, `MOUSE_BUTTON_MIDDLE = 2`, `MOUSE_BUTTON_RIGHT = 3`), NOT GLFW's `0/1/2`! Always use `InputConstants.MOUSE_BUTTON_*` constants.
- **HUD & GUI Rendering**:
  - Use `HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, ...)` instead of `HudRenderCallback`.
  - Draw via `GuiGraphicsExtractor` (`fill`, `outline`, `text`, `centeredText`, `item`, `itemDecorations`, `pose()` returning `Matrix3x2fStack`). All colors are **ARGB** (`0xAARRGGBB`).
  - `Screen` uses `extractRenderState(GuiGraphicsExtractor, int, int, float)`, `extractBackground(...)`, `mouseClicked(MouseButtonEvent, boolean)`, `keyReleased(KeyEvent)`.
  - Opening/closing screens uses `Minecraft.gui.setScreen(Screen)` and `Minecraft.gui.screen()` (**DO NOT** use `Minecraft.setScreenAndShow(Screen)` for normal UI — it calls `renderFrame(false)` and causes a 1-frame flash!).
  - Actionbar toast uses `LocalPlayer.sendOverlayMessage(Component)`.
- **Camera & 3D→2D Projection**:
  - `Minecraft.getInstance().gameRenderer.mainCamera()` (NOT `getMainCamera()`).
  - `Camera.getViewRotationMatrix(Matrix4f)` and `Camera.getViewRotationProjectionMatrix(Matrix4f)` are built directly into `Camera` (no `LevelRendererMixin` required).
  - 26.3 uses Reverse-Z (`Projection.getMatrix` swaps near/far), so clip points strictly by `clip.w <= 0.05f` rather than `ndcZ`.
- **Player Rendering**:
  - `PlayerRenderer` was renamed to `AvatarRenderer`.
  - `AvatarRendererMixin` hooks `shouldShowName(Lnet/minecraft/world/entity/Avatar;D)Z` to hide vanilla player nametags only when ClearTags renders that player (preserving vanilla nametags on NPCs filtered by AntiBot).
- **Keybinds**:
  - Register via `net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(...)` with `KeyMapping.Category.register(Identifier)`.

## 3. Codebase Architecture
- `ClearTagsClient.java` — Client entrypoint, registers keybinds (`K` settings, `G` shortcut grid, `X` radial wheel), `ClientTickEvents.END_CLIENT_TICK`, `HudElementRegistry`, and `shouldRenderFor(...)` (handles `enabled`, `showSelf` in Freecam/F5, and `antiBot`).
- `config/ClearTagsConfig.java` — Gson-persisted config at `.minecraft/config/cleartags.json` (versioned via `configVersion = 0` field default so old JSONs migrate cleanly). Stores all toggles, `nearTagScale`/`farTagScale`, `autoSprint`, and 12 `CommandShortcut` slots.
- `render/NametagHudRenderer.java` — Main 2D HUD renderer:
  1. `PlayerEspRenderer` / `PlayerSkeletonRenderer` (lowest layer: smooth exact-pixel Skeleton, wall-piercing Hitbox Outline / Hitbox Filled)
  2. Distance-gradient Tracers (`Red <=6m -> Yellow 24m -> Green >=56m`, crosshair to player body center, supports offscreen/behind-camera direction, skips self)
  3. 2D HUD Nametags (GUI-scale normalized `2.0 / window.getGuiScale()`, FOV-compensated inverse-distance scaling between independent `nearTagScale` at `<=3m` and `farTagScale` at `>=32m`, fixed 6-slot borderless equipment bar `offhand/head/chest/leg/boot/main`, enchantment abbreviations, bordered info box `PlayerID [GM] Ping HP`)
- `render/PlayerTagData.java` — Extracts player name, gamemode tag, ping, HP+absorption color, and fixed 6-slot `ItemStack[]`.
- `render/EnchantmentFormatter.java` — Formats `DataComponents.ENCHANTMENTS` / `STORED_ENCHANTMENTS` into compact abbreviations.
- `render/AntiBotFilter.java` — Filters fake NPCs (UUID v2, missing `PlayerInfo`, blank/space/`§` names).
- `gui/ClearTagsConfigScreen.java` — 4-tab native settings UI with custom flat glass category tab header bar:
  - Tab 1 (`Nametags`): Nametags toggle, Auto Scale, independent Near/Far Size sliders (`15%–300%`), Items, Enchants, Gamemode, Ping, HP, AntiBot, Show Self (Freecam/F5).
  - Tab 2 (`Visuals`): Player ESP (`OFF / SKELETON / HITBOX_OUTLINE / HITBOX_FILLED / OUTLINE_ONLY / OUTLINE_FILLED`), Tracers, SelfShader (`OFF / OUTLINE_ONLY / OUTLINE_FILLED` first-person hand & held-item outline/fill), Gamma slider (`Default` to `1500%` Fullbright), Dropped Item ESP (`OFF / ON / ON + Name`), Style, `Item Color` toggle, shared `Outline Width` (`1px–4px`), Break Indicator (`OFF / ONLY_OTHERS / ONLY_SELF / ALL`), and BreakESP Thru Walls toggle.
  - Tab 3 (`Social`): MCF toggle, Friend Tracers toggle, Show Tab Friends toggle (light-blue friend IDs + animated Chroma self ID in Tab list), Edit Friend List (`FriendListScreen`), Chat Reminder, Alt+Click Copy Chat, Infinite Chat, F2 Auto-Copy Screenshot, Open Command Shortcuts, Discord RPC (`DiscordRpcConfigScreen`), and Stop-Move Buffer slider (`0–4 ticks`).
  - Tab 4 (`QoLs`): Immature Crop Protection (`OFF / HOE_ONLY / ALL`), No Hoe Break Farmland, No Hoe Till, No Shovel Path, No Axe Strip, No Axe Break Melon/Pumpkin Stems, No Axe Scrape Copper (blocks oxidation & dewax while keeping copper doors/trapdoors/chests interactive), Fish Reminder (`OFF / SOUND / TEXT_AND_SOUND`), Auto Sprint, Particle Block ESP toggle, and Particle Blacklist (`ParticleBlacklistScreen`).
- `gui/FriendListScreen.java` — Paginated friend manager (add by player ID / delete button), friends render with light-blue nametag (`0xFF55CCFF`) and optional light-blue tracer.
- `gui/CommandShortcutScreen.java` & `CommandShortcutEditScreen.java` — 4×3 (12-slot) command shortcut grid (`G`) with Left=run, Right=edit, Middle=delete, live item preview, "Use Held Item Icon", and per-slot `stopMovingAfterCommand` release latch.
- `gui/RadialShortcutScreen.java` — Hold `X` transparent radial wheel that shares the shortcuts list, executes on release/left-click (posting local Chroma `[ClearTags]` + Cyan `Used Command` + Dark Orange `"<name>"` chat feedback), cancels in center deadzone/right-click, and keeps full WASD/Jump/Sneak/Sprint movement enabled while open.
- `mixin/AvatarRendererMixin.java` — Suppresses vanilla player nametags for players handled by ClearTags.
- `mixin/KeyMappingMixin.java` — Implements Stop-Move release latch, Auto Toggle Sprint (`options.keySprint.isDown()`), and live movement key pass-through while `RadialShortcutScreen.isOpen()`.
- `mixin/MouseHandlerMixin.java` — Implements MCF (Middle-Click Friend) on `MouseHandler#onButton` with crosshair + 12-block block-occluded raycast targeting.
- `mixin/ScreenshotMixin.java` & `util/ClipboardHelper.java` — Copies F2 screenshots (`Screenshot#lambda$grab$3` after `writeToFile`) to system clipboard as opaque RGB image (AWT + Windows PowerShell headless fallback).
- `mixin/PlayerTabOverlayMixin.java` & `util/TabFriendsHelper.java` — Enhances Tab list display names (`PlayerTabOverlay#getNameForDisplay`), preserving rank prefixes/suffixes/per-char gradients while recoloring friends' IDs light blue (`#55CCFF`) and the local player's own ID with an animated per-character Chroma rainbow gradient.
- `mixin/ChatComponentMixin.java`, `mixin/ChatScreenMixin.java`, `util/ChatReminderHelper.java` — Implements Infinite Chat (`@ModifyConstant` on `100` -> `100_000`), `Alt + Left-Click` copy full original chat message via `GuiMessage.Line#parent()` and `mc.gui.hud.getChat()`, and Chat Reminder (self-ID light-blue highlight + ding sound on mentions and multi-plugin incoming whispers).
- `render/BreakIndicatorRenderer.java`, `mixin/LevelRendererMixin.java`, `mixin/ClientLevelAccessor.java`, `mixin/MultiPlayerGameModeAccessor.java` — Block breaking progress indicator (`OFF / ONLY_OTHERS / ONLY_SELF / ALL`, Red→Yellow→Green, hides vanilla black outline while breaking, plus 0.2s green post-break fade-out including instant-mine blocks): normal mode uses `SubmitNodeCollector.submitShapeOutline` (`RenderTypes.linesDepthBias()`) + `Gizmos.cuboid` fill; optional `Through Walls` mode renders wall-piercing 3D-to-2D projected boxes via `ItemEspRenderer.drawProjectedBox` on the HUD layer.
- `render/ParticleBlockEspRenderer.java`, `mixin/ClientPacketListenerMixin.java`, `mixin/ParticleEngineMixin.java`, `mixin/LavaParticleMixin.java`, `gui/ParticleBlacklistScreen.java`, `gui/ParticlePickerScreen.java` — Particle Block ESP: intercepts un-scattered server particle packet origins (`ClientPacketListener#handleParticleEvent`) and vanilla ambient particles (`ParticleEngine#createParticle`), suppresses `LavaParticle#tick` smoke sparks and everyday action/weather/combat noise, supports server custom ore particles (including wall-face dripping/falling/block-dust particles), blends multiple active particle colors per block with a 2s fade-out, and provides a wildcard block & `particle:<id>` blacklist with a visual icon+name guide/picker (showing recently detected nearby particles).
- `render/ItemEspRenderer.java`, `render/PlayerEspRenderer.java`, `render/ProjectedQuadRenderState.java`, `render/ItemColorResolver.java`, `mixin/MinecraftMixin.java`, `mixin/EntityMixin.java`, `mixin/ItemFeatureRendererMixin.java`, `mixin/GuiGraphicsExtractorAccessor.java` — Supports both Dropped Item ESP and Player ESP (Skeleton, Hitbox Outline/Filled with exact 3D projected trapezoid faces, Outline Only/Filled), customizable `1px–4px` custom PostEffect shader (`assets/cleartags/shaders/post/item_outline.fsh`, zero dark halo, wall-piercing per-entity fill decoded via 3-bit RGB LSB signature `(r&1=0, g&1=1, b&1=0)` so Player ESP, Item ESP, and vanilla glowing entities remain 100% independent in the same frame), optional 2D HUD name+count labels, and vivid high-brightness sampled resource-pack item colors (pure white default).
- `util/FishReminderHelper.java`, `mixin/FishingHookMixin.java` — Pure client-side fishing bite alert (strictly listens to own `FishingHook` `DATA_BITING` `false -> true` sync, immune to fake splashes/nearby players; plays bell ding and optional HUD banner that clears on reel-in).
- `render/SelfShaderRenderer.java`, `mixin/GameRendererMixin.java`, `mixin/FirstPersonHandsAndItemsRendererMixin.java`, `mixin/SubmitNodeCollectionMixin.java` — First-person hand & held-item outline/fill post-processing using a dedicated offscreen `TextureTarget` and ClearTags' `item_outline.fsh` PostChain (supports bare arms + main/offhand items, `Item Color` tinting, and `Outline Width 1px–4px`).
- `mixin/LightmapRenderStateExtractorMixin.java` — Live Gamma brightness override (`0% Default` to `1500% Fullbright`) without mutating vanilla `options.txt`.
- `util/DiscordRpcManager.java` & `gui/DiscordRpcConfigScreen.java` — Pure-Java Windows Discord Rich Presence client over `\\.\pipe\discord-ipc-0..9` (zero external DLLs): shows `Playing on <ip>` / `Singleplayer` / `Main Menu`, `<Player> · <Dimension>`, automatic multiplayer server icon via `api.mcsrvstat.us/icon/<ip>` with default fallback, small icon + `ClearTags by Shinto <version>`, and world/server elapsed timer.
- `util/CropProtectionHelper.java` & `mixin/MultiPlayerGameModeMixin.java` — Prevents breaking immature crops, hoe-breaking farmland, axe-breaking melon/pumpkin stems (and the farmland directly underneath them), hoe-tilling, shovel-flattening, axe-stripping logs, and axe-scraping/dewaxing copper blocks (all bypassed by sneaking; right-click uses `InteractionResult.FAIL` to prevent abnormal offhand fallthrough; keeps copper doors/trapdoors/chests openable).

## 4. User Preferences & Conventions
- Language: Respond to the user in **Traditional Chinese (繁體中文)**; keep both `zh_tw.json` and `en_us.json` in sync for all UI strings.
- Zero external mod dependencies (no ModMenu / Cloth Config required — keep native Minecraft screens and Gson config).
- Mod icon source is `mod.png` at project root, copied to `src/main/resources/assets/cleartags/icon.png`.
- Never run `git push` unless the user explicitly asks.
