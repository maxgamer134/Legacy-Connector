# Minecraft 1.20.2 to 1.20.6 (Forge and NeoForge)

Alpha. Mods made only for one of these releases are translated onto NeoForge 1.21.1; put them in `mods/1.20.2/` to `mods/1.20.6/` (or in `mods/`).
How 1.20.1 is translated: [Legacy 1.20.1 estimate](Legacy-1.20.1-Estimate.md).

## What differs

Loaders: NeoForge 20.N is Minecraft 1.20.N (20.2 to 20.6). Forge 48 is 1.20.2, Forge 49 is 1.20.3 and 1.20.4, Forge 50 is 1.20.6 (no Forge for 1.20.5).
NeoForge and Forge 1.20.6 use Mojang names; Forge 1.20.2 to 1.20.4 jars use SRG ids of their own MCPConfig.

Measured with `tools/compat/delta_120x.py` on Modrinth mods that have neither a 1.20.1 nor a 1.21.1 build: references of a jar that the 1.21.1 game
does not have.

| Release, loader | Jars | Nothing new to do | References covered by 1.20.1 rows | New missing classes | New missing members |
|---|---|---|---|---|---|
| 1.20.2 Forge | 18 | 13 | 405 | 77 | 22 |
| 1.20.2 NeoForge | 15 | 5 | 97 | 40 | 15 |
| 1.20.3 Forge | 17 | 16 | 6 | 2 | 0 |
| 1.20.3 NeoForge | 8 | 6 | 11 | 11 | 9 |
| 1.20.4 Forge | 15 | 12 | 56 | 13 | 2 |
| 1.20.4 NeoForge | 16 | 6 | 127 | 24 | 28 |
| 1.20.5 Forge | 16 | 15 | 61 | 26 | 618 (SRG ids: 1.20.4 builds filed under 1.20.5, which the script does not rename) |
| 1.20.5 NeoForge | 15 | 14 | 3 | 0 | 2 |
| 1.20.6 Forge | 15 | 11 | 40 | 13 | 1 |
| 1.20.6 NeoForge | 17 | 9 | 37 | 7 | 7 |

The script does not apply the loader's Forge to NeoForge package rules, so the "new" figures of Forge are too high. Many of the jars have no or hardly
any code: they fit easily and say little.

## Design

- **No new versions in the code.** A jar is a 1.20.1 jar (`LegacyVersion.V1_20_1`) with `release` set to `1.20.N` (`Mc120xJars`), the way 1.19.3 and
  1.19.4 jars are handled.
- **One stage per release** (`ForwardStage.G_1202` to `G_1206`), straight to 1.21.1. It reads the tables of the 1.20.1 step. Rows name what they
  replace, so a row for something a later release no longer has does nothing.
- **Where that is not enough**, because a name stayed and its meaning changed: `forward/1.20.1/changed-in-<release>.txt` lists rows that the stages
  from that release on leave out (`Mob.finalizeSpawn` from 1.20.5).
- **What changed after a release** is in `forward/changed-<release>/`: a stage reads every folder of a release later than its own
  (`changed-1.20.3`, `changed-1.20.5`, `changed-1.21`).
- **Recognition**: the `minecraft` range of `mods.toml` or `neoforge.mods.toml` names the release and neither 1.20 nor 1.20.1; without a range the
  NeoForge or Forge bound or the folder `mods/1.20.N/`. A range that admits 1.21.1, such as `[1.20.6,)`, is left to NeoForge in `mods/` and
  translated from `mods/1.20.N/`.
- **Toggles**: `versions.minecraft1202` to `versions.minecraft1206`.

## Most downloaded mods of these releases

Modrinth, 1 January 2027: the most downloaded mods with code whose newest Forge or NeoForge build is for 1.20.2 to 1.20.6 and that have no build for
1.20, 1.20.1 or 1.21 and later (255 such projects among 9376 with a build for these releases; data packs in a mod jar are left out). "Link check" is the
offline check that every class, method and field a jar names exists after translation. It says nothing about how a mod behaves.

| # | Mod | Release | Downloads | Link check |
|---|---|---|---|---|
| 1 | [Smooth Swapping 1.20.4 Port](https://modrinth.com/mod/smooth-swapping-1.20.4-port) | 1.20.4 NeoForge | 61646 | links, some features missing |
| 2 | [More Ender Pearls](https://modrinth.com/mod/more-ender-pearls) | 1.20.6 NeoForge | 24652 | links |
| 3 | [Elemental Odyssey](https://modrinth.com/mod/elemental-odyssey) | 1.20.6 NeoForge | 16495 | links |
| 4 | [Starlight (NeoForge)](https://modrinth.com/mod/starlight-neoforge) | 1.20.4 NeoForge | 13925 | not needed on 1.21.1 |
| 5 | [Lucky Pixelmon](https://modrinth.com/mod/lucky-pixelmon) | 1.20.2 Forge | 5070 | links; needs pixelmon |
| 6 | [Better Leveling](https://modrinth.com/mod/better-leveling) | 1.20.4 Forge | 4150 | links |
| 7 | [Pixel Loot](https://modrinth.com/mod/pixel-loot) | 1.20.4 Forge | 3794 | links; needs pixelmon |
| 8 | [[Gems of Powah]](https://modrinth.com/mod/gop) | 1.20.6 NeoForge | 3440 | links |
| 9 | [Breaking Minecraft Live 2024](https://modrinth.com/mod/breakingmclive2024) | 1.20.6 NeoForge | 2958 | links |
| 10 | [FPS Display Doubler](https://modrinth.com/mod/fps-display-doubler) | 1.20.4 Forge | 2356 | links |
| 11 | [The Vegan Option](https://modrinth.com/mod/the-vegan-option) | 1.20.4 NeoForge | 2301 | links, some features missing |
| 12 | [Unified Storage](https://modrinth.com/mod/unifiedstorage) | 1.20.4 Forge | 2288 | links |
| 13 | [Santa's Toys](https://modrinth.com/mod/santas-toys) | 1.20.4 NeoForge | 2259 | links |
| 14 | [Melon Wireless Redstone](https://modrinth.com/mod/wireless-redstone) | 1.20.4 Forge | 2201 | links; needs architectury |
| 15 | [Toycraft](https://modrinth.com/mod/toycraft) | 1.20.4 NeoForge | 2005 | links |
| 16 | [Copyer](https://modrinth.com/mod/copyer) | 1.20.4 NeoForge | 1918 | not translated (loads as it is or not a mod for the layer) |
| 17 | [JEChUnofficialEdition](https://modrinth.com/mod/jechunofficial) | 1.20.4 NeoForge | 1887 | links |
| 18 | [Stones of the Ancients: The lost stories](https://modrinth.com/mod/stones-of-the-ancients) | 1.20.6 NeoForge | 1821 | links |
| 19 | [Messy Mod](https://modrinth.com/mod/messy-mod) | 1.20.4 NeoForge | 1775 | links |
| 20 | [Chest Inv Sort](https://modrinth.com/mod/chestinvsort) | 1.20.6 Forge | 1767 | links |
| 21 | [Compact UI](https://modrinth.com/mod/compact-ui) | 1.20.4 Forge | 1734 | links; needs architectury |
| 22 | [Random Items Mod](https://modrinth.com/mod/random-items-mod) | 1.20.4 Forge | 1530 | links |
| 23 | [Tau](https://modrinth.com/mod/tau) | 1.20.6 NeoForge | 1483 | links |
| 24 | [Astral](https://modrinth.com/mod/astral) | 1.20.4 NeoForge | 1381 | a call fails while loading |
| 25 | [Pixelmon Photo Fix](https://modrinth.com/mod/pixelmon-photo-fix) | 1.20.4 Forge | 1294 | links |
| 26 | [Ryoamium](https://modrinth.com/mod/ryoamium) | 1.20.6 NeoForge | 1293 | links |
| 27 | [Ex Nihilo: Sequentia - JEI Addon](https://modrinth.com/mod/ex-nihilo-sequentia-jei-addon) | 1.20.4 NeoForge | 1292 | links |
| 28 | [Fastbuild](https://modrinth.com/mod/fastbuild) | 1.20.4 Forge | 1284 | links |
| 29 | [Ex Nihilo: Sequentia - Jade Addon](https://modrinth.com/mod/ex-nihilo-sequentia-jade-addon) | 1.20.4 NeoForge | 1168 | links |
| 30 | [The American Dream](https://modrinth.com/mod/the-american-dream) | 1.20.6 NeoForge | 1120 | links |
| 31 | [ColouredBundles](https://modrinth.com/mod/colouredbundles) | 1.20.6 NeoForge | 1113 | not translated (loads as it is or not a mod for the layer) |
| 32 | [Nucleus](https://modrinth.com/mod/nucleus_pauljoda) | 1.20.4 NeoForge | 1036 | links |
| 33 | [The Config Lib](https://modrinth.com/mod/tcl) | 1.20.4 NeoForge | 959 | links, some features missing |
| 34 | [Nebulus Juice Trader](https://modrinth.com/mod/nebulus-juice-trader) | 1.20.4 Forge | 911 | links |
| 35 | [Better Potions](https://modrinth.com/mod/better-potions) | 1.20.6 NeoForge | 909 | links |
| 36 | [FudgeFix](https://modrinth.com/mod/fudgefix) | 1.20.4 Forge | 909 | links |
| 37 | [Enchantment Requirements](https://modrinth.com/mod/enchantment-requirements) | 1.20.4 NeoForge | 861 | links |
| 38 | [Cobalt Config](https://modrinth.com/mod/cobaltconfig) | 1.20.4 NeoForge | 843 | links, some features missing |
| 39 | [Wiki Lookup](https://modrinth.com/mod/wiki-lookup) | 1.20.2 Forge | 826 | links; needs iceberg |
| 40 | [BouncyBalls](https://modrinth.com/mod/bouncyballs) | 1.20.4 Forge | 806 | links; needs architectury |

Not checked: [Pixelmon](https://modrinth.com/mod/pixelmon) 1.20.2 (335 MB; it has a 1.21.1 build and is not in the ranking). Several mods above need it
or Architectury; a player installs the 1.21.1 build where there is one.

## Interfaces that changed shape

A class built for 1.20.2 to 1.20.4 implements the methods its release had, so it loads and links, and the first call of a changed one is an
`AbstractMethodError`. The translator adds today's method to each implementor (`Shapes120Pass`): NeoForge's `INBTSerializable` without a registry provider
(every MCreator mod's player variables; also the overrides of `ItemStackHandler` and `EnergyStorage` saves), `IAttachmentSerializer`,
`IAttachmentCopyHandler`, `IEntityWithComplexSpawn`, the `codec()` of conditions, loot, biome and structure modifiers and recipe serializers, the serializer's
network form, and `AbstractArrow.getDefaultPickupItem`. The offline check lists what is still open (`abstractOpen`).

## What does not work yet

- Data generators do not run in a game.
- Data packs of these releases (recipe, loot and component formats of 1.20.5 and 1.20.6 against the 1.21.1 formats, folder names), mixins, and network
  protocols between client and server are not checked.

Offline probe: `python tools/compat/probe.py <dir> --mc 1.20.N` (the 1.20.1 gap report; each jar's release is read from the jar). Mods to probe:
`python tools/compat/fetch_probe_mods.py 1.20.N <dir> --loader both`. The weekly probe (`.github/workflows/probe.yml`) runs all five. Server suites:
`tools/dev/verify.sh mc1202 mc1202neo mc1204 mc1206`.
