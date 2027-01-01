![Legacy Connector](https://raw.githubusercontent.com/KyleBeep/Legacy-Connector/master/docs/images/legacyconnector.png)

# Legacy Connector

[![Discord](https://img.shields.io/badge/Discord-5865F2?style=for-the-badge&logo=discord&logoColor=white)](https://discord.gg/vC6x4Kwwdq) [![CurseForge](https://img.shields.io/badge/CurseForge-F16436?style=for-the-badge&logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/legacy-connector) [![GitHub](https://img.shields.io/badge/GitHub-181717?style=for-the-badge&logo=github&logoColor=white)](https://github.com/KyleBeep/Legacy-Connector) [![Ko-fi](https://img.shields.io/badge/Ko--fi-FF5E5B?style=for-the-badge&logo=kofi&logoColor=white)](https://ko-fi.com/kylebeep)

**Run unmodified legacy Forge mods on NeoForge 1.21.1.**

Legacy Connector loads mods built for **Minecraft Forge 1.20 – 1.20.6 (NeoForge 1.20.2 – 1.20.6 too), 1.19.x, 1.18.x, 1.17.x, 1.16.x, 1.15.x, 1.14.x, 1.13.2, 1.12.x, 1.11.x, 1.10.x, 1.9.x, 1.8.x, 1.7.x, 1.6.x, 1.5.x, 1.4.x, 1.3.x, 1.2.x, 1.1, 1.0, and Beta 1.7.3** next to modern NeoForge 1.21.1 mods. Each legacy jar is translated when the game loads and runs as a normal NeoForge mod. It's the same idea as Sinytra Connector, but for old Forge mods instead of Fabric. Your original jars are never modified.

Old **Fabric** mods of 1.20.1, 1.19.2, 1.18.2 and 1.16.5 are an experimental addition that works together with Sinytra Connector (see "Fabric mods" below).

AI is NOT used to translate the mods, it is only used for development of Legacy Connector. All mods are translated in place using common methods.

Maturity differs per version (table below), so back up your worlds before you try a new mod set.

**[Compatibility list & reports](https://kylebeep.github.io/Legacy-Connector/)**: check whether a mod works, or report how it went for you (a tab per legacy version).

![Scanning with the Thaumometer](https://raw.githubusercontent.com/KyleBeep/Legacy-Connector/master/docs/images/thaumometer.png)

## Features

- **Old mods, unmodified.** For each version, Legacy Connector provides that old game's API itself: the engine, block and item ids, world generation, packets, and the rendering of old blocks and items. So even mods that use the game's internals run: Thaumcraft, Witchery, BuildCraft, Thermal Expansion, RedPower and more.
- **Plays well with modern mods.** Legacy content joins the game the way a modern mod's does: biomes, placed features, loot tables, village pools, data packs. It works with your other mods, and data packs can tweak it.
- **Your old worlds open too.** A world of the original 1.7.10 or 1.12.2 Forge can be converted when you open it: its land, the mods' blocks and creatures, chests, machines and inventories come over, after a backup (see the [FAQ](#faq) and [what comes over](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/Original-Worlds.md)).
- **Containers are capabilities.** Legacy machines and items are NeoForge item, fluid and energy capabilities: RF and Forge Energy, IC2 EU and BuildCraft MJ. Hoppers, Create and modern cables work with them.
- **Outdated libraries are bridged** to their modern equivalents instead of being loaded: Baubles to Curios, Waila and The One Probe to Jade, NEI to JEI, Patchouli to Patchouli, CoFH RF to NeoForge energy, Forestry 4 to Forestry Community Edition, and in 1.12.2 MixinBooter, CraftTweaker, Thaumcraft 6, Better Questing and Avaritiaddons to their native successors.
- **Coremods.** Coremods that patch other mods run as they did. Coremods that patch Minecraft's own classes are replayed at the matching places of the modern game; this is experimental.
- **Servers too.** Legacy mods run on a dedicated server. Client-only mods are skipped there.
- **Fast after the first launch.** Translations are cached, and `logs/legacyconnector-report.txt` lists what was detected for each jar.

## Supported versions

| Legacy version | Folder | Maturity | Known to work (examples) |
| --- | --- | --- | --- |
| 1.20.2 – 1.20.6 | `mods/1.20.2/` to `mods/1.20.6/` | 🧪 Alpha (started) | Forge and NeoForge mods made only for these releases are translated, their networking included |
| **Forge 1.20 – 1.20.1** | `mods/1.20.1/` | 🧪 Alpha (remapped in place) | An ATM9 pack reached a world in a real client; the pinned migration set still needs a gameplay smoke test |
| 1.19.x | `mods/1.19.2/` (also for 1.19 to 1.19.4) | 🧪 Alpha | Forge 1.19.2 mods translated onto the 1.20.1 pipeline (registries, creative tabs, GUIs, loot, recipes, worldgen, mixins); server-tested on ATM 8 subsets |
| 1.18.x | `mods/1.18.2/` (also for 1.18 and 1.18.1) | 🧪 Alpha | Forge 1.18.2 mods translated stage by stage up to 1.20.1; server-tested on ATM 7 subsets |
| 1.17.x | `mods/1.17.1/` | 🧪 Alpha | Forge 1.17.1 mods translated stage by stage up to 1.20.1; offline link-checked |
| 1.16.x | `mods/1.16.5/` (also for 1.16 to 1.16.4) | 🧪 Alpha | Forge 1.16.5 mods translated stage by stage up to 1.20.1; a dedicated server with 133 ATM 6 jars starts and generates the world |
| 1.15.x | `mods/1.15.2/` (also for 1.15 and 1.15.1) | 🧪 Alpha (started) | Five small mods load on a test server |
| 1.14.x | `mods/1.14.4/` (also for 1.14.2 and 1.14.3) | 🧪 Alpha (started) | Six mods load on a test server |
| 1.13.2 | `mods/1.13.2/` | 🧪 Alpha | Forge 1.13.2 mods take one stage in front of 1.14.4 |
| **1.12.x** | `mods/1.12.2/` (also for 1.12 and 1.12.1) | ✅ Beta | Atum 2, The Midnight, The Betweenlands, Scape and Run: Parasites, Abyssalcraft |
| 1.11.x | `mods/1.11.2/` (also for 1.11 and 1.11.1) | 🧪 Alpha | Translated as 1.12.2 with 1.11.2 names, signatures and registration calls on top |
| 1.10.x | `mods/1.10.2/` (also for 1.10 and 1.10.1) | 🧪 Alpha | Translated as 1.12.2 with the 1.11.2 tables and 1.10.2 ones (held-stack hooks, null-as-empty item stacks) on top |
| 1.9.x | `mods/1.9.4/` (also for 1.9 to 1.9.3) | 🧪 Alpha | Translated as 1.12.2 through the 1.9.4, 1.10.2 and 1.11.2 tables on top |
| 1.8.x | `mods/1.8.9/` (also for 1.8 to 1.8.8) | 🧪 Alpha | Translated as 1.12.2 with the 1.9.4 to 1.11.2 tables and 1.8.9 ones on top; some mods load on a headless server |
| **1.7.x** | `mods/1.7.10/` | ✅ Beta (the most complete) | Thaumcraft 4, Witchery, HBM's Nuclear Tech, the Reika mods, OreSpawn, Fisk's Superheroes, Morph, Galacticraft |
| **1.6.x** | `mods/1.6.4/` (also for 1.6.1 to 1.6.3) | ✅ Beta | Tinkers' Construct, Mo' Creatures, Twilight Forest, Forestry |
| **1.5.x** | `mods/1.5.2/` (also for 1.5 and 1.5.1) | ✅ Beta | Twilight Forest, Applied Energistics 1, BuildCraft, ComputerCraft |
| **1.4.x** | `mods/1.4.7/` (also for 1.4 to 1.4.6) | ✅ Beta | RedPower 2, BuildCraft, ComputerCraft, Applied Energistics |
| 1.3.x | `mods/1.3.2/` (also for 1.3.1) | 🧪 Alpha | ModLoader / Forge 4 mods (Twilight Forest, Biomes O' Plenty load on a test server) |
| 1.2.x | `mods/1.2.5/` (also for 1.2.1 to 1.2.4) | 🧪 Alpha | Small ModLoader / early Forge mods |
| 1.1 | `mods/1.1/` | 🧪 Alpha (started) | Small ModLoader mods; the first ones load on a test server |
| 1.0 | `mods/1.0/` | 🧪 Alpha (started) | Small ModLoader mods; the first ones load on a test server |
| **Beta 1.7.3** | `mods/b1.7.3/` (jars or zips) | 🧪 Alpha (contributor-maintained) | ModLoader and Forge 1.0 era mods |

1.11.2, 1.10.2, 1.9.4 and 1.8.9 have all been started and are in the table above as alpha. The first 1.15.2 and 1.14.4 mods load on a test server. Not planned: the Alpha/early-Beta jar-mod era. Details per version are under "What to expect per version" below.

**x** means every release of that line. How well mods for each release fit, such as 1.19.4 or 1.18.1: [Versions in between](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/In-Between-Versions.md).

**Forge 1.16.5–1.20.1 mods that cannot load.** A translated mod that throws while it loads is contained and named in `logs/legacyconnector-report.txt`, and the game starts without it (set `quarantine.enabled=true` in `config/legacyconnector.properties` to automatically skip failing jars on the next launch). When a 1.20.1 library has a NeoForge 1.21.1 build (GeckoLib, Curios, Architectury, Pehkui and others), install that build: the report says for each dependency whether it is bridged, translated or missing.

## Fabric mods

Old Fabric mods can be translated too. Legacy Connector turns them into Fabric mods for 1.21.1, and Sinytra Connector loads them. This is experimental. All four versions are on by default.

| Fabric version | Folder | Setting | Maturity | State |
| --- | --- | --- | --- | --- |
| 1.20.1 | `mods/fabric-1.20.1/` | on by default (`versions.fabric1201=false` turns it off) | Alpha (started) | About 30 mods start in automatic server and client tests ([status](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/Fabric-1.20.1.md)) |
| 1.19.2 | `mods/fabric-1.19.2/` | on by default (`versions.fabric1192=false` turns it off) | Started | Four of the five test mods loaded in the one server test so far ([status](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/Fabric-1.19.2-Estimate.md)) |
| 1.18.2 | `mods/fabric-1.18.2/` | on by default (`versions.fabric1182=false` turns it off) | Started | A first small set of mods loads on a test server ([status](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/Fabric-1.18.2.md)) |
| 1.16.5 | `mods/fabric-1.16.5/` | on by default (`versions.fabric1165=false` turns it off) | Alpha (started) | A first set of six mods loads on a test server and in a test client ([status](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/Fabric-1.16.5.md)) |

To use them:
1. Install [Sinytra Connector](https://modrinth.com/mod/connector) and [Forgified Fabric API](https://modrinth.com/mod/forgified-fabric-api) for 1.21.1.
2. For 1.18.2 and 1.19.2, set the version's line to `true` in `config/legacyconnector.properties`. 1.20.1 and 1.16.5 need no setting.
3. Put the Fabric jars into the folder of their version, not into `mods/` itself. Libraries they need must be installed as their 1.21.1 builds. The 1.16.5 folder takes mods for 1.16.2 to 1.16.5.

If a mod has an official 1.21.1 build, use that instead. A jar that holds both a Forge and a Fabric version runs as a Forge mod, from the table above.

## Download

> **Notice:** new CurseForge versions are stuck in CurseForge's manual review for now, so the CurseForge file is out of date. The newest builds are only available on GitHub (the [nightly](https://github.com/KyleBeep/Legacy-Connector/releases/tag/nightly) and the [latest release](https://github.com/KyleBeep/Legacy-Connector/releases/latest)) for the time being. Please download from there until the review clears.

- **Releases** (here, and on the other platform and GitHub) are tested and come less often, with more changes in each.
- **Nightly builds:** every change to the source is also built automatically and published as the [Nightly release on GitHub](https://github.com/KyleBeep/Legacy-Connector/releases/tag/nightly). It is one pre-release, replaced each time; the version is in the jar name. It has the newest fixes but is untested, so back up your world and name the nightly version when you report a problem.

## Installation

1. Create a **Minecraft 1.21.1 / NeoForge 21.1.x** profile (Java 21) and install Legacy Connector. [TerraBlender](https://modrinth.com/mod/terrablender) is recommended: it places old mods' biomes next to other biome mods'. Without it Legacy Connector places them itself.
2. Download the versions of the mods you want that match the table above from their CurseForge or Modrinth pages (Files tab, filter by game version).
   - The CurseForge app won't add old-version mods to a 1.21.1 profile, so add them by hand: in the app, open your profile, click **⋯ → Open Folder**, and drop the jars into `mods`.
3. If a mod needs a library (CodeChickenLib, CoFH Core, etc.), add that library's jar for the same old version too.
4. Each version has its own folder inside `mods`:

   `mods/1.20.1/`, `mods/1.19.2/`, `mods/1.18.2/`, `mods/1.17.1/`, `mods/1.16.5/`, `mods/1.12.2/`, `mods/1.11.2/`, `mods/1.10.2/`, `mods/1.9.4/`, `mods/1.8.9/`, `mods/1.7.10/`, `mods/1.6.4/`, `mods/1.5.2/`, `mods/1.4.7/`, `mods/1.3.2/`, `mods/1.2.5/`, `mods/b1.7.3/`

   Legacy jars you drop into `mods` itself are moved there for you on launch (`legacy.autoSortMods=false` turns that off).
5. **Start the game.** The first launch translates each legacy jar, with a progress bar on the loading screen. The result is cached, so later launches are fast.
6. **Check `logs/legacyconnector-report.txt`** to see what was translated and anything that couldn't be linked. If a legacy mod needs a required library that isn't installed, NeoForge's missing-dependency screen names the mod and the missing dependency.

**Two things to watch for:**
- **Jars that bundle their own Mixin** (common in 1.12.2, e.g. Spartan Weaponry) must be in their version folder before the first launch. In `mods`, NeoForge loads them as launcher plugins before they can be translated, and the game stops with "Module ... contains package org.spongepowered...".
- **Some file names are rejected by NeoForge** before any mod runs, for example a version part that starts with a dot (`HBM-NTM-.1.0.27_X5863.jar`). Rename such a jar or put it into its folder by hand.

---

## What to expect per version

The link figures are an offline check of release 0.4.14 (2026-11-13): how many of the jars probed have all their references resolved. Linking is not the same as working in play; per-mod results are on the [compatibility site](https://kylebeep.github.io/Legacy-Connector/).

- **1.7.10 (beta, the most complete; 528 of 611 jars link):** Thaumcraft 4, Witchery, HBM's Nuclear Tech, OreSpawn, Fisk's Superheroes, Morph, the Reika mods (RotaryCraft, ReactorCraft, ElectriCraft, ChromatiCraft) and Galacticraft with its addons (each planet's own gravity) run with their blocks, items, mobs, recipes, GUIs, world generation and dimensions. Big packs like GT New Horizons load most of their mods. In-game tests of that pack and a 130-jar list rate 166 mods as working and 57 as partly working.
- **1.12.2 (beta; 578 of 645 jars link):** Atum 2, The Midnight, The Betweenlands, Scape and Run: Parasites and Abyssalcraft load and play with their own models, mobs, GUIs, dimensions and world generation. Mod fluids are real fluids with buckets, and items with subtypes become one item each. Modern containers and items are visible to old mods (pipes of an old mod can use a modern barrel), and blocks drawn by a mod's own renderer through CodeChickenLib work (Thermal Dynamics ducts). Some mods (Applied Energistics 2, EnderIO, Industrial Foregoing, Extra Utilities 2) still have rendering defects.
- **1.6.x (beta; 35 of 45):** a layer over the 1.7.10 support. Tinkers' Construct (smeltery included), Mo' Creatures, Twilight Forest, Forestry, IndustrialCraft 2 and others were played in survival. Thaumcraft 4 is missing.
- **1.5.x (beta; 35 of 38) and 1.4.x (beta; 45 of 49):** small deltas over 1.6.4. Twilight Forest, Applied Energistics 1 and BuildCraft (1.5.2) and RedPower 2, BuildCraft, ComputerCraft and Applied Energistics (1.4.7) run in a real client. Mods that replace Minecraft's own classes in a patched `minecraft.jar` (Better Than Wolves) cannot work.
- **Forge 1.20.1 (alpha):** mods are remapped in place onto NeoForge 1.21.1. An ATM9 pack reached a world in a real client on 2026-12-21; that is not a gameplay result for a version-pinned set of migration targets. See [Compatibility and status](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/Compatibility-and-Status.md#recent-evidence) for the build, set and evidence tiers.
- **1.3.2 (alpha, on by default):** ModLoader / Forge 4 mods are translated to the 1.4.7 layer the same way as 1.2.5 ones; `versions.minecraft132=false` turns it off. On a headless test server Twilight Forest, Biomes O' Plenty, Elemental Creepers and five of BuildCraft's six modules load (505 items, 60 blocks, 51 entity types, Twilight Forest's dimension generates); IC2 and BuildCraft's energy module fail at start. Expect mods that load and then do little.
- **1.2.x (alpha, on by default):** ModLoader / early Forge mods are translated to the 1.4.7 layer; `versions.minecraft125=false` in `config/legacyconnector.properties` turns it off (the release and nightly jars carry the needed name table). About a dozen small mods (Obsidian Hilt, BucketCraft, Magic Wands, Backpack, Elemental Creepers and others) register and draw their content in a real client; six small mods (Obsidian Hilt, BucketCraft, Craftable Mob Spawners, Magic Wands, Elemental Creepers, Backpack) were played in survival and keep their items and blocks across a save and restart; expect other mods to load and then do little.
- **Beta 1.7.3 (alpha; 38 of 44 archives link, 20 of them through placeholder APIs):** ModLoader and Forge 1.0 era mods load with their own textures, block behaviour, tile entities and GUIs, and supported mob families run their original callbacks. Entities and world generation are still incomplete. Contributed by Zekken01.

---

## Screenshots

All taken in a real game client on NeoForge 1.21.1, with unmodified legacy mods that have no modern version running next to modern content.

**A Thaumcraft 4 workshop: infusion altar, crucible, alembics, essentia jars, research table, an aura node, and magical trees**

![A Thaumcraft workshop](https://raw.githubusercontent.com/KyleBeep/Legacy-Connector/master/docs/images/thaumcraft-workshop.png)

**A Create Aeronautics airship (Sable physics) carrying 1.7.10 blocks: Thaumcraft essentia jars, crucible and arcane workbench, an Iron Chest, a RotaryCraft engine, and ChromatiCraft crystals**

![A Create Aeronautics airship](https://raw.githubusercontent.com/KyleBeep/Legacy-Connector/master/docs/images/create-aeronautics-ship.png)

**A Witchery ritual site: chalk circle, altar, witch's oven, kettle, distillery, and spinning wheel, crops, and Witchery creatures**

![A Witchery ritual site](https://raw.githubusercontent.com/KyleBeep/Legacy-Connector/master/docs/images/witchery-ritual.png)

**Fisk's Superheroes: Doctor Octopus with his tentacles deployed and the suit's abilities**

![Fisk's Superheroes Doctor Octopus](https://raw.githubusercontent.com/KyleBeep/Legacy-Connector/master/docs/images/fisk-doc-ock.png)

**A vanilla village in All the Mods 10 with Witchery's town walls, keep, and watchtowers, and Thaumcraft's wizard tower, built by their legacy village code**

![Legacy village components](https://raw.githubusercontent.com/KyleBeep/Legacy-Connector/master/docs/images/legacy-village-components.png)

**A nuclear explosion from HBM's Nuclear Tech Mod, drawn by its own effect code**

![An HBM nuclear explosion](https://raw.githubusercontent.com/KyleBeep/Legacy-Connector/master/docs/images/hbm-nuke.png)

**1.12.2: Atum 2, the desert dimension, with its pyramids, sandstorm haze, and creatures**

![Atum's creatures](https://raw.githubusercontent.com/KyleBeep/Legacy-Connector/master/docs/images/atum-creatures.png)

**1.12.2: Scape and Run: Parasites**, with its own models and renderers:

![Scape and Run: Parasites lineup](https://raw.githubusercontent.com/KyleBeep/Legacy-Connector/master/docs/images/srparasites-lineup.png)

**1.12.2: The Midnight**, the Deceitful Bog with its own biomes, Bogshrooms, and night sky:

![The Midnight's Deceitful Bog](https://raw.githubusercontent.com/KyleBeep/Legacy-Connector/master/docs/images/midnight-bog.png)

---

## How it works

1. **Inspect:** detects legacy mods and their Minecraft version from `mcmod.info`, `mods.toml`, `@Mod` annotations, and FML references
2. **Translate:** remaps old Minecraft/Forge classes and names, and fixes Java 8 → 21 and LWJGL 2 → 3 incompatibilities (1.20.1 mods are remapped in place)
3. **Link:** every legacy API call resolves against a hand-written re-implementation of that version's API built on NeoForge. Anything not implemented yet is generated automatically, so mods *load* instead of crashing with `NoClassDefFoundError`
4. **Convert resources:** lang files, textures, blockstates and models are converted to 1.21 formats

Mods work because the legacy API they were written against is rebuilt on top of NeoForge, not because of patches for individual mods. Mod-specific fixes are a rare last resort, kept small and isolated.

## What's bridged

Per version, some items differ; the notes in brackets say where.

- **Registries, blocks, items and tile entities:** metadata subtypes become real items and NBT is preserved (1.12.2: block states through one `meta` property, one item per subtype; 1.4.7 to 1.7.10: numeric ids)
- **Recipes and smelting:** converted to data-pack recipes, including mods' custom recipe types (1.7.10: IC2, AE2, Blood Magic, Witchery). The Ore Dictionary becomes tags
- **Loot, fishing and brewing:** items mods add to dungeon, mineshaft, temple, stronghold and village chests appear in the matching vanilla loot tables; fishing catches and brewing recipes of mods work (1.7.10)
- **Entities:** legacy mobs spawn naturally, tick, use their own AI, fight and save, with their own renderers and models. Legacy bosses get a boss health bar
- **GUIs and HUD:** mods' own custom GUIs and HUD overlays; Custom Main Menu can replace the title screen (1.7.10)
- **Fluids:** flow, render and are NeoForge fluid capabilities (1.12.2: real fluids with buckets)
- **Containers and energy:** legacy tiles and items are NeoForge item, fluid and energy capabilities by default (RF and Forge Energy, IC2 EU, BuildCraft MJ), so hoppers, Create and modern cables work with them. Modern containers and items are visible to 1.12.2 mods
- **Networking, commands, sounds, potions, creative tabs, dispensers, achievements and events**
- **Villagers and villages:** modded professions and trades appear on villagers, and mods' village buildings (Witchery's shops and towers, AgriCraft's greenhouses) generate inside modern villages (1.7.10)
- **World generation and dimensions:** mod biomes become real 1.21 biomes, mod world types appear on the Create World screen (1.12.2 ones from 0.5.3, with vanilla terrain for now), ore generators, dungeons and structures run normally, and mod dimensions run their own terrain, biomes, fog, clouds and sky, with per-dimension gravity (Galacticraft's planets have low gravity and space is silent)
- **Deepslate ores:** legacy ores also generate below y=0 and get an automatic deepslate variant with the same drops and behaviour
- **Block and item rendering:** custom block render handlers, tile entity renderers, item renderers, OBJ and Techne models and mods' own texture loaders (1.12.2: also blocks drawn through CodeChickenLib)
- **Coremods that patch other mods** (CoFH, AE2, OpenMods and more) and **Scala mods** (1.7.10)
- **Mod-specific libraries:** `@Config` classes are filled from their config files, `@ObjectHolder`, `@SidedProxy` and `@EventBusSubscriber` work (1.12.2)

**Experimental:** coremods that patch *Minecraft's own* 1.7.10 and 1.12.2 classes (Fisk's Superheroes, Legends, AppleCore, Quark). Legacy Connector reads the hooks they insert into the original 1.7.10 classes and calls them from the matching places of the modern game (movement, gravity, healing, attacks, weather, player model poses and more); hooks without a modern counterpart yet do nothing, and the log says how many are replayed. This needs the original Minecraft 1.7.10 client jar, which is not shipped: it is found when 1.7.10 is installed in your launcher, and otherwise downloaded once from Mojang (`coremods.vanillaJar` names a local copy, `coremods.downloadVanilla=false` turns the download off). Without it the mods still load, without those hooks. The 1.6.4, 1.5.2 and 1.4.7 versions are read the same way, with few places so far. Mods that replace Minecraft's classes wholesale (Better Than Wolves) cannot work. Engine and launcher patches (FastCraft, Hodgepodge, NEID and other ID extenders, FoamFix, BetterFPS, VanillaFix) are skipped on purpose, since they only make sense on the old engine.

### Bridges to modern mods

**To use a bridge, install the modern mod from the second column next to Legacy Connector.** That's all: the old library isn't loaded, and the old mods that need it use the modern one instead. If the modern mod isn't installed, the old library loads as usual.

| If a legacy mod needs... | Install this modern mod | What you get |
| --- | --- | --- |
| Baubles | **Curios** | Bauble items go in Curios slots |
| NotEnoughItems or JEI (1.12.2) | **JEI** or **EMI** | The old mods' recipe pages show up in JEI, or in EMI when there is no JEI |
| NotEnoughItems' item groups | **EMI** and **Reliable EMI** | The groups of a pack's NEI file (`config/NEI/collapsibleitems.cfg`) and of old mods fold into one entry each |
| Waila | **Jade** | Old mods' tooltips show in Jade |
| Patchouli (1.12.2) | **Patchouli** | Old mods' guide books open in Patchouli |
| Forestry add-ons (1.7.10) | **Forestry Community Edition** | Gendustry, Magic Bees and other add-ons: their bees, mutations, machine recipes and backpacks become Forestry content |
| RPLE colored lights (1.7.10) | **Colorful Lighting** | RPLE itself is not loaded. The light colors from your `config/rple` files, your RPLE jar and the mods that register colors become Colorful Lighting's colors |
| Fluidlogged API (1.12.2) | nothing, built in | Old blocks that hold water use the game's own waterlogging |
| Farmer's Delight Legacy add-ons (1.12.2) | **Farmer's Delight** | Old add-ons' cooking pot and cutting board recipes, heat sources and knives go into the modern mod. They need the Farmer's Delight Legacy jar as an API library, as for Tinkers' below |
| Twilight Forest add-ons (1.12.2) | **Twilight Forest** | Old add-ons use the modern mod. They need the Twilight Forest 1.12.2 jar as an API library, as for Tinkers' below |
| CoFH RF / Redstone Flux | nothing, built in | Old machines and modern cables connect (1 RF = 1 FE) |
| MixinBooter (1.12.2) | nothing, built in | Mods that need it just work |
| CraftTweaker add-ons (1.12.2) | **CraftTweaker** | Old add-ons' commands and recipe changes work with it |
| MineTweaker 3 add-ons (1.7.10) | **CraftTweaker** | Same, for 1.7.10 add-ons. Your own old `.zs` scripts are not run: write them for CraftTweaker |
| Thaumcraft 6 add-ons (1.12.2) | **Thaumaturge** | Old Thaumcraft 6 add-ons use Thaumaturge's aspects and recipes |
| Thaumcraft 4 add-ons (1.7.10) | **Thaumaturge** | Optional extra mod for pack authors, built with your own Thaumcraft 4 jar as API: add-on recipes, item aspects, essentia tiles and wand vis go to Thaumaturge, and add-ons that call Thaumcraft 4's own `ConfigItems` classes load (server-tested with Automagy, Thaumic Exploration, Thaumic Tinkerer, Thaumic Horizons, Thaumic Energistics, Forbidden Magic; infusion enchantments are not bridged) ([examples/thaumaturge-tc4-api](https://github.com/KyleBeep/Legacy-Connector/tree/master/examples/thaumaturge-tc4-api)) |
| Tinkers' Construct add-ons (1.12.2) | **Modern Foundry**, **Neo Tinkers'** or **Tinkers' Classic** | Install one of them. Old add-ons that use Tinkers' API (fluids, materials, tool rendering) work with it. They need the original 1.12.2 Tinkers jar: put it in `mods/1.12.2/api/`, or just leave it in `mods` and Legacy Connector moves it there for you ([how](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/Bridges.md#original-1122-apis-alongside-a-native-replacement)) |
| Tinkers' Construct add-ons (1.7.10) | **Modern Foundry** or **Neo Tinkers'** | Install either one. The old Tinkers' Construct then does not run (its jar is still needed for add-ons). The tool materials, melting, casting and alloys that add-ons add go into the modern mod. Add-ons that need the old mod's own items or blocks will not work |
| Avaritiaddons (1.12.2) | **Re:Avaritia** | Old extreme crafting recipes map to the modern mod |
| Better Questing quest books (1.7.10, 1.12.2) | **FTB Quests** | Install FTB Quests: the quest book in `config/betterquesting` converts automatically on first start (once per change, never over a book you edited) and Better Questing itself is not loaded. Saved player progress is not imported automatically |
| Hardcore Questing Mode quest books (1.7.10) | **FTB Quests** | Install FTB Quests: the quest book in `config/hqm` (`quests.hqm`) converts automatically on first start (once per change, never over a book you edited) and Hardcore Questing itself is not loaded. Reputations, reputation tasks and rewards, quest triggers and saved player progress are not carried over |

Don't want a bridge? Turn it off in `config/legacyconnector.properties` with `bridges.<name>.enabled=false` and the old library loads instead.

### Create contraptions and Create Aeronautics ships

Create contraptions and Create Aeronautics/Sable ships can carry legacy blocks (1.7.10 and 1.12.2): tile entity data and inventories move with the block, and blocks that legacy pistons could not move are refused. Tested in game with a mechanical bearing and an Aeronautics airship (1.7.10: Iron Chest, Thaumcraft, RotaryCraft, ChromatiCraft). Limitations: blocks are not rotated when placed back turned, and legacy inventories are not contraption storage.

## Performance

Thaumcraft 4 measured against no legacy mods in a real client: about +38 MB of heap after a full GC. Frame rate and tick
time vary more between identical runs than between the two setups. Loading Thaumcraft takes about 5.5 s per launch;
translating its jar adds about 0.5 s on the first launch only (the result is cached). Details are in the [documentation on GitHub](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/Home.md).

## Changing legacy recipes

Legacy recipes are normal modern recipes with stable ids (`<mod>:<kind>/<output item>`, e.g. `ic2:shaped/macerator`), in a pack
below your world data packs. Replace or remove them with a data pack, edit them with KubeJS (`event.remove({mod: 'ic2'})`), or
keep using MineTweaker 3 scripts (1.7.10): `recipes.addShaped`, `recipes.remove`, `furnace.addRecipe` and `furnace.remove`
become modern recipes. KubeJS changes also apply in mod crafting tables, autocrafters and furnaces. Removing vanilla recipes from MineTweaker scripts is not supported yet; use a data pack or KubeJS for those.

## Configuration

Settings are in `config/legacyconnector.properties`. The file is created with comments on first launch, and you can also edit it in game under *Mods → Legacy Connector → Config*. Common ones:

| Setting | Default | What it does |
| --- | --- | --- |
| `mods.skip` | empty | Legacy mod ids to leave out entirely |
| `bridges.<name>.enabled` | `true` | `false` loads the legacy library (`baubles`, `waila`, `theoneprobe1122`, `nei`, `cofhEnergy`, `patchouli`, `mixinbooter`, `crafttweaker1122`, `avaritia1122`, `betterquesting`, `betterquesting1122`, `hqm`, `gtnhmixins`, `minetweaker1710`, `thaumcraft1710`, `tconstruct1710`, `tconstruct1122`, `forestry`) instead of its modern replacement |
| `experimental.forge1201`, `versions.minecraft1192`, `versions.minecraft1182`, `versions.minecraft1171`, `versions.minecraft1165`, `versions.minecraft1161`, `versions.minecraft1152`, `versions.minecraft1144`, `versions.minecraft1112`, `versions.minecraft1102`, `versions.minecraft194`, `versions.minecraft189`, `versions.minecraft132`, `versions.minecraft125` | `true` | Turn Forge 1.20.1, 1.19.2, 1.18.2, 1.17.1, 1.16.5, 1.15.2, 1.14.4, 1.11.2, 1.10.2, 1.9.4, 1.8.9, 1.3.2 or 1.2.5 support off |
| `deepLayer.enabled` | `true` | Spreads legacy ores down to the modern world bottom, with the same amount per chunk as the original mod |
| `legacyBiomeFrequency` | `1.0` | How much overworld land legacy biomes take (`0` = none in new chunks) |
| `worldgen.oldBiomeGround` | `new` | 1.7.10 and 1.12.2 biomes stand on ground of the height and relief they had in their own version. `new`: in newly created worlds; `all`: in the new chunks of existing worlds too; `false`: in none |
| `worldgen.modernDimensionTerrain` | `false` | `eligible`: 1.7.10 mod dimensions built on the standard height noise get modern terrain, blended smoothly across biome borders; `true`: every mod dimension (map-driven ones lose their shape); `false`: none |
| `dimensions.names`, `biomes.names`, `blocks.names` | `default` | Readable names for numbered legacy content: dimensions such as `lotr:middle_earth`, biomes, unreadable block/item ids (`modid:legacy:name` entries); old ids keep working; every start writes the resolved table to `config/legacyconnector/names.txt` |
| `villages.legacyBuildings` | `true` | Legacy village buildings join the vanilla village pools |
| `oreDictionary.sameThings` | `false` | `true`: a legacy mod's plant, sapling, leaves, log, planks, food or seed shares a tag with another mod's item of the same kind and name, and legacy recipes take any of them ([details](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/Recipes.md#the-same-thing-from-different-mods)) |
| `legacy.unloadGameDimensions` | `true` | 1.7.10 and 1.12.2 mods may unload the Nether and the End as in those versions (they load again when somebody goes there). **A mod whose original did so may then delete everything saved in that dimension, buildings of players and content of other mods included** (e.g. a ritual that resets the End); it cannot be brought back. `false`: both stay loaded and are never deleted that way ([details](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/Mod-Dimensions.md#unloading-a-dimension)) |
| `modernizeTextures` | `true` | Swaps old vanilla art inside legacy textures for the modern vanilla textures |
| `items.modernCombat` | `true` | Legacy swords and tools (1.7.10 and older, plus Beta 1.7.3) use the current attack cooldown and sweep; `false` brings back the old game's combat without a cooldown (then `combat.legacyAttacks` applies) and leaves the view alone when a bow of a mod of 1.11.2 or older is drawn |
| `experimental.nativeApiLibraries` | `true` | A 1.12.2 mod that a native 1.21.1 build of the same mod replaces serves its 1.12.2 add-ons as an API library (the jar is not moved); `false` runs both copies ([details](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/Bridges.md#original-1122-apis-alongside-a-native-replacement)) |
| `perf.classOnlyCache` | `true` | The translation cache keeps only what the layer changed; unchanged textures, sounds and data are read from your installed jars (never modified or moved), so the cache takes 55 to 80 % less disk. `false` stores whole translated jars |
| `quarantine.enabled` | `false` | `true`: automatically record failing 1.16.5–1.20.1 mods in `.legacyconnector/quarantine.tsv` and skip them on the next launch |

Every key (textures, ore backgrounds, world height, coremods, energy rates, performance switches, ...) is on the [Configuration page](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/Configuration.md).

## FAQ

**What does it do?** It runs mods that were built for older Minecraft versions (Forge 1.20 – 1.20.6, NeoForge 1.20.2 – 1.20.6, 1.19.x, 1.18.x, 1.17.x, 1.16.x, 1.15.x, 1.14.x, 1.13.2, 1.12.x, 1.11.x, 1.10.x, 1.9.x, 1.8.x, 1.7.x, 1.6.x, 1.5.x, 1.4.x, 1.3.x, 1.2.x, 1.1, 1.0, and ModLoader-era Beta 1.7.3) on NeoForge 1.21.1, next to modern mods. Legacy jars are translated when the game loads; the original file is never modified.

**How is it different from Retromod and Retrofit?** They are different tools. These summaries come from their own project pages, so check those for the details.
- [Retromod](https://modrinth.com/mod/retromod) (MIT) also rewrites old mods' bytecode when the game loads. It supports Forge, NeoForge, Fabric and Quilt, and its pages recommend it for content, quality-of-life and library mods, not for mods that hook deep into the game (Create, Tinkers, Applied Energistics and similar).
- [Retrofit](https://github.com/Astryxx/Retrofit) (Astryxx) is an interoperability mod: it lets 1.7.10 and 1.20.1 mods work together (energy systems such as RF and IC2, ore dictionary and tags). It does not load old mods onto a modern game.
- Legacy Connector is for NeoForge 1.21.1 only. For each old version it provides the old game's API itself (the engine, ids, world generation, packets, rendering of the old blocks and items), so mods that use the game's internals can run: Thaumcraft, BuildCraft, Thermal Expansion, RedPower and many more. It bridges outdated libraries to modern equivalents and exposes legacy containers as NeoForge capabilities.

**Where do I put the mods?** Each legacy version has its own folder, see Installation above.

**Can I mix mods from different Minecraft versions in one pack?** Yes, that is what it is for. A 1.7.10 mod, a 1.12.2 mod, a Forge 1.20.1 mod and modern NeoForge 1.21.1 mods can all be installed at once, each legacy jar in the folder of its own version. They share one world, and they meet through the modern game: items, fluids and energy move between them through NeoForge capabilities (pipes, cables and machines of one version connect to those of another), ore dictionary names become tags, and recipes become data-pack recipes that any mod's items can take part in. What does not cross versions is one mod calling another mod's code: an addon needs its parent mod from the same Minecraft version, and a library a mod requires (for example CodeChickenLib or CoFHCore) has to be the build for that mod's version. Install only one version of the same mod.

**Will mod X work?** Check the compatibility site. After a launch, `logs/legacyconnector-report.txt` lists each legacy jar, what was detected, and any references that could not be translated or are only stubbed. Mods that only patch the old engine are skipped on purpose, and coremods that patch Minecraft's own classes are only partly supported (see above).

**Does it work on a dedicated server?** Yes. Legacy mods run on a dedicated server too; client-only mods are skipped there.

**Can I open a world from the original game?** Yes, worlds of the original **1.7.10** and **1.12.2** Forge, and, checked with small worlds only, of 1.8.9 to 1.11.2. Install the same mods in their version folders, put the world into `saves/` and open it. You are asked first, and the whole world is saved as a zip file before anything changes.

- **Comes over:** the land, the Nether and the End, the mods' dimensions and biomes (copy their configs, so that they keep their numbers), the mods' blocks and creatures, chests and machines with what is in them, and every player's inventory, armor and ender chest, with what mods saved on the player itself (such as the Aether's life shards) and, from 1.7.10, what was worn in Baubles' slots. Below the old bedrock, today's game adds its deep underground, with the mods' ores in it.
- **Does not come over:** biomes of mods that are missing (those places get one of the game's), dimensions of mods that are missing or have another number now (those a mod makes while you play, as Mystcraft does, only if the mod registers them again), what mods kept about players in files of their own, and what they saved for the whole world, such as networks, teams or quests.
- **Converted a 1.8.9 to 1.12.2 world with an earlier nightly?** Those builds turned mods' blocks and items with variants (colors, ore types, facing) into the first variant. The game says so when you open such a world. Unpack the zip made before the conversion and open that copy with the current build; what you built or changed since is not in it.
- **ID extenders:** worlds made with NotEnoughIDs, EndlessIDs, JustEnoughIDs or RoughlyEnoughIDs open like any other.
- **Without mod content:** worlds of 1.6.4 and older open without the content of their mods.
- **Worlds of 1.13 to 1.20.4 with mods** can be opened as well; Minecraft upgrades them itself. You are asked first, and the whole world is saved as a zip file. The mods' creatures stay, and so do the names, enchantments and other data of items in frames, chests and machines (checked with worlds of 1.16.5 and 1.20.1). Items of a mod that is no longer installed are lost, as in the original game. If you opened such a world with a build older than this one, what it lost does not come back by itself: use a copy made before.

If a mod is missing, its things are kept and come back when you install it. The full list is on the [Original worlds](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/Original-Worlds.md) page.

**What happens to my world when I remove an old mod?** If the mod is one for 1.15.2 or older, you are asked before the world opens, as in Forge then: continue without its blocks and items, after a backup, or leave the world as it is. A server waits for `/fml confirm` or `/fml cancel` in its console.

**Does it work on Fabric or Forge?** Legacy Connector itself needs NeoForge 1.21.1; it does not run on the Fabric or Forge loader. Fabric mods made for 1.21.1 need only Sinytra Connector. Old Fabric mods (1.20.1, 1.19.2, 1.18.2, 1.16.5) are experimental: Legacy Connector translates them and Sinytra Connector loads them.

**Something broke. How do I report it?** Run `/legacyconnector report` in the game (0.5.3 and later): it writes one zip with the logs and the mod list, with your user name and paths removed. Attach it to a [GitHub issue](https://github.com/KyleBeep/Legacy-Connector/issues). Without the command, attach `logs/latest.log` and `logs/legacyconnector-report.txt` as files (and the crash report if there is one). Please say the Legacy Connector version (for a nightly, the full version), the mod and its Minecraft version, and what you did. Crash reports of a translated mod belong here, not with the mod's author.

## Troubleshooting

After launching, check **`logs/legacyconnector-report.txt`**. For each legacy jar, it lists the detected version, the mod IDs, any unresolved references, and which APIs are stubbed. Known issues and workarounds are on the [GitHub page](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/Compatibility-and-Status.md#known-compatibility-issues). Please report results on the [compatibility site](https://kylebeep.github.io/Legacy-Connector/).

**The game stops on launch with "Module ... contains package org.spongepowered..." or "Modules org.spongepowered.mixin and ... export package org.spongepowered...":** a jar in `mods/` bundles its own Mixin (Scape and Run: Parasites 1.10, Spartan Weaponry, MixinBooter mods, SuperMartijn642's Core Lib). NeoForge loads such jars as launcher plugins before any mod code (including Legacy Connector) can run, so this cannot be fixed from inside the mod. Move the jar into its version folder (for example `mods/1.12.2/`); Legacy Connector reads those folders and removes the bundled Mixin when it translates the jar.

**A legacy mod is not picked up from `mods/`:** NeoForge rejects some file names (a version part that starts with a dot) before any mod runs. Rename the jar or put it into its version folder by hand.

**"Warnings while loading mods":** it names a legacy mod, a dependency it needs and the folder for the dependency's jar. The mod is still loaded.

### Commands (operator)

| Command | What it does |
| --- | --- |
| `/legacyconnector mods` | List loaded legacy mods |
| `/legacyconnector list <blocks/items/entities> <mod>` | List a mod's IDs |
| `/legacyconnector inspect` | Describe the block or entity you're looking at (legacy class, metadata, tile entity, render type) |
| `/legacyconnector give <item> [meta] [count]` | Give a legacy item with metadata |
| `/legacyconnector place <block> [meta]` | Place a legacy block with metadata |
| `/legacyconnector spawn <entity> [count]` | Spawn a legacy mob |
| `/legacyconnector gui <mod> <id> [pos]` | Open a mod's GUI by its handler ID |
| `/legacyconnector dim list` / `dim <id> [pos]` | List or travel to legacy mod dimensions |
| `/legacyconnector biome <id>` | Jump to a legacy biome |

IDs tab-complete.

## Writing addons

Other NeoForge mods can build on the legacy mods (every supported version) through a small public API that ships inside the jar (version 0.5): load phase events,
access to legacy classes by their original names, conversion of items, blocks, fluids and tile entities between legacy and modern, NeoForge capabilities for legacy
tile entities and items, a read-only view of the legacy ore dictionary and tool materials, inter-mod messages to legacy mods (0.4), and changes to the recipes translated from legacy mods and blocks that legacy code reads as other blocks (0.5).
Guide, support matrix and example addon (modern aspects for Thaumcraft 4):
[Addon API](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/Addon-API.md).
[Legacy Connector Extras](https://github.com/KyleBeep/Legacy-Connector-Extras) is an optional addon built on it.

## Roadmap

✅ 1.7.10 → ✅ **1.12.2** (beta) → ✅ **1.6.4** (beta) → ✅ **1.5.2** (beta) → ✅ **1.4.7** (beta) → **1.20.1** (alpha) → **1.2.5** (alpha) → **1.3.2** (alpha) → **1.19.2** (alpha) → **1.18.2** (alpha) → **1.17.1** (alpha) → **1.16.5** (alpha) → **1.11.2** (alpha)

Beta 1.7.3 (alpha) was added on a contributor's request, outside this order. 1.19.2, 1.18.2 and 1.16.5 are planned as a chain of stages on top of the 1.20.1 pipeline ([plan](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/Legacy-1.16-1.19-Plan.md), [roadmap](https://github.com/KyleBeep/Legacy-Connector/blob/master/docs/wiki/Version-Roadmap.md)). 1.11.2 (started, alpha), 1.10.2, 1.9.4 and 1.8.9 follow in that order, as layers over the 1.12.2 shim.

## AI disclosure

I build most of this project with Claude Code: I decide what gets worked
on, and it writes most of the code, tests and documentation. Many replies in the issue tracker are written by it too; those end with
"(Written by Claude Code)". Fixes are often made from the code and your logs instead of by playing, so each reply says what was actually
tested and what was not. Contributions from other people are listed under Credits.

## Credits

- Beta 1.7.3 support: contributed and maintained by Zekken01.
- The Forestry, colored light, EMI and Fluidlogged bridges, many coremod hooks and the legacy rendering work: contributed by maxgamer134.
- Thanks to everyone who tests mods and reports what works on the [compatibility site](https://kylebeep.github.io/Legacy-Connector/) and in the issues.

## Star history

[![Star History Chart](https://api.star-history.com/svg?repos=KyleBeep/Legacy-Connector&type=Date)](https://star-history.com/#KyleBeep/Legacy-Connector&Date)

---

**Modpacks:** anyone may include Legacy Connector in a modpack, on any platform, without asking for permission. This covers Legacy Connector only; the legacy mods you put next to it keep their own licenses.

**Legal:** Legacy Connector is released under the MIT License. It contains no Minecraft, Forge or third-party mod code. You supply your own mod jars; please don't redistribute them. Third-party notices (including MIT-licensed portions adapted from Retromod): [THIRD_PARTY_NOTICES.md](https://github.com/KyleBeep/Legacy-Connector/blob/master/THIRD_PARTY_NOTICES.md).

[CurseForge](https://www.curseforge.com/minecraft/mc-mods/legacy-connector) · [Source & issue tracker (GitHub)](https://github.com/KyleBeep/Legacy-Connector) · [Compatibility list](https://kylebeep.github.io/Legacy-Connector/)
