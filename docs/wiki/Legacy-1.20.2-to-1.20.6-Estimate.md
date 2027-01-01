# Minecraft 1.20.2 to 1.20.6 (Forge and NeoForge)

Mods made only for one of these releases are translated since 1 January 2027 (alpha). **None of it has been run in a game**: the figures below come
from offline checks. How 1.20.1 is translated: [Legacy 1.20.1 estimate](Legacy-1.20.1-Estimate.md).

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

## What does not work yet

The networking of these releases (NeoForge 20.4's payloads, Forge 48 to 50's channels, NeoForge 20.2's `SimpleChannel`) and `ITeleporter`,
`IPlantable`/`PlantType` and `GameRenderer.cycleEffect` are translated; none of it has run in a game. Data generators do not run in a game.

Offline probe: `python tools/compat/probe.py <dir> --mc 1.20.N` (the 1.20.1 gap report; each jar's release is read from the jar). Mods to probe:
`python tools/compat/fetch_probe_mods.py 1.20.N <dir> [--loader neoforge]`.

Also not checked: data packs of these releases (recipe, loot and component formats of 1.20.5 and 1.20.6 against the 1.21.1 formats, folder names),
mixins, and network protocols between client and server.

## Order of work

1.20.6 first (Mojang names, one step from 1.21), then 1.20.4 (the most used of these releases), then 1.20.2. 1.20.3 and 1.20.5 need little of their own.
