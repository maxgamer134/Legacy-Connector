---
name: shim-stubs-reached
description: Shim stubs that mods really called in kept test logs, ranked (2026-12-25), and what is left of the November gap lists
metadata:
  type: project
---

`tools/compat/stub_hits.py <log or folder>...` ranks the stubs that were called: it reads "Legacy API X is not implemented yet; using a default" in logs and the `legacyconnector-degraded.txt` ledgers. A stub that no mod calls costs nobody anything, so work from this list and not from the link probe's.

## The November lists against the shim of 2026-12-25
Counted by reading the sources, so "there" means the member has a body, not that it was seen working.

| List | There | Empty body | Not there |
|---|---|---|---|
| [[shim-gaps-1710-missing]] | 3 of 3 vanilla members | | |
| [[shim-gaps-1710-stubs]] | 344 | 43, mostly constructors without arguments | 156 |
| [[shim-gaps-1122-missing]] | 9 of 9 | | |
| [[shim-gaps-1122-stubs]] | 455 | 32 | 52 |

What is not there is mostly the inside of renderer replacements and performance mods, OpenGL capability fields, and other mods' own members listed under a vanilla class.

## Reached in 82 kept logs: 18 stubs
Fixed since the log was written: 12, one of them below, the others (`ItemBlock.setTranslationKey`, `ModLoader` game mode, `registerChatListener`, `registerTickHandler`, `ChunkProviderServer.func_152380_a`, `WorldProvider.shouldMapSpin`, `StructureVillagePieces$Start.getBiomeProvider`, `WorldSpecificSaveHandler.getMapFileFromName`, `FMLControlledNamespacedRegistry.getDefaultValue`, `World.setBlockAndMetadataWithNotify`, `BlockRailBase$Rail.func_94511_a`).

- `BlockButton.updateNeighbor` (1.7.10): the shim had it under its id only. One case of a whole class: 49 fields and a number of methods were out of mods' reach that way. `ShimReadableNamesTest` guards it.
- `ForgeEventFactory.onPlayerSleepInBed` (1.12.2): added.
- `DispenserBehaviors.registerDispenserBehaviours()` (1.6.4): doing nothing is right, the game has registered its behaviours by then.
- `Item.getSubItems` with the item as an argument (1.10.2, Botania): fixed by d3f4426c83. Botania's items call `super.getSubItems` through its own `ItemMod`, which the redirect rows did not see before; the mc1102 suite of 2026-12-24 no longer reaches the stub.
- `WorldProvider.setCloudColor`: a mod's own method, not the game's.

## A second count, 25 December: 345 kept logs and ledgers, 6 stubs

| Reached | Version | What it costs | State |
|---|---|---|---|
| `EntityRenderer.renderHand(float, int)` (Morph) | 1.7.10 | the player in first person has no hand while changed into a mob | written, `OwnArm1710Test`; the picture is `morph1710-kill-and-change`, not seen yet |
| `RenderGlobal.updateDestroyBlockIcons()` (iChunUtil's portals) | 1.12.2 | the breaking stages of a renderer the mod builds itself | written, not seen in a client |
| `mcc$takeLegacyConstructorArgs` of `MapGenNetherBridge`, `EntityDamageSource`, `FurnaceRecipes` | 1.7.10 | nothing now | only in logs of older builds; `CoremodConstructorTails.REPLAYED` leaves these to the runtime |
| `API.registerBookmarkContainerHandler` (NEI) | 1.7.10 | no bookmark button for that screen | open: JEI has bookmarks of its own |

The logs cover what the scenarios and server tests do, not hours of play: run it again over new logs.

## A third count, 27 December: 3470 logs and 113 ledgers since 20 December, 2 stubs
`ClientPlayerEntity.spawn()` and `InteractionManager.preparePlayerRespawn(PlayerEntity)` (Beta, through StationAPI): empty in Beta's own code too, now empty methods.

A stub that is called says so; an event that nobody posts does not. A scan of 7298 jars for the event classes no layer code creates gave what `tools/dev/event-audit.tsv` lists under
`PlayerWakeUpEvent`, `HarvestCheck`, `FluidEvent` and `CanUpdate`: the first three are posted now, unit tests only.
