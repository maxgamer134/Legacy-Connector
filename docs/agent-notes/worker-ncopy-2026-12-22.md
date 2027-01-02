# Worker ncopy, 2026-12-22: 1.12.2 shim gaps (branch b21-ncopy, on batch20)

Worklists `shim-gaps-1122-missing.md` and `shim-gaps-1122-stubs.md` (2026-11-03) checked against the shim and the newest probe data. The
"missing" list has nothing left for the layer (what is open belongs to other mods). The top of the stub list was already done.

Verified: changed files compile with plain javac; `ShimGaps1122Test` (CraftTweaker liquids, border listeners, a WorldInfo without a level) passes.
No Gradle gate, no server, no game client: everything below is untested in a game.

| Fix | Lanes |
| --- | --- |
| A script's liquid reaches 1.12.2 `mods.*` handlers (`ShimArgs` refused it); `CraftTweakerMC` liquid, ingredient, block and match conversions | 1.7.10: `getLiquidStack` and the script side exist |
| `RightClickEmpty` / `LeftClickEmpty` were never posted; `ForgeHooks.onEmptyClick`, `onEmptyLeftClick` | 1.7.10 has right click, and no left event existed; 1.8.9: `Action.OTHER` for what it did not report |
| World border: listeners, `World.worldBorder`, `WorldInfo` setters and level.dat keys | 1.7.10 and older: no border |
| `GuiContainer.updateDragSplitting`, drag kind and remnant | 1.7.10: open |
| `VanillaInventoryCodeHooks.extractHook`, `FMLEventChannel.sendToAllTracking` | not in 1.7.10 |
| `LivingPackSizeEvent` | 1.7.10: open |
| `MinecraftServer` difficulty, monsters, game mode, world name, profiles; `WorldSummary` game type and version | 1.7.10: partly open |
| Chat hooks of `ForgeEventFactory`, `getDamageModel`, `GameSettings` skin layers, `ModelHumanoidHead` | 1.7.10: `onClientChat` open |

1.11.2 to 1.8.9 run on this shim and get all of it. The in-place lanes (1.13.2 to 1.20.1) and Beta were not checked.

## For the 1.7.10 agent

Absent by name in the 1.7.10 shim: `GuiContainer` drag remnant (`updateDragSplitting`, `field_146996_I`), `LivingPackSizeEvent`,
`ForgeEventFactory.onClientChat`, `MinecraftServer.allowSpawnMonsters`, `getOnlinePlayerProfiles`, `func_147135_j` (difficulty) and
`func_147139_a` (set difficulty). Only searched, not checked against what mods use.

## For the 1.8.9 agent

`Redirects189.interactAction` and `PlayerInteractEvent.Action` changed here (`OTHER`): possible merge conflict with b21-n189.

## Server and client checks owed

- Client: swing at air with a mod weapon that acts on it; drag a stack over slots in a mod container; toggle a skin layer from a mod.
- Server: a CraftTweaker script giving a liquid to a mod's machine; a mod's border listener.

## Still open (2 mods or fewer unless noted)

`ModelDragonHead`, `RenderGlobal` entity counters, `CPacketUseEntity` and other packets, `ItemEgg`, `B3DLoader`,
`IClip`/`IJointClip`, `KeyBindingMap.map`, `FMLConfigGuiFactory`, `GuiOldSaveLoadConfirm`, `ModContainer.getSigningCertificate`,
`NetworkDispatcher.get`, `AccessTransformer` (5, coremods), `RenderArmEvent`, LAN server list classes.

# Second round: popular 1.12.2 mods rated "fails" or "partial"

`docs/data/mods.json` has 61 "fails" and 59 "partial" for 1.12.2, mostly from October and November. In the probe records of 2026-12-22 the
popular ones with a local jar link: Astral Sorcery, Bookshelf, BuildCraft, CodeChickenLib, Mekanism CE, Craftify, Obscure Tooltips, Rustic, UniLib,
Valkyrien Skies, Careerbees, Wynntils. Brandon's Core, Draconic Evolution, /dank/null, LittleTiles, Rechiseled, WR-CBE, Flux Networks and Ice and Fire
lack only another mod's jar. Linking is not running: a new probe and a server run have to replace the old ratings. Xaero's maps, JourneyMap and
CraftPresence were rated by several builds of themselves in one mod set.

| Fix | Mods | Other lanes |
| --- | --- | --- |
| `AccessTransformer`, `ModAccessTransformer` | InventoryTweaks, Fusion, Core Lib, MAGE, ZenUtils, Logistics Pipes | 1.7.10 has both |
| `RenderGlobal.cloudTickCounter` | iChunUtil, The Framework, Ice and Fire | 1.7.10: not checked |
| `GL32`/`ARBSync` with `GLSync`; ARB and AMD debug callbacks | Distant Horizons | 1.7.10 has the sync part, not the callbacks |
| Hosted minecarts and boats take damage and break | Railcraft, Industrial Renewal carts; boats without an own `attackEntityFrom` | 1.7.10: carts done, boats open |
| `Block.shouldCheckWeakPower` | 17 in the audit | 1.7.10: open |
| `Item.canDisableShield`, mod axes against shields | 9 in the audit | 1.7.10 and older have no shields; whether their axes should disable one is open |
| `WorldProvider.calcSunriseSunsetColors` | dimension mods | 1.7.10 has it |
| `probe.py` probes the newest build of a mod, `--all-builds` for all | 533 of 1425 archives in test-mods-audit | every version probed through `checkLegacyMod` |

1.11.2 to 1.8.9 get the shim fixes with 1.12.2 (the LWJGL and coremod classes too). Beta and the in-place lanes (1.13.2 to 1.20.1) were not checked.

Verified: changed files compile; `AccessTransformer1122Test`, `VersionedExternalShimRemapTest`, `Legacy1122BlockHostsTest`, `HandWrittenMembers1122Test`
and the probe's self test pass. No gate, no new probe, no server, no client.

For the 1.7.10 agent: `EntityBoat` has no `attackEntityFrom` for a mod's boat; `Block.shouldCheckWeakPower` is declared and never called;
`gen_block_hosts.py` reorders the committed 1.7.10 host files (order only, left as committed).

Checks owed: hit a mod's cart and boat in survival and creative (the wobble is not sent to the client); redstone through a block that overrides
`shouldCheckWeakPower`; a mod axe against a shield; Distant Horizons on a client; dawn in a mod dimension.

Seen and left: `ASMEventHandler.getPriority`, `MinecraftForgeClient.getImageLayer`, `PlayerChunkMap.removeEntry`, `RegionRenderCacheBuilder.worldRenderers`,
`EntityRenderer.setupOverlayRendering` (empty, 14 mods), JEI ghost ingredients and transfer handlers, `Block.canBeReplacedByLeaves` (13),
`WorldProvider.canCoordinateBeSpawn` (9), `World.updateAllPlayersSleepingFlag` (8), `Chunk.addEntity` (7). From the audit; not checked in source.

# Third round: forks in the probe, audit items of 1.12.2

`probe.py` rates a fork that shares a mod id (JEI and Had Enough Items, RFTools and refinedtools) in a further pass without the archive it clashes with. In
test-mods-audit/1.12.2 that is one more pass for 10 archives: JEI, JustEnoughIDs, LibrarianLib, Mekanism, Nutrition UEL, OpenBlocks, Quark, RFTools,
Super Sound Muffler, VanillaIcecreamFix. 523 older builds stay left out. A project is told by its mcmod.info name or the letters its file name starts with,
so a fork that keeps both counts as a build of the original. The 1.13.2 to 1.20.1 probes use the gap report and are not changed.

JEI and Had Enough Items never got a new rating for another reason too: the check dropped every library the layer replaces by a modern mod without a record.
They now have one (`bridge`), and the site entry becomes `native` ("install the 1.21.1 version of jei"). This also applies to Waila, NEI, Baubles, The One
Probe and Patchouli in all versions checked through `checkLegacyMod`; entries from a client, corpus or maintainer stay as they are.

| Fix (1.12.2) | Mods in the audit | 1.7.10 and older | 1.13.2 to 1.20.1 |
| --- | --- | --- | --- |
| `EntityRenderer.setupOverlayRendering` | 14 | open: empty, can call `RenderContext.mcc$setupOverlay` | not checked |
| `Block.canBeReplacedByLeaves` | 13 | open: only its own shrub and big mushroom ask it | 1.16.5 has it, 1.15.2 not checked |
| `GuiScreen.onResize` | 14 | the method does not exist there | not checked |
| `EntityLiving.despawnEntity` overrides | 10 | has it | not checked |
| `Chunk.addEntity` | 7 | has a body, not compared | not checked |
| `PlayerInteractionManager.updateBlockRemoving` | 6 | has it (`ItemInWorldManager`) | not checked |
| `World.setAllowedSpawnTypes` | 4 | has it | not checked |
| `World.updateAllPlayersSleepingFlag` | 8 | open: empty | not checked |

1.11.2 to 1.8.9 run on this shim and get all of it. Beta was not checked.

False findings, now in the audit's allowlist: JEI ghost ingredients, recipe registry plugins and transfer handlers (bridged), `Item.getArmorModel`,
`Block.canCreatureSpawn`, `TileEntity.rotate` and `mirror`.

Checks owed (nothing here ran in a game):
- Client: a HUD that calls `setupOverlayRendering` (Simply Jetpacks, Quark); resize the window with text typed in a mod's screen; Flux Networks' item in fire.
- Server: a tree next to Immersive Engineering's floodlight; Twilight Forest bosses far away and on Peaceful; an OpenComputers robot digging.
- `./gradlew checkLegacyMod -PcheckRate=<file>` through Gradle (run here only by starting `CheckJar` directly), and a probe with a further pass.

Left: `EntityPlayer.sleeping` written by a mod does nothing (Cyclic's sleeping mat); OpenComputers and Integrated Tunnels read private fields of
`PlayerInteractionManager` that the shim lacks; the server does not ask a provider's `setAllowedSpawnTypes` itself (Just Enough Dimensions);
`TileEntity.getDisplayName` (18), `WorldProvider.isSkyColored` (8), `Block.recolorBlock` (10), `Entity.dealFireDamage` (8).

# Fourth round: open points, audit items of 1.12.2

| Fix (1.12.2) | Who needs it | 1.7.10 and older | 1.13.2 to 1.20.1 |
| --- | --- | --- | --- |
| `EntityPlayer.sleeping` written by a mod; `bedLocation` is where the player sleeps, no longer the spawn point | Cyclic, LittleTiles, Railcraft; beds of Aether, Comforts, Advanced Rocketry read `bedLocation` | open: `mcc$set$sleeping` is empty | not checked |
| Digging state of `PlayerInteractionManager` (8 private fields) | OpenComputers, Integrated Tunnels, PneumaticCraft, Plethora | open: `ItemInWorldManager` has none of the two looked for | not checked |
| The server asks the provider's `setAllowedSpawnTypes` | Just Enough Dimensions | open: nothing outside the shim calls it | not checked |
| `Entity.dealFireDamage`, `setOnFireFromLava` overrides | 8 in the audit: fire-proof items and vehicles (Avaritia, Computronics, EvilCraft) | open: only the shim's own code calls them | not checked |
| `Item.getForgeRarity` colours the name | Actually Additions, Exchangers, Apotheosis, Epic Fight | the method does not exist there | not checked |
| `EntityLivingBase.getFallSound` | 7 | not checked | not checked |
| `ItemArmor.removeColor`, `hasColor`: washing in a cauldron | 7 | open: no cauldron entry for hosted armour | not checked |
| `WorldProvider.canDoLightning`, `canDoRainSnowIce` | 7: Aether, Wizardry, NuclearCraft, Thaumic Augmentation, Advanced Rocketry | open: declared, not asked | not checked |
| `BlockLeaves.dropApple` | 7: Biomes O' Plenty | `func_150124_c` exists, its caller was not checked | not checked |

1.11.2 to 1.8.9 run on this shim and get all of it. Beta was not checked. "Open" is from a search of the 1.7.10 source, for the 1.7.10 agent.

False findings, now in the audit's allowlist: `Block.recolorBlock` (only mods' paint tools call it, as in 1.12.2) and `TileEntity.getDisplayName` (asked when a
GUI is opened on the tile entity).

Checks owed (nothing here ran in a game):
- Cyclic's sleeping mat: lie down, wake up, the spawn point stays. The client lifts a sleeper 0.69 blocks when the position syncs.
- A second player at an occupied Aether bed. An OpenComputers robot and an Integrated Tunnels breaker digging.
- A dimension of Just Enough Dimensions without monsters, again after `/difficulty`. A dimension made while the server runs is not asked until then.
- Rain in the Aether (no snow, no lightning); a fire-proof item in fire and lava; dyed leather-material armour of a mod in a cauldron, on a server too.
- The two new mixins (`MinecraftServerSpawnTypes1122Mixin`, `ServerLevelChunkWeather1122Mixin`) were never applied: a test only checks that their targets exist.

Left: `WorldProvider.isSkyColored` (8): 1.12.2 drew a plane below the horizon in the sky's colour, darker unless the provider says false; the modern sky has no
such plane, so it needs drawing of its own. `TileEntity.canRenderBreaking` (11): cracks on tile entity renderers. `WorldProvider.canCoordinateBeSpawn` (9),
`MapGenStructure.getNearestStructurePos` (9), `EntityMinecart.killMinecart` (9), `WorldType.getSpawnFuzz` and `getMinimumSpawnHeight` (8, 7),
`NetHandlerPlayServer.setPlayerLocation` (12), `isEntityInsideMaterial` (7). From the audit; not checked in source.

Tests: `ModHooks1122Test`, `ProviderHooks1122Test`, `ItemHooks1122Test` cover this round's fixes except the sleeping field and `dropApple` (both need a world), and
of the third round `despawnEntity` and `setAllowedSpawnTypes`. `setupOverlayRendering`, `canBeReplacedByLeaves`, `onResize`, `Chunk.addEntity`, `updateBlockRemoving` and
`updateAllPlayersSleepingFlag` have none: they need a client, a placed block or a running level.

# Fifth round: the 1.7.10 side of the fourth, spawn points and structures of 1.12.2

"1.7.10" includes the versions on its shim (1.7.2, 1.6.4 to 1.2.5), "1.12.2" those on its own (1.11.2 to 1.8.9). 1.13.2 to 1.20.1 and Beta were not checked.

| Fix | 1.12.2 | 1.7.10 |
| --- | --- | --- |
| Overrides of `dealFireDamage`, `setOnFireFromLava` | round 4 | fixed: 1.7.10 asked them in `moveEntity` and `onEntityUpdate` |
| Provider's `setAllowedSpawnTypes`, `canDoLightning`, `canDoRainSnowIce` | round 4 | fixed: Forge asked them in the server's world tick and when the difficulty was set |
| A dimension made while the server runs gets the server's spawn types, and its provider is asked | fixed | fixed |
| `EntityPlayer.sleeping` and `playerLocation` written by a mod | round 4 | fixed |
| Digging state of the game mode | round 4 | fixed: `ItemInWorldManager`, all 12 private fields |
| Washing armour in a cauldron | round 4 | fixed; 1.7.10 took a level of water for armour without a colour too, this does not |
| Extra drops of leaves | round 4 (`dropApple`) | fixed: `func_150124_c` had no caller, so oak-type leaves of mods gave no apples |
| `Block.isEntityInsideMaterial`, and materials other than water and lava | fixed | not affected: 1.7.10's Forge has no such block hook; `isInsideOfMaterial` knows only water and lava there too (open) |
| `getNearestStructurePos` of a mod's generator: eyes of ender, `/locate`, maps, `World.findNearestStructure` with the mod's own names | fixed | has it (`findClosestStructure`) |
| First spawn point by `canCoordinateBeSpawn` and the biome provider; `WorldEvent.CreateSpawnPosition` | fixed | has it; a column without ground now takes the world type's spawn height |
| `WorldType.getMinimumSpawnHeight` | fixed | used for the spawn point only |
| `WorldType.getSpawnFuzz` for players without a bed | fixed | fixed |

False findings: `NetHandlerPlayServer.setPlayerLocation` (empty bodies in mods' fake players) and `TileEntity.canRenderBreaking` (from the source of the game's
level renderer: it draws the cracks over the geometry of a tile entity's renderer; not looked at in a game), both in the allowlist now.
`EntityMinecart.killMinecart` was already called since the second round.

Checks owed (nothing here ran in a game):
- `ServerPlayerSpawnFuzzLegacyMixin` and the 1.7.10 calls in the two mixins of round 4 were never applied.
- New worlds: Botania's or another skyblock type (spawn on the island), a Biomes O' Plenty 1.12.2 world, a world type of 1.7.10. The walk to a spawn column loads
  up to 1000 chunks, as 1.12.2 did: look at the time it takes.
- An eye of ender and `/locate` in a hosted dimension; Atum 2 was not at hand (issue 723 is about its portal, which this does not touch).
- Breathing in a mod's fluid (Astral Sorcery's starlight, BuildCraft oil), 1.12.2.
- 1.7.10: a fire-proof item in fire and lava, a mod's leaves broken and decaying, dyed cloth armour in a cauldron.

Tests: `ModHooks1710Test`, `CauldronWash1710Test`, `ProviderHooks1122Test` (structure names, spawn radius method). Without a test: sleeping, leaves, the spawn point of
1.12.2, the generator's structure search, `isInsideOfMaterial`, runtime dimensions (all need a level).

# Sixth round: rounds 4 and 5 in 1.13.2 to 1.20.1 and Beta, optional mixins, bounded searches

Read from the pipeline's rows and the class files of the local jars: 1.14.4 (420), 1.15.2 (2), 1.16.5 (35), 1.18.2 (3), 1.20.1 (405), Beta (about 80).
There are no local jars of 1.13.2, 1.17.1 and 1.19.2: those lanes follow from the rows alone.

| Fix of round 4 or 5 | 1.13.2 to 1.15.2 | 1.16.5 to 1.20.1 | Beta |
| --- | --- | --- | --- |
| `dealFireDamage` (`Entity.burn`) | fixed (Enigmatic Legacy, Lycanites Mobs, Tropicraft, Endergetic, ThreeCore) | not affected: nothing called it there | fixed (Portal Gun) |
| `setOnFireFromLava` (`lavaHurt`) | not affected: 1.21.1 calls it | not affected | no override |
| Fall sound (`getFallDamageSound`) | fixed (Lycanites Mobs, Vampirism) | fixed up to 1.17.1 (`getFallSounds` since 1.18) | no such method |
| Washing dyed items in a cauldron | fixed | fixed for 1.16.5 (Immersive Engineering, Twilight Forest); since 1.17 mods fill the table | no cauldron |
| `canDoLightning`, `canDoRainSnowIce` | fixed (Futurepack, The Midnight) | no such methods | none |
| Digging state, sleep counter | not affected: same members in 1.21.1 | not affected | the shim has no digging manager; sleeping: `BedsB173` |
| `getRarity` | handled before (`mc-bridges.tsv`) | handled before | none |
| `setAllowedSpawnTypes`, spawn fuzz, spawn height, `isEntityInside(Material)` | no user in the local jars | no user | none |
| Structure search | rows exist | rows exist; one generator override, same method (1.20.1) | none |
| Leaves' drops | loot tables since 1.14; 1.13.2 not checked | loot tables | not checked |

Optional mixins: `OptionalInjectorTargetsTest` checks every injector that may miss in silence (about 1,040) against Minecraft's and NeoForge's classes. It does
not see a target of another mod that is not on the class path, nor `@Slice`, ordinals and local captures.

Spawn search: in the shims a block read does not load a chunk, so round 5's walk saw air everywhere, no column was accepted and nothing was loaded; the 1,000
chunks written above were wrong. Now each column's chunk is loaded first, at most 48 chunks or 20 seconds, then the first dry land serves.

Structure search: `core/worldgen/LegacySearches`, 64 chunks or 5 seconds. A mod's pure arithmetic (biome checks over a wide radius) cannot be interrupted;
its answer is kept for questions from within 256 blocks.

`isSkyColored`: `client/LowerSky`, from NeoForge's event after the sky. Only for providers that answer false, are a surface world and have no sky renderer of
their own.

Checks owed (nothing here ran in a game):
- `BaseFireBlockBurns1152Mixin` was never applied. 1.14.4: an Enigmatic Legacy item in fire, a Lycanites mob in fire and landing from a height.
- 1.16.5: dyed earmuffs in a cauldron, on a server too. 1.14.4: Futurepack's dimensions in rain.
- New worlds of a legacy world type, 1.7.10 and 1.12.2: the spawn is on the ground, and the log has no "accepted no spawn column".
- The Aether, 1.12.2 and 1.7.10: look down from an island, with Sodium, and with Iris without a pack; with a pack nothing may change.

Left: 1.14 and 1.15 `getSpawnPosInChunk` and `getValidSpawnPosition` of a mod's dimension (Futurepack, Tropicraft, The Midnight) are not asked, nor is `mayRespawn`
for a player without a bed. The Midnight's `isSkyColored` (1.14.4). `isSkyColored` true, the default, had a darker plane in 1.12.2: not drawn, those worlds keep the modern look.

# Seventh round: reads of unloaded chunks, respawning, drops (branch b21-ncopy7)

Places where the layer runs a mod's code (or its own copy of an old method) on the server thread with a position that may be unloaded. The old game loaded
the chunk in all of them. "Scope" is `LegacySearches.action`: a read loads the chunk, within the bounds of the kind of action, never on a generating thread.

| Place | 1.12.2 (hosts 1.8.9 on) | 1.7.10 (hosts 1.6.4 and older) | Beta |
| --- | --- | --- | --- |
| Teleporter placing a traveller | only 5 x 5 chunks were loaded; now a scope of 400 chunks or 30 s | had its scope (no bound) | had its scope |
| Command | read air; now 64 chunks or 5 s | had it | no commands of mods |
| Packet of a player | read air; now 64 chunks or 5 s | had it | not checked |
| Right click with an item or on a block, item used up | read air; now 16 chunks or 2 s, real players only | same; long ray traces still stop at loaded chunks | not changed |
| Respawn without a bed, first join (`getRandomizedSpawnPoint`) | never asked; now asked in a scope | same | has its own respawn |
| Bed search | reads the modern level, which loads | same | same |
| First spawn (`canCoordinateBeSpawn`) | round 6 | round 6 | no such search |
| `getTopSolidOrLiquidBlock` | loads | loads in a scope | - |
| Structure search | round 6 | round 6 | none |
| Villages, sieges, village golems | near players or on the modern level: loaded | same | none |
| Mob spawners | the modern spawner | same | same |
| Map items | the modern map's scan | same | same |
| World, player, entity and tile entity ticks, events | left alone on purpose: a load per tick froze servers (a mob mod, LOTR) | same | same |

1.13.2 to 1.20.1 mods hold the real level, whose reads load; not affected. While the server thread waits for a chunk the scope is lifted, so chunk events do not
load in turn. A kind of action that runs out of chunks is logged once ("read more unloaded chunks than it may load").

| Other fixes | Lanes |
| --- | --- |
| Respawn in a mod's dimension: `mayRespawn`, `getRespawnDimension`, `getValidSpawnPosition` (`ModDimensions1152`). `getSpawnPosInChunk` was only asked for the overworld's first spawn: nothing to do | 1.13.2 to 1.15.2 |
| `World.getSpawnPoint` asks a provider that overrides it; `getRandomizedSpawnPoint` is asked by `ServerPlayer.adjustSpawnLocation` | 1.7.10, 1.12.2 |
| The plain stand-in provider's `canRespawnHere` (true) no longer keeps players in dimensions of modern or 1.13+ mods | 1.7.10, 1.12.2 listeners |
| Blocks without a loot table drop by their class; leaves, ore counts with fortune, `dropApple`, `dropBlockAsItemWithChance` (`Blocks1132`) | 1.13.2 |
| A block's own `dropBlockAsItemWithChance`; 0.3 in explosions with drop decay | Beta; its leaves were right |
| `Entity.burn(amount)`: call rows moved to 1.16.5. Its game has the method and no caller, so its fire does not ask an override | 1.16.5 |

Nothing of this has run in a game. Checks owed: a teleporter of a 1.12.2 mod into an unvisited dimension and back (finds its portal, how long it takes); a
waypoint or `/tp`-like command far away; death without a bed in a 1.12.2, a 1.14.4 (Tropicraft) and a modern mod's dimension; a skyblock map with a provider of
its own; breaking blocks and leaves of a 1.13.2 mod; IndustrialCraft's rubber wood in Beta.

Left: `WorldProvider.setSpawnPoint` overrides and `getSpawnCoordinate` are not asked; a 1.13.2 leaf that names no sapling drops an oak's, from memory of the
old rules; no 1.13.2 jar is here to try. Tests: `LegacyActionsTest`, `PlayerSpot1152Test`, `BlockDrops1132Test`, `BlockHarvestBaselineB173Test`, `EntityMembers1152Test`.

# Eighth round: one budget for each player, the End's entrance (branch b21-ncopy8)

`core/worldgen/PlayerLoads`: every packet, click and command had its own bound (seventh round), so a client that sends them in a row kept the server loading.

| Asked by | What it may load |
| --- | --- |
| Packets, clicks and commands of one player (commands: who is no operator) | together 64 chunks in any 10 s, besides the bound of each |
| Teleporters those set off | together 1400 chunks in any 60 s, besides 700 chunks or 30 s each |
| A command of an operator, the console, a command block | 1.12.2: 64 chunks or 5 s each; 1.7.10: no bound, as before |
| A portal somebody walks into, the spawn place of a joining or respawning player | the bound of its kind only; not counted for the player |

An action inside a player's action (a command that a packet runs) counts for the player. The window goes when the player leaves; a used-up one is logged once per
stay. 1.7.10: packets, other players' commands and teleporters had no bound and have those of the table now; ray traces in them load within the bound and read
stone behind it, and what runs while a chunk is awaited no longer counts as the action. A teleporter's 400 chunks became 700: Twilight Forest's looks 200 blocks
around. 1.13.2 to 1.20.1 have no such scope (mods read the real level, as in their own game, without a limit); Beta only has it for portals.

| Other fixes | Lanes |
| --- | --- |
| `World.setSpawnPoint` / `setSpawnLocation` ask a provider that overrides `setSpawnPoint`. No mod in the local jars does, except a stand-in world | 1.7.10, 1.12.2 |
| Who goes to dimension 1 from elsewhere arrives where its provider says (`getSpawnCoordinate`, `getEntrancePortalLocation`: 100, 50, 0) and the game's own teleporter builds the platform there. The coordinates were kept, which is mostly over the void. A mod's teleporter still places the traveller itself | 1.7.10, 1.12.2; 1.13.2 with a mod's teleporter; 1.14.4 to 1.20.1 had it |
| The old game asked for that place in dimension 1 only, so the overrides of other dimensions (AE2's storage cells, Extra Utilities' Underdark) need nothing | - |

`Entity.changeDimension(1, teleporter)` of 1.12.2 builds the platform also when the teleporter is a mod's. The modern End portal still uses 100, 50, 0 when a mod
replaced the End's provider. The old rules of the End's entrance are from memory of the old game.

Nothing of this has run in a game. Checks owed: a waypoint teleport (1.7.10 and 1.12.2) as the first thing after joining; a mod's item or command that leads to
the End, with and without a teleporter of its own; Twilight Forest's portal in both versions; a long scan command as an operator. Tests: `PlayerLoadsTest`,
`LegacyActionsTest`, `ProviderHooks1122Test`.
