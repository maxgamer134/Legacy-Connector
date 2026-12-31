# Legacy 1.15.2 (alpha, started 2026-12-21)

Forge 1.15.2 mods (Forge 31; Forge 29 and 30 jars, 1.15 and 1.15.1, come along) run through the in-place Forge pipeline as one more forward stage in front of 1.16.5:
the jar gets Mojang's 1.15.2 names, is translated with the 1.15.2 to 1.16.5 tables (**forward stage A0**), then goes through A1 (1.16.5 to 1.17.1), A2, B, C and D
([Legacy-1.16.5](Legacy-1.16.5.md)). There is no shim of its own. The measurements and the plan are in [Legacy-1.15.2-Estimate](Legacy-1.15.2-Estimate.md).

Status: recognition, the name step and stage A0's tables cover the common API; the offline link probe rates 340 of 406 corpus jars "links" (see below).
Client scenes so far (2026-12-24 to 26): Benched and Illagers+ (drawn models, a mob, a structure the world generated), Mekanism (faint particles), The Endergetic Expansion (its biomes are reached). Nobody has played with a set of such mods for a longer time. Server runs: see "Results".

## How a jar is recognised

`loader/.../Mc1152Jars`, asked by `LegacyJarInspector.inspectForge1201` before `Mc1165Jars` (whose rule "classes with MCP names and no Mojang ones are 1.16.5" would take them).
`LegacyJar.version` = `V1_20_1`, `LegacyJar.sourceVersion` = `V1_15_2`. A `mods.toml` jar is a 1.15.2 jar when

- its `minecraft` range contains a 1.15 version and no 1.16 or later one (`[1.15.2,1.16)`, `1.15.2`), and its classes use no MCP class only 1.16 has or Mojang-named package;
- its range holds 1.15 and later versions too (`[1.15.2,1.16]`, `[1.15,)`), or it has no range or only a wide Forge one, and its classes show 1.15: an MCP class 1.16 removed
  (`Vec3d`, `Block$Properties`, `SharedMonsterAttributes`, DFU 2's `Dynamic`, the `client.renderer` vector classes, `Dimension`, `Biome$SpawnListEntry`, `IAttributeInstance`,
  `AbstractAttributeMap`, the tag `Wrapper`s), or a call or override of one of 12 SRG method ids 1.15 has and 1.16.5 does not (`drawStringWithShadow`, `getFormattedText`,
  `appendSibling`, `TileEntity.read`, ...); a 1.16-only class or Mojang API still makes it a 1.16.5 jar;
- or it has neither and sits in `mods/1.15.2/`.

Before this rule 29 of the 200 corpus jars were translated as 1.16.5 jars and kept their 1.15 SRG ids. The class markers are "older than 1.16", not "1.15":
a 1.14.4 recogniser must be asked before `Mc1152Jars`. Switch: `versions.minecraft1152` (default `true`), system property `-Dlegacyconnector.mc1152`. The translation
cache key carries the source version.

## Names and tables

- Name step: `transform.Mcp1165Names.get("1.15.2")` renames MCP classes and `func_`/`field_` ids to Mojang's 1.15.2 names, with tables built at build time (never committed) by
  `:loader:genSrgMojang1152` from MCPConfig `1.15.2-20200515.085601` and Mojang's 1.15.2 `client.txt` (SHA-1 checked), written to `legacyconnector/mappings/1.15.2/`. A 1.15.2 jar's ids are
  all 1.15.2's, so `SrgMojangTable.loadChain` lets the 1.15.2 table win over 1.16.5's.
- Stage A0: `ForwardStage.A0_1152`, tables `legacyconnector/forward/1.15.2/` (same files as the neighbouring stages, plus `mc-defaults.tsv` and `stand-in-supers.tsv`; class keys
  are Mojang 1.15.2 names, member and call keys the final host names), helpers in `org/kylebeep/legacyconnector/v1_15_2/migrate/`.
- Generated rows (re-run after a table change): `tools/dev/gen_member_renames_1152.py --work <dir>` (183 member renames proven by an SRG id both versions have under another
  name), `tools/dev/gen_tag_fields_1152.py` (the 1.15 tag constants, typed `Tag`), `tools/dev/gen_gui_rows_1152.py` (the pose-less `GuiComponent` drawing calls).
- Loader pass: `Attributes1152Pass` (a living entity's own `registerAttributes()` runs at the end of its constructors). `Rows1152Test` checks that every A0 call row names a
  helper with the descriptor the loader calls.
- Two table rules with a test each: a bridge whose super calls go through a helper names a method 1.21.1 has (`ForwardedSuperTargetTest`; a row that stops at a later stage's
  old shape ends in NoSuchMethodError at the first `super` call), and a member row is keyed by the class's name in 1.15.2, not the new one (`MemberRowOwnerTest`).
- Offline delta: `py -3 tools/compat/forward_delta_mojang.py test-mods-1152 --work <cache dir>` (the same tool serves any pair of versions it has sources for).

## What stage A0 translates

- Text: 1.15's mutable `Style` is a stand-in (`LegacyStyle1152`) written back to its component; `appendSibling`/`appendText`, `getFormattedText`, `setStyle`, `deepCopy`, `HoverEvent`.
- GUI: the pose-less `render`/`renderButton`/`renderBg` overrides get the 1.16 shape (bridges; the 1.19.2 stage takes them to `GuiGraphics`); string constructors of buttons, text
  boxes, sliders, confirm screens, `ExtendedButton`; `Font.draw*`, `GuiComponent` drawing, tooltips (also Forge's `GuiUtils.drawHoveringText`/`drawGradientRect`), key names,
  `thirdPersonView`, `fancyGraphics`, `FontManager.get` (the game's font).
- Dimensions: 1.15's `DimensionType` and `Dimension` are stand-ins keyed by the level key (`LegacyDimensionType1152`, `LegacyDimension1152`); `getDimension`, `entity.dimension`,
  `server.getLevel(type)`, `changeDimension`, Forge's `DimensionManager.getWorld`. Mod dimensions: see `ModDimensions1152` below.
- Entities: attributes (`Attributes1152`: every 1.15 mod entity type gets a supplier, and `registerAttributes()` runs again, see the pass); `mobInteract` and
  `interactLivingEntity` answered a boolean (bridges, and `=post` call rows that also serve super calls); sitting (`isSitting`/`setSitting`, `SitGoal` stand-in).
- Blocks and block entities: `load(CompoundTag)` gets 1.16's `load(BlockState, CompoundTag)`; `lightValue`, `getMaterial(state)`, `Material.isAlwaysDestroyable`, static
  `isFaceSturdy`, `getTickDelay`, `PooledMutableBlockPos` (a stand-in for try-with-resources).
- Loot: 1.15's condition and function serializers (name and class) are stand-ins over the layer's JSON serializer; `register(serializer)` registers a 1.21.1 type, which the
  condition or function class answers from `getType()` (mc-defaults.tsv); `BLOCK_POS` reads as `ORIGIN`, a 1.15 jar's reads give the block position and its writes take one.
- A mod's own decorator is asked in 1.15's shape (`getPositions(level, generator, random, config, pos)`, bridge row on `FeatureDecorator1171`; also 1.14.4). Before 2026-12-22 its
  method was never called and its features went to the chunk's corner; not run on a server yet. `CountTopSolidDecorator`, which a mod extends, is `LegacyTopSolid1152`.
- World generation: features, decorators, surface builders, carvers and structures built from a DFU 2 deserializer get a codec reading through it (`Worldgen1152.codec`;
  such a codec cannot write); `Feature.place` and `ConfiguredFeature.place` took an `IWorld`; the decorators 1.16 folded into composable ones (`COUNT_RANGE`, `COUNT_HEIGHTMAP`,
  `CHANCE_RANGE`, ... with their configurations) place as 1.15 did through placement modifiers (`LegacyDecorator1152`; since 2026-12-24 heights
  drawn with headroom above a heightmap, `_32` and `_DOUBLE`, are drawn as they were, so most tries miss, and every kind has its own case; before, they all went on the
  surface and such plants were far too common. Ground at 0 or below, which 1.15 did not have, is counted from the world's bottom. An unknown kind says so once in the log); the ore filler enum is `RuleTest`. Biomes: `biome.addFeature(step, feature)` and `biome.getMobs(category).add(spawn)` are recorded per biome id and handed to the
  biome by the layer's biome modifier (the native extension point); before a world, `ForgeRegistries.BIOMES`, `Registry.BIOME` and `Biomes.X` answer the game's own biomes.
  `addCarver`, `addStructureStart` and `addSpawn` in code work the same way, and the structure constants 1.15 kept in `Feature` are found there.
  Removals from biome feature lists are carried, removals from spawn lists are not. A biome a mod makes itself (`class X extends Biome` with the 1.15
  `Biome.Builder`) extends `LegacyBiome1152` (`SuperStandIn1165Pass`): its water colours, surface builder, depth, scale and category are kept, what it adds in and after its
  constructor (features, carvers, spawns, `BiomeDefaultFeatures.addXxx(biome)`: `BiomeDefaults1152`) joins the game's biome of its id when that loads, and `level.getBiome(pos)`
  answers the mod's object. Overridden sky, grass and foliage colours become constants. Not run in a game yet; the spawn biome list has no counterpart.
- Trees: 1.15's tree configurations of plain heights, a mod's own tree feature (`LegacyTreeFeature1152`, its `doPlace` places the blocks) and saplings whose grower names one.
  Not run in a game yet.
- Mod dimensions (`ModDimensions1152`): what a mod registers with `DimensionManager.registerDimension` in `RegisterDimensionsEvent` becomes a dimension type and a dimension of
  the layer's data pack. The type comes from the answers of the mod's `Dimension` made without a level (one that needs its level gets the overworld's rules); the generator is the
  one `createRandomLevelGenerator()` makes. 1.15's generators and biome sources are in `v1_15_2/world`: `LegacyChunkGenerator1152` calls the mod's 1.15 steps from 1.21.1's,
  the overworld, nether and end terrains are written after 1.15's formula without the ground shaped under villages. `ChunkGeneratorType.DEBUG` is there
  with its settings; `FLAT` is not. A step that throws is logged once and leaves the chunk.
  The client's fog, sunrise and clouds ask the mod's `Dimension`. Not run on a server or seen in a client yet. A dimension registered after the world's data was read
  exists from the next start on. `DimensionType.factory` can be written (1.14.4 and 1.15.2): for a mod dimension the new factory is used, for the overworld, nether and
  end it is only kept (one warning in the log), so a mod that swaps the end's generator that way loads but its end terrain and biomes do not appear.
- Forge's own attributes were constants of `LivingEntity` a mod could read while it was built. NeoForge's have no value before attributes are registered, so an early
  read makes the object with NeoForge's own supplier and hands it to its register (`EarlyAttributes`): the mod's object is the registered one.
- Attributes a mod makes itself (`new RangedAttribute(parent, name, ...)`) get a registry entry `modid:name` (`OwnAttributes1152`), without which 1.21.1 can
  neither save nor send them. `registerAttribute` adds one to that entity's map, also in Forge's `EntityConstructing`: the map a mod asks for there is the one
  the entity keeps. An effect may name one before it is registered. An attribute made after attributes
  are registered is reported: only the mod that added it to an entity finds it there, and it is neither saved nor sent.
- `new ParticleType<>(alwaysShow, deserializer)`: the class was not abstract; the layer builds one that uses the mod's deserializer (`LegacyParticle1152`).
- All in-place versions: a mod class with a field named like a game field it inherits (`head` in a model) had two fields, as Forge ran with SRG ids. An access
  to the game's goes past the mod's own after the rename (`HidingFields`).
- A mod's carver may override `carveBlock` with 1.15's `AtomicBoolean` (1.16: `MutableBoolean`): `WorldCarver1165` asks the shape the mod wrote.
- `LootTableLoadEvent` handlers that ask `LogicalSidedProvider` for the server run again when the server exists (`LootAfterStart1152`): 1.16 and later read loot before it.
- `StructureTemplatePool.Projection.create` (Forge 1.14 to 1.20.1): `Projections1201`, for every in-place version.
- Block answers 1.16 made block properties (hardness, redstone conduction, suffocation, valid spawns, light) and a 1.15 block still overrides:
  `BlockOverrides1152Pass` hands them to the states after registration (`Blocks1152.overrides`). An answer that depends on the position is asked with the real level where
  1.21.1 passes one; hardness and light are taken once per state.
- World types: `LegacyLevelType1152` answers which type the running world has (a client can tell only flat from not flat). A type a 1.13 to 1.15 mod
  makes (`new WorldType(name)`) is a world preset (`WorldTypes1152`): on the create-world screen, preselected when the mod asks for that, and on a
  dedicated server as `level-type`, by the old bare name or as `<modid>:<type>`; a type the mod writes into the server's properties itself also counts for
  a new world. Forge asked the type for the generator of every dimension, so the overworld, the Nether and the End of the preset ask it
  (`createChunkGenerator`) while their level is made; a dimension it leaves alone, or cannot make (logged), gets the game's own. As for 1.16 world
  types the land is 0 to 255 high, with nothing below 0. The type's own settings screen is not opened.
- Storage and resources: `world.getSaveHandler()` (a stand-in answering the world folder), `server.getStorageSource()`, `server.getResources()` (a loader registered there joins
  every later data reload; one registered while the server is about to start also runs once right after that event, `OldServerStart1152`). Forge's id mapping event
  comes after that event in a new world, as it did; in a world that exists it comes before it, since one event serves the mods of all versions and 1.16 posted it there.
- Tags: the wrappers and the 1.15 tag constants. Small: about 60 removed members (`LazyOptional.filter`, `NbtUtils` UUID compounds, `PlantType` enum constants, lightning bolts,
  game event packet ids, level names, `netherBedExplosion`, projectile owners, ...).

- Library members (2026-12-22): a mod's own tag entry and tag builder, state definitions with 1.15's two-argument factory, loot table maps, a list's header click,
  `BiomeDefaultFeatures`' 59 configuration constants (`BiomeConfigs1152`, values read from the 1.15.2 server) and the plain and forest flower providers (to 1.17.1).
- Shared members (2026-12-22, `Members1152`, `ClientMembers1152`): the DataFixerUpper's Optional answers, `Block.getMapColor`, `GameRules.register` without a category,
  the client's `Locale` map (`I18n.locale.storage`; a text put there is used where the languages have none), `MusicManager.Music`, ray casts along the motion
  (`Raycasts1152`), `Entity.updateInWaterState`, `LayeredTexture`. Hopper shapes and firework particles made from a tag are fixed for every in-place version.
- Level, player and layer members (2026-12-22, `WorldMembers1152`): `getEntityCollisions` with a set, `getTopBlockState`, `EntityType.spawn` on any level, spawn points,
  `setInLava`, `getAttributes`, `HoverEvent.getValue`, a mod's own registry, drops from a loot context, a falling block's `onLand`, `Layer.get(x, z)` (the running
  world's biomes), a material's "breaks without a tool", the biased noise decorator with its heightmap. `Layers.getModdedBiomeSize` answers the size unchanged.
- A switch over `PlantType` or `BannerPattern` (enums then) works; a value of a data pack or another mod takes the default branch.
- Forge 28 to 31 declared `HarvestDropsEvent`, `GetCollisionBoxesEvent` and `PlayerEvent.Visibility` (this one to Forge 36) but no patch of theirs posted them. The
  classes exist here and are not posted: a handler that never ran in 1.15.2 does not run here.
- Village pools (1.14.4 and 1.15.2, `PoolElementNames1152`): the text of a building in a pool names its file as it did (`Single[minecraft:village/plains/houses/plains_temple_3]`;
  1.16 and later write `Single[Left[...]]`), so a mod that looks up the game's buildings by that text finds them. A mod's class that writes its own text keeps it.

## Results

First headless server run with mods loaded (2026-12-22, suite `mc1152`): the five small mods load, 0 fail, 80 items register (Fantasy Weapons 77, xptome 2, Void Totem 1; Ageing Spawners and BetterBurning register nothing by design); no crash, no verify error. None of them has a block, block entity or entity, and no gameplay was tried.
An earlier run was green without a single mod: `mods/1.15.2/` was not scanned (`ScannedFoldersTest`), so check `mods_loaded_1201` before trusting a pass.

Offline link probe, `tools/compat/probe.py test-mods-1152 --mc 1.15.2` (200 Modrinth jars, gitignored):

| run | links | obsolete | unresolved |
|---|---|---|---|
| before stage A0 (p0) | 39 | 17 | 144 |
| A0 batch 1, recognition fix (p2) | 74 | 17 | 109 |
| A0 batch 2 (p4) | 83 | 17 | 100 |
| A0 batches 3 to 5 (p5) | 113 | 17 | 70 |
| A0 batch 6 (p6) | 124 | 17 | 59 |

Since 2026-12-22 the probe runs on the larger corpus (`test-mods-1152b`, 423 jars), without the dependency download, and counts jars whose open references are all
soft apart. Other workers' merged fixes are in these numbers too:

| run | jars rated | links | soft only | unresolved | engine or library |
|---|---|---|---|---|---|
| published (nightly.654) | 419 | 301 | 13 | 93 | 12 |
| 2abebfb9ae | 406 | 328 | 13 | 53 | 12 |
| f1bda81833 | 406 | 340 | 8 | 46 | 12 |

Link check of 2026-12-23 (426 jars with the libraries they name; soft-only jars count as linking): 364 link, 50 unresolved before the members of that day, 376 and 38 after,
12 engine or library. None of the newly linking mods was played. The outline texturing (`RenderState.OUTLINE_TEXTURING`) sets the texture environment, which only the program for several textures reads.

"Links" means every reference resolves, not that the mod works. The gaps left at f1bda81833 are of one to three jars each: `BlockPattern.PortalInfo` with the portal search, structure configurations (`MineshaftConfiguration`,
`VillageConfiguration`), Forge's own locator classes, members of `Player` a fake or replacement player overrides, `LevelSettings` of the create-world screen,
`LocalPlayer.sprintTime`, `ShareToLanScreen`'s buttons.

The largest gaps of p5: world types (`LevelType`, 10 jars; a stand-in was added after that run), biomes built in code
(`Biome.Builder`, 6; added after that run), the 1.15 tree configurations (6), chunk generator and biome source types with their settings (5), mod dimensions (4).

Added after that run and not measured yet (batch 21): the configurations of vanilla structures and features (`MineshaftConfiguration`, `VillageConfiguration`,
`SeagrassFeatureConfiguration`, ...; a biome that starts a vanilla structure joins that structure's biome tag), attributes by name, `BiomeSource`'s remembered
structures and surface blocks, tags a mod builds itself, a mob's own knockback answer. Details: `docs/agent-notes/worker-n1152-2026-12-22-b21.md`.

Batch 21b (2026-12-22, n1152; unit tests only, nothing run in a game): fields of `Biome` (climate, colours, spawners, carvers), the function manager's map, portals as pattern
matches (`BlockPattern.PortalInfo`, `PortalForcer.findAndMoveToPortal`, `Portals1152`), a chunk's structures by name, `LevelData.getDimensionData` (saved with the overworld,
`DimensionData1152`), sea pickle counts, `ZOMBIE_PIGMAN_*` sounds. For 1.14.4 to 1.20.1: teleporters that place the traveller themselves (`DimensionTravel1201`) and the meat
flag of foods (`FoodMeat1201`). Details and open points: `docs/agent-notes/worker-n1152-2026-12-22-b21b.md`.
- Block ticks (1.13.2 to 1.15.2, `Ticks1152`): until 1.15.2 a random tick was the block's `tick`, where the game's ice melted, grass spread and crops grew; 1.16 moved
  that into `randomTick`. `super.tick`, `block.tick` and `state.tick` do both again, a mod's class below such a block gets its own `tick` at random, and stairs made
  of ice or grass melt, spread and die. Not seen in a game.

## Limits

Realms classes are not carried. Mod world types are world presets. A mod dimension's own sky and cloud renderers are called where Forge 36's were; its weather renderer is not. No picture of either was taken yet.
`BlockEvent.HarvestDropsEvent` exists but is never posted (its stand-in explains why). Codecs made from 1.15 deserializers read but cannot write. A 1.15 `PlantType`
created by a mod takes the default branch of a switch. A block made of a stone or metal material does not ask for the right tool by itself (1.15 did, through the material). `Biome.getMobs` and `addFeature` only add. Attribute values a 1.15 mob sets outside `registerAttributes` are kept, but
every 1.15 mod entity type gets all registered attributes (Mob's defaults otherwise).
