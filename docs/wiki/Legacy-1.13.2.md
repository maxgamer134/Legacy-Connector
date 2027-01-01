# Legacy 1.13.2 (Forge 25), alpha, started 2026-12-22

A SOURCE version on the in-place Forge pipeline, the stage in front of [1.14.4](Legacy-1.14.4.md): 1.13.2 -> 1.14.4 -> 1.15.2 -> ... -> 1.21.1.
Measurements, value and what is left: [Legacy-1.13.2-Estimate](Legacy-1.13.2-Estimate.md). Back to [Home](Home.md).

**Early alpha, not a verified mod set.** The survey below was offline (unit tests and link reports). Later client observations covered a machine with a game block entity and a block outline in first and third person; see [the worker's run notes](../agent-notes/worker-nfork-2026-12-22.md). Scripted scenes on 2026-12-25 and 26 (server suite `mc1132` and a client) covered EmbellishCraft, Xerca Music, Waddles, Scarecrows and Corail Tombstone: blocks, a mob and its own task, a music sheet, effect icons, a grave after a death, particles. Nobody has played with a set of such mods for a longer time.

## Recognition

- `LegacyVersion.V1_13_2`, `Mc1132Jars` (asked before `Mc1144Jars`; toggle `versions.minecraft1132`, system property `legacyconnector.mc1132`; folder `mods/1.13.2/`).
- Not 1.13.2: Forge 26 or later, a `minecraft` range without a 1.13 version, or classes with names only 1.14 and later have.
- 1.13.2: a range that names 1.13 and nothing newer; otherwise class names 1.14 dropped (100 of the 110 real jars carry one), or the folder. `[25,)` alone decides nothing.
- 1.12.2 jars never reach the question: they have `mcmod.info`, no `mods.toml`.

## Names

Mojang has no mappings for 1.13.2. `:loader:genSrgMojang1132` (`mapping/SrgJoin1132`) joins MCPConfig 1.13.2 with the 1.14.4 names at build time: a member id 1.14.4 kept gets its Mojang 1.14.4 name.
The inputs are pinned by hash and never committed. Reviewed by hand: `forward/1.13.2/class-pairs-hand.tsv` and `member-names-hand.tsv`. A member 1.14 dropped keeps its `func_`/`field_` id, and
the stage's rows are keyed by it. The Python reference of the join is `tools/compat/join_1132.py`; the measuring tool is `tools/compat/delta_1132.py`.

Two defects of the name step (`Mcp1165Names`) were fixed for every version that uses it (1.13.2 to 1.16.5): a mod's own method that gets the same name as a renamed game method is moved aside
(`mod$name`), and jars older than 1.15.2 no longer skip that stage's field renames.

## Stage Y0 (`ForwardStage.Y0_1132`, `forward/1.13.2/`, helpers `org/.../v1_13_2/migrate`)

The most used gaps of the 110 corpus mods:

- Forge 25: `fml.common.gameevent` events, recipe types, `EnumPlantType`, `enqueueWork` and `addScheduledTask` answering Guava futures (`World1132`).
- Levels: `spawnEntity` (client worlds too), player and entity lists, game rules by name, explosions, ray traces with one result class and null for a miss (`World1132`).
- Entities: `motionX/Y/Z`, `width`, `height` and `setSize` (`LegacyEntitySizes`), entity types made from a class (spawn category by class, as 1.13 did), attribute operations as numbers (`Entity1132`).
- Blocks: shapes without a context, `onBlockActivated` with side and three floats, `BlockFaceShape` (as the block's support shape), drops decided in code: `getItemDropped`, `quantityDropped`
  and Forge's `getDrops` answer 1.21.1's `getDrops`, with fortune, silk touch and explosions as 1.13 applied them (`Blocks1132`).
- Containers: `IInteractionObject`, `NetworkHooks.openGui` and `ExtensionPoint.GUIFACTORY` over one menu type of the layer, `legacy_1_13_2` (`Menus1132`, `ClientMenus1132`); inventory fields.
- `ItemFood` as a stand-in class (`Food1132`), recipe serializers that know their name (`Recipes1132`).
- Client: numbered buttons, sliders and text fields, list entries, mouse wheel, `zLevel`, textured rectangles (`Gui1132`), model angles (`Model1132`), `LayerRenderer`, an interface until 1.14 (`Layer1132`),
  sprites registered in the stitch event.
- Recipe conditions as Forge 25 registered them (`Conditions1132`), loading bars (`StartupProgress1132`) and `GuiIngameForge`'s heights.
- The game's own containers with 1.13's constructors, for mods that open or extend them (furnace, chest, anvil, crafting table, enchanting table; `Menus1132`).
- Conditional loot functions and their serializers (`Loot1132`), the fields of the target goals (`Goals1132`, `Gaps1132`, `Sorter1132`), particle types that know their id. Unit tests only, no game yet.

Measured offline over the 110 real jars (`gap1132`, 2026-12-22; no game was run for this survey):

| | Names only | With the stage tables |
|---|---|---|
| All references link | 19 | 34 |
| Unresolved references | 82 | 67 |
| Skipped as engine or library mods | 9 | 9 |
| Distinct missing symbols | 3,323 | 2,737 |

Measured again on 2026-12-26 with the same report over another set of 151 jars, 71 of them with more than a few hundred references (so not to be compared line by
line): all references of 123 link, 43 of the 71. 512 distinct symbols are missing in the other 28, two thirds of them in Biomes O' Plenty, Futurepack and a whitelist
tool.

Members several mods call that 1.14 dropped (entity data, distances, explosions, block state questions, recipe queries, menu constructors, `IEntityOwnable`, model
animation hooks) are in `Members1132`/`ClientMembers1132`; not run in a game.

**Loot made in code (2026-12-26).** A mod's `new LootEntryItem(...)`, `new LootPool(...)`, `pool.addEntry`, `pool.getEntry(name)`, an entry's `weight`,
`new SetCount(...)`, `new EnchantWithLevels(...)`, `context.getKiller()` and `withDamageSource` are answered by `LootCode1132`. An entry of the game
has no name any more, so `getEntry` finds it as Forge named it: after its item or table, numbered (`name#0`) when the name comes again. A loot condition or function class of a mod's own with 1.13's serializer is not covered.
Not run in a game.

## Link rate (2026-12-27, GitHub run 52041007998)

26 of 41 sampled 1.13.2 jars have every reference (23 before; 20 more are engine or library mods). Added for it: `GameSettings.Options` with its buttons and sliders
(`SettingOption1132`), numbered lists (`GuiSlot`, `LegacySlotList1152`, also 1.14.4 and 1.15.2), labels, dyed mask textures, sleeping (`Sleep1132`), condition functions
(`Conditions1132`), `move`, `rayTrace` and blast density with the old arguments (`Asked1132`), `.obj` models a mod loads in code (`ObjModel1144`). Linked, not run in a game.

Left, by what is missing: entity properties of loot tables (ScalingHealth), a rider's own overlay call and enchanted loot (Balkon's WeaponMod), server level internals (WorldEdit), camera
and texture calls (HammerLib), 1.13 biome layers and flower features (Biomes O' Plenty).
No Forge was ever released for 1.13, 1.13.1, 1.14 or 1.14.1: jars listed for 1.13 are 1.12 code or for a Forge test build.

## Limits

- A 1.13.2 block without a loot table (1.13 mods ship none) drops what its class dropped in 1.13: itself, two from a double slab, a sapling from leaves, nothing from glass (`Blocks1132.withoutTable`).
  A data pack's table for the block wins. Leaves of a mod that names no sapling drop an oak's. Not run in a game.
- Skipped among the 100 most used: Forge's old `Fluid`, `FluidStack.getFluid`, the boolean `doFill` (4 to 6 jars): Forge 25 had no working fluid registry, so no game fluid stands behind them.
- An ore feature's target predicate cannot be written to data; `field` values of vanilla inventories answer 0.
- World generation: a mod's composite features (`Features1132`), the placements a biome names (`Biomes1132`), its call for the game's own structures (`Biome.addStructureFeatures`), its carvers, the biome of an old number, spawn rules and the phantom spawner are translated. Biome layers,
  chunk generator settings and chunk internals are not (estimate, section 3). Forge 25 asked no `IWorldGenerator` any more; the type is there for mods that still name it.
- A village is read-only: its center is the bell, its doors are the beds within 32 blocks (`Village1132`).
- Elytra flight from a mod's own chestplate does not work: Colytra's chestplate is crafted and worn, but the player does not glide. Colytra relies on
  Caelus 1.13.2, which makes its flight attribute only when first used (after attributes are registered, so it is neither saved nor sent to the client)
  and hooks the game's flight with a JavaScript coremod written for 1.13's methods.
  It would take two pieces, neither done: the attribute registered in time (Caelus' API class would have to be initialised while the registry is
  still open), so that Colytra's modifier reaches the client; and, in place of the three coremod hooks (which name 1.13's methods), an answer of
  "this entity can elytra fly" from that attribute to NeoForge's `canElytraFly` and `elytraFlightTick`, which the game asks of the worn item, here a
  vanilla chestplate (a compat mixin). Caelus jars of 1.14.4 to 1.16.5 are translated the same way and have no handling of their own (not tested).
- **Chunk unload events.** A 1.13.2 mod's `ChunkEvent.Unload` and `ChunkDataEvent.Save` handlers are listeners of the game's own events, with no event bridge around them as for 1.7.10 and 1.12.2 (`core/UnloadingChunk`, `legacy.unloadEventChunk`). A handler that asks the world for a block or tile entity of the very chunk that is unloaded makes the server read an older copy of it, which can later be saved over the newer one. Found by reading, not tried. None of the 79 most downloaded 1.13.2 Forge mods on Modrinth (2026-12-26) names either event. A tile entity that asks while it is written is covered.

## Testing

`tools/compat/probe.py <dir> --mc 1.13.2`; `./gradlew gap1132` (as `gap1144`); suite `tools/dev/verify.sh mc1132` (first run 2026-12-25, baseline of 2026-12-27: server starts, four of the six jars load, 162 blocks placed); jars: `tools/compat/fetch_probe_mods.py 1.13.2 test-mods-1132`
(gitignored; more than half are multi-loader wrappers without 1.13.2 code). `Mc1132CorpusNeighboursTest` with `LC_NEIGHBOUR_CORPORA=<dir;dir>` checks that jars of other versions keep theirs.

## Particles that draw themselves

Up to 1.20.1 the particle engine drew with the tesselator's one builder. A particle on 1.13.2's layer 3 (later `ParticleRenderType.CUSTOM`) got it without a batch and began its own; one on a sheet could end the
engine's batch, draw something else and begin it again. Today's engine keeps the builder it began. `ParticleBatches` (mixin `ParticleEngineBatchLegacyMixin`) hands the particles of 1.13.2 to 1.20.1 mods the
tesselator's builder in that state and goes on with the batch they leave. A batch that is finished and never drawn is gone with the next `begin` up to 1.14.4, as in those versions. Unit tests only, not seen in a game yet.
