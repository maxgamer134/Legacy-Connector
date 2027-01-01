# Legacy 1.8.9 (alpha, started 2026-12-21)

Back to [Home](Home.md). Design and the delta list with corpus counts: [Legacy 1.8.9 estimate](Legacy-1.8.9-Estimate.md). Same idea as [Legacy 1.11.2](Legacy-1.11.2.md).

**Status: the first slice is in. Nothing has been run in a game client, and the Gradle gate and the link probe had not run when this was written (the shared build lock never reached the worker); every number below comes from the offline constant-pool scan.** Mods work only as far as they link and their registered content loads; hand-less interaction, sounds, `DataWatcher`, mutable bounds and 1.8 models are still to do.

## How it is hosted

A Forge 1.8.9 jar is a SOURCE version (`LegacyVersion.V1_8_9`, `LegacyJar.sourceVersion`), hosted as 1.12.2 (`jar.version` stays `V1_12_2`): same shim, same platform, no shim of its own. It is recognised by `Mc189Jars` (mcmod.info `mcversion` 1.8 / 1.8.8 / 1.8.9, `@Mod(acceptedMinecraftVersions)`, folder `mods/1.8.9/`, or class evidence: `net.minecraft.util.BlockPos`, `IChatComponent`, `MovingObjectPosition` and none of 1.9's `EnumHand`, `SoundEvent`). Toggle `versions.minecraft189` (default on), system property `legacyconnector.mc189`.

Tables: `LegacyVersion.forwardTableIds()` is `1.11.2, 1.10.2, 1.9.4, 1.8.9`, later entries win and missing folders are skipped. A 1.8.9 jar therefore gets the 1.11.2 tables (registration, recipes in code, `getSubItems`, ...) and, once the other stages land, theirs. The rows of `forward/1.8.9/` name final 1.12.2 classes and shapes because merged tables are keyed by the old shape and never chain.

| File | Content |
|---|---|
| `class-renames.tsv` | 315 rows, generated from the 1.8.9 SRG class list (`tools/gen_forward_189.py`): `BlockPos`, `Vec3` -> `Vec3d`, `MovingObjectPosition` -> `RayTraceResult`, `ChatComponentText`, `EnumChatFormatting`, packets `S35PacketUpdateTileEntity` -> `SPacketUpdateTileEntity`, `BiomeGenBase` -> `Biome`, ... |
| `member-renames.tsv` | methods whose SRG id 1.12.2 no longer has, paired with the one same-descriptor method that appeared in the shim's hierarchy and shares a word with the old name (25 rows: `getConfigurationManager` -> `getPlayerList`, `provideChunk` -> `generateChunk`, `getPosition` -> `getPos`, ...) |
| `member-manual.tsv` | `getCurrentEquippedItem`/`getHeldItem()` -> `getHeldItemMainhand`, `getDimensionId` -> `getDimension` |
| `call-redirects.tsv` | `GameRegistry.registerBlock/registerItem/findItem/findBlock`, `ItemStack.loadItemStackFromNBT`, `AxisAlignedBB.fromBounds`, `playSoundAtEntity/playSoundEffect/playSound(String..)`, `markBlockForUpdate`, `swingItem`, equipment accessors, all to `v1_8_9/bridge/Redirects189` |

MCP names: `McpMappings` chains `mcp_stable:22-1.8.9` under the 1.12.2 names (extracted at build time, never committed). SRG ids that survive resolve to the 1.12.2 name automatically; ids that changed in 1.9 stay orphans (see "Not done").

## Measuring

`py -3 tools/compat/forward_delta.py <jar dir> --mcp mcp_stable-22-1.8.9.zip --mcp-host mcp_stable-39-1.12.zip --renames forward/1.8.9/class-renames.tsv --only-old` reads the constant pools of the jars (no game, no Gradle) and lists what the 1.12.2 shim lacks: classes, members, changed signatures, overrides of changed methods and orphan overrides. On the 166 genuine 1.8.x jars of `test-mods-189` (fetched with `tools/compat/fetch_probe_mods.py 1.8.9 test-mods-189`) it reports, after the class table and before the member tables of this slice, 103 jars with a missing class, 148 with a missing member, 125 with a changed signature, 92 with an override the engine never calls. `tools/compat/probe.py <dir> --mc 1.8.9` is the real link probe (the shim index and the loader decide there, not the text scan); its first numbers go below when the lock allows a run.

`py -3 tools/compat/forward_gaps.py <1.8.9|1.9.4|1.10.2|1.11.2> <jar dir> --index <folder with shim-index.txt>` applies every table of the version's chain and lists what is left: missing members,
stubs, mod methods the game never calls. The index is in every build and every released jar. `--tables <forward folder>` measures another state of the tables.

## Bridges and shim classes (second batch)

- `bridge-methods.tsv` (31 rows): hands (`Item.onItemRightClick`, `onItemUse`, `Block.onBlockActivated`, `itemInteractionForEntity`, `EntityLiving.interact`) run the mod's 1.8 method for the main hand only (a `guard` column: the off hand returns PASS/false), the held stack comes from the new `heldPH` token, `boolean` becomes `EnumActionResult`, a returned stack replaces the held one (`Redirects189.rightClickResult`); commands (`processCommand` to `execute`, tab completion, permission), `TileEntity`/`WorldSavedData.writeToNBT` (void to returning the tag), `getDescriptionPacket` to `getUpdatePacket`, `Container.slotClick` (int mode to `ClickType`), `onNeighborBlockChange` to `neighborChanged`, `addCollisionBoxesToList`, block hooks that gained the state (`getMaterial`, `isOpaqueCube`, `isFullCube`, `getBlockHardness`, `getSelectedBoundingBox`, `shouldSideBeRendered`), mob sound names to `SoundEvent`.
- Shim: `DataWatcher` (facade over `EntityDataManager`, id N is key 100+N; `entity.dataWatcher` is `Redirects189.dataWatcher(entity)`), `ChestGenHooks` and `WeightedRandomChestContent` (1.8 list API; the additions are an extra pool of the modern loot table of the same structure, `ChestLoot189`), `PlayerInteractEvent.Action` (the `action` field is computed from the 1.12 subclass; `pos`, `face`, `world` read the getters), `LivingHurtEvent.ammount` field rules.
- `IExtendedEntityProperties` (`Entity.registerExtendedProperties`/`getExtendedProperties`): kept on the entity's legacy view; as in Forge they read and write the entity's own tag, before the entity does, and every load asks them. For players and vanilla entities the tag is the layer's part of the persistent data: the mods' keys are shared there, the vanilla ones (`Health`, `Pos`, ...) are not in it. They are put there right before the entity is written (`core/EntityLegacyData`), so a chunk unload or a mob's dimension change keeps them. A player back from the End keeps the objects; after a death the mod copies them in `PlayerEvent.Clone`. Forge removed the interface on 2016-03-23, early in 1.9.
- Known gaps of these: 1.12 fires `PlayerInteractEvent` once per hand (a 1.8.9 listener can run twice); mutable block bounds (`setBlockBounds*`) have no row yet; `BossStatus` is a client boss bar and mirrors the game's (`core/client/BossStatusBar`). `getRenderType` is answered by the shim (1 liquid, 2 left to the tile entity renderer, 3 the model, any other number draws nothing). `EntityInteractEvent` is posted once per click, as in 1.8 (`core/EntityClickOnce`).

## Link probe (offline, 2026-12-21; gate ok)

`tools/compat/probe.py test-mods-189 --mc 1.8.9` over 272 jars of the corpus (166 genuine 1.8.x jars, the rest multi-version jars; one mod set, so cross-mod references link):

| Run | links | unresolved | missing dependency | not legacy | obsolete |
|---|---|---|---|---|---|
| first slice (tables, bridges, DataWatcher, ChestGenHooks) | 147 | 82 | 6 | 28 | 7 |
| after the Object-receiver helper fix and the static `MinecraftServer.getServer` redirect | 226 | 3 | 6 | 28 | 7 |

The 3 left: IC2's `IKineticSource` (synthesized `ForgeDirection`), `Packet.<init>`, `OBJLoader.<init>`, Guava `HostAndPort.getHostText` and Chameleon's `ChamRender`. A link is not behaviour: nothing has been run in a server or client.

## Models, display transforms, potions, biomes (2026-12-21)

- Baked models: `IBakedModel.getQuads`/`getOverrides` default to `Models18`, which asks 1.8's `getFaceQuads`/`getGeneralQuads`, `ISmartBlockModel.handleBlockState` and `ISmartItemModel.handleItemState`. `IFlexibleBakedModel` is renamed to `IBakedModel` (its `Wrapper` is a shim class), `client.model.{TRSRTransformation,IModelState,IModelPart,ITransformation}` to `common.model`. `IModel.bake` with Guava's `Function` and `IModelState.apply` with Guava's `Optional` (used until 1.11.2) work in both directions. Two interfaces a rename makes one are written once (`LegacyJarTransformer.distinct`, all 1.9-1.11.2 jars too).
- Camera transforms (`Assets1122.convertDisplay18`): every 1.8 context is converted; a root model (elements, or a `builtin/*` parent) gets the converted identity for the contexts it does not name, `builtin/entity` items their half turn. Limit: a matrix a mod builds in code (`handlePerspective`) is taken as it is.
- An `EntityItem` made without a world (a tile entity renderer's constructor) is drawn through a stand-in in the open world (`RenderEntityItem.mcc$worldless`).
- `new ItemStack(Items.potionitem, n, 8193)`: the damage value becomes the potion (`PotionMeta189`).
- Biomes: 1.8 registered them by number only; after postInit every numbered biome of a 1.8-style constructor is registered as `<mod id>:<biome name>` (`Biome.mcc$registerNumbered`).

## World generation (2026-12-22)

- Generators: 1.8's `IChunkProvider` was the generator too (1.9: `IChunkGenerator`). A mod class that implements it gets `IChunkProvider189` (loader `ChunkProviders189`), which is both: the 1.12 members call the mod's `provideChunk`, `populate(provider, x, z)`, `populateChunk`, ... Vanilla's generators are only `IChunkGenerator`, so every 1.8 call on an `IChunkProvider` goes through `Worldgen189`, which calls what the object has. `WorldType.getChunkGenerator`/`getChunkManager`, `WorldProvider.createChunkGenerator` and `MapGenBase.generate` get bridge methods.
- Dimensions: `DimensionManager.registerProviderType(id, class, keepLoaded)` and `registerDimension(id, providerId)` make a `DimensionType` of the provider class (named after it); `WorldProvider.getDimensionType` answers the registered one for providers that have none.
- `hasNoSky`, a field until 1.11, sets `nether` and `hasSkyLight` (1.10.2 and 1.9.4 too: their caves had sky light).
- Events: `ChunkProviderEvent` is `ChunkGeneratorEvent`; `event.chunkProvider` reads the generator. `InitNoiseGensEvent.newNoiseGens` is an array over the typed context of 1.12: what a handler puts in it is what the generator uses.
- Structures: `StructureStart.components` is the list the start keeps. 1.8 pieces turn their blocks themselves: `getMetadataWithOffset` answers by 1.8's table and the placing methods they call put the state down as given (`StructurePieces189`); 1.12's own turning stays for everything else.
- `DecorateBiomeEvent.pos`, `Chunk.getBlock(x, y, z)`, `Biome.getIntRainfall`, `ChunkProviderServer.loadedChunks`; `BiomeDictionary.registerBiomeType` and `getBiomesForType` (1.10.2 and 1.9.4 too).
- Not run in a world yet; offline only.

## Registry names

`setRegistryName` (returning the block or item) and `getRegistryName` (a string) are `R` rows, so calls on a mod's own block class count too. `GameRegistry.registerBlock(block)`, `registerBlock(block, itemClass)` and `registerItem(item)` take the name the object carries (1.9.4 and 1.10.2 too); a name given again with `registerBlock(block, name)` is ignored.

## Not done (in order)

1. Block bounds (`setBlockBounds`, `setBlockBoundsBasedOnState`, `getBlockBounds*`), `getRenderType`, `Item.getColorFromItemStack`.
2. The rest of the 1.7.10 donor classes (above), `Potion`/`Enchantment` numeric ids.
   1.8's baked model API works through the 1.12.2 one: `IBakedModel.getFaceQuads`/`getGeneralQuads`/`getFormat`, `IFlexibleBakedModel`, `ISmartBlockModel.handleBlockState`, `ISmartItemModel.handleItemState`, `IModel.bake` and `IModelState.apply` with Guava functions and optionals. A mod that reads the 1.8 display names (`thirdperson`, `firstperson`) itself gets no in-hand transform from them.
3. `ItemStack` nulls and `stackSize` are the 1.10.2 to 1.11.2 stage's, the 1.9.4 to 1.10.2 rows are the 1.9.4 stage's: until they merge, a 1.8.9 jar gets 1.11.2's tables and the runtime part of those stages only if they have landed.
4. `tools/dev/verify.sh` suite `mc189` and the picker entry.

## Members with another shape in 1.12

A 1.8 call or override whose shape is gone used to link to a stand-in that did nothing. These behave now (offline checks only, not run on a server and not seen in a client):

- Overrides and `super` calls (`bridge-methods.tsv`): `Container.slotClick` (the click mode is `ClickType`'s order), `EntityLiving.interact`, mob sounds by name, `Item.getArmorTexture`,
  `getArmorModel` and `isValidArmor` (slot numbers 1 feet to 4 head, armour types 0 head to 3 feet), `ItemBucket.tryPlaceContainedLiquid`, dispenser projectiles, owners as text, `allowLeashing`,
  and the block hooks without a state (`canSustainPlant`, `isLeaves`, `getPushReaction`, `getLightOpacity`, ...). A call with a world and a position passes the state found there.
- Constructors: a thrown entity made with its thrower is thrown (`getVelocity`, `getInaccuracy`), `EntityArrow` can be made directly and is shot, `EntityLightningBolt` without the effect flag. A `Potion` or
  `Enchantment` registers itself under its own name; the number passed is not used, `id` and `effectId` answer the registry's.
- Fields: `minX` to `maxZ`, `armorType`, `canBePickedUp`, `useBlock`/`useItem`, the constants of `Enchantment` and `AchievementList`, doors in `Blocks`.
- `PlayerUseItemEvent` (Start, Tick, Stop, Finish) is posted for players; cancelling, `duration` and `result` are written back.
- Equipment by number (`getEquipmentInSlot`, `setCurrentItemOrArmor`, `getCurrentArmor`, `getHeldItem()`) and `getDataWatcher()` also when a mob asks itself: the redirect rows only match calls that name a vanilla class.
- `GameRegistry.registerItem(item, name, modId)` registers; `EntityPotion` takes 1.8's damage values; a `BiomeDecorator` that overrides `genDecorations(biome)` runs and has `currentWorld` and `randomGenerator`.
- A particle was an entity: where a mod passes one as `Entity` (`new BlockPos(this)`, a helper of its own), the method gets an entity that stands for the particle during
  the call, and what it changes (place, motion, size, dead) goes back (`transform/ParticleEntities189`, `ParticleEntity189`). Not covered: a particle kept as an `Entity`.
- `GuiAchievements` opens the advancements screen on the mod's page.
- `FishingHooks`: modern fishing also rolls the fish, junk and treasure mods add. A chest filled from an unchanged `ChestGenHooks` category gets the modern loot table.
- `EntitySkeleton.setSkeletonType`, `EntityZombie.setVillager`, `EntityHorse.setHorseType`, `EntityGuardian.setElder` (up to 1.10): these kinds are entities of their own now, so a vanilla mob is
  exchanged for the other kind (`core/EntityKinds`), before it spawns when the mod made it, else by the game's own conversion. The object the mod holds stays valid.
- `ForgeHooksClient.getArmorTexture`/`getArmorModel` with a slot number; `onDataWatcherUpdate` for the values a mod added; `FluidUtil` answering stacks and booleans, `EntityList` and spawn eggs by old name,
  `IContainerListener.sendAllContents` with a list, `CreativeTabs.getIconItemDamage`, `BiomeDictionary.Type` as an enum. Numeric fluid ids, `World.playRecord` by name, `PlayerManager` (`PlayerChunkMap`),
  `EntityPlayer.EnumStatus` (`SleepResult`), the chat message type as a byte, `ModelBakery.addVariantName`. `FMLMissingMappingsEvent` exists and is never posted, as in the 1.7.10 lane.
- `Entity.getPosition()` rounds half a block up, as in the old game. `Minecraft.displayWidth`/`displayHeight` can be written: a view a mod draws itself (`EntityRenderer.renderWorld`, mirrors)
  gets that size in the lower left corner of the framebuffer (`client/LegacyDisplaySize`).
- A sound name without a namespace in a mod's `sounds.json` is the mod's own file. Level events have their 1.8 numbers; `World.playRecord` on the client plays the sound.

- Names whose meaning moved: 1.9 swapped the SRG ids of `Block.getCollisionBoundingBox` and `getSelectedBoundingBox`, 1.12 gave the id of `moveForward`/`setMoveForward` to the vertical movement
  (all versions before 1.12: a ridden mob got no forward input). `M` and `F` rows put both back. `I` rows do the same for an id in a string (reflection).
- `Block.isSideSolid` and `canPlaceTorchOnTop` of a mod's block count for the game's own support checks (torches, levers, rails; `core/SolidFaces`, 1.7.10 to 1.12.2) and add support. Mods written for 1.7.10 and 1.12.2 are also asked what each block of the game asked there (fences, walls, panes, torches, redstone, rails, doors: `BlockAskers1710`, `BlockAskers1122`), and that answer counts either way; mods of the versions between keep the rule above.
- A mod's mob answers for its jump height, drag in water, swimming and splash sounds, wing beats, grazing, lead and potion effects (every version on the 1.12.2 shim; the 1.7.10 family for
  the hooks it has). `EntityAITempt.isTempting` decides what the tempt goal follows.
- `ItemPotion.getEffects`, `ItemStack.useItemRightClick(world, player)`, `Entity.interactAt`, `onPlayerRightClick`, `renderEntityStatic`, `ToolMaterial.customCraftingMaterial`, inventory listeners
  (`IInvBasic`), 1.8's armour layers with a slot number, `CraftingManager.addShapelessRecipe`.
- Item colours of 1.8 blocks (`getRenderColor`), 1.8 leaves tinted by the biome, `IWorldAccess` listeners, `RenderGlobal.drawSelectionBoundingBox`, `ModelBiped.aimedBow` and `heldItemRight`.
- A jar in obfuscated names (`ave.A()`) gets SRG names first, as Forge did when it loaded a class (`transform/ObfuscatedNames`, table
  `legacy/1.8.9/notch.txt`). The same step serves 1.7.10 and 1.12.2 jars; 1.9.4 to 1.11.2 have no table and the jar gets a note.

Limits: `PathNavigateGround.setAvoidsWater(true)` makes water costly instead of forbidden. A potion made
after the registry events misses attribute changes added after its constructor.
