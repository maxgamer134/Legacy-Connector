# Fabric mods of Minecraft 1.18.2: design and state

[Home](Home.md) | [Fabric 1.20.1](Fabric-1.20.1.md) | [Fabric 1.19.2](Fabric-1.19.2-Estimate.md) | [Forge 1.18.2](Legacy-1.18.2.md)

State (2026-12-23): **groundwork, not run in a game; on by default since 2027-01-01 (`versions.fabric1182=false` turns it off).** The way of a jar, the names and the install are those of
[Fabric 1.20.1](Fabric-1.20.1.md) and [1.19.2](Fabric-1.19.2-Estimate.md); this page has only what differs.

## What it is worth

Modrinth lists 5,678 Fabric mods with a 1.18.2 file. 269 have no file for a newer Minecraft, all of them small (the largest has 32,870 downloads). Of the 700 most
downloaded, 27 can only be reached as Fabric mods, and all 27 have a newer build, which is the better source.

## Which jars

- `fabric.mod.json`, `depends.minecraft`: a range that admits 1.18.2, 1.18.1 or 1.18 and not 1.21.1. An open range (`>=1.18`) is left to Sinytra Connector unless
  the player puts the jar into `mods/fabric-1.18.2/`.
- A jar that several versions admit goes to the newest one switched on.

## Names and stages

- Intermediary 1.18.2 -> Mojang 1.18.2 by `:loader:genFabricNames1182` at build time, never committed: 6,386 classes, 58,340 members.
- Stages `fabric-1.18.2 -> 1.18.2 -> fabric-1.19.2 -> 1.19.2 -> fabric-1.20.1 -> 1.20.1`. The passes of the 1.18.2 stage (`Random`, text components, model data) apply by
  themselves, so the text component classes and the tag and registry changes of 1.19 come from the Forge 1.18.2 tables.
- Of the 56,316 members both name, the Forge tables would miss 49 with plain 1.18.2 names and 1,484 with 1.20.1 names. The 49 are private to Realms or have a row in a
  later table, so this stage has no `mc-members.tsv`.

## Fabric API

Fabric API 0.77.0+1.18.2 against the one of 1.21.1 (`tools/compat/fabric_api_delta.py --mc 1.18.2`):

| | 1.18.2 | 1.19.2 | 1.20.1 |
|---|---|---|---|
| classes and members that are gone or changed | 293 | 258 | 245 |
| with a row | 130 | 106 | 103 |
| data generation, never runs in a game | 68 | 58 | 36 |
| without a row | 95 | 94 | 106 |

"Without a row" counts inner classes and return types one by one, and most of it is deprecated modules (the version 0 events, old key bindings and
containers). None of the 30 test mods needs one of them.

| 1.18.2 | Now | For |
|---|---|---|
| loot API v1 (`LootTableLoadingCallback`, `FabricLootPoolBuilder`, `FabricLootSupplierBuilder`) | the callbacks run inside loot API v2's events | all three versions |
| command API v1, server (`CommandRegistrationCallback`) | v2's event | all three |
| networking v0 (`ServerSidePacketRegistry`, `ClientSidePacketRegistry`, `PacketContext`) | networking v1 as the 1.20.1 rows host it; `PacketContext.getPacketEnvironment()` is missing | all three |
| command API v1, client (`ClientCommandManager.DISPATCHER`) | v2's event | 1.18.2 |
| biome selection by category, `validForBuiltInStructure`, `getStructureKey` | the 1.18.2 stage's category and structure stand-ins | 1.18.2 |
| points of interest and professions with a `PoiType` | the registered key | 1.18.2 |
| transfer API: `iterator(transaction)`, `SingleFluidStorage`, `SingleViewIterator` | without the transaction | 1.18.2 |
| fluid variant name, sprite, colour; `emitBlockQuads`/`emitItemQuads` with a `Supplier<Random>` | the 1.21.1 calls; the random source is wrapped | 1.18.2 |

The rows are in `forward/fabric-1.18.2/` and `forward/fabric-1.20.1/`, the helpers in `org.kylebeep.legacyconnector.fabric.v1_18_2` and `v1_20_1`.

## Libraries

The 43 test mods of 1.18.2 and 1.19.2 against the 1.21.1 builds of the libraries, classes and members by name:

| Library | Mods | Result |
|---|---|---|
| Mod Menu | 9 | only its entry point, which Mod Menu itself asks |
| Cloth Config with AutoConfig | 6 | everything they call is there; no rows needed |
| Fabric Language Kotlin | 4 | everything they call is there |
| Roughly Enough Items | 4 | plugin classes, read only by REI; not compared |
| Trinkets | 1 | everything it calls is there |
| Patchouli | 2 | `IComponentRenderContext.renderItemStack` with a `PoseStack` is open (1 mod) |
| Cardinal Components | 1 | the 1.20.1 rows cover it except `PlayerComponent` (Somnia), which version 6 dropped; open |

## Offline measure

30 mods from Modrinth (at most 2.5 MB each; `test-mods-fabric1182*/`, never committed): all 30 are translated, 29 have no missing reference to Minecraft, NeoForge or
Fabric API. Stylish Occult misses a structure class (`JigsawFeature`). The first translation, before the rows, missed 11 symbols in 14 of these mods. Mixins are not
counted: an injection without a place is taken out with a note.

In a game: `tools/dev/verify.sh fabric1182-a` (five mods that need no other mod and have no newer build, pinned in `tools/dev/verify/jars/fabric1182-a.json`).

## Next

1. The first start in a game.
2. Structures of 1.18.2 (`JigsawFeature` subclasses) have no stand-in for Fabric mods.
3. A model that extends `ForwardingBakedModel` and calls `super.getQuads` with a `Random` was not tried.
