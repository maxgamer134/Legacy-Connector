# Fabric mods of Minecraft 1.20.1

Back to [Home](Home.md). Started 2026-12-22. **On by default** since 2026-12-26 (`versions.fabric1201=false` turns it off; a `false` that an earlier build wrote as its default is switched on once). About 30 mods have started in the automatic server and
client tests; nobody has played with them (see [Status](#status)).

Sinytra Connector loads Fabric mods of 1.21.1 on NeoForge 1.21.1. This lane turns a Fabric mod of 1.20.1 into one of 1.21.1 and hands it to Connector, which
then does what it always does: mixin adaptation, entrypoints, the Fabric Loader API, metadata. The player installs
[Sinytra Connector](https://modrinth.com/mod/connector) and [Forgified Fabric API](https://modrinth.com/mod/forgified-fabric-api) for 1.21.1; without them each
Fabric jar gets one line in the log and the report that says what to install, and nothing is loaded.

## Which jars

- A jar with `fabric.mod.json` whose `depends.minecraft` admits 1.20 or 1.20.1 **and not 1.21.1**. It is moved from `mods/` to `mods/fabric-1.20.1/`
  (`legacy.autoSortMods`): Connector reads every jar lying in `mods/` itself and would stop at the unsatisfied Minecraft version.
- A jar that admits 1.21.1 (`>=1.20`) is Connector's own business and stays where it is. Many 1.20.1 mods declare such an open range, although their code only
  runs on 1.20.1: put those into `mods/fabric-1.20.1/` by hand, the folder then says what they are. The report has a line for such a jar when its classes use
  intermediary names that are not in the list Connector's own jar carries for 1.21.1.
- A jar that also has a Forge or NeoForge part goes the way of that part.
- A `mods.toml` with `"connector:placeholder" = true` beside a `fabric.mod.json` is no such part: the author wrote it so Forge asks for Sinytra Connector. The jar is
  a Fabric mod everywhere in the layer, and may sit in `mods/1.20.1/` (it is moved to `mods/fabric-1.20.1/`; with the version switched off, a warning says what to set
  and install). When its `fabric.mod.json` names no Minecraft version, the `mods.toml` range says it, then the nested mod of the same id. A Forge mod that
  really depends on `connectormod` is satisfied by Connector's 1.21.1 build (id `connector`).
- Left out with a line in the report: Fabric API for 1.20.1 itself, a mod whose 1.21.1 build is installed, the older of two versions of one mod.

## The way of a jar

Code: loader package `fabric/`; `FabricLane` (game), `tools/TranslateFabric` (offline), both on `FabricTranslator`. The jars of the folder are one set.

1. **Names** (`FabricNames`): intermediary to Mojang 1.20.1 names in classes, descriptors, string constants (reflection, `MappingResolver` arguments) and access
   wideners. The refmap is written into the mixin annotations, also for `@Accessor`/`@Invoker` methods whose target is only implied by their name, and is not
   needed afterwards. The table joins FabricMC's intermediary (CC0) with Mojang's `client.txt` at build time (`FabricNameTable`, Gradle task
   `:loader:genFabricNames1201`) and is never committed. Every class and member of 1.20.1 is in it; ten ids stand for two members and are told apart by descriptor.
2. **Nested jars** (`jars`) are units of their own and go back to their place. A nested module of Fabric API itself is left out: the installed one is used. A
   nested library without a reference to Minecraft stays as it is. Left out with a report line: a nested jar whose name is no plain file name (`..`, a drive,
   a device name), one that is not there, and one more than three levels deep. A jar with all that is nested in it may unpack to 1 GiB, one entry to 256 MiB.
3. **Minecraft 1.20.1 to 1.21.1**: the existing [1.20.1 pipeline](Legacy-1.20.1-Estimate.md) (`Forge1201Transformer`), with the stage `F_1201` in front. Rules
   for Forge classes find nothing to act on in a Fabric jar.
4. **Fabric API 1.20.1 to 1.21.1**: the rows of `legacyconnector/forward/fabric-1.20.1/` (stage `F_1201`), same file formats as `forward/1.20.1/`, keyed by Mojang
   names; helpers in `org/kylebeep/legacyconnector/fabric/v1_20_1/` (a helper column without a `/` means that package). Methods Fabric API adds to Minecraft
   classes are read from the mixins of the installed Forgified Fabric API, so calls to them link.
5. **Common tags** (`FabricTags`, before step 3): `c:iron_ingots` is `c:ingots/iron` in 1.21.1. Tag files, references in data and the keys code makes
   (`TagKey.create`, runtime `FabricConventionTags`) get the new names from `legacyconnector/fabric/c-tag-names.tsv`; what has no row goes on through the
   names of the Forge lane (`DataConverter1201.mapTag`). `c:axes`, `hoes`, `pickaxes`, `shovels` and `swords` have no counterpart: a jar whose data uses one
   brings it along with vanilla's items.
6. **Mixins for Connector** (`ConnectorMixins`): see the traps below.
7. **Metadata**: `minecraft` becomes 1.21.1, dependencies on single Fabric API modules become one on `fabric-api` (some modules are gone), version ranges of other
   mods are opened. The access widener is now `META-INF/accesstransformer.cfg`, which Connector uses when a jar has one.
8. **Hand-over**: each translated jar goes to a folder of its own, `.legacyconnector/cache/fabric/<key>/mods/`, which is added to Connector's setting
   `connector.additionalModLocations`. Connector reads it after all mod locators have run, so in the same start.

The cache is per jar. The key holds the jar, the loader build, the installed game and the translation switches; `deps.txt` holds what the translation asked about
the other jars and the native mods, with the answers (`TranslationDeps`, as in the 1.20.1 Forge lane). `facts.txt` answers those questions for the other jars
without opening them. When an answer changed, all jars are read and only those concerned are translated.

The lane passes the ids of the translated mods to the runtime (`legacyconnector.fabric1201.mods`). They start the 1.20.1 runtime (`Forge1201Runtime.needed`: payload
types, data components, enchantments, item modifiers) also when no Forge mod is there, and count where a mod's data, shaders and recipes are read leniently
(`contentModIds`). They are not in `modIds()`: load guard, `@ObjectHolder`, config screens, quarantine and the addon API's list are for Forge mod containers.
Nested mods are not listed. The client scenarios `fabric1201-start` (with a Forge mod of 1.20.1 beside it) and `fabric1201-start-alone` are the first
start: Connector, Forgified Fabric API and Windchimes from Modrinth (Development, "Client scenarios on GitHub's runners").

## Why the jar stays in Mojang names

The first plan was to rename back to 1.21.1 intermediary, so that Connector gets an ordinary Fabric mod. Compared:

| | Back to intermediary | Mojang names (chosen) |
|---|---|---|
| NeoForge's own members, the layer's stand-ins and helpers | have no intermediary name and must be recognised and left alone | pass as they are |
| Member names | need the owner's hierarchy (`getName` is many members); a miss breaks a call | nothing to do |
| Connector's renaming | undoes ours | acts only on `net/minecraft/class_`, `method_`, `field_`, `comp_` names, so finds nothing |
| Connector's mixin adaptation | runs on Mojang names after its renaming | the same |
| Metadata generated by ourselves instead | not needed | not needed |

Traps handled in `ConnectorMixins`:

- Connector resolves annotation strings itself in a config that names no refmap, or with `remap = false`, and writes `null` for a field it does not know. Every
  config therefore names an empty refmap, and `remap = false` is taken off.
- Connector asks Mixin for an injection point class of the mod's own (`@At("my.mod.BeforeFoo")`) before any mod class can be loaded, which stops the whole
  launch. Such an injector is taken off its method, with a report line.
- An injector whose place is gone in 1.21.1 makes Connector stop the first start with a list (its mixin safeguard). It is taken off with a report line
  when the target method exists and neither Mojang's nor NeoForge's code of it holds the call, field access or construction the `@At` names. A place that is in
  Mojang's code only is left to Connector's adapter, but made optional (`require = 0`), so that a failed adaptation loses the feature and not the start. A `@ModifyVariable` at
  a `STORE` or `LOAD` is taken off when the method has no variable of that kind at all. Read from the game jars in `libraries/` (a development run: next section); where they are not found nothing is taken
  off. The feature behind such an injector is missing in the game: the lines are the worklist for real replacements.
- The adapter gives up on a few injectors whose place NeoForge's code does have (a grindstone handler of Origins' library; the cause was not found). Injectors like that are marked
  `require = 0` as well: Mixin still applies them, and Connector's list no longer stops the start. Not those that capture local variables, which can differ.
- The adapter expects a name and a local variable entry for every parameter of a handler and fails on jars whose build left them out. Missing ones are added.
- A redirect whose call moved into a NeoForge method with fewer values loses the trailing parameters it never reads.
- On three kinds of places that only Mojang's code has, the adapter does not give up but ends in an error, and the whole mod with it. Those injectors are taken off with a
  report line: a changed argument of a yes-or-no call (NeoForge asks such questions through a type check or another call), an injection that captures local variables when
  another method of the class has the place now, and the breathing part of `LivingEntity.baseTick`.
- More that end the adapter in an error, and are taken off the same way: a wrapped or redirected call that NeoForge replaced when the handler takes marked parameters
  (`@Local`, `@Share`), a place named by a constant alone that NeoForge's code no longer has, a `@ModifyVariable` for a variable number the method does not have, and the use
  animation in `LivingEntity.isBlocking`.
- A mixin config plugin runs before any game class may load. What the layer puts into a plugin's code calls `EarlyCalls1201`, which names no game class.
- Simple Voice Chat finds plugins by an entry point on Fabric and by an annotation on NeoForge; the lane adds the annotation (`FabricPluginMarks`). EMI, REI and JEI pages of
  translated Fabric mods are taken from Fabric Loader's entry points and added to what the viewer finds (`compat/fabric/RecipeViewerPlugins`); with Connector Extras' bridge for a
  viewer installed it is left to that. Not seen in a client.
- Reach Entity Attributes and Step Height Entity Attribute, which mods up to 1.20.4 carry in their jars, add to distances 1.21.1 reads from its own attributes; their values are added
  there (`compat/fabric/AddedAttributes`). Not seen in a game.
- Two of the adapter's own changes name classes of the old Forge (`net.minecraftforge...`), and Mixin stops the game when a mixin names a class that is not there: the shield
  question in `Player.hurtCurrentlyUsedShield` and the table of keys in `KeyMapping.resetMapping`. Those injectors are taken off with a report line as well.
- An injector into a method that 1.21.1's class only inherits or no longer has is made optional, with a report line. Its feature is missing.
- On a dedicated server Mixin ends the start over a client class anywhere in a mixin's code. In mixins for classes a server has, injectors that use one are taken off there (report
  line); other methods fail only when they are called.

Traps in plain code, handled in `ConnectorCode`, `compat/FabricAsmEnums` and the runtime:

- Connector puts "null" where a text constant looks like a Fabric field name it does not know, also for a part of a name (`"field_"`) or a channel called `comp_sync`. Such constants
  are written so that it does not recognise them.
- Forgified Fabric API's `RegistryIdRemapCallback.event` throws "Not implemented on NeoForge". The call goes to `FabricRegistryEvents`, which fires on NeoForge's `IdMappingEvent`.
- Fabric-ASM, a library mods nest, adds enum constants with the constructor of 1.20.1. Where 1.21.1 changed it (`Pose` has a network id now), `EnumExtensions` adds the old
  constructor, which calls the new one: a new number is the ordinal, a new text the lower-case name. Without a constructor that fits, the constants are left out.
  The library itself (`mm`, `mm_shedaniel`) is hosted as it is: it works on Fabric Loader's and Mixin's insides, not on the game. Its additions to an enum
  1.21.1 no longer has go to the layer's stand-in (`GoneEnums`: enchantment categories work; any other such enum is named in a warning and left out), and
  `ClassTinkerers.getEnum` of a stand-in is answered by the layer. Not seen in a game.
- `RegistryEntryRemovedCallback` (gone from Fabric API) is a stand-in that never fires: `LegacyEntryRemovedCallback`.
- A `fabric-gametest` generator of a mod that fails (porting_lib_gametest builds 1.20.1's `TestFunction`) is left out with a log line (`FabricGameTestGeneratorMixin`).
- The model providers of the old `ModelLoadingRegistry` (`legacyconnector/fabric/api-classes.tsv`) go through a `ModelLoadingPlugin`.

## Status

Checked offline (2026-12-23), with Connector 2.0.0-beta.17 and Forgified Fabric API 0.116.15:

- The translator runs on the 16 jars of the local Fabric corpus as one set without a failure. 31 symbols are left without a counterpart, most of them Fabric API
  (networking channels by id, `FabricItemSettings`, resource conditions in code, `ExtendedScreenHandlerType`): the rows of `forward/fabric-1.20.1/`.
- Connector's own transformer (its MIT command line runner, not part of this project) took the output of the 16 jars in two halves. It reports success for the
  one with MC Dungeons Weapons and Armors, Friends&Foes, Farmer's Delight, More Hitboxes, Shield Overhaul, Dark Waters and Fabric API. Before the third
  trap was handled it reported failure because of four injectors of MC Dungeons Weapons, all at calls 1.21.1 no longer makes.
- The other half (CrosshairBobbing, Custom Entity/Item Attributes, Eldritch End, Origins, ReBalance, Beautify, Continuity) does not pass; see the limits.
- In an earlier run over four mods Connector also changed three ordinary classes: one lost its server-only method (the run was for a client), in two only the
  constant pool was written anew.
- The 156 `c:` tags of Fabric API 0.85.0 for 1.20.1: all but the five tool tags and the block tag `c:shulker_boxes` get a name that Forgified Fabric API has.
- `FabricTranslatorTest`: a small mod made in the test, through every step; the version ranges; the hand-over to a stand-in Connector jar (setting, cache per jar);
  hostile names and sizes of nested jars; injections with and without a place; tags; the report lines.

In a running game (GitHub's runners, 2026-12-23): `fabric1201-start` and `fabric1201-start-alone` pass. Windchimes registers its content, its recipes and models load, its block
entities are drawn, with and without a Forge mod of 1.20.1 beside it.

**More mods**: 96 mods without an official NeoForge or Fabric 1.21.1 build, the most downloaded ones of [the ranking](Fabric-1.20.1-Estimate.md), in ten sets.

| Set | Server suite | Client scenario | Mods |
|---|---|---|---|
| a | `fabric1201-a` | `fabric1201-blocks-a` | the 10 most downloaded that need no other mod |
| b | `fabric1201-b` | `fabric1201-blocks-b` | the next 10 of that kind |
| c | `fabric1201-c` | `fabric1201-blocks-c` | 10 that need a library (the library's 1.21.1 build is installed) |
| d | `fabric1201-d` | `fabric1201-blocks-d` | 5 found risky while reading their code, apart so that they do not stop the others |
| e | `fabric1201-e` | `fabric1201-blocks-e` | the next 9 by downloads that need few libraries |
| f | `fabric1201-f` | `fabric1201-blocks-f` | 9 big ones or ones that need Trinkets, Cardinal Components, Patchouli, Pehkui, Necronomicon, Fzzy Config or Simple Voice Chat, and Fzzy Core for three of them; in a client without Minecraft Backrooms Found Footage (`spb-revamped`), which is alone in `fabric1201-blocks-veil` |
| g | `fabric1201-g` | `fabric1201-blocks-g` | the next 10 content mods by downloads; some need GeckoLib, Architectury, Patchouli, Pehkui or Fzzy Config. Not run in a game yet |
| h | `fabric1201-h` | `fabric1201-blocks-h` | 12 small and middle-sized ones: a shop, weapons, a health system, animals; some need GeckoLib, MavAPI or Satin. Not run in a game yet |
| i | `fabric1201-i` | `fabric1201-blocks-i` | 14 small ones: movement, stack sizes, explosions, wolves and dogs, blocks; some need Cloth Config, M.R.U or Clutter. Not run in a game yet |
| j | `fabric1201-j` | `fabric1201-blocks-j` | 7 with many mixins or a library of their own, apart from the others: Zenith Renewed, Zenith Attributes, Real Pain, Modern Key Binding, Gotta Go Fast. Not run in a game yet |

- Suites: a line `fabric-1.20.1 <jar>` goes to `mods/fabric-1.20.1/`, Connector, Forgified Fabric API and libraries are `lib` lines. `verify.sh` then builds with
  `-PvanillaClean` and turns the lane on. `mods_loaded_fabric` counts the mods the runtime names at the end of loading, `mods_failed_fabric` every other jar of the
  folder, with FML's reason where it gives one. A jar the lane leaves out because something it needs is not installed is counted as `mods_left_out_fabric` instead, with the
  lane's sentence, and does not fail the set.
- One mod that fails ends the start for all. `tools/dev/verify/fabric_drop.py` therefore takes the jars the failure names out of the test's folder and the harness starts again, up to
  eight starts in all, no new one after 35 minutes. A client result ends with "Fabric mods: N loaded, M failed, K left out" and names what each left out mod needs. Each such mod counts as failed with its reason. A client scenario that lost a mod fails, and its result says how the others did.
- First runs (2026-12-23, before that): no set started. Causes: two mixins that broke Connector's adapter (Spelunker, Pick Me Up; the traps above), Crop Growth Modifier needs Cloth
  Config without declaring it (now in set b), Nether's Delight needs Porting Lib, one mixin of set d has no place, and the newest Fabric Language Kotlin (next section).
- Second runs (2026-12-23), mods loaded on a server: a 0 of 10, b 10 of 10, c 8 of 10, d 4 of 5. In a client all four sets failed (c only for the mod it had to take out). Causes: a
  client method in a common mixin stopped set a on a server (Pick Up Me, next point); Dawn API calls Fabric API's own accessor mixins, which Forgified Fabric API names
  differently (`legacyconnector/fabric/api-accessors.tsv`); the library in AutoSlabs builds block states itself. Two mods fail the same way on Fabric, judged by their code, and
  left a set: lilac on a dedicated server (its common entry point uses client events) and Gun Scaling in a client without Soulslike Weaponry (every tooltip).
- Third runs (2026-12-23), servers: a 8 of 10, b 10 of 10, d 4 of 5. Clients: b, c and the first start pass; in a the 8 mods that load pass every step (283 blocks, 291 items). Causes
  of the three failures, cured or stated since, but not run again yet: Spelunker registers a potion through the old registry field, whose stand-in could not be written to; the
  library in AutoSlabs fills the table of neighbour states with keys 1.21.1 does not find; Polymorphic Tom's Simple Storage is built on parts of Polymorph and Tom's Simple Storage that
  their 1.21.1 builds no longer have, so it is left out with a line that says what it needs.
- Next runs (2026-12-23): set a passes on a server; d, e and f fail on both sides. Causes, cured since, but not run in a game again yet: AutoSlabs (the text constants and the id event
  above), Bits And Chisels in a client (model providers), Bewitchment (methods that are only inherited), Amethyst Imbuement (a class of the old Forge), SP's Backrooms (client code in a
  common mixin) and Umu Little Maid (`Pose`). Offline all 24 jars of the three sets pass Connector's own transformer.
- The block model step of the client scenarios does not count a state that the mod's own blockstate file leaves out (Wetlands' mire block above level 4).
- Latest runs (2026-12-23) of sets a, d, e and f, 33 different mods (Fzzy Core is in two sets). "Starts" means that the server reached "Done" and stopped by itself, or that the
  client had the mod loaded in a world:

  | Set | Server | Client |
  |---|---|---|
  | a | 9 start: Dawn API, Windchimes, AutoTag, Compressed Blocks, Runtime Resource Pack (ARRP), Prominence Original Soundtrack, Tree Hollows, Spelunker, Pick Up Me. Polymorphic Tom's Simple Storage is left out (above) | not in these runs |
  | d | all 5 start: AutoSlabs, Fzzy Core, Convenient Name Tags, Quick Shulker, Archeology Plus | all 5 start, every step passes (8 of 8 blocks placed and drawn) |
  | e | all 9 start: More Geodes, Crafting Pad, Diggus Maximus, Beacon Overhaul, Path Under Fence Gates, Grappling Hook Mod, Wetlands, Pocket Tools, Bits And Chisels | all 9 start, 77 block models are right; the script stopped at the item models, so items, tooltips, placing and entities are not checked |
  | f | none starts: 9 load, Bewitchment does not, then the server hangs before its first world | none starts: 8 load and the title screen comes, Bewitchment and SP-Backrooms Revamped do not load, and creating a world hangs |

  So 23 of the 33 start on a server and 14 in a client. Sets b and c were not run again.
- Set f since then: all 10 mods load and run on a server. In a client 7 run every step (72 blocks, 253 items, 34 entities); three were taken out:
  - Bewitchment, by mistake. It reads `Sheets` in its client entrypoint, before the registries are complete; NeoForge logs that as an error and goes on. The sign and pot materials
    registered later are added at client setup (`Sheets1201.flush`) and at the end of loading (Connector's `LateSheetsInit`); banner and shield materials are made when asked for. The
    test blamed the first trace in the log; it now takes the crash report, then the last trace (`tools/dev/verify/fabric_drop.py`).
  - SP-Backrooms Revamped: its copy of Veil loads the registries of its particles with the single steps of 1.20.1's `RegistryDataLoader`, which 1.21.1 changed (`RegistryLoaders1201`). The
    files are read from the registry's own folder too, as on Fabric; NeoForge's loader looks only below the namespace.
  - Little Maid: `RenderProvider` of GeckoLib's Fabric build is `GeoRenderProvider` in 4.9, with other method names and null for "none" (`GeckoClientRenderProviders`, `GeckoRenderProviders`, rows in `lib-*.tsv`).
- The next client run of set f (2026-12-23): all 10 mods load, but the first resource reload fails and the game stays on a loading screen. The nested Veil 1.0.0 of Minecraft Backrooms Found
  Footage puts shader objects of its own in place of the game's core shaders, made without a vertex format; 1.21.1 always asks for the format. Cured since, not run in a game yet:
  - A core shader without a vertex format has no attributes to bind, as in 1.20.1 (`ShaderInstanceNoFormat1201Mixin`).
  - A mixin that makes its own object where the game makes one, and fails, now gets the game's object (`RedirectedNew1201`). So one mod's shader no longer ends the reload of all.
  - The bounds of a mixin's slice follow a call whose parameters changed (`InjectionRepair.sliceBounds`). Before, Veil's start of a frame was applied nowhere and it reported "ImGui state
    de-synced" in every frame.
  - "Failed to add import: #include veil:material" is not an error of the layer: the file is in Veil's resource pack `veil:deferred`, which is off at the start. The mod turns it on by itself
    after the first loading, and the shaders compile in the next one.
- Set f in a client, the run after that (2026-12-23): all 9 mods load. 28 of 416 blocks could not be placed; the first is a Bewitchment coffin, a `BedBlock` that makes `minecraft:bed`,
  which 1.21.1 refuses for a block the type does not list. A mod's block is now valid for the type it makes, as the Forge versions had it (`BlockEntityNullStateMixin`). Minecraft
  Backrooms Found Footage stopped in its client entrypoint: it adds chunk layers from a class that extends `RenderType`, and NeoForge numbers the layers while `RenderType` is still
  initialising (`RenderTypeChunkLayers1201Mixin`). Neither cure has run in a game yet.
- What the hang of set f was: Trinkets adds a field to the data fixers' entity types, which makes every upgrade of an item from before the flattening throw. DataFixerUpper keeps the
  abandoned rewrite as pending, and the next upgrade waited for it for ever. The layer has a table for old item names now (`VanillaFlattening.upgradedItem`), its other calls into the
  fixers have a time limit (`FixerGuard`). Upgrading a world from before 1.13 with Trinkets installed still meets the defect in the game's own calls.
- A translated mixin that replaces a game method and names no priority gets 999 (`OverwritePriority1201`, the Forge versions translated in place too), so that hooks of other mods in the
  method still apply (Pehkui's in `GameRenderer.bobView`). If an installed mod replaces the same method, the installed mod's version is used.
- An item model without a particle texture is named by the client scenarios, not counted as wrong: Bits And Chisels' own model answers none in 1.20.1 as well. All scenarios of these
  sets go on after a failed step (`failures: all`).
- Likely to look wrong still: Minecraft Backrooms Found Footage in a client. Veil's deferred renderer hooks into places of 1.20.1's renderer that 1.21.1 does not have (7 injections of Veil and 5
  of the mod are left out, among them the chunk layers), so its lights, sky and camera effects are not expected to work. It has a scenario of its own, `fabric1201-blocks-veil`.
- Not in the sets although popular: Origins (has an official Fabric build for 1.21.1), Cosmetic Armor and other mods with a successor for 1.21.1, EnchantedShulkers (its nested copy of
  Polymer replaces network classes 1.21.1 does not have), and mods built on the 1.20.1 API of Spell Engine or Cobblemon.
- Members with `@Environment` of the other side are taken out in the translation (`FabricTranslator.withoutOtherSide`), as Fabric Loader does it before anything reads the class.
  A field that the rest of the class still sets or reads stays (without the annotation): a library in Bits And Chisels sets a client-only constant in a common static initializer, which
  Mixin merges into `ItemStack`; without the field the first server run of set e ended there for all nine mods (2026-12-23).
- The client scenarios share their steps, which name no mod: all loaded, block and item models and particle textures, tooltips, one of every block placed, block entities, one of
  every entity type. Each step lists the ids that are wrong. How things look only the two pictures show.

## A mod that ends the start

Connector stops the whole game when it cannot transform one jar, when a mixin has no place or when an entrypoint throws. When the game closes after such an error, the jars it names are
written to `.legacyconnector/fabric-failed.tsv` and the next start leaves them out, with the reason in the log and the report (`versions.fabric1201.leaveOutFailed`, default on; loader class
`FailedStarts`). It cannot be done in the same start: Connector transforms after the lane has handed the jars over. A jar is tried again when it or Legacy Connector changes, and after a
missing class or dependency also when the installed files change. A mod that has finished loading once in this game folder (`fabric-worked.txt`) is never left out, because a world may hold
its content; the log then says which jar to take out by hand. Checked by unit tests only.

A start can also end outside FML's errors: a mixin that cannot be applied to a class of the start ends a server with an uncaught exception and a client with a crash report. Those two
are read as well, but they blame a mod only when a mixin error names it, or when the root cause is an error of code that does not fit the game (a missing method, field or class) and was
thrown in the mod's own code or in a mixin handler of it. When such an error comes from the game's own class (its static initializer, a merged method), the lane looks through the mixins
of the jars it translated (`MixinParts`, nested jars too) for one of that class that has the missing name in it, and blames its jar; without a name, only when a single jar has a mixin of
that class. Any other crash blames nobody. The test harness reads the same note (`fabric_drop.py`) when the log names no mod.

To turn it off, set `versions.fabric1201.leaveOutFailed = false` in Legacy Connector's config file: every start then tries all jars. To try the left out ones once more, delete
`.legacyconnector/fabric-failed.tsv`.

## Libraries

- **Fabric Language Kotlin**: 1.13.x (1.13.14 is the one in the test sets). The 1.14 builds are made for a Fabric Loader newer than Connector's 0.19.3 and are not in intermediary names; Connector refuses them
  ("unsupported mapping official", without naming the jar). The lane says it first, in the log, the report and the game's list of loading problems: any Fabric jar that asks for a newer
  Fabric Loader than Connector's or is in other names is named with what to install instead. Such a jar has to be replaced by hand.
- **Porting Lib** of 1.20.1: a mod that nests it brings its own copy, which is translated with the mod. A mod that relies on another mod to bring it (Nether's Delight, from the old Fabric
  Farmer's Delight) is left out with a line that says so. It is found by the package its code uses (`legacyconnector/fabric/library-hints.tsv`), because such mods do not declare it. A row of
  the kind `entry` in that list is for a library that is often used optionally (Polymorph, Tom's Simple Storage): it counts only when an entry point class uses it and the jar never asks
  whether the mod is there. Porting Lib is not bridged to NeoForge's classes: its events, transfer and model API are too wide for that.

Limits known so far:

- A few injectors of that half still count as failing (Architectury's `MixinNaturalSpawner`, `MixinEffectInstance`, Apoli's `GrindstoneScreenHandlerOutputSlotMixin`,
  Additional Entity Attributes' `BackgroundRendererMixin`): the safeguard would stop the first start (`enableMixinSafeguard=false` in Connector's config turns it off).
- The set is translated on one thread.
- Libraries (Cloth Config, Architectury, GeckoLib, Trinkets...) need their Fabric or NeoForge 1.21.1 build; calls to API they changed are not adapted beyond the
  `lib-*` rows of the 1.20.1 stage.
- Architectury: the NeoForge 1.21.1 build is the one to install (a Fabric mod's `architectury` dependency is met by it). Sinytra Connector runs Fabric entrypoints
  before NeoForge has a mod list, so what a mod registers through Architectury at its start is kept and put on its event bus when the layer's own mod is made
  (`compat/architectury/EarlyArchitectury`, only with hosted Fabric mods installed; what it registers there goes into the game's registry at once, and
  `Platform.getMod` answers from the list of mods FML found). Connector Extras has no Architectury bridge for 1.21.1.
- Trinkets 3.10 names the slot of a trinket by id instead of UUID and takes attribute holders. A mod's own `getModifiers` with the UUID is called through a bridge (rows in
  `forward/1.20.1/lib-*.tsv`, runtime `AccessoryModifiers`, shared with Curios); `TrinketInventory.getModifiers()` still answers with ids as keys.

## Development runs

Connector compares every mixin with Minecraft as Mojang ships it (in Mojang's names, without NeoForge's patches). In an installation that is
`libraries/net/minecraft/client/<version>/client-<version>-srg.jar` (`server` on a dedicated server), which NeoForge's installer writes and FML itself loads: without it
NeoForge reports a corrupted installation. A development run has no such file, and Connector stops with "Could not determine clean minecraft artifact path" unless
the system property `connector.clean.path` names one. `-PvanillaClean` on any Gradle call that starts or writes a run makes it
(`build/moddev/artifacts/minecraft-1.21.1-clean.jar`, from NeoForm's own steps) and sets the property; the lane reads the same file. `client.py` adds the switch when a
scenario has a `mods: fabric-...` line, `quick-shots.sh` when the game folder has `mods/fabric-*/`. The jar is Mojang's: never commit or upload it.

What else differs from an installation: Connector also looks for Fabric mods on the class path (there are none on ours), the clean jar and the running game hold
the classes of both sides, and mods are told that they run in a development environment (`FabricLoader.isDevelopmentEnvironment`).

## Offline

`TranslateFabric <shim-index.txt> <output folder> [api=<forgified-fabric-api jar>] [game=<Mojang's 1.21.1 jar>;<NeoForge's>] <jar>...` (or `@list.txt`), Gradle:
`./gradlew translateFabric -PfabricJars=a.jar,b.jar -PfabricOut=<folder>`. Prints the notes per jar and each Minecraft, or with `api=` Fabric API, symbol without a
counterpart.

### Connector's transformer and Mixin, without the game

`python3 tools/dev/connector_check.py <translated jar or folder>...` runs Connector's own transformer with its adapter over the translator's output
(`TranslateFabric`, `gapFabric -Pgap.translated.dir`), applies the mixins of what came out to the game's classes and lets the JVM verify them. No game and
no code of the mods (their mixin plugins are taken out, so a mixin a plugin would switch off can show up). It needs a JDK 21, the jars of
`createMinecraftArtifacts` and the layer's classes (`--help` for the paths). Stages of a finding: `transform` (Connector stops on the jar), `read`, `apply-verify`
(a game class does not verify with the mixins in it) end a start or crash in play; `apply-optional` is a hook that does not apply; `verify-mixin` is a mixin
class looked at by itself, which only matters when it shows as `apply-verify` too.

### What the lane changes in mixins before Connector's adapter reads them

`ConnectorMixins.fit`, run after the translation. The adapter reads shapes, so each change has to leave one it can read:

| Change | Why the adapter takes it |
| --- | --- |
| `require = 0` on an injector | only a value of the annotation |
| an injector's annotation removed (no place in 1.21.1, or the adapter would break it) | the handler is a private method of the mixin, which no patch looks at |
| `at` retargeted to the call of NeoForge's static hook | the same annotation with another `target` |
| handler made static | frames, locals and annotations move with the parameters (`InjectionRepair.makeStatic`); the class is read back before it is kept |
| unread parameters of a handler cut off, frames with them | Mixin takes a handler with fewer arguments; frames follow (`FrameLocals`) |
| `MethodParameters` added where they are missing | the adapter wants them for handlers |
| anonymous game class as a target written with dots | same class for Mixin; `DynamicAnonClassIndexPatch` finds no class file and leaves it |
| client code taken out on a server | methods throw, their injectors go as above |

## Older versions

1.19.2 has its first tables ([Fabric 1.19.2](Fabric-1.19.2-Estimate.md), `versions.fabric1192`, on by default, one server start), 1.18.2 too
([Fabric 1.18.2](Fabric-1.18.2.md), `versions.fabric1182`, on by default, not tried in a game), and so has 1.16.5
([Fabric 1.16.5](Fabric-1.16.5.md), `versions.fabric1165`, on by default, a first set of six mods run on GitHub). A further version (1.17.1, 1.19.4) takes the same way:

- the name table: intermediary of that version joined with its `client.txt` (`FabricNameTable` takes any version; add the Gradle task), and the comparison with
  the names the Minecraft stage's rows expect (the 1.19.2 page says why);
- a stage of its own (`fabric-<version>`, in front of the Minecraft stage) for what Fabric API changed up to the next version. `ForwardStage.chainFrom` puts the Fabric stage
  of every later version into the chain, and the passes that ask "does the chain contain `B_1182`" then apply by themselves. Fabric jars need no
  MCP name step (`Forge1201Transformer.mcpNames` leaves them out);
- recognition, switch and folder: a constant of `FabricSource`.

Most of the work per version is the Fabric API rows: 1.19.2 has the registry and item group changes of 1.19.3 in front of it, 1.18.2 also the
text and command changes of 1.19, 1.16.5 the 1.17 rendering and the old networking and tag modules.
