<p align="center">
  <img src="pulseopt-avatar.png" width="144" height="144" alt="PulseOpt Icon" />
</p>

<h1 align="center">⚡ PulseOpt</h1>

<p align="center">
  <strong>134 unique, zero-overlap engine-level FPS, frame-time &amp; TPS optimizations for Minecraft 26.2 (Fabric)</strong><br/>
  <em>Bytecode-audited across 66 popular Fabric 26.2 mods — stacks cleanly with Sodium, Iris, Lithium, C2ME, ModernFix, ImmediatelyFast, EntityCulling, MoreCulling, BetterBlockEntities, AsyncParticles, Lomka, ZakoOpt, ApexBoost &amp; more.</em>
</p>

<p align="center">
  <a href="https://github.com/Timyr1543/PulseOpt/releases"><img src="https://img.shields.io/badge/Version-0.1.1--alpha-22d3ee?style=for-the-badge" alt="Version 0.1.1-alpha" /></a>
  <img src="https://img.shields.io/badge/Minecraft-26.2%20Fabric-34d399?style=for-the-badge" alt="Minecraft 26.2 Fabric" />
  <img src="https://img.shields.io/badge/Mixins-134%20Unique-818cf8?style=for-the-badge" alt="134 Unique Mixins" />
  <img src="https://img.shields.io/badge/Java-25%2B-fbbf24?style=for-the-badge" alt="Java 25+" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-94a3b8?style=for-the-badge" alt="MIT License" /></a>
</p>

<p align="center">
  <a href="https://github.com/Timyr1543/PulseOpt/releases">📦 Releases</a> ·
  <a href="https://modrinth.com/mod/pulseopt">🟢 Modrinth</a> ·
  <a href="https://github.com/Timyr1543/PulseOpt/issues">🐛 Report a Bug</a> ·
  <a href="#-русский">🇷🇺 Русская версия</a>
</p>

---

## 🇬🇧 English

**PulseOpt** is an open-source, engine-level **FPS, frame-time (1% / 0.1% Low) & TPS optimization mod** built natively for **Minecraft 26.2 (Fabric / Java 25)**.

Instead of duplicating mixins that Sodium, Lithium, ImmediatelyFast, or other optimization mods already implement, every single mixin in PulseOpt (`134` total: **`31` common + `103` client**) targets **untouched vanilla CPU, GPU, and allocation bottlenecks** — without downgrading your vanilla video settings.

> ⚠️ **Early Alpha (`0.1.1-alpha`)**  
> PulseOpt is under active development. **Bug reports, crash logs, mod compatibility reports, and feedback are very welcome!** Please open an [Issue](https://github.com/Timyr1543/PulseOpt/issues) if you encounter any bug or crash.

### ✨ What PulseOpt Optimizes

- **Zero-Alloc Render, OpenGL & GUI Pipelines:**
  - Eliminates thousands of per-frame heap allocations across OpenGL RenderPass / VAO / RenderSetup / GpuBufferSlice paths, GUI blit/tiled/item/text bounds, ScissorStack, Picture-in-Picture renderers, text/chat/tooltip wrapping, skull/shulker/pot/flame/block-model renderers, dropped-item quaternion reuse, and sound event selection.
  - Iris-shader-safe fast paths (`FrameThresholds.irisShadersActive` guards).
- **Smart Caches (0% Visual Loss):**
  - 16-slot 4×4 client chunk lookup cache, temporal within-tick entity state cache (mobs, items, frames, distant players, display holograms), GUI & ground item render-state caches, 2048-slot rain/snow weather column cache, stationary crosshair raycast cache (`Minecraft.pick`), block outline & block tint caches, ThreadLocal Voronoi biome lookup cache (C2ME-safe), and 3D sky/fog environment attribute frame cache.
- **3D View-Cone Pre-Culling & Clean Micro-LOD:**
  - 0-`sqrt` 3D FOV view-cone pre-culling for off-screen entities and particles, optional wall occlusion culler (auto-defers to EntityCulling when installed), and clean distance-based micro-LOD (far armor glint/trims, distant banner patterns, campfire/lectern/shelf/vault/item-frame inner items, distant TrialSpawner inner mob) while preserving close-up visuals.
- **Client & Server Tick Engine (FPS + TPS):**
  - Smooth 1.5 ms time-budgeted client light queue pacing (`pollLightUpdates`) to prevent 100 ms chunk-entry spikes, Windows OpenAL device-poll throttling (`20 Hz → 1 Hz`) to cut JNI micro-stutters, client-side idle tick/physics cleanup on remote entities, plus server/singleplayer TPS optimizations (zero-alloc enchantments, attributes, cubic splines, NBT strings, potion ticks, distant mob AI/despawn/LOS sensing throttling, and fast XP orb merging).
- **Built-in Dashboard (`F9` or ModMenu) & A/B Benchmark:**
  - **5 Presets:** `ENGINE` (pure engine optimizations, 0% visual changes) → `BALANCED` (default) → `AGGRESSIVE` → `ULTRA` → `HYPER`
  - **0% Profiler Overhead:** Telemetry counters stay completely off during gameplay and auto-activate only while the `F9` dashboard is open.
  - **In-Game A/B Benchmark:** Run `/pulseopt compare` anytime for an automated 5s OFF vs 5s ON test on your exact world, hardware, and modpack.

### 🧩 Verified Zero-Overlap Compatibility

In `0.1.1-alpha`, every mixin was bytecode-audited at the method level against **66 Fabric 26.2 mods**, removing all overlapping hooks so PulseOpt stacks cleanly with:

| Category | Verified Compatible Mods |
| :--- | :--- |
| **Rendering & Shaders** | Sodium, Iris, Sodium Extra, ImmediatelyFast, MoreCulling, EntityCulling, BetterBlockEntities |
| **Engine & World / TPS** | Lithium, C2ME, ModernFix, AsyncParticles, StutterFix, Dynamic FPS |
| **Companion Optimizers** | Lomka (`1.1.0+`), ZakoOpt (`2.1.13+`), ApexBoost (`0.18.0+`) |
| **Visuals & Utility** | EMF, ETF, Polytone, LambDynamicLights, ModMenu, ChatPatches, Controlify, Debugify |

### 🎮 Commands & Controls

| Command / Key | Description |
| :--- | :--- |
| `F9` *(or ModMenu)* | Open the PulseOpt Dashboard (9 themes, live frame-time graph, search, presets) |
| `/pulseopt compare` | Automated A/B benchmark (5s OFF → 5s ON) showing real avg FPS & 1% Low delta |
| `/pulseopt bench` | Quick live FPS / 1% Low / 0.1% Low / frame-time report |
| `/pulseopt preset <name>` | Switch preset (`ENGINE`, `BALANCED`, `AGGRESSIVE`, `ULTRA`, `HYPER`) |

### 📦 Installation & Requirements

Download the compiled `.jar` from [**GitHub Releases**](https://github.com/Timyr1543/PulseOpt/releases) (or [**Modrinth**](https://modrinth.com/mod/pulseopt)) and drop it into your `.minecraft/mods` folder.

- **Minecraft:** `26.2`
- **Loader:** Fabric Loader `0.20.1+` + **Fabric API**
- **Java:** `25+` *(ModMenu optional)*

### 🛠️ Building from Source

```bash
./gradlew clean build
```

Compiled artifacts are output to `build/libs/pulseopt-0.1.1-alpha+mc26.2.jar`.

---

## 🇷🇺 Русский

**PulseOpt** — это открытый движковый мод на оптимизацию **FPS, стабильности кадра (1% / 0.1% Low) и TPS** для **Minecraft 26.2 (Fabric / Java 25)**.

Вместо того чтобы повторять миксины Sodium, Lithium, ImmediatelyFast, Lomka и других популярных модов, PulseOpt содержит **134 полностью уникальных миксина** (`31` общих + `103` клиентских), которые устраняют нетронутые узкие места ванильного CPU, GPU и памяти — **без ухудшения настроек графики Minecraft**.

> ⚠️ **Ранняя Альфа (`0.1.1-alpha`)**  
> Мод активно развивается. **Любые баг-репорты, краш-логи, сообщения о конфликтах и предложения очень приветствуются!** Создайте [Issue](https://github.com/Timyr1543/PulseOpt/issues), если найдёте проблему.

### ✨ Что оптимизирует PulseOpt

- **0-Alloc конвейеры рендера, OpenGL и GUI:**
  - Убирает тысячи лишних аллокаций в кадр в OpenGL RenderPass / VAO / RenderSetup / GpuBufferSlice, рендере GUI (Blit / Tiled / Item / Text bounds, ScissorStack, Picture-in-Picture), переносе текста/чата/тултипов, рендере черепов/шалкеров/горшков/огня/моделей блоков, вращении дропа и выборе звуков.
  - Встроена защита для шейдеров **Iris** (`FrameThresholds.irisShadersActive`).
- **Умные кэши (0% потерь качества картинки):**
  - 4×4 L1-кэш чанков клиента, внутритиковый кэш сущностей (мобы, дроп, рамки, дальние игроки, голограммы), кэш предметов в GUI и на земле, 2048-слотовый кэш столбцов дождя/снега, кэш рейкаста прицела (`Minecraft.pick`), кэш контура и оттенков блоков, ThreadLocal-кэш биомов (безопасен с C2ME) и кэш 3D-атрибутов неба/тумана.
- **3D View-Cone и аккуратный Micro-LOD:**
  - Отсекает невидимые сущности и частицы за пределами обзора до Frustum, имеет встроенный DDA-куллинг сквозь стены (автоматически уступает EntityCulling) и аккуратный дальний LOD (блик/отделка чужой брони, узоры дальних знамён, мелкие предметы на кострах/кафедрах/полках/рамках, мобы внутри дальних TrialSpawner) с сохранением чистой картинки вблизи.
- **Движок тиков клиента и сервера (FPS + TPS):**
  - Плавный бюджет очереди света (1.5 мс/кадр в `pollLightUpdates`) против 100 мс фризов при входе в чанки, снижение нативных Windows OpenAL-опросов (`20 Гц → 1 Гц`) для высокого 1% / 0.1% Low, очистка лишних клиентских тиков/физики чужих сущностей, а также серверные оптимизации TPS (0-alloc зачарования, атрибуты, сплайны рельефа, NBT-строки, тики зелий, троттлинг AI/деспавна/зрения дальних мобов и быстрое слияние XP-сфер).
- **Встроенное меню (`F9` или ModMenu) и A/B-бенчмарк:**
  - **5 пресетов:** `ENGINE` (чистый движок, 0% изменений визуала) → `BALANCED` (по умолч.) → `AGGRESSIVE` → `ULTRA` → `HYPER`.
  - **0% нагрузки от телеметрии:** счётчики выключены во время игры и включаются только при открытом окне `F9`.
  - **Честный A/B-тест:** команда `/pulseopt compare` автоматически замеряет 5с БЕЗ мода → 5с С модом прямо на вашей сборке и сцене.

### 🧩 Полная совместимость без пересечений (аудит 66 модов)

В версии `0.1.1-alpha` каждый миксин проверен на уровне байткода против **66 модов на Minecraft 26.2** — все пересечения удалены. Мод идеально дополняет:
**Sodium**, **Iris**, **Sodium Extra**, **Lithium**, **C2ME**, **ModernFix**, **ImmediatelyFast**, **EntityCulling**, **MoreCulling**, **BetterBlockEntities**, **AsyncParticles**, **Lomka 1.1.0+**, **ZakoOpt 2.1.13+**, **ApexBoost 0.18.0+**, **Dynamic FPS**, **StutterFix**, **EMF/ETF**, **Polytone**, **ModMenu** и другие.

### 📦 Скачать и требования

Скачайте `.jar` из раздела [**Releases**](https://github.com/Timyr1543/PulseOpt/releases) (или с [**Modrinth**](https://modrinth.com/mod/pulseopt)) и поместите в папку `.minecraft/mods`.

- **Minecraft:** `26.2`
- **Загрузчик:** Fabric Loader `0.20.1+` + **Fabric API**
- **Java:** `25+` *(ModMenu по желанию)*

---

## 📋 Changelog

- **[v0.1.1-alpha](https://github.com/Timyr1543/PulseOpt/releases/tag/v0.1.1-alpha)** — Full 66-mod bytecode deduplication (`148 → 134` 100%-unique mixins), zero overlaps with Lomka 1.1.0 / Sodium / Iris / Lithium / ImmediatelyFast / EntityCulling / BetterBlockEntities / AsyncParticles / ZakoOpt / ApexBoost / Sodium Extra, Iris shader safety guards, cleaned `F9` dashboard.
- **[v0.1.0-alpha](https://github.com/Timyr1543/PulseOpt/releases/tag/v0.1.0-alpha)** — Initial public alpha release for Minecraft 26.2 Fabric.

---

## 📄 License

Distributed under the **MIT License**. See [LICENSE](LICENSE) for details.
