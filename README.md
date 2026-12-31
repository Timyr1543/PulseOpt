<p align="center">
  <img src="pulseopt-avatar.png" width="144" height="144" alt="PulseOpt Icon" />
</p>

<h1 align="center">⚡ PulseOpt (0.1.0-alpha)</h1>

<p align="center">
  <strong>148 unique engine-level FPS, frame-time &amp; TPS optimizations for Minecraft 26.2 (Fabric)</strong><br/>
  <em>Stacks cleanly with Sodium, Iris, Lithium, C2ME, ImmediatelyFast, EntityCulling &amp; more — 0 overlaps, clean visuals.</em>
</p>

<p align="center">
  <a href="https://github.com/Timyr1543/PulseOpt/releases"><img src="https://img.shields.io/badge/Version-0.1.0--alpha-22d3ee?style=for-the-badge" alt="Version" /></a>
  <img src="https://img.shields.io/badge/Minecraft-26.2%20Fabric-34d399?style=for-the-badge" alt="Minecraft 26.2 Fabric" />
  <img src="https://img.shields.io/badge/Java-25%2B-fbbf24?style=for-the-badge" alt="Java 25+" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-94a3b8?style=for-the-badge" alt="MIT License" /></a>
</p>

---

## 🇬🇧 English

**PulseOpt** is an engine-level **FPS, frame-time & TPS optimization mod** for **Minecraft 26.2 (Fabric)**.  
Instead of repeating what Sodium, Lithium, or other popular optimization mods already do, PulseOpt focuses on **148 unique, non-overlapping mixins** (`32` common + `116` client) that eliminate untouched vanilla CPU, GPU, and memory bottlenecks — without downgrading your vanilla graphics settings.

> ⚠️ **Early Alpha (`0.1.0-alpha`)**  
> PulseOpt is in early alpha and actively developed. **Bug reports, crash logs, mod conflict reports, and feedback are very welcome!** Please open an [Issue](https://github.com/Timyr1543/PulseOpt/issues) if you run into any problem.

### 📈 Performance Gains

You can test your real FPS difference right in-game anytime with `/pulseopt compare` (automated 5s OFF vs 5s ON benchmark):

- **Vanilla + PulseOpt:** Noticeable **FPS boost** (typically **+15% to +40%+** avg FPS depending on the scene), much higher **1% / 0.1% Low**, fewer GC micro-stutters, and lower CPU/RAM usage — especially in hubs, entity farms, storage rooms (chests, shulkers, skulls), and heavy UI/chat/tooltip scenes.
- **Stacked with optimization modpacks** *(Sodium, Iris, Lithium, C2ME, ModernFix, ImmediatelyFast, EntityCulling, MoreCulling, BetterBlockEntities, AsyncParticles, etc.)*: Adds **extra FPS (+5% to +20% depending on the scene)** and noticeably **smoother frame pacing / higher 1% Low**, because all 148 mixins target vanilla hotspots those mods don't touch.
- **Singleplayer & Server TPS:** Eliminates redundant allocations in terrain cubic splines, NBT strings, blockstate properties, enchantments, item attributes, potion ticks, and distant mob AI/despawn/LOS checks.

### ✨ Key Features

- **Zero-Alloc Engine & Render Pipelines:** Eliminates thousands of per-frame heap allocations across OpenGL RenderPass/VAO/RenderSetup paths, GUI rendering, text/tooltip/chat wrapping, font glyph selection, item/entity/XP-orb/skull/shulker/pot renderers, and audio event selection.
- **Smart Caching (0% Visual Loss):** Temporal caches for entities, block entities, GUI/dropped items, light lookups, entity shadows, biomes, weather columns, crosshair raycasts, and 3D sky/fog environment attributes.
- **Smart 3D View-Cone & Clean Micro-LOD:** Pre-culls off-screen entities/block entities and optionally simplifies distant details (far armor glint/trims, 2nd player skin layer, distant banner patterns, campfire/lectern/shelf/vault/item-frame inner items) while keeping close-up visuals clean.
- **Built-in Dashboard (`F9` or ModMenu):**
  - **5 Presets:** `ENGINE` (100% pure engine opts, zero visual changes) → `BALANCED` (default) → `AGGRESSIVE` → `ULTRA` → `HYPER`
  - **Zero-Cost Telemetry:** Off during gameplay (`0%` profiler overhead); auto-activates only while the `F9` menu is open
  - **Built-in A/B Benchmark:** `/pulseopt compare` and `/pulseopt bench`

### 📦 Download & Requirements

Download the compiled mod `.jar` from [**GitHub Releases**](https://github.com/Timyr1543/PulseOpt/releases).

- **Minecraft:** `26.2`
- **Mod Loader:** Fabric Loader `0.20.1+` + **Fabric API**
- **Java:** `25+` *(ModMenu optional)*

### 🛠️ Building from Source

```bash
./gradlew build
```

The built JAR will be output to `build/libs/pulseopt-0.1.0-alpha+mc26.2.jar`.

---

## 🇷🇺 Русский

**PulseOpt** — это движковый мод на оптимизацию **FPS, стабильности кадра (1% / 0.1% Low) и TPS** для **Minecraft 26.2 (Fabric)**.  
Вместо того чтобы дублировать то, что уже делают Sodium, Lithium и другие популярные моды, PulseOpt содержит **148 уникальных миксинов без пересечений** (`32` общих + `116` клиентских), которые устраняют узкие места ванильного CPU, GPU и памяти — без ухудшения базовых настроек графики.

> ⚠️ **Ранняя Альфа (`0.1.0-alpha`)**  
> Мод находится на стадии ранней альфы и активно развивается. **Любые баг-репорты, краш-логи, сообщения о конфликтах и идеи очень приветствуются!** Создайте [Issue](https://github.com/Timyr1543/PulseOpt/issues), если найдёте баг или краш.

### 📈 Какой прирост даёт мод

Проверить реальную разницу прямо в игре можно командой `/pulseopt compare` (автоматический A/B-тест: 5с БЕЗ мода → 5с С модом):

- **Ванилла + PulseOpt:** Заметный рост FPS (в среднем **+15%…+40%+** в зависимости от сцены), ощутимый подъём **1% / 0.1% Low**, меньше микрофризов от GC и ниже нагрузка на процессор и ОЗУ — особенно на серверах/хабах, фермах, складах с сундуками/шалкерами/головами и при активном чате/тултипах.
- **В связке со сборкой на оптимизацию** *(Sodium, Iris, Lithium, C2ME, ModernFix, ImmediatelyFast, EntityCulling, MoreCulling, BetterBlockEntities, AsyncParticles и др.)*: Даёт **дополнительный буст (+5%…+20% в зависимости от сцены)** и более ровный график кадра (**1% Low**), потому что все 148 миксинов оптимизируют те участки ванильного движка, которые эти моды не трогают.
- **Одиночка и серверный TPS:** Убирает лишние аллокации в генерации сплайнов рельефа, NBT-строках, свойствах блоков, зачарованиях, атрибутах предметов, тиках зелий и оптимизирует AI/деспавн/зрение дальних мобов.

### ✨ Основные возможности

- **0-Alloc конвейеры рендера и движка:** Убирает тысячи лишних аллокаций в кадр в OpenGL RenderPass/VAO/RenderSetup, рендере GUI, переносе текста/чата/тултипов, выборе глифов, рендере предметов/сфер опыта/черепов/шалкеров/горшков и выборе звуков.
- **Умные кэши (0% потерь графики):** Внутритиковые кэши сущностей и блок-сущностей, кэш предметов GUI/дропа, света, теней, биомов, столбцов погоды, рейкаста прицела и 3D-атрибутов неба/тумана.
- **3D View-Cone и аккуратный Micro-LOD:** Отсекает невидимые сущности и блок-сущности вне поля зрения и (опционально) упрощает мелкие дальние детали, сохраняя чистую картинку вблизи.
- **Встроенное меню (`F9` или ModMenu):** 5 пресетов (`ENGINE` → `HYPER`), 9 тем, телеметрия с 0% нагрузки в игре и встроенный A/B-бенчмарк `/pulseopt compare`.

### 📦 Скачать и требования

Готовый `.jar` файл мода доступен в разделе [**Releases**](https://github.com/Timyr1543/PulseOpt/releases).

- **Minecraft:** `26.2`
- **Загрузчик:** Fabric Loader `0.20.1+` + **Fabric API**
- **Java:** `25+` *(ModMenu по желанию)*

---

## 📄 License

Distributed under the **MIT License**. See [LICENSE](LICENSE) for more information.
