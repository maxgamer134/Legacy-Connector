<div align="center">

<img src="docs/images/legacyconnector.png" alt="Legacy Connector logo" width="128" height="128">

# Legacy Connector

**Run unmodified legacy Forge mods on NeoForge 1.21.1.**

[![Modrinth](https://img.shields.io/modrinth/dt/legacyconnector?style=for-the-badge&logo=modrinth&logoColor=white&label=Modrinth&color=00AF5C)](https://modrinth.com/mod/legacyconnector)
[![CurseForge](https://img.shields.io/badge/CurseForge-F16436?style=for-the-badge&logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/legacy-connector)
[![Discord](https://img.shields.io/badge/Discord-5865F2?style=for-the-badge&logo=discord&logoColor=white)](https://discord.gg/vC6x4Kwwdq)
[![Ko-fi](https://img.shields.io/badge/Ko--fi-FF5E5B?style=for-the-badge&logo=kofi&logoColor=white)](https://ko-fi.com/kylebeep)

[![Release](https://img.shields.io/github/v/release/KyleBeep/Legacy-Connector?style=flat-square&label=release)](https://github.com/KyleBeep/Legacy-Connector/releases/latest)
[![Nightly](https://img.shields.io/github/actions/workflow/status/KyleBeep/Legacy-Connector/nightly.yml?branch=master&style=flat-square&label=nightly)](https://github.com/KyleBeep/Legacy-Connector/releases/tag/nightly)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1-62B47A?style=flat-square)](https://neoforged.net/)
[![NeoForge](https://img.shields.io/badge/NeoForge-21.1.x-E05D25?style=flat-square)](https://neoforged.net/)
[![License](https://img.shields.io/github/license/KyleBeep/Legacy-Connector?style=flat-square)](LICENSE)

[**Compatibility list**](https://kylebeep.github.io/Legacy-Connector/) ·
[**Download**](#download) ·
[**Wiki**](docs/wiki/Home.md) ·
[**Report a problem**](https://github.com/KyleBeep/Legacy-Connector/issues)

<img src="docs/images/thaumometer.png" alt="Scanning with Thaumcraft 4's Thaumometer on NeoForge 1.21.1" width="85%">

</div>

## About

Legacy Connector loads mods built for **Minecraft Forge 1.20 – 1.20.6 (NeoForge 1.20.2 – 1.20.6 too), 1.19.x, 1.18.x, 1.17.x, 1.16.x, 1.15.x, 1.14.x, 1.13.2, 1.12.x, 1.11.x, 1.10.x, 1.9.x, 1.8.x, 1.7.x, 1.6.x, 1.5.x, 1.4.x, 1.3.x, 1.2.x, 1.1, 1.0, and Beta 1.7.3** next to
modern NeoForge 1.21.1 mods. Each legacy jar is translated when the game loads and runs as a normal NeoForge mod, the same way
[Sinytra Connector](https://github.com/Sinytra/Connector) runs Fabric mods on NeoForge. The original jars are never modified.

Old **Fabric** mods of 1.20.1, 1.19.2, 1.18.2 and 1.16.5 are an experimental addition that works together with Sinytra Connector (see [Fabric mods](#fabric-mods)).

> [!WARNING]
> Maturity differs per version (see [Supported versions](#supported-versions)). Back up your worlds before you try a new mod set.

## Features

- **Old mods, unmodified.** For each version, Legacy Connector provides that old game's API itself: the engine, block and item ids, world generation, packets, and the rendering of old blocks and items. So even mods that use the game's internals run: Thaumcraft, Witchery, BuildCraft, Thermal Expansion, RedPower and more.
- **Plays well with modern mods.** Legacy content enters the game through the hooks a modern mod uses: biomes, placed features, loot tables, village pools, data packs. It works with the pack's other mods, and data packs can tune it.
- **Your old worlds open too.** A world of the original 1.7.10 or 1.12.2 Forge can be converted when you open it: its land, the mods' blocks and creatures, chests, machines and inventories come over, after a backup (see the [FAQ](#faq) and [what comes over](docs/wiki/Original-Worlds.md)).
- **Containers are capabilities.** Legacy tile entities and items are NeoForge item, fluid and energy capabilities: RF and Forge Energy, IC2 EU and BuildCraft MJ. Hoppers, Create and modern cables work with them.
- **Outdated libraries and some mods are bridged** to their modern equivalents instead of being loaded (see [Bridges](#bridges)).
- **Coremods** that patch other mods run as they did. Coremods that patch Minecraft's own classes are replayed at the matching places of the modern game. This is experimental; see the [FAQ](#faq).
- **Servers too.** Legacy mods run on a dedicated server. Client-only mods are skipped there.
- **Fast after the first launch.** Translations are cached, and `logs/legacyconnector-report.txt` lists what was detected for each jar.

## Supported versions

| Legacy version | Folder | Maturity | Known to work (examples) |
|---|---|---|---|
| 1.20.2 – 1.20.6 | `mods/1.20.2/` to `mods/1.20.6/` (or `mods/`) | Alpha (started) | Forge and NeoForge mods made only for these releases are translated, their networking included ([status and most downloaded mods](docs/wiki/Legacy-1.20.2-to-1.20.6-Estimate.md)) |
| Forge 1.20 – 1.20.1 | `mods/1.20.1/` | Alpha | Remapped in place onto NeoForge 1.21.1. An ATM9 pack reached a world in a real client; the pinned migration set still needs a gameplay smoke test ([evidence](docs/wiki/Compatibility-and-Status.md#recent-evidence)) |
| 1.19.x | `mods/1.19.2/` (or `mods/`; also for 1.19 to 1.19.4) | Alpha | Forge 1.19.2 mods are translated to 1.20.1 and then run on the 1.20.1 pipeline (registries, creative tabs, GUIs, loot, recipes, worldgen, mixins). Tested on dedicated servers with ATM 8 subsets ([status](docs/wiki/Legacy-1.19.2.md)) |
| 1.18.x | `mods/1.18.2/` (or `mods/`; also for 1.18 and 1.18.1) | Alpha | Forge 1.18.2 mods are translated stage by stage up to 1.20.1 (1.19.2), then run on the 1.20.1 pipeline. Tested on servers with All the Mods 7 subsets (`RegistryEvent.Register`, fluids, side-by-side libraries, Architectury 4) ([status](docs/wiki/Legacy-1.18.2.md)) |
| 1.17.x | `mods/1.17.1/` (or `mods/`) | Alpha | Forge 1.17.1 mods are translated stage by stage up to 1.20.1 (1.18.2, 1.19.2), then run on the 1.20.1 pipeline. Link-checked on 268 jars |
| 1.16.x | `mods/1.16.5/` (or `mods/`; also for 1.16 to 1.16.4) | Alpha | Forge 1.16.5 mods get Mojang names and are translated stage by stage up to 1.20.1 (1.17.1, 1.18.2, 1.19.2), then run on the 1.20.1 pipeline. A dedicated server with 133 ATM 6 jars starts, generates the world and runs its self test ([status](docs/wiki/Legacy-1.16.5.md)) |
| 1.15.x | `mods/1.15.2/` (also for 1.15 and 1.15.1) | Alpha (started) | Forge 1.15.2 mods take one more stage in front of 1.16.5. Five small mods load on a test server (Fantasy Weapons, xptome, Void Totem and two more) ([status](docs/wiki/Legacy-1.15.2.md)) |
| 1.14.x | `mods/1.14.4/` (also for 1.14.2 and 1.14.3) | Alpha (started) | Forge 1.14.4 mods take one stage in front of 1.15.2. Six mods load on a test server with 196 blocks and 200 items ([status](docs/wiki/Legacy-1.14.4.md)) |
| 1.13.2 | `mods/1.13.2/` | Alpha | Forge 1.13.2 mods take one stage in front of 1.14.4 ([status](docs/wiki/Legacy-1.13.2.md)) |
| 1.12.x | `mods/1.12.2/` (also for 1.12 and 1.12.1) | **Beta** | Atum 2, The Midnight, The Betweenlands, Scape and Run: Parasites, Abyssalcraft; mod fluids are real fluids with buckets |
| 1.11.x | `mods/1.11.2/` (also for 1.11 and 1.11.1) | Alpha (started) | Translated as 1.12.2 with the 1.11.2 names, signatures and registration calls on top; link-checked and server-tested ([status and limits](docs/wiki/Legacy-1.11.2.md)) |
| 1.10.x | `mods/1.10.2/` (also for 1.10 and 1.10.1) | Alpha (started) | Translated as 1.12.2 with the 1.11.2 tables and the 1.10.2 ones (held-stack hooks, null-as-empty item stacks) on top; link-checked and server-tested ([status and limits](docs/wiki/Legacy-1.10.2.md)) |
| 1.9.x | `mods/1.9.4/` (also for 1.9 to 1.9.3) | Alpha (started) | Translated as 1.12.2 through the 1.9.4, 1.10.2 and 1.11.2 tables (registration, string-named entities, old fluid API, null-as-empty item stacks); link-checked and server-tested ([status and limits](docs/wiki/Legacy-1.9.4.md)) |
| 1.8.x | `mods/1.8.9/` (also for 1.8 to 1.8.8) | Alpha (started) | Translated as 1.12.2 with the 1.9.4, 1.9-1.10, 1.10.2 and 1.11.2 tables and the 1.8.9 ones (hands, sounds, `DataWatcher`, biome and sound-type constants) on top; some mods load on a headless server (BiomesOPlenty and BuildCraft Energy do not yet) ([status and limits](docs/wiki/Legacy-1.8.9.md)) |
| 1.7.x | `mods/1.7.10/` | **Beta** (the most complete) | Thaumcraft 4, Witchery, HBM's Nuclear Tech, the Reika mods, OreSpawn, Fisk's Superheroes, Morph, Galacticraft and its addons; GT New Horizons loads most of its mods |
| 1.6.x | `mods/1.6.4/` (also for 1.6.1 to 1.6.3) | **Beta** | Tinkers' Construct (smeltery included), Mo' Creatures, Twilight Forest, Forestry (played in survival) |
| 1.5.x | `mods/1.5.2/` (also for 1.5 and 1.5.1) | **Beta** | Twilight Forest, Applied Energistics 1, BuildCraft, ComputerCraft, Forestry |
| 1.4.x | `mods/1.4.7/` (also for 1.4 to 1.4.6) | **Beta** | RedPower 2, BuildCraft, ComputerCraft, Applied Energistics |
| 1.3.x | `mods/1.3.2/` (also for 1.3.1) | Alpha | ModLoader / Forge 4 mods, translated to the 1.4.7 layer. Twilight Forest, Biomes O' Plenty and Elemental Creepers load on a test server; IC2 and BuildCraft's energy module do not yet. Expect mods that load and then do little ([status and limits](docs/wiki/Legacy-1.3.2.md)) |
| 1.2.x | `mods/1.2.5/` (also for 1.2.1 to 1.2.4) | Alpha | Small ModLoader / early Forge mods, translated to the 1.4.7 layer; the big Forge-era mods are only link-probed, so expect mods that load and then do little ([status and limits](docs/wiki/Legacy-1.2.5.md)) |
| 1.1 | `mods/1.1/` | Alpha (started) | Small ModLoader mods, renamed to the 1.4.7 layer like 1.2.5 ones. The six test mods load on a test server; the bigger mods are only link-checked, so expect mods that load and then do little ([status and limits](docs/wiki/Legacy-1.1.md)) |
| 1.0 | `mods/1.0/` | Alpha (started) | Same as 1.1: a handful of small mods load on a test server ([status and limits](docs/wiki/Legacy-1.1.md)) |
| Beta 1.7.3 | `mods/b1.7.3/` | Alpha (contributor-maintained) | ModLoader and Forge 1.0 era mods: blocks, items, recipes, tile entities, GUIs, supported mob families; entities and world generation are incomplete |

**x** means every release of that line. How well mods for each release fit, such as 1.19.4 or 1.18.1: [Versions in between](docs/wiki/In-Between-Versions.md).

1.11.2, 1.10.2, 1.9.4 and 1.8.9 have all been started and are in the table above as alpha. The first 1.15.2 and 1.14.4 mods load on a test server. Not planned: the Alpha/early-Beta jar-mod era.

**Forge 1.16.5–1.20.1 mods that cannot load.** A translated mod that throws while it loads is contained and named in `logs/legacyconnector-report.txt`, and the game starts without it (set `quarantine.enabled=true` in `config/legacyconnector.properties` to automatically skip failing jars on the next launch). When a 1.20.1 library has a NeoForge 1.21.1 build (GeckoLib, Curios, Architectury, Pehkui and others), install that build: the report says for each dependency whether it is bridged, translated or missing.

More detail:
- Per-mod results: the [compatibility site](https://kylebeep.github.io/Legacy-Connector/).
- Probe figures and known problems: [Compatibility and status](docs/wiki/Compatibility-and-Status.md).
- Order and reasons: [Version roadmap](docs/wiki/Version-Roadmap.md).
- What changed recently: the [releases page](https://github.com/KyleBeep/Legacy-Connector/releases) (latest release: **v0.6.4**).

## Fabric mods

Old Fabric mods can be translated too. Legacy Connector turns them into Fabric mods for 1.21.1, and Sinytra Connector loads them. This is experimental. All four versions are on by default.

| Fabric version | Folder | Setting | Maturity | State |
| --- | --- | --- | --- | --- |
| 1.20.1 | `mods/fabric-1.20.1/` | on by default (`versions.fabric1201=false` turns it off) | Alpha (started) | About 30 mods start in automatic server and client tests ([status](docs/wiki/Fabric-1.20.1.md)) |
| 1.19.2 | `mods/fabric-1.19.2/` | on by default (`versions.fabric1192=false` turns it off) | Started | Four of the five test mods loaded in the one server test so far ([status](docs/wiki/Fabric-1.19.2-Estimate.md)) |
| 1.18.2 | `mods/fabric-1.18.2/` | on by default (`versions.fabric1182=false` turns it off) | Started | A first small set of mods loads on a test server ([status](docs/wiki/Fabric-1.18.2.md)) |
| 1.16.5 | `mods/fabric-1.16.5/` | on by default (`versions.fabric1165=false` turns it off) | Alpha (started) | A first set of six mods loads on a test server and in a test client ([status](docs/wiki/Fabric-1.16.5.md)) |

To use them:
1. Install [Sinytra Connector](https://modrinth.com/mod/connector) and [Forgified Fabric API](https://modrinth.com/mod/forgified-fabric-api) for 1.21.1.
2. For 1.18.2 and 1.19.2, set the version's line to `true` in `config/legacyconnector.properties`. 1.20.1 and 1.16.5 need no setting.
3. Put the Fabric jars into the folder of their version, not into `mods/` itself. Libraries they need must be installed as their 1.21.1 builds. The 1.16.5 folder takes mods for 1.16.2 to 1.16.5.

If a mod has an official 1.21.1 build, use that instead. A jar that holds both a Forge and a Fabric version runs as a Forge mod, from the table above.

## Bridges

Some old libraries and mods have modern replacements. **To use a bridge, install the modern mod from the second column next to Legacy Connector.** That's all: the old library isn't loaded, and the old mods that need it use the modern one instead. If the modern mod isn't installed, the old library loads as usual.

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
| Thaumcraft 4 add-ons (1.7.10) | **Thaumaturge** | Optional extra mod for pack authors, built with your own Thaumcraft 4 jar as API: add-on recipes, item aspects, essentia tiles and wand vis go to Thaumaturge, and add-ons that call Thaumcraft 4's own `ConfigItems` classes load (server-tested with Automagy, Thaumic Exploration, Thaumic Tinkerer, Thaumic Horizons, Thaumic Energistics, Forbidden Magic; infusion enchantments are not bridged) ([examples/thaumaturge-tc4-api](examples/thaumaturge-tc4-api)) |
| Tinkers' Construct add-ons (1.12.2) | **Modern Foundry**, **Neo Tinkers'** or **Tinkers' Classic** | Install one of them. Old add-ons that use Tinkers' API (fluids, materials, tool rendering) work with it. They need the original 1.12.2 Tinkers jar: put it in `mods/1.12.2/api/`, or just leave it in `mods` and Legacy Connector moves it there for you ([how](docs/wiki/Bridges.md#original-1122-apis-alongside-a-native-replacement)) |
| Tinkers' Construct add-ons (1.7.10) | **Modern Foundry** or **Neo Tinkers'** | Install either one. The old Tinkers' Construct then does not run (its jar is still needed for add-ons). The tool materials, melting, casting and alloys that add-ons add go into the modern mod. Add-ons that need the old mod's own items or blocks will not work |
| Avaritiaddons (1.12.2) | **Re:Avaritia** | Old extreme crafting recipes map to the modern mod |
| Better Questing quest books (1.7.10, 1.12.2) | **FTB Quests** | Install FTB Quests: the quest book in `config/betterquesting` converts automatically on first start (once per change, never over a book you edited) and Better Questing itself is not loaded. Saved player progress is not imported automatically |
| Hardcore Questing Mode quest books (1.7.10) | **FTB Quests** | Install FTB Quests: the quest book in `config/hqm` (`quests.hqm`) converts automatically on first start (once per change, never over a book you edited) and Hardcore Questing itself is not loaded. Reputations, reputation tasks and rewards, quest triggers and saved player progress are not carried over |

Don't want a bridge? Turn it off in `config/legacyconnector.properties` with `bridges.<name>.enabled=false` and the old library loads instead. More detail for each bridge: [Bridges](docs/wiki/Bridges.md).

## Download

> **Notice:** new CurseForge versions are stuck in CurseForge's manual review for now, so the CurseForge file is out of date. The newest builds are only available on GitHub (the [nightly](https://github.com/KyleBeep/Legacy-Connector/releases/tag/nightly) and the [latest release](https://github.com/KyleBeep/Legacy-Connector/releases/latest)) for the time being. Please download from there until the review clears.

| Channel | Where | When to use it |
|---|---|---|
| **Release** | [Modrinth](https://modrinth.com/mod/legacyconnector) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/legacy-connector) · [GitHub](https://github.com/KyleBeep/Legacy-Connector/releases/latest) | Tested builds. They come less often and collect more changes. |
| **Nightly** | [GitHub pre-release `nightly`](https://github.com/KyleBeep/Legacy-Connector/releases/tag/nightly) | Built from every push to `master`, so it gets a fix before the next release. Untested: back up your world, and name the nightly version (it is in the jar name) when you report a problem. |

## Installation

1. Install **NeoForge 21.1.x** for Minecraft 1.21.1 (Java 21) and put Legacy Connector into `mods/`. Recommended: [TerraBlender](https://modrinth.com/mod/terrablender) (NeoForge), which places old mods' biomes next to other biome mods'; without it Legacy Connector places them itself.
2. Put the legacy mods, and the libraries they need (CodeChickenLib, CoFH Core, ...), into the folder of their Minecraft version:

   ```
   mods/
     legacyconnector-<version>.jar
     1.20.1/   1.19.2/   1.18.2/   1.17.1/   1.16.5/   1.12.2/   1.11.2/   1.10.2/   1.9.4/   1.8.9/   1.7.10/   1.6.4/   1.5.2/   1.4.7/   1.3.2/   1.2.5/   b1.7.3/
   ```

   Jars you drop into `mods/` itself are moved there on launch (`legacy.autoSortMods=false` turns that off).
3. **Start the game.** The first launch translates each legacy jar, with a progress bar on the loading screen. The result is cached, so later launches are fast.
4. **Check `logs/legacyconnector-report.txt`.** For every jar it lists what was detected, which references could not be linked and which APIs were synthesized.

If a legacy mod needs a required library that is not installed, NeoForge's missing-dependency screen names the mod and the missing dependency just like a modern mod.

> [!NOTE]
> Two things to watch for (details in [Troubleshooting](docs/wiki/Troubleshooting.md)):
> - **Jars that bundle their own Mixin** (common in 1.12.2: Spartan Weaponry, MixinBooter mods) must be in their version folder before the first launch. In `mods/`, NeoForge loads them as launcher plugins before they can be translated, and the game stops with "Module ... contains package org.spongepowered...".
> - **Some file names are rejected by NeoForge** before any mod runs, for example a version part that starts with a dot (`HBM-NTM-.1.0.27_X5863.jar`). Such a jar is not sorted for you: put it into its version folder by hand, or rename it.

## Configuration

Settings are in `config/legacyconnector.properties`. The file is written with defaults and comments on first start, and you can also edit it in game under *Mods → Legacy Connector → Config*. Common ones:

| Key | Default | Effect |
| --- | --- | --- |
| `mods.skip` | empty | Legacy mod ids to leave out entirely |
| `bridges.<name>.enabled` | `true` | `false` loads the legacy library (`baubles`, `waila`, `theoneprobe1122`, `nei`, `cofhEnergy`, `patchouli`, `mixinbooter`, `crafttweaker1122`, `avaritia1122`, `betterquesting`, `betterquesting1122`, `hqm`, `gtnhmixins`, `minetweaker1710`, `thaumcraft1710`, `tconstruct1710`, `tconstruct1122`, `forestry`) instead of its modern replacement |
| `assets.oldTextureReplacements` | `true` | Textures a mod of 1.5.2 or older brings under the game's own names replace the game's (below your resource packs) |
| `experimental.forge1201`, `versions.minecraft1192`, `versions.minecraft1182`, `versions.minecraft1171`, `versions.minecraft1165`, `versions.minecraft1152`, `versions.minecraft1144`, `versions.minecraft1112`, `versions.minecraft1102`, `versions.minecraft194`, `versions.minecraft189`, `versions.minecraft132`, `versions.minecraft125` | `true` | Turn Forge 1.20.1, 1.19.2, 1.18.2, 1.17.1, 1.16.5, 1.15.2, 1.14.4, 1.11.2, 1.10.2, 1.9.4, 1.8.9, 1.3.2 or 1.2.5 support off |
| `deepLayer.enabled` | `true` | Spread legacy ores down to the modern world bottom (same total per chunk as the original mod) |
| `legacyBiomeFrequency` | `1.0` | How much overworld land legacy biomes take (`0` = none in new chunks) |
| `worldgen.oldBiomeGround` | `new` | 1.7.10 and 1.12.2 biomes stand on ground of the height and relief they had in their own version. `new`: in newly created worlds; `all`: in the new chunks of existing worlds too; `false`: in none ([details](docs/wiki/World-Generation.md#the-old-ground-in-an-existing-world)) |
| `worldgen.modernDimensionTerrain` | `false` | `eligible`: 1.7.10 mod dimensions built on the standard height noise get modern terrain, blended smoothly across biome borders; `true`: every mod dimension (map-driven ones lose their shape); `false`: none ([details](docs/wiki/Mod-Dimensions.md#modern-terrain-for-mod-dimensions)) |
| `dimensions.names`, `biomes.names`, `blocks.names` | `default` | Readable names for numbered legacy content: dimensions such as `lotr:middle_earth`, biomes, unreadable block/item ids (`modid:legacy:name` entries; old ids keep working; every start writes the resolved table to `config/legacyconnector/names.txt`, [details](docs/wiki/Name-Mappings.md)) |
| `villages.legacyBuildings` | `true` | Legacy village buildings join the vanilla village pools |
| `oreDictionary.sameThings` | `false` | `true`: a legacy mod's plant, sapling, leaves, log, planks, food or seed shares a tag with another mod's item of the same kind and name, and legacy recipes take any of them ([details](docs/wiki/Recipes.md#the-same-thing-from-different-mods)) |
| `legacy.unloadGameDimensions` | `true` | 1.7.10 and 1.12.2 mods may unload the Nether and the End as in those versions (they load again when somebody goes there). **A mod whose original did so may then delete everything saved in that dimension, buildings of players and content of other mods included** (e.g. a ritual that resets the End); it cannot be brought back. `false`: both stay loaded and are never deleted that way ([details](docs/wiki/Mod-Dimensions.md#unloading-a-dimension)) |
| `modernizeTextures` | `true` | Swap old vanilla art inside legacy textures for the modern vanilla textures |
| `items.modernCombat` | `true` | Legacy swords and tools (1.7.10 and older, plus Beta 1.7.3) use the current attack cooldown and sweep; `false` brings back the old game's combat without a cooldown (then `combat.legacyAttacks` applies) and leaves the view alone when a bow of a mod of 1.11.2 or older is drawn |
| `experimental.nativeApiLibraries` | `true` | A 1.12.2 mod that a native 1.21.1 build of the same mod replaces serves its 1.12.2 add-ons as an API library (the jar is not moved); `false` runs both copies ([details](docs/wiki/Bridges.md#original-1122-apis-alongside-a-native-replacement)) |
| `perf.classOnlyCache` | `true` | The translation cache keeps only what the layer changed; unchanged textures, sounds and data are read from your installed jars (never modified or moved), so the cache takes 55 to 80 % less disk. `false` stores whole translated jars |
| `quarantine.enabled` | `false` | `true`: automatically record failing 1.16.5–1.20.1 mods in `.legacyconnector/quarantine.tsv` and skip them on the next launch |

Every key (textures, ore backgrounds, world height, coremods, energy rates, `perf.*` switches, ...) is documented on the [Configuration](docs/wiki/Configuration.md) page.

## FAQ

<details>
<summary><b>Will mod X work?</b></summary>

Check the [compatibility site](https://kylebeep.github.io/Legacy-Connector/), then `logs/legacyconnector-report.txt` after a launch. Some mods won't run, by design or because they can't:
- Mods that only patch the old engine (performance patches, id extenders) are skipped on purpose.
- Mods that replace Minecraft's classes wholesale (Better Than Wolves and other patched-`minecraft.jar` mods) cannot work.
</details>

<details>
<summary><b>Can I mix mods from different Minecraft versions in one pack?</b></summary>

Yes, that is what it is for. A 1.7.10 mod, a 1.12.2 mod, a Forge 1.20.1 mod and modern NeoForge 1.21.1 mods can all be installed at once, each legacy jar in the folder of its own version. They share one world, and they meet through the modern game: items, fluids and energy move between them through NeoForge capabilities (pipes, cables and machines of one version connect to those of another), ore dictionary names become tags, and recipes become data-pack recipes that any mod's items can take part in. What does not cross versions is one mod calling another mod's code: an addon needs its parent mod from the same Minecraft version, and a library a mod requires (for example CodeChickenLib or CoFHCore) has to be the build for that mod's version. Install only one version of the same mod.
</details>

<details>
<summary><b>How is it different from Retromod and Retrofit?</b></summary>

They are different tools. These summaries come from their own project pages, so check those for the details.

- [Retromod](https://modrinth.com/mod/retromod) (MIT) also rewrites old mods' bytecode when the game loads.
  - It supports Forge, NeoForge, Fabric and Quilt.
  - Its pages recommend it for content, quality-of-life and library mods, not for mods that hook deep into the game (Create, Tinkers, Applied Energistics, and similar).
  - Some MIT-licensed portions of Retromod are adapted in this project (see [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)).
- [Retrofit](https://github.com/Astryxx/Retrofit) (Astryxx) is an interoperability mod. It lets 1.7.10 and 1.20.1 mods work together (energy systems such as RF and IC2, ore dictionary, tags). It does not load old mods onto a modern game.
- Legacy Connector is for NeoForge 1.21.1 only.
  - For each old version it provides the old game's API itself, so mods that use the game's internals can run.
  - It bridges outdated libraries to modern equivalents and exposes legacy containers as NeoForge capabilities.
</details>

<details>
<summary><b>What about coremods?</b></summary>

- **Coremods that patch other mods** run as they did.
- **Coremods that patch Minecraft's own 1.7.10 classes** (Fisk's Superheroes, Legends and the like) are partly supported, and this is experimental:
  - Legacy Connector shows their transformers the original 1.7.10 classes once and notes the hooks they insert.
  - It then calls those hooks from the matching places of the modern game: movement, gravity, natural healing, tick length, player attacks, weather, arm swing, sprint particles, entity removal, and player model render and pose.
  - Hooks in places with no modern counterpart yet do nothing. The log says how many are replayed.
- **This needs the original Minecraft 1.7.10 client jar**, which Legacy Connector does not ship.
  - It is found when 1.7.10 is installed in your launcher, and otherwise downloaded once from Mojang (`coremods.vanillaJar`, `coremods.downloadVanilla`).
  - Without it, the mods still load, without their hooks.
- **Coremods of other versions** (1.12.2: AppleCore, Quark, Charm, RandomThings; 1.6.4, 1.5.2, 1.4.7) are read the same way against their own client jar. 1.12.2 has places for many hooks, the older versions for few.

Details: [Coremods](docs/wiki/Coremods.md).
</details>

<details>
<summary><b>Does it work on a dedicated server?</b></summary>

Yes. Legacy mods run on a dedicated server too; client-only mods are skipped there.
</details>

<details>
<summary><b>Can I open a world from the original game?</b></summary>

Yes, worlds of the original **1.7.10** and **1.12.2** Forge, and, checked with small worlds only, of 1.8.9 to 1.11.2. Install the same mods in their version folders, put the world into `saves/` and open it. You are asked first, and the whole world is saved as a zip file before anything changes.

- **Comes over:** the land, the Nether and the End, the mods' dimensions and biomes (copy their configs, so that they keep their numbers), the mods' blocks and creatures, chests and machines with what is in them, and every player's inventory, armor and ender chest, with what mods saved on the player itself (such as the Aether's life shards) and, from 1.7.10, what was worn in Baubles' slots. Below the old bedrock, today's game adds its deep underground, with the mods' ores in it.
- **Does not come over:** biomes of mods that are missing (those places get one of the game's), dimensions of mods that are missing or have another number now (those a mod makes while you play, as Mystcraft does, only if the mod registers them again), what mods kept about players in files of their own, and what they saved for the whole world, such as networks, teams or quests.
- **Converted a 1.8.9 to 1.12.2 world with an earlier nightly?** Those builds turned mods' blocks and items with variants (colors, ore types, facing) into the first variant. The game says so when you open such a world. Unpack the zip made before the conversion and open that copy with the current build; what you built or changed since is not in it.
- **ID extenders:** worlds made with NotEnoughIDs, EndlessIDs, JustEnoughIDs or RoughlyEnoughIDs open like any other.
- **Without mod content:** worlds of 1.6.4 and older open without the content of their mods.
- **Worlds of 1.13 to 1.20.4 with mods** can be opened as well; Minecraft upgrades them itself. You are asked first, and the whole world is saved as a zip file. The mods' creatures stay, and so do the names, enchantments and other data of items in frames, chests and machines (checked with worlds of 1.16.5 and 1.20.1). Items of a mod that is no longer installed are lost, as in the original game. If you opened such a world with a build older than this one, what it lost does not come back by itself: use a copy made before.

If a mod is missing, its things are kept and come back when you install it. The full list is on the [Original worlds](docs/wiki/Original-Worlds.md) page.

</details>

<details>
<summary><b>What happens to my world when I remove an old mod?</b></summary>

If the mod is one for 1.15.2 or older, you are asked before the world opens, as in Forge then: continue without its blocks and items, after a backup, or leave the world as it is. A server waits for `/fml confirm` or `/fml cancel` ([details](docs/wiki/Configuration.md#worlds-with-missing-mods)).
</details>

<details>
<summary><b>Does it work on Fabric or Forge?</b></summary>

Legacy Connector itself needs NeoForge 1.21.1; it does not run on the Fabric or Forge loader. Fabric mods made for 1.21.1 need only Sinytra Connector. Old Fabric mods (1.20.1, 1.19.2, 1.18.2, 1.16.5) are experimental: Legacy Connector translates them and Sinytra Connector loads them (see [Fabric mods](#fabric-mods)).
</details>

## Addon API

Other NeoForge 1.21.1 mods can build on the legacy mods through a small public API that ships inside the Legacy Connector jar (API 0.5,
package `org.kylebeep.legacyconnector.api`). An addon is an ordinary NeoForge mod; it never touches the internals of the layer. It can:

- react to the legacy load phases, and to a legacy mod failing or missing a dependency;
- call a legacy mod's own classes by their original names, and convert items, blocks, fluids and tile entities between legacy and modern;
- expose legacy tile entities and items as NeoForge capabilities (items, fluids, energy) on top of the ones the layer already provides;
- read the legacy ore dictionary and tool materials, and send inter-mod messages to legacy mods (new in 0.4);
- change the recipes translated from legacy mods (shared ingredients, another result) and let legacy code read one block as another (new in 0.5).

The API does not break in patch releases. Guide, support per legacy version and an example addon (modern aspects for Thaumcraft 4):
[Addon API](docs/wiki/Addon-API.md). [Legacy Connector Extras](https://github.com/KyleBeep/Legacy-Connector-Extras) is an optional addon
built on it (Tetra and Tinkers' materials from other mods' metals, shared machine recipes).

## Reporting problems

Open a [GitHub issue](https://github.com/KyleBeep/Legacy-Connector/issues) and attach these as files:
- `logs/latest.log`
- `logs/legacyconnector-report.txt`
- the crash report, if there is one

In the game (0.5.3 and later) `/legacyconnector report` writes one zip with the logs and the mod list (user name and paths removed) that you can attach instead.

Also say:
- the Legacy Connector version (for a nightly, the full version)
- the mod and its Minecraft version
- what you did

Crash reports of a translated mod belong here, not with the mod's author. For questions, join the [Discord](https://discord.gg/vC6x4Kwwdq).

## Screenshots

All taken in a real NeoForge 1.21.1 client, with unmodified legacy mods that have no modern version, running next to modern content. The older versions have their own [gallery](docs/screenshots/old-versions/README.md).

<table>
<tr>
<td width="50%"><img src="docs/images/witchery-ritual.png" alt="A Witchery ritual site"><br><sub><b>Witchery (1.7.10)</b>: ritual circle, altar, witch's oven, kettle and crops, drawn by Witchery's own renderers</sub></td>
<td width="50%"><img src="docs/images/create-aeronautics-ship.png" alt="A Create Aeronautics airship carrying legacy blocks"><br><sub><b>Create Aeronautics + 1.7.10 blocks</b>: Thaumcraft jars, an Iron Chest, a RotaryCraft engine and ChromatiCraft crystals on a Sable airship</sub></td>
</tr>
<tr>
<td><img src="docs/images/thaumonomicon.png" alt="The Thaumonomicon"><br><sub><b>Thaumcraft 4</b>: the Thaumonomicon, drawn by Thaumcraft's own font renderer and book code</sub></td>
<td><img src="docs/images/thaumcraft-workshop.png" alt="A Thaumcraft workshop"><br><sub><b>Thaumcraft 4</b>: a workshop with infusion altar, crucible, alembics, essentia jars and an aura node</sub></td>
</tr>
<tr>
<td><img src="docs/images/hbm-nuke.png" alt="An HBM nuclear explosion"><br><sub><b>HBM's Nuclear Tech (1.7.10)</b>: fireball, mushroom cloud and scorched crater from HBM's own effect code</sub></td>
<td><img src="docs/images/fisk-doc-ock.png" alt="Fisk's Superheroes Doctor Octopus"><br><sub><b>Fisk's Superheroes (1.7.10)</b>: Doctor Octopus's suit, its abilities on Fisk's own HUD</sub></td>
</tr>
<tr>
<td><img src="docs/images/legacy-village-components.png" alt="Legacy village components in a modern village"><br><sub><b>Villages in All the Mods 10</b>: Witchery's town walls and Thaumcraft's wizard tower in a vanilla village</sub></td>
</tr>
<tr>
<td><img src="docs/images/atum-creatures.png" alt="Atum's creatures"><br><sub><b>Atum 2 (1.12.2)</b>: the desert dimension and its creatures, from Atum's own chunk generator</sub></td>
<td><img src="docs/images/midnight-bog.png" alt="The Midnight's Deceitful Bog"><br><sub><b>The Midnight (1.12.2)</b>: the Deceitful Bog under the mod's night sky</sub></td>
</tr>
<tr>
<td><img src="docs/images/srparasites-lineup.png" alt="Scape and Run: Parasites on 1.21.1"><br><sub><b>Scape and Run: Parasites (1.12.2)</b>: parasites drawn by the mod's own renderers, Complementary shaders</sub></td>
<td><img src="docs/screenshots/old-versions/1.6.4/tinkers-smeltery-molten-metal-survival-shaders.jpg" alt="Tinkers' Construct smeltery on 1.6.4"><br><sub><b>Tinkers' Construct (1.6.4)</b>: the smeltery melting ore, in survival</sub></td>
</tr>
<tr>
<td><img src="docs/screenshots/old-versions/1.4.7/redpower-logic-not-gate-lever-lamp-lit-survival-shaders.jpg" alt="RedPower 2 on 1.4.7"><br><sub><b>RedPower 2 (1.4.7)</b>: lever, red alloy wire, NOT gate and lamp</sub></td>
<td><img src="docs/screenshots/old-versions/1.5.2/applied-energistics-1-controller-terminal-drive-shaders.jpg" alt="Applied Energistics 1 on 1.5.2"><br><sub><b>Applied Energistics 1 (1.5.2)</b>: controller, terminal and drive</sub></td>
</tr>
</table>

## Building from source

You need JDK 21 or 25 (the build uses the one in `JAVA_HOME`):

```sh
./gradlew bundleJar        # the distributable jar: build/dist/legacyconnector-<version>.jar
./gradlew build            # everything, with the checks
```

To contribute:
- Read [Development](docs/wiki/Development.md) (test tools, regression suites) and [`AGENTS.md`](AGENTS.md) (design rules and workflow).
- The [Architecture](docs/wiki/Architecture.md) page explains how the translation works.

The full technical documentation starts at the [wiki home](docs/wiki/Home.md).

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

## License

Legacy Connector is released under the [MIT License](LICENSE).

**Modpacks:** anyone may include Legacy Connector in a modpack, on any platform, without asking for permission. This covers Legacy Connector
only; the legacy mods you put next to it keep their own licenses.

This project contains no Minecraft, Forge or third-party mod code. Do not commit or redistribute legacy mod jars; users supply their own.
Third-party libraries and the MIT-licensed portions adapted from Retromod are listed in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).
