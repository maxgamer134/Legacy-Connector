# Architecture

How the loader, the shim and the runtime fit together. Back to [Home](Home.md).

Legacy Connector translates a legacy mod jar at load time, links it against a hand-written shim of the old API (plus a synthesized API for whatever the shim lacks) and bridges its registrations to the modern registries.

```
mods/SomeMod-1.7.10.jar
        │  loader (FML locator service, runs before mod discovery)
        ▼
  1. Inspect      detect the legacy version (mcmod.info, @Mod, FML/Forge references; notch-name fingerprint: member references that resolve against one version's obfuscated names, used for 1.4.7 and for bare ModLoader mods of 1.5.2/1.6.4 that have neither FML metadata nor mcmod.info)
  2. Translate    relocate Minecraft/Forge/FML classes into the shim namespace, SRG -> MCP names,
                  Java 8 -> 21 fixes (removed JDK APIs, reflection on final fields, Guava, LWJGL 2 -> 3)
  3. Link         every legacy API reference is resolved against, in order:
                    a. the hand-written shim   - legacy API re-implemented on top of NeoForge (real behaviour)
                    b. the synthesized API     - generated for whatever the shim lacks (links, default behaviour)
  4. Resources    lang files, textures and models converted to 1.21 formats
        ▼
.legacyconnector/cache/SomeMod-<hash>.jar  +  legacyconnector-synth-1.7.10-<hash>.jar  ->  loaded by NeoForge
        │  runtime (normal NeoForge mod)
        ▼
  Bridges         legacy registrations -> modern registries (blocks, items with metadata, tile entities,
                  recipes -> data pack, ore dictionary -> tags, GUIs -> menus/screens, networking, world gen, ...)
```

## Mods distributed as a folder

A legacy mod can also be a folder in `mods/` (MCHeli: `mods/mcheli/` with `mcmod.info`, the class packages and `assets/`, plus content packs the user adds as zips). FML's own locator ignores folders. The loader packs such a folder into `.legacyconnector/dirmods/<name>.jar` (rebuilt only when a file's name, size or time changes; zips/jars at the folder's top level are left out) and translates that jar like any other. The legacy `ModContainer.getSource()` of the mod stays the real folder, so code that lists its content with `java.io.File` (and reads the content packs next to it) works; for jar mods it is the jar, unchanged.

Some mods load content packs with classes of their own (vehicle and gun models): they read the archives in a folder beside `mods/`, hand each to `URLClassLoader.addURL` by reflection and look the classes up by name. Today's class loader takes no files, and the classes are legacy code. `ContentPackClasses` (loader) recognises such a mod by that call and by a constant that names the folder, and translates the mod together with the packs' classes as one jar (`.legacyconnector/contentpacks/`). The mod's own classes win, then the first pack by name; damaged archives and classes that cannot be used are left out with a line in the report. The translation cache follows the merged jar, so a pack that is added, removed or gets other classes translates the mod again at the next start. The packs themselves are only read. At run time `GameClassPath` answers the `addURL` call and logs each file (translated, without classes, or not there at launch); **a pack put into the folder while the game runs works after a restart**. The packs' textures, sounds and language files are served by `LegacyModPacks` once the mod registers them (`FMLClientHandler.addModAsResource`). This applies to 1.2.5 to 1.12.2 mods.

A mod unpacked straight into `mods/` is another shape: its package folder, `textures/` and `mcmod.info` lie there side by side. The classes tell it (`resin/Main.class` declares `resin/Main`). Those folders, the usual resource folders beside them, `mcmod.info` and loose classes are packed together into `unpacked-<folder>.jar`; the log, the report and the start screen name them and ask for the mod's own archive instead. Nothing is moved or deleted.

## Generic first, per-mod code only as a last resort

The layer is not written for specific mods. Mods are made to work by implementing the **legacy API** they
were written against:

- **Hand-written shim** (`src/main/java/legacyconnector/v1_7_10/...`): `Block`, `Item`, `ItemStack`, `World`, `Entity`,
  `GameRegistry`, `Container`, `GuiContainer`, `TileEntitySpecialRenderer`, `SimpleNetworkWrapper`, ... as views
  over the modern objects.
- **Synthesized API** (`loader/.../synth/`): any legacy class or member the shim does not implement yet is generated
  at load time from the legacy class hierarchy (shipped as `loader/src/main/resources/legacyconnector/legacy/<ver>/hierarchy.txt`)
  and the descriptors the mods use. Generated classes keep their real supertypes (a synthesized `BlockColored` *is*
  a `Block`), constructors chain to the closest real one, methods return safe defaults, and calls on hand-written
  classes for missing methods are dispatched to the mod's own override when it has one. This is what lets an
  arbitrary mod *load* instead of crashing with `NoClassDefFoundError`; the first call to each stub is logged so the
  most-used gaps can be implemented properly.
  A synthesized Forge or FML class also declares every field Forge's own class had (`legacy/<ver>/forge-fields.txt`, generated by
  `tools/extract_forge_fields.py`), because mods read private ones by name through `ReflectionHelper`, which the linker cannot see.

Legacy content enters the game through the **native extension points** a 1.21.1 mod would use, and the layer only translates
the legacy API into them: biomes through the pack's biome placement, world generators as placed features in biome modifiers,
village buildings as extra pieces of the vanilla village structure (vanilla's layout untouched), structure chests through loot tables (and global loot modifiers),
spawns through biome modifiers, recipes and tags as a data pack, containers as capabilities. Post-generation decorators,
mixins that override a vanilla result, or filling things directly are avoided where a native hook exists: they ignore the pack's
other mods (legacy village pieces overlapped houses, legacy chests skipped the pack's loot, a biome override was bypassed by
TerraBlender).

Mod-specific code is the exception: it is used only when no generic fix works, only for popular mods, and it is kept small
and isolated (today: the DragonAPI crafting/smelting hooks in `CoremodHooks`).

### Mod ids, mod checks and failing handlers

- A legacy mod whose modern id a modern mod of the pack also uses (declares, or names as a dependency) loads under `<id>_legacy`
  (legacy Witchery is `witchery_legacy` next to mods that integrate with Witchery: Resurrected); its registry namespace stays
  `<id>`, so items, textures and saves are unchanged.
- Legacy `Loader.isModLoaded` only counts legacy mods and bridged libraries, never a modern mod of the same id: legacy
  integrations call the legacy API (ChromatiCraft registered its Forestry bee frame for the modern Forestry and failed).
- A legacy event handler that fails 1,000 times in a row without one success is unregistered with one log line (handlers of a
  mod that failed to load threw about 1,000 exceptions a second). `events.skip` switches handlers off by hand.
- A creative tab that gets the same stack twice skips the duplicate instead of failing the tab build (`CreativeTabDuplicateMixin`).
- Mixins of other mods are never applied to classes of translated legacy jars (`LegacyMixinPlugin`, a Mixin extension that empties the mixin set of a class whose jar carries the provenance resource). A legacy mod and its modern port share class names (Mekanism `RenderFlame` vs Iris's mixin for the 1.21 one), and the failed injection would take the legacy mod down. This mod's own configs (`legacyconnector*`) still apply, and so do those of a native mod that depends on both `legacyconnector` and the hosted mod (see [Addon API](Addon-API.md#mixins-into-hosted-mods)). A 1.12.2 jar's own mixins (`LegacyMixinConfigs`) apply to its own classes and to shim classes of vanilla types (Wolf Armor and Storage makes `EntityWolf` implement its `IArmoredWolf`) when every `@Shadow`/`@Accessor`/`@Invoker` member exists in the shim class; injectors that find nothing are skipped, and a mixin whose mixin superclass is dropped is dropped too. Before translation, the mixin's reads and writes of `@Shadow` fields become accesses of the vanilla class (so a view reads the modern entity's position, not a stale field copy). A vanilla mob is a modern entity with a view object, so for views whose class received injector callbacks `MixedViews1122` runs what 1.12 ran: the view's `onUpdate`/`onLivingUpdate` each tick, its `processInteract` before the modern click (a taken click cancels it), its `writeEntityToNBT` output kept in the entity's persistent data, and its data manager values synced to tracking clients. Layers mods add to vanilla renderers (`entityRenderMap.get(EntityWolf.class).addLayer(...)`, the map now answers the shim's vanilla renderer ports) are drawn on the modern mob renderer by `LegacyMobLayer1122`.

## Legacy loader behaviour that is reproduced

- FML `@Optional.Interface` / `@Optional.Method` stripping for absent mods, and removal of interfaces from APIs that
  exist nowhere (what some mods' own coremods did). Methods left behind whose signature names a class that exists nowhere
  (`overridePipeConnection(IPipeTile.PipeType, ...)` after BuildCraft's interface went) and that no code of the mod set calls are removed
  too (`OptionalStripper.stripAbsentSignatures`): nothing could call them, but they made every reflective look at the class
  (`getMethods`, `getDeclaredMethods`: other mods, capability scans, tooltips) throw `NoClassDefFoundError`.
- `World.setBlock` with the block and metadata already in place does nothing and returns false, as 1.7.10's chunk did. Passing it to
  the modern call under NeoForge's block snapshot capture (bone meal, item use) cost a linear snapshot removal per call, so a large
  generator rewriting its own blocks (a huge tree grown by bone meal) stalled the server for minutes.
- Writes straight into chunk storage (`ExtendedBlockStorage.func_150818_a`, `setExtBlockMetadata`) change the chunk section and do only the
  modern bookkeeping (heightmaps, the section's empty flag, one queued light check where light properties changed, a batched block change
  for clients), as 1.7.10 changed the array only (no neighbour updates, block-added callbacks, packets or relighting). Mods use it for bulk
  placement (MineFactory Reloaded's huge trees): two full block changes per block made that seconds of server time. Blocks with block
  entities, fluids or points of interest, writes off the server thread and generation keep the ordinary path (`RawStorageWrites`).
- 1.12.2's `Chunk.getBlockStorageArray()` was the chunk's own array. A loaded server chunk keeps one for as long as it is loaded, and a section a mod stores in it
  (also a copy made field by field, also from a thread of its own, as large explosions do) is written into the modern chunk on the server thread, without
  asking any block, and shows the chunk from then on (`ChunkSections1122`). Not on the client: a section stored in a client chunk's array has no effect.
- A world a mod kept from its generator answers from the live world once that chunk is finished: blocks (`KeptLand`), block entities, and the tile entities of note
  blocks and flower pots, which have no block entity today. What a mod sets on those two from a thread of its own is written by the server, in the order it was set.
  The live world gives a mod's own thread the same tile entities, the game's own chests and furnaces included, without loading or making any.
  Limits: a read straight after such a write still sees the old value, and the write is dropped when the chunk is no longer loaded or the server has stopped.
- **Generation is server work.** Legacy code run by world generation on a worker thread (C2ME's or the integrated server's pool) sees `FMLCommonHandler.getEffectiveSide()` as SERVER (`core/ServerWork`, a per-thread marker set by the feature, structure-piece and region entry points). 1.7.10 generated on the server thread; answering CLIENT there made mods send their effects to the server as client packets, so every player heard them (ChromatiCraft crystals dinging hundreds of times while a world was created).
- **`areAllPlayersAsleep`** is false for a world without players, as in 1.7.10: a mod that skips the night when it holds set the time every tick otherwise (`/time set` did nothing and the sun flickered).
- Integrations with mods that are not installed: methods that need an absent API are replaced by a lazy
  `NoClassDefFoundError`, so the rest of the class still loads (the JVM verifies whole classes at once).
- Jars downgraded with JVM Downgrader (built for a newer Java, run on Java 8 through stub classes such as
  `xyz.wagyourtail.jvmdg.j21.stub.java_base.J_U_List`, e.g. GTNH builds) without its runtime: `JvmDowngraderStubs` turns each stub call
  (and method reference) back into the Java 21 method it replaced (the stub's package letters and class name name the JDK class; an
  instance method's receiver is the stub's first argument), before absent classes are stubbed out.
- Names of the game's classes (1.7.2 to 1.12.2 mods, `GameClassNames` and the runtime's `LegacyClassNames`): `getName`, `getSimpleName`, `getCanonicalName` and `toString` of a class of the
  game answer the name the old version had, the constants a mod compares them with are the old names too, and a lookup by such a name finds the shim's class. Relocated names from
  older saves and configs are read as the old ones, also where the name is the key of a saved tag, a saved data file, a counter, a capability or a tile entity
  (`SavedNameKeys`; the next write replaces the old entry). Not covered: a name inside a longer saved text, two stacks that differ only in this (the game does not put them together), names put together by `"" + clazz` or `Object.toString`, files a mod reads itself, classes that work on byte code (they get the
  real names), and mods for 1.6.4 and older.
- Exactly one class of the game (mods up to 1.12.2, `GameClassCompares` and the runtime's `GameClasses`): the title screen a mod is handed is a subclass of the shim's `GuiMainMenu`.
  `gui.getClass() == GuiMainMenu.class` (also with `equals`, from a variable or parameter, against a class from a list, and the `getClass()` of two objects) and a map, set or list asked for
  `getClass()`, or told to remove it, answer for the class the stand-in stands for; the stand-in's own entry comes first. Every other `getClass()` is the object's own class. A view the old game's object was more special than
  (an armour slot, a modern screen 1.12.2 never had) implements `GameClasses.Subclass` and stands for no class. Not covered: `Table` and Trove lookups, classes put into a collection, Kotlin's `KClass`.
- Access transformers: the shim is public and non-final throughout, as mods compiled against AT-widened Minecraft.
- What a 1.12.2 or older jar carries beside its own classes: a jar under `lib/`, `libs/` or `libraries/` is unpacked into the mod and stays a file. Of a
  multi-release jar (`Multi-Release: true` in its manifest) the copy under `META-INF/versions/N/` with the highest N up to the running Java is the class, as Java itself picks it; without the
  line those copies are files only. Of a bundled library the game ships too (Guava, Gson, Netty, commons, ...) the game's copy is used, and only classes that copy lacks and the mod
  names are kept (all of them from a jar that adds classes to the library without having it: another jar may name them), in a package of the jar's own (`legacyconnector_extra/<mod>/`), because two modules cannot share a package. Classes of a mod in `net.minecraft` or Forge packages move there
  too, and every jar of the set that names one finds it.
- FML's Scala language adapter (`object` mods) and the libraries 1.7.10 shipped: Scala 2.11, Trove, vecmath.
- The release contains no jar inside the jar. The runtime mod, the legacy libraries and the coremod API jars are stored as plain entries with an
  index (`gradle/embed-jar.gradle`), and the loader (`EmbeddedJar`) assembles each jar in `.legacyconnector/cache` when it needs it. `bundleJar` fails
  if a nested archive slips in. TerraBlender is optional and not bundled.
- Bundled libraries (Scala 2.11 + akka, Scala 2.10, typesafe config, Trove, vecmath, javax.activation, lzma, argo, commons-codec where the game lacks it, netty-codec-http: the HTTP codec of the netty-all that 1.12.2-1.16.5 shipped) are not jar-in-jar entries
  (those always enter the game module layer and clash with modern mods bundling the same packages, e.g. ScalableCatsForce's Scala 2.13:
  `ResolutionException: Modules X and Y export package scala.annotation`). `BundledLibraries` hands a library group to FML only when a legacy
  jar references it and no other jar of the mods folder (or jar nested in one) has a package of it; another Trove/config/activation then serves
  the legacy mods, while a foreign Scala (not 2.11) makes the Scala-using legacy mods skipped with a message in the report. `-PembeddedLibs`
  (dev) tests this path with the libraries read from `build/legacy-libs`.
- APIs shaded by legacy jars that a modern mod of the pack also ships (DragonAPI carries the 1.7.10 AE2 API, `appeng.api.*`, next to modern AE2)
  are relocated in every legacy jar to `legacyconnector_relocated/<version>/...` (`CrossVersionPackages.modern`), so the two never export the same
  package. Classes only the modern mod has keep their name. The package of a legacy `@Mod` class moves too when a modern mod defines it (CodeChickenLib 1.12.2 and
  1.21.1 both have `codechicken.lib.CodeChickenLib`), and the generated entrypoint names the moved class. A legacy mod whose FML id a modern mod also uses loads as
  `<id>_legacy` (the id check reads the modern jar's `neoforge.mods.toml`, tab or space indented), so a 1.12.2 CodeChickenLib in `mods/1.12.2/` runs next to the
  1.21.1 one.
- Coremods: their plugins are constructed and set up as FML did (construct all, then `getASMTransformerClass` /
  `injectData` / setup hook by sorting index; mod containers count as loaded mods). A coremod jar without `@Mod` whose plugin names, as a constant,
  a `DummyModContainer` subclass that stores a constant into `ModMetadata.modId` (Player API's `PlayerAPIContainer`) is listed as that mod, as FML
  1.7.10 listed it (`CoreModContainers`): the translated jar gets a `neoforge.mods.toml` entry whose entrypoint does nothing (the plugin still builds
  and registers its container itself, `registerBus` included), so it is a mod file and NeoForge registers the mixins generated for what its
  transformers add to Minecraft's classes; other mods' `required-after` on the id is met. Its version is the constant stored into `ModMetadata.version`, or, when the container stores a static String field there, that field's `ConstantValue` or the one constant its static initializer stores (Player API: 1.4); otherwise `0.0.0-legacy`. A legacy `@Mod` or a modern mod of the pack with the
  same id wins (logged: "the coremod container ... is not listed as a mod"); any other coremod jar stays a game library. Their class transformers run over
  the legacy mod classes before translation, in a stand-in LaunchWrapper class loader with the legacy FML API, so
  coremods that patch *mod* classes work: CoFH `@Strippable`, AE2 `@Integration`, OpenMods, Steve's Addons, patcher
  mods fixing other mods' API mismatches.
  Two registrations came later than the plugin set-up and are made up for before the first class is transformed. A mod that hands its transformer
  constants while it is constructed (Alfheim: three Botania helmets become Thaumcraft's `IVisDiscountGear`): `CoremodConstructionCalls` reads the handlers of
  `FMLConstructionEvent`, answers `Loader.isModLoaded` with the mods of the set, and calls what would be called; it stops at anything it cannot know. And
  a hook library (HookLib and its copies) registers its second transformer, the one for SRG names and mod classes, from a hook into FML's
  `Loader.injectData`, which never runs here: such a method is read like a static initialiser and its transformer runs after the deobfuscation.
  Such a library reads its hook classes as files and, on a dedicated server, leaves out the hooks marked `@SideOnly(CLIENT)`. A hook that adds subtypes to
  `getSubBlocks`/`getSubItems` is marked so, but the layer makes an item of every listed subtype on both sides: a server's coremods are shown these hooks
  without the mark, and the translated class keeps them (`ListingHooks`). Without it a server had fewer items than its clients.
- Coremod hooks in Minecraft's own classes (the summary of what works and what cannot, how to read the log line and how to add a place is [Coremods](Coremods.md); 1.7.10; 1.6.4, 1.5.2, 1.4.7 and 1.12.2 are scanned the same way into their own list; the 1.12.2 list is replayed by `CoremodSites1122`, which declares places with 1.12.2 types on the same lists and binding (so far: entity base tick, all players waking, the `Item.ToolMaterial` getters, `World.isRainingAt` and `canSnowAt`, the item entity tick, `BlockFalling.canFallThrough`, the potion effect particles of `EntityLivingBase.updatePotionEffects`, the name tag check of `RenderLivingBase`, the slot ranges of the shift-click of the crafting table and the trading screen (a place keyed to one occurrence of a repeated instruction: `=` keys; `Site.plain()` keeps `(II)I` hooks from being taken for value joiners), `Entity.move` (a hook before it and one after the block collisions, with the movement that happened and the one asked for), `FoodStats` (tick, `needFood`, the 20 and 40 limits, exhaustion added: mixins on the modern `FoodData`), the exhaustion of jumping, attacking, damage, breaking a block and the hunger effect (`Site.named`: a hook parameter of the mod's own enum type gets the constant the place names, e.g. `SPRINTING_JUMP`), what a shulker box takes, the furnace input slot, the chorus fruit teleport; plugins are constructed at the first mod construct, before any vanilla `Items` exist, as FML did before Bootstrap); the 1.6.4, 1.5.2 and 1.4.7 lists are replayed by the same `CoremodSites` places: the loader writes them in 1.7.10 class names (`PreSeventeenKeys`, through the forward renames), so far one place is hit, the in-bed check of OpenBlocks; `tools/dev/agent-tasks/coremod-sites-pre17.md` lists the hooks found): those classes do not exist at run time, so on a cache-miss translation the loader shows the
  transformers the original 1.7.10 client classes (`VanillaJar` finds the jar in a launcher folder, `coremods.vanillaJar`, or downloads it from Mojang
  unless `coremods.downloadVanilla=false`; only the exact official file is accepted and it is never shipped), first obfuscated and then in SRG names; a transformer whose plugin has a sorting index above 1000 ran after FML's deobfuscation and is shown the SRG form only
  (`CoremodHookScan`). `CoremodHookDiscovery` diffs each method and records every added static call with a site key
  (`<class>.<method><desc>#head-cancel | tail | const:<v> | replace:<call> | after:<insn> | cancel-after:<insn>`) in
  `.legacyconnector/cache/coremod-hooks-1.7.10.txt`. At run time `CoremodSites` maps site keys to modern places (mixins and shim methods that are no-ops
  unless a hook is listed there), finds the hook method in the translated mod, binds its parameters by type to the values the place offers and applies
  it as cancel / notify / modify / replace; a mod's own `(ZZ)Z`, `(FF)F`... helper at the site combines a hook's result with the value. It is keyed by
  Minecraft method, never by mod. Interfaces, fields and methods a transformer adds to a game class (Factorization's `IExtraChunkData` on `Chunk`) are
  recorded the same way in `coremod-structure-<mc>.txt`. An added interface that is a class of a mod jar is applied with its accessor methods as a mixin on the
  legacy API class (`CoremodAdditionMixins` generates it into that jar before translation; the added fields live in `CoremodState`, per game object, because
  a chunk view is made per lookup); static members, constructors and methods without such an interface are not applied
  (`tools/dev/agent-tasks/coremod-structural-additions.md`). One start-up log line gives hooks found, replayed and without a place (`-Dlegacyconnector.coremodHooks.report=full`
  lists them). Limits: Forge's binary patches are not applied before the transformers, so a transformer looking for a Forge-added instruction finds
  nothing; whole-class replacements are not handled.
- 1.12.2 coremods: the `FMLCorePlugin` plugins of 1.12.2 jars run in the same isolated loader as the 1.7.10 ones, over their own API flavour (`loader/src/coremodApi1122`:
  `net.minecraftforge.fml.relauncher.*`, `FMLLog`, AT/deobfuscation stand-ins and `CoreModManager`, packed as `legacy/1.12.2/coremod-api.jar` next to the shared
  LaunchWrapper classes; the shim is served with the `legacyconnector/v1_12_2/` prefix undone). Their class transformers run over the 1.12.2 mod classes before
  translation and are shown the original 1.12.2 client classes (`legacy/1.12.2/notch.txt`, from `tools/extract_legacy_signatures.py 1.12.2`). A plugin's own
  SpongePowered Mixin copy (MixinBooter, mixin-only coremods) is isolated in that loader (`LaunchClassLoader.mcc$isolate`) so it never drives the game's Mixin;
  such plugins fail to bootstrap there and are skipped with one log line.
- Mixin configs of legacy jars (`MixinConfigs` in the manifest; 1.12.2 MixinBooter mods and 1.7.10 UniMixins / GTNH Mixin mods such as Solaris) run on
  NeoForge's Mixin (`LegacyMixinConfigs`): a mixin is applied when its target is a class of the translated mod set (1.12.2: also a shim class whose members
  it uses; 1.7.10: a mod class, of the mixins on shim classes the changes that hold whatever code the method has, see [Coremods](Coremods.md), and mixins that do nothing but overwrite the
  world's rules for snow, ice and rain (`LegacyMixinConfigs.WORLD_RULES`), which the modern weather then asks through `WorldRules1710`). A mixin on a shim class that is not applied as a whole
  still adds its interfaces (`MixinInterfaceParts`: the interface methods and what they use, without the other overwrites and injectors), because the mod casts
  the game's objects to them. The config is renamed to `legacyconnector.legacy.*`, made
  optional, and loses its refmap, `minVersion` and plugin. A plugin's `getMixins()` is not run; every `@Mixin` class of the config's package that the json does
  not list is a candidate instead, and the target check keeps those whose target mod is installed (what such plugins decide).
  Configs a mod switches with annotated config fields (a booter library's `@MixinConfig` class, `@MixinConfig.MixinToggle` and
  `@MixinConfig.CompatHandling` fields; `MixinToggleConfigs`) are decided the way that library decides them: the field's `B:` line in
  `config/<name>.cfg`, else its default, and off when a compat-handled mod is present or absent against the field's wish. A config switched
  off is left out of the translated jar; the `B:` lines are part of the translation cache key, so changing a switch translates the jar again.
  Before this, every such config whose targets existed was applied, including patches the player never turned on.
  A jar that only declares mixin configs (Mixin's `TweakClass`, no `@Mod`, no coremod: 1.7.10 mods split this way to load their mixins after their
  coremod) is skipped, and its configs are given to the jar that holds the config's mixin package (`MixinOnlyJars`).
- Client calls from common code (`ClientOnlyMethodGuard`): 1.7.10 mods called client helpers from code that runs on both sides (a projectile's trail
  through `Minecraft.getMinecraft().theWorld`), which worked in single player and crashed a dedicated server. On a dedicated server a `void` method
  that reaches client classes on every path returns at once, and one that asks for `Minecraft.getMinecraft()` / `FMLClientHandler.instance()` on
  some paths returns at that call (what it did before still happens). The client runs both unchanged.
- LaunchWrapper's `Launch.blackboard` / `Launch.classLoader`.
- Resource URLs: mod jars are served from NeoForge's `union:` file system; mods that list their own jar's files
  (checking for `jar:`/`file:` URLs) get the equivalent `jar:file:` URL.
- Mods linking against each other's classes (e.g. RotaryCraft extends DragonAPI) are linked as one modset; APIs
  shaded into several jars are merged, preferring the copy from the mod that owns the API.
