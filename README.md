# Nosa Panel

Nosa Panel (`apochacks`) is a client-side utility mod for Minecraft Forge 1.20.1, built with a focus on low frame-time overhead, clean Mixin isolation, and compatibility with heavy modpacks (Embeddium, Oculus, TacZ, and Create).

## Version Support

* **Tested:** Minecraft `1.20.1` — Forge `47.3.0` (built with Java 17 and Mixin 0.8.5). Also launched on Forge `47.4.x` (47.4.32) with Embeddium and Oculus present.
* **Potentially compatible (untested):** Other Forge `1.20.1` builds in the `47.2.x`–`47.4.x` range.
* **Not supported:** `1.20.2+`, `1.21.x`, Fabric, Quilt, or NeoForge. Mixin targets and Mojang mappings are locked to 1.20.1.

## Features

All 38 modules are registered through `ModuleManager` using an `IdentityHashMap` for constant-time lookup, and every new combat, movement, or Mixin-backed module defaults to **disabled**.

### Combat
* **HostileKillAura** — Targets hostile entities with configurable reach, delays, and automatic ranged-mod exclusion (`tacz`).
* **TriggerBot** — Attacks hostile entities under the crosshair with cooldown sync, crit-only toggle, and weapon filtering.
* **CritAssist** — Hop and Packet crit modes for hostile targets.
* **Velocity** — Scales horizontal, vertical, and explosion knockback independently.
* **AutoArmor** — Scores and swaps armor safely via delayed inventory clicks, with an option to avoid unequipping non-armor items (backpacks, Elytra).
* **AutoTotem** — Keeps a Totem of Undying in the offhand (`Always` or `BelowHP` mode) using safe offhand swaps.
* **Surround** — Places solid blocks on the four cardinal offsets around your feet at a locked Y plane.
* **AutoWeapon** — Switches to the best melee weapon when engaging.

### Movement
* **Sprint** — Legit and Omni sprint modes.
* **ScaffoldBridge** — Predictive block placement with `KeepY` / `SameY` support and optional `Tower` mode. No forced camera rotation or Shift-key hijacking.
* **SafeWalk** — Prevents walking off edges without interfering while jumping or airborne.
* **NoSlow** — Reduces item-use slowdown while respecting ranged-mod namespaces.
* **NoFall** — Spoofs `onGround` in `sendPosition` above a configurable fall distance (leave disabled when using `AutoClutch`).
* **Spider** — Climbs vertical walls on contact.
* **Jesus** — `Solid` and `Bounce` water/lava surface movement (hold Shift to dive).
* **Blink** — Queues outgoing `ServerboundMovePlayerPacket` traffic up to a configurable limit and flushes on disable/logout (clears and disables on level unload).
* **StepAssist** / **AutoClutch** — Step height adjustment and automated water-bucket fall recovery.

### Render
* **HostileESP** & **ItemESP** — Shader-safe 2D projected boxes and cached labels with distance/count caps.
* **OreESP** — Uses `OreScanner` with primitive `fastutil` collections, chunk-radius eviction, and single-pass scratch maps.
* **ContainerSpawnerESP** — Cached chest, barrel, furnace, and spawner highlighting with radial sorting from the player.
* **Tracers** — Bounded hostile tracers using reusable primitive arrays.
* **Trajectories** — Projectile path prediction for bows, crossbows, tridents, pearls, potions, snowballs, and eggs.
* **TargetHud** — Animated target display with ID-based lookup and a 120 ms grace window.
* **FreeLook** — Independent camera orbit (first-person and third-person back/front) with guards against conflicting Freecam mods.
* **Fullbright** & **NoBlinds** — Gamma lightmap override and Blindness/Darkness fog guards compatible with Oculus/Iris.

### Misc
* **FastPlace** — Clamps `rightClickDelay` after `startUseItem()` (defaults to blocks only).
* **Timer** — Clamps client tick speed between `0.25x` and `2.5x`, restoring `1.0x` on disable, reset, or panic.
* **AutoReplenish** — Refills low hotbar stacks from the main inventory with cursor-safe clicks.
* **ChestStealer** — Delayed `QUICK_MOVE` transfers for chests and shulker boxes with inventory-space checks.
* **HudOverlay** — Cached, animated ArrayList, horde counter, and `F8` soft-hide fade.
* **QuickWhitelist** — In-game entity whitelist/blacklist management.

## Controls

* **Right Shift** — Open/close Nosa Panel (ClickGUI)
* **F8** — Soft Hide HUD and overlays
* **F10** — Panic (disables modules, restores Timer speed, clears Blink queue)

## Building from Source

Requires **JDK 17**.

```bash
git clone <repo-url>
cd ZombieMenu
./gradlew clean build
```

On Windows PowerShell:

```powershell
.\gradlew.bat clean build
```

The compiled mod JAR is written to `build/libs/apochacks-1.0.0.jar`. Drop it into your Forge `1.20.1` `mods/` folder.

## Technical Notes

* **Mixin Layout:** All 11 client Mixins live in `com.nosaki.apochacks.mixin` and are registered in `apochacks.mixins.json` (`JAVA_17`, `defaultRequire: 1`). Shared duck interfaces (`MinecraftTimerAccess`, `TimerSpeedAccess`) are isolated in the sibling package `com.nosaki.apochacks.access` to prevent `IllegalClassLoadError`.
* **Oculus / Iris:** `ApocMixinPlugin` enables shader uniform guards (`OculusLegacyUniformsMixin`, `OculusModernUniformsMixin`) only when Iris/Oculus classes are detected on the classpath.
* **Memory & GC:** `RenderBatch2D` discards/releases empty `RenderedBuffer` objects and resets OpenGL state in `finally` blocks. ESP caches are bounded and trimmed, and hot render paths avoid per-frame `ArrayList` or `ChunkPos` allocations.
* **Recommended JVM Flags (16 GB system RAM):**
  ```text
  -XX:+UseG1GC -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 -XX:MaxGCPauseMillis=50 -XX:G1HeapRegionSize=32M
  ```

## Known Quirks

* `NoFall` and `AutoClutch` should not be enabled at the same time.
* `Timer` speeds above `1.0x` are intended for singleplayer; multiplayer servers with movement checks will flag or rubberband you.
* `Blink` only queues `ServerboundMovePlayerPacket` traffic, so interacting with blocks or entities while far from your queued position can desync server state.
* In `HostileKillAura`, reach is clamped to `ForgeMod.ENTITY_REACH` (`3.0` blocks in vanilla survival).