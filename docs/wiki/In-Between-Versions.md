# Versions in between

Legacy Connector has its own support for one release of each Minecraft line, usually the last one (1.12.2, 1.16.5, 1.19.2, ...).
This page says what happens with mods made for the other releases of a line, such as 1.12.1 or 1.19.4.

**If a mod also has a build for a supported release, take that one.** It is always the safer choice.

## How to read the table

- **Fits** counts mods that find everything they use after translation (the offline link check, see [Development](Development.md)). It is not a
  test in the game: a mod that fits can still have faults.
- **Server test** means that a small set of mods made only for the releases in between also starts on a dedicated server and registers its content.
  So far this has been done for 1.12.x: 10 mods, none failed, 294 blocks, 1083 items and 11 creatures. For 1.15.x, eight mods loaded and all 2045 blocks passed the check. For 1.20, eight mods loaded and all 495 blocks passed the check.
  For 1.14.2 and 1.14.3, eleven mods loaded and all 1110 blocks passed the check (suite `between114`); blocks and creatures of five of them draw in a
  client (scenario `between114-blocks`).
  For 1.19, ten mods made only for 1.19, 1.19.1, 1.19.3 and 1.19.4 loaded and none failed (suite `mc119`); 17 candle cake blocks of one of them are
  placeholders, because 1.21.1 takes only a candle as the candle of a cake.
  For 1.6 and older, one set per line: 1.6.1 and 1.6.2 with 14 mods (681 items, 88 blocks), 1.5 and 1.5.1 with 11 mods (164 items, 24 blocks), 1.4.4 to 1.4.6
  (501 items, 70 blocks), 1.4.2 with 6 mods (312 items, 51 blocks), 1.2.3 and 1.2.4 with 9 mods (173 items, 27 blocks); no mod failed.
  The sets for 1.2.3 to 1.6.2 are the suites `between12`, `between14`, `between142`, `between15` and `between16` in `tools/dev/verify/suites/`.
- The samples are up to about 60 of the most downloaded Forge builds on Modrinth that do **not** also name the supported release.
- A line gets an **x** (1.12.x) when mods for all its releases fit about as well as those for the supported one.

## State on 26 December 2026

| Line | Release | Taken as | Fits | Supported release, for comparison | Verdict |
|---|---|---|---|---|---|
| **1.12.x** | 1.12 | 1.12.2 | 58 of 59 | 52 of 53 | works like 1.12.2 (server test passed) |
| | 1.12.1 | 1.12.2 | 34 of 35 | 52 of 53 | works like 1.12.2 |
| **1.20** | 1.20 | 1.20.1 | 47 of 48 | 27 of 29 | works like 1.20.1 (server test passed) |
| **1.19.x** | 1.19 | 1.19.2 | 40 of 47 | 27 of 28 | a bit behind 1.19.2 (server test passed) |
| | 1.19.1 | 1.19.2 | 53 of 56 | 27 of 28 | nearly like 1.19.2 (server test passed) |
| | 1.19.3 | the 1.19.2 pipeline, after a stage of its own | 34 of 37 | 27 of 28 | nearly like 1.19.2 (server test passed) |
| | 1.19.4 | the 1.19.2 pipeline, after a stage of its own | 55 of 58 | 27 of 28 | nearly like 1.19.2 (server test passed) |
| **1.18.x** | 1.18 | 1.18.2, with a step of its own | 41 of 51 | 27 of 30 | most fit; some world generation code still does not (server test passed) |
| | 1.18.1 | 1.18.2, with a step of its own | 36 of 45 | 27 of 30 | same as 1.18 |
| **1.17.x** | 1.17 | 1.17.1 | 5 of 5 | 36 of 37 | works like 1.17.1 (Forge was never made for 1.17 itself, so there are hardly any such mods) |
| **1.16.x** | 1.16.4 | 1.16.5 | 60 of 60 | 36 of 37 | works like 1.16.5 |
| | 1.16.3 | 1.16.5 | 56 of 58 | 36 of 37 | works like 1.16.5 |
| | 1.16.2 | 1.16.5 | 53 of 54 | 36 of 37 | works like 1.16.5 |
| | 1.16.1 | 1.16.5 | 45 of 51 | 36 of 37 | nearly like 1.16.5, with a step of its own (server and client test passed on a few mods) |
| | 1.16 | 1.16.5 | 40 of 46 | 36 of 37 | takes the same step as 1.16.1 |
| **1.15.x** | 1.15 | 1.15.2 | 29 of 31 | 37 of 41 | works like 1.15.2 (server test passed) |
| | 1.15.1 | 1.15.2 | 45 of 51 | 37 of 41 | works like 1.15.2 |
| **1.14.x** | 1.14.3 | 1.14.4 | 31 of 32 | 37 of 43 | works like 1.14.4 (server and client test passed) |
| | 1.14.2 | 1.14.4 | 30 of 32 | 37 of 43 | works like 1.14.4 (server and client test passed) |
| | 1.14, 1.14.1 | 1.14.4 | Forge released no builds for these | 37 of 43 | nothing missing |
| **1.13** | 1.13, 1.13.1 | 1.13.2 | Forge released no builds for these | 28 of 41 | nothing missing |
| **1.11.x** | 1.11 | 1.11.2 | 29 of 30 | 49 of 54 | works like 1.11.2 |
| | 1.11.1 | 1.11.2 | 3 of 3 | 49 of 54 | works like 1.11.2 |
| **1.10.x** | 1.10 | 1.10.2 | 26 of 26 | 48 of 54 | works like 1.10.2 |
| | 1.10.1 | 1.10.2 | 3 of 3 | 48 of 54 | works like 1.10.2 |
| **1.9.x** | 1.9 | 1.9.4 | 54 of 57 | 48 of 49 | works like 1.9.4 |
| | 1.9.1 to 1.9.3 | 1.9.4 | hardly any mods exist | 48 of 49 | taken |
| **1.8.x** | 1.8 | 1.8.9 | 39 of 42 | 44 of 46 | works like 1.8.9 |
| | 1.8.8 | 1.8.9 | 16 of 18 | 44 of 46 | works like 1.8.9 |
| | 1.8.1, 1.8.2 | 1.8.9 | 3 of 3 | 44 of 46 | works like 1.8.9 |
| | 1.8.3 to 1.8.7 | 1.8.9 | no mods made only for these exist | 44 of 46 | such a mod would be read as 1.8.9 |
| **1.7.x** | 1.7.2 | 1.7.10 | 39 of 40 | 50 of 51 | works like 1.7.10 |
| | 1.7.3 to 1.7.9 | 1.7.10 | no mods made only for these exist | 50 of 51 | such a mod would be read as 1.7.10 |
| **1.6.x** | 1.6.2 | 1.6.4, with a name table of its own | 18 of 20 | 41 of 42 | works like 1.6.4 (server test passed); the other two miss a mod they need |
| | 1.6.1 | 1.6.4, with a name table of its own | 4 of 4 | 41 of 42 | works like 1.6.4 (server test passed) |
| | 1.6.3 | 1.6.4 | no mods made only for it found | 41 of 42 | taken |
| **1.5.x** | 1.5.1 | 1.5.2, with a name table of its own | 19 of 19 | 41 of 44 | works like 1.5.2 (server test passed) |
| | 1.5 | 1.5.2, with a name table of its own | 13 of 13 | 41 of 44 | works like 1.5.2 (server test passed) |
| **1.4.x** | 1.4.6 | 1.4.7, with a name table of its own | 6 of 8 | 43 of 44 | works like 1.4.7 (server test passed) |
| | 1.4.5 | 1.4.7, with a name table of its own | 18 of 19 | 43 of 44 | works like 1.4.7 (server test passed) |
| | 1.4.4 | 1.4.7, with a name table of its own | 8 of 8 | 43 of 44 | works like 1.4.7 (server test passed) |
| | 1.4.2 | 1.4.7, with a name table of its own | 13 of 15 | 43 of 44 | works like 1.4.7 (server test passed) |
| | 1.4, 1.4.1, 1.4.3 | 1.4.7 | too few mods to tell | 43 of 44 | taken |
| **1.3.x** | 1.3.1 | 1.3.2, with a name table of its own | too few mods to count | 28 of 32 | works like 1.3.2: the three mods we have (Elemental Creepers, Rei's Minimap, Timber) do their main job in a client test |
| **1.2.x** | 1.2.4 | 1.2.5, with a name table of its own | 3 of 3 | 43 of 46 (1.2.5) | works like 1.2.5 (server test passed) |
| | 1.2.3 | 1.2.5, with a name table of its own | 14 of 14 | 43 of 46 (1.2.5) | works like 1.2.5 (server test passed) |
| | 1.2.1, 1.2.2 | 1.2.5 | no mod to measure | 43 of 46 (1.2.5) | a mod would be read as 1.2.5; the one jar found (also made for 1.2.3) replaces the game's own classes and is not taken |

In 1.6 and older many archives are not mods for Forge or ModLoader but patches: they replace classes of the game itself. Those are not taken and not counted.
The figure for 1.2.5 is that of its larger archive corpus ([Legacy 1.2.5 corpus](Legacy-1.2.5-Corpus.md), measured on 16 November 2026).

### Builds that do not link fully

- **1.19.3:** Animatic Title uses a drawing method of text labels, Iceberg a tooltip painter and Distant Horizons the game's lighting and chunk internals
  that the layer does not have.
- **1.19.4:** two mods read fields their own classes do not have, so the fault is in the mod. Symlink Check creates a world storage object the layer
  does not have.
- **1.4.2:** Not Enough Items 1.4.2.1 uses two members (`ConfigFile.getSortedTagList`, `ServerUtils.getWorld`) that the CodeChickenCore build measured
  with it (0.6.12) does not have. MiscPeripherals 1.3b1 needs ComputerCraft and CCTurtle, which were not in the set; nothing else is missing.
- **1.4.6:** ChickenChunks 1.3.1.2 and EnderStorage 1.4.1.5 both use `PacketCustom.sendToPlayer`, which the CodeChickenCore build measured with them
  (0.8.1.3) does not have.

Forge's file list has builds for 1.13.2, 1.14.2, 1.14.3 and 1.14.4, and none for 1.13, 1.13.1, 1.14 and 1.14.1. A jar that names one of these four was
built against a neighbouring release or is not a Forge mod.

Mods made only for Minecraft 1.20.2 to 1.20.6 (Forge or NeoForge) are translated with a step of their own (alpha): put them into `mods/1.20.2/` to
`mods/1.20.6/`, or into `mods/`. Many mods that use networking do not fit yet, and none of this has been run in a game
([1.20.2 to 1.20.6](Legacy-1.20.2-to-1.20.6-Estimate.md)).

### What does not fit among the 1.18 and 1.18.1 mods

Here each mod is checked alone, with the mods it requires. "Fits" means that every reference links; it does not mean that the mod was played.

- **Built for another version or loader** (nothing to do here): Cave Tweaks (a 1.16 build); CreativeCore (parts of the jar call methods it no
  longer has); Effortless Building, FallingTree and most of WorldEdit's gaps (the Fabric half of a jar made for both loaders); MTR (a bundled
  library's hooks for the pre-1.13 launcher).
- **A library that does not fit:** Biomes O' Plenty (TerraBlender's 1.18 interface; the 1.21.1 TerraBlender that takes its place has another);
  Snowy Spirit and Supplementaries (the only Selene on Modrinth is the 1.18.2 build).
- **Ours, still missing:** the structure code of 1.18 and 1.18.1 (Integrated Dungeons and Structures, Repurposed Structures,
  Supplementaries): those versions placed a structure by the spacing a mod put into `StructureSettings`, and the layer has no such settings for
  their structure features, only for 1.17.1's; registry internals (Dynamic Registries); the old light engine (Distant Horizons); data generator
  code (Paladin's Furniture).
- **Structures of mods that fit:** a 1.18 or 1.18.1 mod that sets the spacing of its structures in code can load without a fault and still generate none of
  them, for the same reason. This comes from reading the code; it has not been measured mod by mod.

## Where to put the jar

Use the folder of the supported release of the line: a mod for 1.12.1 goes into `mods/1.12.2/`, one for 1.16.4 into `mods/1.16.5/`.
A folder named after a release in between, such as `mods/1.12.1/`, is read as well.

How the folder and the jar decide together, for Minecraft 1.0 to 1.6.4:

- **The folder decides the line.** A jar in `mods/1.5.2/` is read as a mod for 1.5, 1.5.1 or 1.5.2, whatever else it looks like a little.
- **The jar's own names decide the release within the line.** A mod for 1.5.1 in `mods/1.5.2/` is read as 1.5.1. When the names fit several
  releases, the folder's release is taken, then the version the mod declares, then the supported release.
- **A jar in the wrong folder that is clearly something else goes by its names:** when another line explains at least nine tenths of the game
  names it uses, and the folder's line clearly fewer. `logs/legacyconnector-report.txt` then says so and names the folder the jar belongs in.

A jar directly in `mods/` is told by its names and what it declares, and is moved into the folder of the supported release. A mod that uses hardly any names
of the game cannot be told that way: put it into the folder of its version yourself.

## Why a release in between can fail

- **1.6 and older:** the game's internal names were scrambled anew in each release, so a mod for 1.5.1 names other classes than one for 1.5.2. A
  name table per release solves this.
- **1.13 and newer:** the names are stable, but some small releases changed the game's code a lot (1.16.2, 1.18.2, 1.19.3, 1.19.4). Such a mod also
  fails on the original Forge of the later release. It needs a translation step of its own.
