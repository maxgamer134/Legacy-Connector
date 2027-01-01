# Mod dimensions

Back to [Home](Home.md); see also [World generation](World-Generation.md).

A dimension a legacy mod registers with `DimensionManager.registerDimension` becomes a modern dimension, keyed by its name
(`lotr:middle_earth`, see [dimension names](#dimension-names)) or, without one, `legacyconnector:dim/<id>`. Its chunk generator (`LegacyChunkGenerator`) runs the mod's `WorldProvider.createChunkGenerator()`:
terrain comes from `provideChunk` (block/metadata arrays; opt-in, from the game's modern noise: see
[modern terrain](#modern-terrain-for-mod-dimensions)), trees, structures and ores from `populate`. Biomes come from the
provider's own `WorldChunkManager` layers (`LegacyBiomeSource`), and `World.provider` is an instance of the mod's provider class.
The chunk manager builds its layers through `getModdedBiomeGenerators`, which posts Forge's `WorldTypeEvent.InitBiomeGens` on the
terrain bus as Forge did, so a mod that swaps in its own layers for its world type there gets its biomes (CandyCraft's candy
biomes in its dimension). Each legacy biome the layers answer is mapped by its instance: a mod biome becomes its own modern biome
even when its legacy id collides with a vanilla id or was moved to a free one (a lookup by id gave such dimensions vanilla biomes).
Biome lookups need the mod's generation monitor (mods keep layer state in statics); `LegacyBiomeSource`
looks up 8x8 quarts per hold of the lock and keeps them in a lock-free table, and the server thread reads that table first, so a
mob asking for its biome does not wait for a worker populating a chunk. Mod dimensions leave out the game's stronghold rings
(1.7.10 had none there; their placement sampled about a hundred thousand legacy biomes per dimension at every server start).
A legacy mod that asks for the biome of a place gets the provider's answer for that block column, as its chunks kept it (`LegacyBiomeSource.exactLegacy`, 1.12.2:
`LegacyBiomeSource1122.exactLegacy`); the modern chunk knows one biome per 4x4 columns only. A cell whose biome a mod changed since keeps the changed one.
After `populate` the mods' IWorldGenerators run, as `Chunk.populateChunk` ran them; hooks that coremods patched around that pass
run first (`LegacyChunkGenerator.addPopulationInterceptor`, a cancelled hook skips the pass): DragonAPI's `ChunkPopulationEvent`,
from which ChromatiCraft places its dimension structures. Those are computed whole at startup into per-chunk buffers (about
100 MB in a heap summary of an ATM10 pack) and each chunk's part is placed and dropped when the chunk populates, so the buffers
of chunks nobody generated stay, as in 1.7.10.
`ServerConfigurationManager.transferPlayerToDimension` and `Teleporter` work as in 1.7.10. Verified with Twilight Forest's
terrain, portal and fog, and Galacticraft's planets (per-planet gravity, silent space). A dimension takes its fog colour, cloud height, sky/cloud/weather renderers and flat-world horizon from its legacy `WorldProvider`; legacy sky renderers that draw with unsupported GL fall back to the vanilla sky.

Time follows 1.7.10 too (`DimensionTime1710`). A mod that replaces a world's `worldInfo` by reflection (LOTR's own 48000-tick
Middle-earth clock) gives that level its day time, which the server also sends to the players there, as `S03PacketTimeUpdate`
carried each world's `getWorldTime()`. A provider that overrides `calculateCelestialAngle` or `getMoonPhase` decides the modern
level's sun angle and moon phase for that time on both sides (sky, sky light, beds, night mobs). After a night slept through,
a provider that overrides `resetRainAndThunder` is called, as `wakeAllPlayers` did (LOTR moves its clock to the morning there).
Textured sky geometry drawn with `GL_ONE` (moons, star boxes) uses an unfogged sky type.
Dimensions registered while the server runs get the same kind of level on first use (`worldServerForDimension`,
`DimensionManager.initDimension`, teleports), with a generic dimension type with or without a sky, since dimension types
cannot be added to a running server. Verified with Mystcraft's instability profiling dimension and a dimension registered at
runtime with Twilight Forest's provider; Mystcraft ages and Galacticraft space stations take the same path but are not
verified yet.

A pack may mix 1.7.10 and 1.12.2 mods. A library shipped for both versions (CodeChickenLib) or an API shaded by mods of both
keeps one copy per version: the 1.12.2 jars' copy of every package that 1.7.10 jars also define is relocated, so each version's
mods link to their own, and `Loader.isModLoaded` does not report a mod of the other version.

## What a world asks its provider

`World.isDaytime` and the biome of a place (`getBiomeGenForCoords`, `getBiome`) go to the mod's `WorldProvider` when its class answers them, as Forge did; the provider's default is the
world's own answer. `getCloudHeight` defaults to the world type's. Transfers through a legacy teleporter, and an entity's own `travelToDimension` / `changeDimension`, multiply x and z by the two providers' `getMovementFactor` (8 for the Nether) before
the teleporter runs, except to and from the End; a 1.7.10 teleporter still gets the unscaled coordinates as its arguments, as then. A 1.12.2 arrival stays 16 blocks inside the target world's border. The game's own portals and `/execute in` do
not know the factor of a mod dimension.

Making the land around an arrival can keep the server busy for seconds. The client's player stands still for that time, as in 1.7.10 and 1.12.2, where a player without the chunk it is in was not ticked; the server's place
for an arriving player is the one the teleporter gave it (`LegacyTravel.tellPlace`), also when the portal was touched in the middle of the player's own tick (`doTick`).
A portal touched while a movement packet is handled is not covered: `handleMovePlayer` then goes on with the packet's place until the client confirms the journey, as 1.12.2's `processPlayer` did.

A 1.12.2 teleporter may ask for every block column around the arrival whether its chunk was made before (`isChunkGeneratedAt`). The answer comes from the table of the region file, as then (`SavedChunks`);
a chunk 1.21.1 has saved half made counts as not made, since a mod told otherwise asks for it. Of a saved chunk only that state is read, once for each time it was saved.

## Where a player comes back after a death

First the way of 1.21.1: a valid bed, a charged respawn anchor or a point set by `/spawnpoint` counts in whatever dimension it is, also for a player who
died in a dimension of a 1.7.10 or 1.12.2 mod (and of the older versions hosted on them). Only when the game finds none, the rule of the old mod's
dimension he died in decides: `canRespawnHere` and `getRespawnDimension` of its `WorldProvider` name the dimension, and he appears at the point he has
there, else at its spawn place. Otherwise he appears at the world spawn. A missing or blocked bed counts as none; the game's message about it is still
shown. The way back through the End's portal and the dimensions of modern mods are 1.21.1's alone.

This differs from the original on purpose: up to 1.12.2 a bed in another dimension did not count, so a player with a bed at home who died in a dimension
that allows respawning came back there.

A mod that makes the player anew itself (`respawnPlayer`, `recreatePlayerEntity`) names the dimension: there only the point the player has in that
dimension counts, not a bed elsewhere.

The old game kept one spawn point per dimension, and mods still read and set them so (`getBedLocation(dimension)`, `setSpawnChunk`; `core/SpawnPoints`).
The bed slept in last is the game's one point. A point a mod sets for its own dimension without a bed (a portal's arrival place) is kept for that
dimension alone and does not take the bed at home away.

## What mods keep per chunk

1.7.10 and 1.12.2 had a chunk in the world as soon as its land was made, and decorated it when its neighbours were there. 1.21.1 saves and drops chunks that are not finished without telling a mod. For those chunks a mod of either
version gets `ChunkDataEvent.Save` and `Load` from the step on that ends their land (`UnfinishedChunks`; a mark in the saved chunk says that the mods had it), and `ChunkEvent.Unload` when a chunk goes that they know from its load event or
from their saved data. A chunk with land is then written also when nothing changed in it, since the mod's data may have. C2ME's chunk system drops chunks by itself and has hooks of its own for this; with its asynchronous saving the unload
event follows the save, as for finished chunks.

## Eyes of ender and `/locate` in mod dimensions

In 1.7.10 an eye of ender asked `World.findClosestStructure("Stronghold", ...)`, which asked the dimension's chunk provider; a mod
provider could answer with its own structures (RFTools dimensions with their strongholds) or with none (Twilight Forest's, so eyes of
ender found nothing there). The modern eye of ender and
`/locate` ask the chunk generator (`findNearestMapStructure`), so a legacy dimension's generator asks its provider when the provider has an
answer of its own (`LegacyChunkGenerator.findNearestMapStructure`): the vanilla structures of the request by their legacy names
(Stronghold, Village, Mineshaft, Temple, Fortress, Monument), and the provider's answer is the answer for them. Other structures of the
request (modern mods'), providers without an answer of their own and maps that skip known structures (explorer maps) use the modern
locator; a provider whose answer falls back to its parent's reaches the modern locator, never itself again (`locateNatively`).

## Modern dimensions and 1.12.2 mods

1.12.2 mods know a dimension by its number only, so each modern mod's dimension has one for them (`ModernNumbers1122`): a free number from 2 up, in the order
of the dimensions' names when a world is opened for the first time. `level.dat` remembers the numbers (`legacyconnector_world.ModernDimensions`), so a mod
that saved one still means the same dimension after other mods were added, and the number of a dimension whose mod is missing is not given to another.
`dimensions.modernNumbers` lists fixed ones, for mods whose files name a dimension by number, and wins over what a world remembers. A 1.12.2 mod's own
registration wins over both.

A world saved by a version without this memory can get other numbers than it had the first time it is opened: those versions counted the dimensions in the
order they were loaded, which could change with each start, and gave out numbers 1.12.2 mods had used before. From then on they stay.

Events, `MinecraftServer.getWorld` and `PlayerList.transferPlayerToDimension` use the same numbers (`WorldBridge1122.levelOf`). They used to go by a hash of
the name from 1000 up; a mod that saved such a number still reaches the dimension with it, but is told the new one.

`DimensionManager.isDimensionRegistered` answers true for the running server's modern dimensions, as Forge did for every world a mod could see; `getIDs` and
`getStaticDimensionIDs` list the dimensions of 1.12.2 mods and the game's three only.

For 1.7.10 mods the number is made from the dimension's name (`WorldProvider.mcc$internalId`), so it is the same in every world and nothing is remembered.
`isDimensionRegistered` answers true for it as well, unless a 1.7.10 mod used that number for a dimension of its own in this world.

A client is sent the server's numbers when it joins and again when a dimension is made while it plays (`NumbersSync`), and they win over its own setting.

## Dimension names

Legacy dimensions are numbers. A dimension the shipped list or `dimensions.names` in `config/legacyconnector.properties` names
(`modid:dimensionId:name`) gets the key `<mod>:<name>`. A dimension neither names gets the name of its provider class: everything up to
the last `WorldProvider` is dropped and the rest is snake cased (`WorldProviderPocketPlane` -> `<mod>:pocket_plane`,
`LOTRWorldProviderMiddleEarth` -> `middle_earth`; a class with nothing after it keeps the part before, `BedrockWorldProvider` -> `bedrock`;
without `WorldProvider`, the name without `Provider`). When that name is taken (one provider class for several dimensions), the id is
appended (`_<id>`, `_m<id>` for negative ids); only a dimension with no usable class name keeps `legacyconnector:dim/<id>`. The mechanism, the config format and the tools
are shared with biomes, blocks and effects, see [Name mappings](Name-Mappings.md). `<mod>` is the legacy mod's NeoForge id (its registry
namespace, or the separate id it gets when a modern mod already uses the name, such as `witchery_legacy`), so a name never takes a modern
mod's own dimension key. The mod is the one that was active when the dimension was registered (else the mod whose jar holds the provider
class). Every start writes the ids and names in force to `config/legacyconnector/names.txt`; legacy commands take the name where they take
a dimension number, and the layer's log lines name dimensions by their key.

The shipped list holds only ids a mod registered with its default config in a server run; a mod whose config moved a dimension keeps the
plain key for it unless the pack adds an entry for the new id.

| Mod | Dimensions |
| --- | --- |
| The Lord of the Rings Mod | `lotr:middle_earth` (100), `lotr:utumno` (101) |
| CandyCraft | `candycraftmod:candy_world` (23), `candycraftmod:candy_void` (24) |
| AbyssalCraft | `abyssalcraft:abyssal_wasteland` (50), `:dreadlands` (51), `:omothol` (52), `:dark_realm` (53) |
| Alfheim | `alfheim:alfheim` (-105), `:niflheim` (-106), `:domains` (-104), `:helheim` (-103) |
| Shadow World | `shadowworld:shadow` (-45), `:cookie` (-44), `:angel` (-43) |
| ChromatiCraft | `chromaticraft:chroma_dimension` (60) |
| Thaumcraft | `thaumcraft:outer_lands` (-42) |
| Eternal Frost | `eternalfrost:freezer` (4) |
| Thaumic Tinkerer | `thaumictinkerer:bedrock` (-19) |
| Thaumic Horizons | `thaumichorizons:pocket_plane` (69) |

Hardcore Ender Expansion and Mariculture have no dimension of their own (HEE replaces the End, see [a replaced End](#a-replaced-end)).

**Plain keys only for unnamed dimensions.** `legacyconnector:dim/<id>` (and the older `legacyconnector:dim_<id>`, an alias of it) exists
only for a dimension that has no configured or inferred name; a named dimension is not registered under its number at all. A world saved
under an older key keeps its chunks: when the folder of the dimension's key does not exist and the folder of another of its keys does
(`dimensions/legacyconnector/dim_100`), the level uses that folder (`DimensionStorageFolderMixin`; also when names are turned off again).

**Dimensions made while a world runs** (Mystcraft ages, RFTools dimensions, space stations: registered after loading, under another id than their
provider type's) always have the id in their name: `mystcraft:myst_7`, `rftoolsdim:generic_7`. One type serves any number of them, so the plain name
would go to whichever is asked for first, another one after a restart, and the folder with it (`LegacyDimensions.registered`,
`Dimensions1122.registered`). Older versions did that for 1.12.2 mods: a dimension the mod registers from its saved data when the world starts and that
has no folder yet takes the folder with the plain name over. The folder is moved, by ascending id, and `legacyconnector-former-key.txt` in it keeps the
old key as an alias for the players saved there (`FormerKeys1122`).

**Mods with classes in the same package.** Builds up to 0.6.3 could take one of two such mods for the owner of both, and named the other one's
dimension after it. That dimension now has its own mod's key and keeps its chunks in the folder it had (`FormerDimensionKeys`). A folder only
one dimension can have had goes to that one; a folder two can have had goes to the lower number, and the log names both and the choice. No
folder is moved or deleted.
Limit: both mods have a dimension of the same name, and the one that was named after the other mod has the lower number (`second:moon` is 5,
`first:moon` is 10; the earlier keys were `first:moon` and `first:moon_10`). Then `first:moon` opens the folder with the land of `second:moon`, its
own stays unread in `first/moon_10`, and `second:moon` starts anew, without a line in the log. No such pair of mods is known: none was among the
8216 jars searched for it on 2027-01-01 (the search does not see every dimension of mods for 1.6.4 and older).

**A provider type without a dimension.** 1.7.10 mods register provider types while loading, and some register the dimension of the same id only when the
server starts (Galacticraft), after the dimension data is written. Such a type gets a level under its own id. When no dimension ever comes (Mystcraft:
`mystcraft:myst` is the type, the ages have their own ids) that level is a placeholder: its provider cannot be built, it stays empty without an
error, no mod's world generators or world events run for it, and the dimension self test does not count it (`LegacyDimensions.emptyPlaceholder`).

Players who logged out inside a named dimension under an old key, and commands naming the old key, no longer find it. The level.dat entry
of an old key names a dimension type that no longer exists, so the game drops it as it loads.
`LegacyDimensions.idOf` reads every key in force, and the layer's code asks it instead of parsing keys.

## Shared dimension ids

1.7.10 had one global number space, and a pack whose mods' configs pick the same id crashed with Forge's "One is already registered".
Here a dimension is its provider class's mod plus the id that mod registered (`DimensionIds`), so two mods may both own id 7:

- The first mod keeps 7 as the layer's internal id: a pack without conflicts behaves exactly as before.
- A later mod registering 7 succeeds and gets a hidden internal id (from `0x40000000`, derived from its mod id and 7, so it is the same on
  every start and on client and server). Provider type ids are handled the same way. `isDimensionRegistered(7)` answers false to a mod
  that does not own 7 (it may register it); the same mod registering 7 twice still gets Forge's error.
- Mods never see a hidden id: a provider's `dimensionId`, an entity's `dimension`, `getStaticDimensionIDs` and `getProviderType` report
  the mod's own numbers. An id a mod passes in (`getWorld(7)`, `worldServerForDimension(7)`, `travelToDimension(7)`, packets sent to a
  dimension) is mapped back; only an id two mods own looks at the caller (the nearest class on the stack from one of the owners' jars,
  else the first owner). Ids without a conflict are a map lookup.
- The hidden dimension's level key is its configured or inferred name, else `<mod>:dim/<id>`; `legacyconnector:dim/<id>`, where it exists (an unnamed dimension), stays the first
  owner's. Hidden ids are never saved: levels are keyed by name.

Client and server need the same setting: the client maps the key the server sends back to the legacy id (sky, fog and horizon come from
the dimension's legacy provider). Names cover the 1.7.10 layer and the versions running on its shim (1.6.4, 1.5.2, 1.4.7, 1.2.5); 1.12.2
dimensions stay `legacyconnector:dim_<id>`.

**Two keys of one 1.12.2 dimension.** A save upgraded from an older build can load both the named key (`erebus:erebus`) and the old
`legacyconnector:dim_<id>`. `DimensionManager.getWorld(id)` then answers the level that has players. Each level's generator makes
the mod's chunk generator over its own level (bound when the level loads, `LegacyChunkGenerator1122.bind`), never over the other key's
level. Before this, decoration on a worker read the other level's chunks while the server thread waited on this one, and the server froze
on first entry (#526; client scenario `erebus526-two-keys`).

A 1.7.10 dimension loaded under two keys does not freeze: its decoration reads through the generation region, not the other level
(client scenario `erebus1710-two-keys`, The Erebus 0.4.7). Each level's generator is bound to the level that loads with it, as on 1.12.2
(`LegacyChunkGenerator.bind`, on `LevelEvent.Load` before the mods' `WorldEvent.Load`): its chunk provider and its biome source use that level's
own world provider, not the one the id finds (the current key's). A chunk provider already made over another level is made again. A level
under a named dimension's old numbered key gets the mod's provider class too (`LegacyDimensions.newProvider`), though `idOf` does not know a named
dimension by its number.

## Modern terrain for mod dimensions

Off by default; `worldgen.modernDimensionTerrain = eligible` turns it on for the dimensions it suits: a 1.7.10 mod dimension whose
generator is built on vanilla's height-noise algorithm gets its terrain from the game's modern noise instead of the mod's
`provideChunk`; map-driven or hand-shaped ones keep their own. `true` applies it to every mod dimension (those lose their own
shape), `false` to none; `<id>=off`, `<id>=on` and `<id>=force` in `worldgen.modernDimensionTerrain.dimensions` decide one
dimension (see [Configuration](Configuration.md)). The mod's biome layout (`LegacyBiomeSource`), its `populate` (biome decorators, structures it builds), its
structure generators, the IWorldGenerators of all mods and the dimension's sky and physics stay as they are. Only the
shape of the land changes:

- **Heights.** Each legacy biome's `rootHeight` and `heightVariation` drive the legacy height model on the overworld's
  modern 3D noise (`BlendedNoise`, which is 1.7.10's limit and main noise divided by 128, with vanilla's vertical smear),
  read at 4x8x4 cell corners and interpolated as the modern noise chunk does. The biome heights are blended over a smooth
  radius of 4 quarts (16 blocks). 1.7.10 blended 2 quarts with a steep peak and halved the weight of higher neighbours,
  which left steps at the borders of high biomes.
- **Surface.** Each biome's `topBlock` (with its metadata) and `fillerBlock`, laid down as 1.7.10's surface pass did
  (sand over sandstone, gravel under deep water, ice on cold seas). A biome that overrides `genTerrainBlocks` (layered
  surfaces) runs its own pass, under the legacy generation lock.
- **The dimension's own materials.** A probe generates 16 sample chunks with the mod's provider when the server starts and
  takes the filler (`abyssalcraft:dreadstone`, `shadowworld:shadowstone`, ...), the fluid and its sea level (liquid coralium,
  quicksilver, a frozen sea at y=191), the bedrock floor and the air convention of the mod's arrays from them. It also
  calibrates a height offset when a mod raised or lowered the whole algorithm.
- **Caves and structures.** The provider's vanilla cave and ravine generators run on per-thread copies; its own carvers and
  its structure generators (which record the starts its `populate` builds from) run under the legacy lock, as its
  `provideChunk` ran them.

The terrain fill runs without the legacy generation lock, so chunks of a modern-terrain dimension generate in parallel
(C2ME-style worker pools included); only one biome-layer read per 64x64 block tile and the mod's own carvers and
structure starts take the lock. The generator never throws: a chunk whose modern fill fails gets the mod's own terrain.
Detail a mod adds inside its own `provideChunk` beyond the standard algorithm (extra noise, hand-placed shapes) is not
reproduced: the terrain looks like the mod's, it is not block-exact. Chunks that already exist keep their old terrain, so
turning the mode on in a world with explored land leaves seams at the edge of the old chunks.

### Eligibility

Decided per dimension, from the generator alone, never from the mod's name:

1. **Static check.** The chunk provider is vanilla's `ChunkProviderGenerate`, a subclass that does not override its terrain
   methods, or a class whose bytecode carries the standard algorithm: the 684.412 noise scale, the parabolic 5x5 biome blend
   (10/sqrt(d^2 + 0.2)), a `getBiomesForGeneration` call and reads of the biomes' height fields.
2. **Probe.** The mod's terrain at the 16 sample chunks must not have a ceiling, a void floor (islands) or be mostly empty;
   its per-biome mean surface height must agree with the modern terrain's (within 10 blocks after the offset), with a
   similar relief; and an offset larger than 12 blocks must show in at least 4 biomes. Heights that come from more than
   the biomes (Middle-earth's map) fail here.

`all` (or `<id>=force`) turns the mode on for a dimension that fails either step, with the probe's materials. Each
dimension's verdict is logged when the server starts:
`Modern terrain: dimension 51 (...ChunkProviderDreadlands): on (candidate: own provider with the standard height-noise
algorithm; probe agrees: mean surface 69.3 (mod) vs 68.1 (modern), offset +1.3, per-biome difference 2.3 over 4 biomes, ...)`.
The server self test adds a `MODERN TERRAIN SELF TEST` line per dimension that compares the height jumps between
neighbouring columns of different biomes (and of the same biome) on the mod's terrain and on the modern terrain, for the
same chunks and biome layout. The 1.12.2 dimensions keep their own terrain for now; the shaper
(`core/terrain/ModernTerrainShaper`) and the bytecode check are version-neutral, so a 1.12.2 adapter only has to supply
the biomes' `baseHeight`/`heightVariation` and the probe.

### Results in a 1.7.10 pack

Every dimension the 1.7.10 jars of one 36-jar pack register, with the verdict of the eligibility check (whether the generator
qualifies; the server test ran with only qualifying dimensions on, Middle-earth forced; server self test, 2026-12-06; mods without a loadable set in that pack checked from their bytecode only):

| Mod | Dimension (id) | Chunk provider | Verdict | Why |
| --- | --- | --- | --- | --- |
| AbyssalCraft | Abyssal Wasteland (50) | `ChunkProviderAbyss` | on | standard algorithm; probe agrees (offset +2.8, relief 6.7 vs 6.7); abyssal stone, liquid coralium sea at y=63 |
| AbyssalCraft | Dreadlands (51) | `ChunkProviderDreadlands` | on | standard algorithm; 4 biomes agree within 1.5 blocks; dreadstone |
| AbyssalCraft | Omothol (52) | `ChunkProviderOmothol` | ineligible | own algorithm (floating islands: no biome blend, no biome heights) |
| AbyssalCraft | Dark Realm (53) | `ChunkProviderDarkRealm` | on | standard algorithm with darkstone; probe agrees (offset -0.7); its look comes from population, which stays |
| CandyCraft | Candy World (23) | `ChunkProviderCandyWorld` | on | standard algorithm; 9 biomes agree within 4.6 blocks |
| CandyCraft | Candy Void (24) | `ChunkProviderCandyVoid` | ineligible | own algorithm (dungeon void) |
| Eternal Frost | Freezer (4) | `ChunkProviderFreezerSurface` | on | standard algorithm raised by 124 blocks (frozen sea at y=191); 9 biomes agree within 8.6 blocks after the offset |
| Shadow World | Shadow World (-45) | `ChunkProviderNew` | on | standard algorithm; 5 biomes agree within 3.5 blocks; shadow stone, quicksilver sea |
| Shadow World | Cookie World (-44) | `ChunkProviderCookie` | on | standard algorithm; chocolate block, chocolate milk sea |
| Shadow World | Angel World (-43) | `ChunkProviderAngel` | ineligible | own algorithm |
| The Lord of the Rings | Middle-earth (100) | `LOTRChunkProvider` | ineligible | the bytecode has the standard algorithm, but the probe fails: its heights come from the map (a +34 block shift over only 2 biomes); `100=force` works and loses the map's shape (its own cave carver expects the map's terrain and is skipped there) |
| The Lord of the Rings | Utumno (101) | `LOTRChunkProviderUtumno` | ineligible | own algorithm (layered underground) |
| ChromatiCraft | Dimension (60) | `ChunkProviderChroma` | ineligible | own biome layout (no `getBiomesForGeneration`, no biome heights) |
| Alfheim | Alfheim, Helheim | `WE_ChunkProvider` (ASJCore WorldEngine) | ineligible (bytecode) | overrides `provideChunk` with its own engine; not loadable in this pack (needs Botania) |
| Alfheim | Niflheim | `ChunkProviderNiflheim` | ineligible (bytecode) | no 684.412 scale, no `getBiomesForGeneration`, no biome heights |
| Alfheim | Domains | `ChunkProviderDomains` | ineligible (bytecode) | own algorithm |
| Hardcore Ender Expansion | The End (replaced) | `ChunkProviderHardcoreEnd` | not a mod dimension | a [replaced End](#a-replaced-end); the mode applies to mod dimensions only |
| Natura | Nether (replaced provider) | `NetheriteChunkProvider` | not a mod dimension | a [replaced Nether](#a-replaced-nether); its bytecode has no biome heights either |

Biome borders on the same chunks and biome layout (8x8 chunks, `MODERN TERRAIN SELF TEST`; height jump between
neighbouring columns of different biomes, mod's terrain -> modern terrain):

| Dimension | Border pairs | Mod's terrain: mean / p95 / max, share >= 4 blocks | Modern terrain | Inside biomes (mean, mod's -> modern) |
| --- | --- | --- | --- | --- |
| Shadow World (-45) | 543 | 1.32 / 4 / 32, 5.2% | 0.23 / 1 / 3, 0.0% | 0.83 -> 0.30 |
| Dreadlands (51) | 169 | 1.01 / 3 / 16, 4.7% | 0.26 / 1 / 2, 0.0% | 0.50 -> 0.30 |
| Candy World (23) | 1329 | 0.42 / 2 / 16, 1.1% | 0.23 / 1 / 11, 0.8% | 0.49 -> 0.26 |
| Freezer (4) | 734 | 0.17 / 1 / 3, 0.0% | 0.16 / 1 / 2, 0.0% | 0.18 -> 0.16 |
| Middle-earth (100, forced) | 164 | 0.37 / 1 / 2, 0.0% | 0.22 / 1 / 2, 0.0% | 0.15 -> 0.11 |

The Abyssal Wasteland, Dark Realm and Cookie World samples lie in one biome each. Modern chunks took 1 to 2 ms each
(about 3 ms in Shadow World) on one worker without the legacy lock; legacy population ran in every generated chunk
(49 per dimension in the self test) with no failures. Inside biomes the modern terrain is smoother than these mods'
providers make it: what they add on top of the standard algorithm is not reproduced.

The same comparison against a reference copy of 1.7.10's terrain algorithm (`ModernTerrainShaperTest`, plains next to
hills, 3 seeds): border jump mean 1.84 -> 0.72 blocks, p95 4 -> 2, max 8 -> 2, with the same mean height (75.3 / 75.9)
and roughness inside the biomes (mean jump 0.19 / 0.21; a rough biome alone: relief 12.0 / 14.5).

## Unloading a dimension

`DimensionManager.unloadWorld` works in 1.7.10 and 1.12.2 as Forge had it: the request goes on a list, and at the end of the server tick the level's
chunks and data are saved, the unload event is posted, the files are closed and the level leaves the server (`core/LevelUnloads`). Whoever asks for
it next (a portal, a command, a modern mod) gets it made again, with everything in it; `DimensionManager.getWorld` answers null until then.

- Unloaded can be the dimensions the layer made while the server runs, and the Nether and the End with `legacy.unloadGameDimensions` (on by
  default). The overworld and the dimensions of the data pack (a mod's fixed ones) stay loaded.
- Only a mod's request unloads one. The layer itself never does, and Forge 1.12.2's own unloading of empty dimensions is left out.
- Never with a player inside. Chunk loading tickets of any mod and the game's `/forceload` also hold a request back; in 1.7.10 Forge did not look at
  either, which left players in a world the server no longer had. A 1.7.10 request waits, until a player enters after it: then the world is in use again and the request is dropped; a 1.12.2 request is dropped, as in Forge, which asked
  `canUnloadWorld` when the request came and again when its turn came. `dimensionUnloadQueueDelay` of 1.12.2's `forge.cfg` is read.
- A level that cannot be saved stays loaded.
- **No endless wait for a chunk.** The game's order to unload a chunk that was wanted again puts itself back in the queue while world generation holds the chunk. Where
  that queue is emptied without a time limit it never ends: "Saving world" for good, or a `/save-all flush` that does not come back. In those two cases,
  and while a dimension is unloaded, `ChunkMapStaleUnloadMixin` drops such an order (it saves nothing: the chunk is back among the loaded ones and gets a new order when
  it goes); unloading a dimension also works in rounds of 50 ms. `ChunkMapUnloadOrdersTest` reads in the game's class what this rests on; `ChunkMapStaleUnloadMixinTest` plays every order of six steps
  and checks that the chunk is let go exactly once, through the save. With C2ME the queue stays empty.

**A mod may then delete the dimension.** Some mods reset the End or the Nether: they have it unloaded and delete `DIM1` or `DIM-1`, with everything
that was built there. With `legacy.unloadGameDimensions = true` that works as it did, and it cannot be undone. `core/DimensionFolders` stands in for the
file calls these mods use: the folder is moved aside in one step and deleted then, so a failure leaves all of the old chunks; it goes only if a mod had
that dimension unloaded in this session and nobody is inside. An End reset that got stuck under an older version of the layer stays stopped when the
world is opened, and operators are told to hold the ritual again. After the End is gone its dragon fight starts fresh. A mod that only unloads loses nothing.
With `false` nothing is unloaded or deleted, and the log says so once per dimension.

## A replaced Nether

A mod of 1.7.10 or 1.12.2 that puts its own `WorldProvider` in the Nether's place (`unregisterProviderType(-1)` and `registerProviderType(-1, ...)`, or
`unregisterDimension(-1)` and `registerDimension(-1, ...)`) has the Nether, as in the original: `world.provider` and
`DimensionManager.createProviderFor(-1)` are the mod's. When the provider also has a `createChunkGenerator` of its own, that generator makes the
land, with the biomes of the provider's chunk manager. A provider without one leaves the game's land and its biomes. The dimension keeps the game's
type (portals, the scale of 8, height 0 to 255), and nothing of the mod is written into the world's settings.

When a 1.7.10 mod and a 1.12.2 mod both bring a Nether, the 1.12.2 one makes the land.

The mod's land stays block for block what its generator makes. On top of it comes what the Nether of the mod's version did not have
(`dimensions.replacedNetherAdditions = false` leaves all of it out):

| Added to the mod's land | Left out, and why |
|---|---|
| ancient debris (both sizes), blackstone, nether gold ore, soul fire; magma for 1.7.10 mods | lava springs, fire, glowstone, mushrooms, quartz, gravel and soul sand: the old Nether had them, so the mod's generator decides about them (1.12.2: magma too) |
| what modern mods add to the `minecraft:nether_wastes` biome (features, and mobs outside the mod's own structures) | world generators of old mods: they run with the mod's own population, those of 1.7.10 and 1.12.2 mods in the order the game's own Nether runs them |
| bastions, ruined portals and structures of modern mods that may stand in `nether_wastes`, with their mobs | the game's fortress: the mod builds its own. Where the game would choose one its place stays empty, so bastions are as rare as in the game |
| | the other modern Nether biomes, and what belongs to them alone (nether fossils, basalt, the fungus forests): they cannot stand beside the mod's own biomes |

The mod's lists of mobs stay as they are. The game's own newer ones join them with the weights they have in `nether_wastes`: piglins and striders, and endermen for
1.7.10, whose Nether did not list them. A mob the mod lists itself keeps the mod's entry. Where the mod's generator answers with a list of its own
(inside its fortress, or everywhere) nothing joins. A new chunk also starts with striders (and creatures of modern mods) by the game's own chance and rules, in the
step in which the game's Nether gets them; if the mod's generator asks for the animals of the game's Nether biome itself, they do not come a second time.

A feature stands where the block tags let it: ancient debris needs a block of `minecraft:base_stone_nether` (netherrack, basalt, blackstone). In land that a mod makes
of blocks of its own that are not in the tag there is none. The additions of a chunk are made after every old population that builds in it, with random numbers of
their own (`NetherAdditions`). A bastion and a fortress of the mod may cut into each other, since neither knows of the other. `/locate` finds the added structures;
for a fortress it asks the mod's generator, and some (Biomes O' Plenty for 1.7.10) have no answer.

Two limits. Each chunk makes its own part of an added feature, from the land as it finds it. So a feature that crosses a chunk border can have two halves that do not
match. And in a world brought over from the original game, the Nether chunks that exist count as the game's own land for mobs, even where the mod made them there:
the layer marks only the land it has generated itself.

In a world that already has a Nether, the chunks that exist keep their blocks, biomes, mobs and fortresses (what the provider decides for the whole dimension, such
as fog, is the mod's there too; `/locate` no longer finds the game's fortresses in them) and new ones come from the mod's generator, so there is a hard border
between the two (no blending: the old generators know none), also inside a half explored area. The same border appears where the game's generator goes on after the
mod was removed or `dimensions.replacedNether` was set to `false`. That setting keeps the game's Nether, with its biomes, and its provider. Without such a mod
nothing changes. Not seen in a game client yet.

## A replaced End

A mod that takes the End over (it unregisters provider type 1 and registers its own `WorldProvider` with its own chunk
generator) generates the End. The generated data pack replaces `minecraft:the_end` with the generator
`legacyconnector:legacy_end`, removes the vanilla obsidian spikes with a biome modifier and gives the dimension a copy of
the End's type, so the vanilla dragon fight (and its dragon) does not run beside the mod's boss. Within 64 chunks of the
origin, vanilla's main-island radius, terrain and population are the mod's; outside it the game's outer islands and end
cities generate as usual and the mod's provider adds its terrain into the air and populates on top. A mod dragon (a
multi-part boss) opens an end gateway when it dies. Not available: dragon breath bottles (they need the vanilla dragon)
and respawning the vanilla dragon with crystals. Chunks that already exist keep their old terrain, so a new world (or a
deleted `DIM1`) is needed to see the mod's End. Config `dimensions.replacedEnd`.

The 1.7.10 End provider every such mod extends (`ChunkProviderEnd`) runs Forge's surface pass after its terrain: the overridable
`replaceBiomeBlocks(x, z, blocks, biomes, meta)`, which posts `ChunkProviderEvent.ReplaceBiomeBlocks`, and its `populate` posts
`PopulateChunkEvent.Pre`/`Post`. Mods record their map-gen structures in that override: Hardcore Ender Expansion's biome islands
(Burning Mountains, Enchanted Island, Infested Forest, from 1600 blocks out) and towers start there and are built by its
`populate`; before the layer ran the pass they never placed. Check: `tools/dev/server-scripts/scenarios/end-islands.js` asks the
mod's provider where its structures start and counts the blocks around them.

## Beta 1.7.3 ShockAhPI dimensions

Beta uses the original `DimensionBase` registrations through a separate native adapter. A custom registration becomes
an owner-scoped realm key, `b173_<owner>:dimension_<number>`, with its own dimension type and biome resources. The
registration number selects the native level; the original provider's `id` is preserved even when its initialization
assigns a different value. Vanilla Overworld and Nether registrations retain their existing levels. This does not
change the `legacyconnector:dim/<id>` (or named) mapping used by the later-version adapters above.

`ChunkGeneratorB173` binds the original provider to the live world and creates its original `ChunkSource` once.
Terrain comes from `getChunk`: the Beta chunk retains its 32,768-byte array while the provider fills it, with unsigned
block IDs, metadata, local heightmaps and y=0..127. Shared Beta noise, climate, cave and lake APIs run the original
algorithms. `BiomeSourceB173` queries the provider's original biome source and resolves custom biome identities to
registered native holders. Before live levels exist, it uses the supplied registered biome holders.

During native biome decoration, `decorate` runs against the generation region with scoped legacy world/player context.
The owning mod, chunk source and biome manager serialize their mutable state. Native biome modifiers can add features
after original population; the adapter adds no modern terrain, surface or carver pass, no features the game itself has in
that biome and none of its structures. Missing neighbour terrain comes
from bounded snapshots generated by an independent original source, preserving the active populator's random stream
and biome scratch arrays. Pending deferred writes override these snapshots. Distant writes and tile stand-ins use the
shared deferred-write bridge; neither fallback reads nor height queries request full native chunks. Spawn collision
checks remain strict about available native terrain.

Completed Beta population writes and final tile NBT are persisted in per-level SavedData until normal native chunk
loading accepts them. Replay retains write order, hydrates pending overlays before generation, and acknowledges an
attachment only after it succeeds. Unfinished population snapshots are excluded from saves.

Shared SAPI block interception uses the first matching original handler before a write. Batched writes defer neighbour
and shape notifications while retaining client synchronization. Registered portals use native server travel plus original
distance scaling and teleporters, including keep-previous-angle placement. Client distortion and configured portal sounds
use the same portal lifecycle; player placement refreshes preserve existing inventory state.

**Native verification:** unchanged Aether 1.02 activates its portal through real water-bucket input and completes
walking round trips on dedicated servers and integrated single-player, retaining original landing placement and all eight
equipped accessories. Integrated save/reopen preserves the realm and equipment. Dedicated full-process restarts preserve
custom biome identities and complete block/metadata digests of two island chunks. A separate restart preserves 26,476
pending writes and two unloaded dungeon-chest inventories; normal native chunk loading materializes both exact loot
snapshots. Original game hooks also return a falling player to the Overworld.

Native gameplay checks additionally cover original tool mining/drop/wear behavior, freezer/enchanter processing, a full
6,000-tick incubator hatch and Moa feeding, passive interactions/relog, native weapon-triggered lightning/flash, and
two-client poison application, victim-only timed damage/recovery and isolation during attacker realm travel. Life Shard
use establishes native health/capacity 22 while preserving foreign health attributes; server and owner client agree after
native death/Respawn and full-process rejoin. Two real clients also pass owner and remote presentation/inventory checks.
Neptune equipment changes actual submerged movement. See [verified Beta gameplay](Legacy-b1.7.3.md#verified-native-gameplay-and-current-limits) for scope.

Incubator post-hatch empty inventory/progress0 survives a full-process restart in live and stored chunk NBT, with the
same hatched Moa UUID and no duplicate after another 6,000 ticks. Both parachutes pass native safe-fall checks. Real
MiniCloud air-click input creates two original projectiles with native ticking and client tracking/rendering; combat and
full-lifetime acceptance remain separate.

The custom biome's eight passive and three hostile entries participate in the Beta scheduler. Fresh-world native natural
spawn finalization/joins and subsequent original ticking are verified for Zephyr, Aerwhale, Cockatrice and Aechor Plant;
native caps remain enforced, and ordinary Overworld spawn ownership is unchanged. This is bounded admission/ticking
proof, not complete AI coverage for all eleven entries.

A naturally generated Bronze Slider survives a full-process restart in the deferred entity queue with identical complete
NBT, UUID, original/native type, dungeon home and name, while its target has never reached native FULL. Native chunk
loading then materializes exactly one matching boss and acknowledges the entry. The same 500-HP boss passes real native
pickaxe combat in Survival, original charging/player damage and critical visuals, death, doorway/block unlocking,
trapdoors and actual drop pickup. Native armor and declared Resistance protect the test actor; original boss state is
not changed by the fixture. The actual key unlocks the generated chest, its original screen renders, and real mouse
transactions collect all three generated items. A full client/server restart preserves the empty unlocked chest,
doorway, defeated-boss outcome and exact collected native stacks. Silver/Gold encounters and other remaining gameplay
checks are separate; these results do not establish complete Aether gameplay or universal ShockAhPI compatibility.

### NeoForge integration boundaries

Beta custom spawning uses `ModifyCustomSpawnersEvent` and the native `CustomSpawner` lane, with the Beta entry first and
existing spawners retained. Narrow mixins still capture native eligible chunks/accounting, intercept all block writes
before storage for SAPI, and supply provider celestial time: placement events cover fewer write paths, while level
extensions and sleep-time events do not expose a celestial-fraction override. Native chunk generators, biome resources,
level events and deferred-write SavedData handle the other dimension lifecycle work. The
[Beta API/mixin matrix](Legacy-b1.7.3.md#native-apis-and-narrow-mixin-gaps) records the precise remaining gaps, including
container rendering and inventory input; an available event is preferred whenever it preserves the complete operation.

## Extra relief for flat 1.12.2 dimensions

`worldgen.dimensionRelief` (`core/terrain/DimensionRelief`, hooked into `LegacyChunkGenerator1122`'s copy of the mod's primer): a 1.12.2
mod dimension that keeps its own terrain can get a few blocks of smooth rise and fall on top of it. Each column of the generated
terrain moves up or down by a two-octave simplex noise (hills about 100 blocks across plus small bumps, up to the dimension's amplitude);
only the 16 blocks under the surface move, deeper layers and bedrock stay. It runs before the mod's `populate`, so its trees, plants and
structures stand on the new ground. The dimension's water line is learnt from its first chunk with one (the most common fluid surface),
and lowered ground under it fills with that fluid, so shores become ponds instead of holes beside walls of water; raised lake beds
become islands. Off by default; `default` uses the built-in table, `src/main/resources/legacyconnector/dimension-relief.tsv` (a near-flat swamp dimension gets 4
blocks); a pack replaces it with `<dimension id>=<blocks>` entries ([Configuration](Configuration.md)). Only new chunks change.

## Parallel terrain for 1.12.2 dimensions (C2ME)

`LegacyChunkGenerator1122` can build a 1.12.2 mod dimension's terrain on several instances of the mod's chunk generator at once
(`legacyconnector.worldgen.lanes1122`: 0 = half the cores, at most 8; 1 = off), so C2ME's or the game's generation threads are not
queued behind one instance. Each instance comes from the dimension's world provider (`createChunkGenerator`), like the first one.
Mods keep per-chunk state on shared objects too (the Betweenlands' biome generators hold their noise and the chunk's biome grid on the
biome singletons), so a dimension earns it: `TerrainLaneCheck` builds 64 test chunks on one instance, then twice on several at once,
and several are used only when every chunk's blocks come out the same (the log says which: "terrain is built by up to N generator
instances at once" or "... by one generator instance: <why>"). The check keeps no chunk waiting: until it is done the first instance
builds everything, and it works on its own thread in moments when no chunk of the dimension is wanted (none for 250 ms), in slices of one
or two chunks per instance, each alone under the lock. After 60 s of work it gives up and the dimension stays on one instance for the session.
The answer is kept in `.legacyconnector/terrain-lanes/` (one file per world and dimension) and holds as long as nothing it may depend on
changes (`TerrainLaneKey`): every mod file as loaded and the jars in `mods`, the layer, Java, the layer's switches, the config files
(without those of mods made for 1.21.1), the world, its seed and options, the generator's class. Any other key, or a damaged file, is no
answer. A kept "yes" is used at once but checked again in the background until three sessions agree; a "no" is kept as it is. Delete the
folder to check again. Population stays on the first instance and in order; it learns the structure starts of
chunks another instance built through `recreateStructures`, the hook 1.12 runs for chunks loaded from disk. Lanes run only beside each
other, never beside the first instance's terrain, population or structure replay. Thread safety in the shim: `GenLayer`'s chunk seed is
per thread, `MapGenStructureData` and `MapGenStructure.initializeStructureData` lock the shared per-world structure data. 1.12.2 mod
dimensions also skip the concentric-ring (stronghold) placement search, which scanned their biome sources at world load.

## Villages (1.7.10)

The overworld's villages are the modern game's. A mod dimension's chunk provider brings its own through `MapGenVillage` or a subclass: those are laid out
as in 1.7.10 (a well, roads, buildings along them, mods' village buildings included) with the modern village's buildings on the plots, one villager in each
house. Roads follow the terrain; a building stands at one height, read from the terrain the provider makes there. Villages a mod lays out from
`StructureVillagePieces.Start` with the world's chunk manager get the same wells and roads.
