# Diagnostic switches

Back to [Home](Home.md). The user-facing settings are in [Configuration](Configuration.md); this page lists the JVM system properties (`-Dname=value` in the launcher's JVM arguments, or `systemProperty` in a Gradle run) that switch on diagnostics, drive tests, or override a setting for one run. None of them is needed to play.

How they behave:

- Every switch is declared once, with its type, default, category and description: `org.kylebeep.legacyconnector.core.flags.Flags` for the runtime (switches that name a specific mod are in `compat/CompatFlags`), `org.kylebeep.legacyconnector.loader.LoaderFlags` for the loader. The loader runs before the runtime exists and cannot see its classes, so it has its own registry of the same shape; the properties the loader sets for the runtime are declared in both.
- **flag**: true only for the text `true` (`Boolean.getBoolean`). **toggle**: on unless the text is `false`. **int** and **long**: a number, the default when the text is not one. **string** and **path**: the text; "unset" as default means the feature is off until a value is given.
- Most switches are read when the class that uses them loads, so give them on the command line, not at run time. A few are read on every use (`mc125.clientCallbacks`, the script switches) and can be changed from a script or a test.
- At start the log has one line, `Legacy Connector switches set to a non-default value: name=value, ...` (and one for the loader's), so a log shows how a run was configured. The internal switches below are left out of it.
- The internal switches are how the loader hands information to the runtime; do not set them by hand.
- To add a switch: add one constant to the registry, read it through the constant (`Flags.MY_SWITCH.on()`), and run `SwitchRegistryTest` with `SWITCH_DOCS_UPDATE=1` to rewrite the table below. The test fails when a `legacyconnector.*` property is read or set anywhere else, or when this page is out of date.

<!-- switches:begin (generated from Flags, CompatFlags and LoaderFlags; run SwitchRegistryTest with SWITCH_DOCS_UPDATE=1 to rewrite) -->

250 switches. "Read by" says which half of the layer reads (or, for internal ones, sets) the property.

### Debug (42)

| Switch | Type | Default | Read by | What it does |
|---|---|---|---|---|
| `legacyconnector.audit` | toggle | `true` | loader | Toggle: the translation-time audit of each legacy jar against the shim's liveness index (report section and logs/legacyconnector-audit.json); false skips it. |
| `legacyconnector.bufferDiag` | flag | `false` | runtime | 1.20.1: diagnostics in the compat buffer builder. |
| `legacyconnector.constructionWaitMs` | int | `30000` | runtime | How many milliseconds a translated 1.16.5 to 1.19.2 Forge mod waits at most, at construction, for each required hosted dependency to finish its own (Forge constructed dependencies first; FML 4 runs them in parallel). |
| `legacyconnector.contentIds` | flag | `false` | runtime | The content summary also logs every legacy item and block by registry name (items with legacy id and metadata), the block self test the names it placed (also LEGACYCONNECTOR_CONTENT_IDS in the environment). |
| `legacyconnector.coremodGuards` | toggle | `true` | runtime | false switches off the guards around coremod hook calls (for timing). |
| `legacyconnector.coremodHooks.report` | string | `unset` | runtime | full: the coremod hook discovery prints every site instead of a summary. |
| `legacyconnector.crossFitEveryGap` | flag | `false` | loader | true: the cross-version fit lists every reference that keeps a mod from counting as loaded for another version's mods (load report notes), not only the first, and skips its cache. |
| `legacyconnector.debug.palladiumFlight` | flag | `false` | runtime | 1.20.1 Palladium compat: logs the flight key handling. |
| `legacyconnector.debug.palladiumRendererRegistry` | flag | `false` | runtime | 1.20.1 Palladium compat: logs the renderer registry calls. |
| `legacyconnector.debugAsm` | string | `unset` | runtime | 1.12.2: logs the annotations found on classes whose name contains this text. |
| `legacyconnector.debugAssets` | string | `unset` | runtime | 1.12.2: dumps the asset translation of the item or block with this path. |
| `legacyconnector.debugIcons` | string | `unset` | runtime | 1.7.10: logs icon lookups of block classes whose name contains this text. |
| `legacyconnector.debugItemBounds` | flag | `false` | runtime | Logs the inventory bounds of each block item handler once (also on with the LC_DEBUG environment variable). |
| `legacyconnector.debugItems` | string | `unset` | runtime | 1.12.2: any value logs the mod items registered at start. |
| `legacyconnector.dumpPacks` | string | `unset` | runtime | A folder, or true for .legacyconnector/pack-dump: every generated resource and data pack is written there when built (wins over debug.dumpPacks in legacyconnector.properties). |
| `legacyconnector.dumpQuads` | flag | `false` | runtime | Dumps the quads captured from legacy block renderers. |
| `legacyconnector.earlyChunkLoad` | toggle | `true` | runtime | false: the legacy ChunkEvent.Load of a chunk is posted only when the chunk is promoted to a full chunk (after its decoration) instead of before the decoration of it and its neighbours, as 1.12.2 and 1.7.10 did (for comparing). |
| `legacyconnector.entityDataDiag` | flag | `false` | runtime | 1.20.1: logs every synched entity data id a mod defines, with the caller. |
| `legacyconnector.failFast` | flag | `false` | runtime | A legacy mod that throws in a lifecycle phase aborts the load with its exception instead of being logged and skipped. |
| `legacyconnector.frameStallMs` | int | `1000` | runtime | Client: a frame that takes longer than this many milliseconds in a world is logged with the render and server thread stacks seen while it waited (0 = off). |
| `legacyconnector.genTiming` | flag | `false` | runtime | 1.12.2: logs the time each legacy generator takes per chunk (a line every 20 s while chunks generate). |
| `legacyconnector.keepDatagen` | flag | `false` | loader | 1.20.1: keeps the datagen code of a jar in place to measure its unresolved references. |
| `legacyconnector.legacyRecipeView` | toggle | `true` | runtime | false: legacy recipe JSON hooks (a mixin on RecipeManager.apply of a 1.20.1 or older mod) get the 1.21.1-shaped recipes instead of their own version's shape (for comparing runs). |
| `legacyconnector.mc125.unresolved` | path | `unset` | loader | 1.2.5: writes the unresolved names of the jar translation to this file. |
| `legacyconnector.memoryLog` | flag | `false` | runtime | Every 10 s heap and direct memory, every 30 s a per-level entity and chunk census in the log; client: every 10 s the batches drawn per frame and what made the legacy GL emulation draw them (DrawStats). |
| `legacyconnector.msptLog` | int | `0` | runtime | Logs mean, median, 99th percentile and maximum server tick time and the heap every N ticks (0 = off). |
| `legacyconnector.nestedLevel` | toggle | `true` | runtime | Client: false leaves the level views that 1.15.2 to 1.20.1 mods draw inside the frame empty (the far side of a portal, a mirror). |
| `legacyconnector.netTrace` | string | `unset` | runtime | Comma-separated 1.20.1 channel namespaces (or *): logs each send, receipt and handling of their messages with the thread. |
| `legacyconnector.particleDebug` | flag | `false` | runtime | Logs which legacy particle classes spawn near the camera. |
| `legacyconnector.placementDiag` | string | `unset` | runtime | Any value: the 1.12.2 placement self test adds the legacy checks to every failure line. |
| `legacyconnector.realLevelGuard` | flag | `false` | runtime | Guards against legacy code reaching the real ServerLevel from generation threads (also on with legacytest.autostop). |
| `legacyconnector.saveVerbose` | flag | `false` | runtime | true: failures of the steps that bring an older world's saved data to today's form are logged with their stack, which may name folders. |
| `legacyconnector.secondViewProbe` | flag | `false` | runtime | Whole second views (a mod's EntityRenderer.renderWorld) record what each frame drew and where its first block entity landed (SecondWorldView.lastFrameReport; reads the depth buffer back). |
| `legacyconnector.serverLagMs` | int | `3000` | runtime | A server further behind than this many milliseconds is logged with what its thread is busy with, at most once a minute; also logged: 100 ticks that ran in less than half their time when it caught up (0 = off). |
| `legacyconnector.serverLoadLog` | int | `0` | runtime | Every N ticks with a player: the mean and median time of a server tick, entities by type, block entities, loaded chunks, legacy event handlers and heap, each with its number in the first period (0 = off). |
| `legacyconnector.skyDiag` | flag | `false` | runtime | 1.7.10 client: logs which legacy sky, cloud and weather renderers a dimension uses and the camera they get. |
| `legacyconnector.softlink` | string | `degrade` | runtime | 1.20.1 soft link: strict makes the no-op and default stand-ins of missing 1.21.1 members throw (our tests); anything else degrades quietly and counts. |
| `legacyconnector.soundDebug` | flag | `false` | runtime | Logs every legacy sound handed to the sound engine. |
| `legacyconnector.structurePreviews` | flag | `false` | runtime | true: structures.previews is on whatever the config says (for the scenes that check these files). |
| `legacyconnector.traceHandlers` | string | `unset` | runtime | Part of a legacy event handler name: logs the first 60 runs of matching handlers. |
| `legacyconnector.traceMessages` | flag | `false` | runtime | Logs the first 400 legacy network messages as they arrive. |
| `legacyconnector.worldLastDepth` | toggle | `true` | runtime | Client: false draws RenderWorldLastEvent handlers of 1.7.10 to 1.14.4 mods against the depth with the translucent blocks in it, not the depth before that layer. |

### Test (82)

| Switch | Type | Default | Read by | What it does |
|---|---|---|---|---|
| `api.docs.update` | flag | `false` | runtime | Unit test rewrites the generated support matrix in docs/wiki/Addon-API.md (same as API_DOCS_UPDATE=1). |
| `legacyconnector.assetsClientProxies` | string | `unset` | runtime | Comma list of 1.12.2 client proxy classes the server self test runs first, so their blockstate mappers and model registrations exist. |
| `legacyconnector.assetsSelfTest` | string | `unset` | runtime | Any value: a dedicated server generates the client assets anyway (1.12.2, Beta 1.7.3) so the self test can check them. |
| `legacyconnector.autostopSprint` | flag | `false` | runtime | With autostop: once the self tests have unfrozen the world, the ticks left before the stop run at full speed (/tick sprint): the same ticks, less waiting. |
| `legacyconnector.autostopTicks` | int | `0` | runtime | Stops the server after this many ticks (0 = never). |
| `legacyconnector.b173.actualPlasticCraftEntities` | flag | `false` | runtime | Beta 1.7.3 actual-mod entity fixtures are present (unit test). |
| `legacyconnector.b173.vanillaJar` | path | `build/devtools/b1.7.3/client.jar` | runtime | Beta 1.7.3 vanilla client jar used by unit tests. |
| `legacyconnector.beta.combatArtifact` | path | `unset` | loader | Translated artifact a Beta provenance unit test inspects. |
| `legacyconnector.beta.combatShimIndex` | path | `unset` | loader | Compiled shim index a Beta provenance unit test needs. |
| `legacyconnector.betaEcologySelfTest` | flag | `false` | runtime | Beta 1.7.3 ecology self test (needs entitySelfTest). |
| `legacyconnector.betaSpawnSchedulingControlTest` | flag | `false` | runtime | Spawn scheduling self test also keeps spectator actors eligible (control run). |
| `legacyconnector.betaSpawnSchedulingSelfTest` | flag | `false` | runtime | Beta 1.7.3 spawn scheduling self test (needs entitySelfTest). |
| `legacyconnector.betaSpawnSchedulingTestTicks` | int | `300` | runtime | Duration in ticks of the spawn scheduling self test (at least 80). |
| `legacyconnector.boundsSelfTest` | flag | `false` | runtime | Beta 1.7.3 entity bounds self test (also part of the entity self test). |
| `legacyconnector.clientSelfTest` | string | `unset` | runtime | Any value: client smoke test on the title screen (missing textures and models per mod), then quits. |
| `legacyconnector.dimTestRadius` | int | `2` | runtime | Radius in chunks of the dimension self test scan. |
| `legacyconnector.dimensionTour` | flag | `false` | runtime | Visits every dimension as a sprinting player (a moving view-distance chunk ticket) and reports ticks the watchdog would have stopped the server for, then stops the server. |
| `legacyconnector.dimensionTourOnly` | string | `unset` | runtime | Comma list of dimension ids the dimension tour visits; unset visits all. |
| `legacyconnector.dimensionTourSeconds` | int | `75` | runtime | Seconds the dimension tour spends in each dimension. |
| `legacyconnector.drive` | flag | `false` | runtime | Test runs only: the automatic driver uses everything the hosted mods register, as a player does, and writes logs/legacyconnector-drive.txt. Never set in a game. |
| `legacyconnector.driveMod` | string | `unset` | runtime | Comma list of mod ids the automatic driver is limited to; unset drives every hosted mod. |
| `legacyconnector.driveTicks` | int | `0` | runtime | How long the automatic driver starts new subjects, in server ticks (the test server sprints through them); 0 is by what there is to drive, with 5 minutes at most; what is left is reported as not reached. |
| `legacyconnector.entitySelfTest` | flag | `false` | runtime | Runs the headless server self tests (blocks, items, entities, dimensions, world generation, placement) after the server starts, and enables the per-level census. |
| `legacyconnector.glslDir` | string | `unset` | runtime | Folder of name.vert/name.frag legacy GLSL pairs that GlslDriverTest translates, compiles and links with the real driver (hidden window); unset skips that test (gradle -PglslDir=...). |
| `legacyconnector.hotdogPersistenceSelfTest` | flag | `false` | runtime | Beta 1.7.3 roster persistence self test (also part of the entity self test). |
| `legacyconnector.joinSizeTest` | flag | `false` | runtime | Logs the size of the join payload (also part of the entity self test). |
| `legacyconnector.keepIdPrefixes` | flag | `false` | runtime | Keeps the item./tile. prefix in the modern ids of legacy blocks and items, as before 2026-12-20 (for testing that older worlds load). |
| `legacyconnector.libsDir` | path | `unset` | loader | Folder with the bundled-library layout used instead of the embedded resources. |
| `legacyconnector.mixinTargetLibs` | string | `unset` | runtime | Jar files (path-separator list) of library builds whose methods the layer's mixins inject into; InjectorTargetsKeepThisTest checks them (set by the test task: full JEI builds); unset checks the class path only. |
| `legacyconnector.naturalSpawnTickSelfTest` | flag | `false` | runtime | Beta 1.7.3 natural spawning tick self test. |
| `legacyconnector.naturalSpawnTickTestTicks` | int | `unset` | runtime | Duration in ticks of the natural spawning tick self test. |
| `legacyconnector.neiDump` | flag | `false` | runtime | Logs each NEI -&gt; JEI handler's recipe count (fluids, catalysts) and the legacy crafting stations after the block self test. |
| `legacyconnector.permissionSelfTest` | flag | `false` | runtime | At server start, checks that the NeoForge permission nodes of legacy commands answer what their legacy check answers, for an operator and a player. |
| `legacyconnector.plasticCraftBlocksSelfTest` | flag | `false` | runtime | Beta 1.7.3 actual-mod block self test. |
| `legacyconnector.plasticcraftItemsSelfTest` | flag | `false` | runtime | Beta 1.7.3 actual-mod item self test. |
| `legacyconnector.renderOracle` | string | empty | runtime | Render oracle (screenshot scenario renderoracle): comma list of scenario name fragments to run; empty = all. |
| `legacyconnector.renderOracleDir` | path | `<game dir>/render-oracle` | runtime | Where the render oracle writes report.txt and the reference/emulated/diff images of failing scenarios. |
| `legacyconnector.runtimeClasses` | path | `unset` | loader | Development runs: directory of the compiled runtime classes (coremod patches read them). |
| `legacyconnector.screenshotDir` | path | `<game dir>/shots` | runtime | Where the screenshot test writes its pictures. |
| `legacyconnector.screenshotTest` | string | `unset` | runtime | Any value: runs the screenshot test (world, tour, shots) instead of the normal title screen. |
| `legacyconnector.selfTestFailFast` | flag | `false` | runtime | A failed silent-failure check during the self test throws instead of only being logged. |
| `legacyconnector.selfTestParts` | string | `unset` | runtime | Which self tests run (comma list of blocks, entities, dimensions, worldgen, villages, terrain, placement); unset runs them all. Blocks covers items and creative tabs. |
| `legacyconnector.selfTestSkip` | string | `unset` | runtime | Block ids the block self test leaves out (comma list, e.g. a debug block that fills the heap in a large pack); unset tests them all. |
| `legacyconnector.serverDevScript` | path | `unset` | runtime | Directory of developer script files for a running server. |
| `legacyconnector.serverScript` | path | `unset` | runtime | Directory of script files a server test runs on startup. |
| `legacyconnector.serverScriptMod` | string | `unset` | runtime | Mod id the server script is limited to. |
| `legacyconnector.serverTickScript` | path | `unset` | runtime | Script file evaluated on server ticks. |
| `legacyconnector.serverTickScriptFrom` | int | `200` | runtime | First server tick the tick script runs on. |
| `legacyconnector.shimIndex` | path | `unset` | loader | Shim index file used instead of the one in the runtime jar. |
| `legacyconnector.shotBlocks` | string | empty | runtime | Comma list of block ids to show. |
| `legacyconnector.shotBlocksPerMod` | int | `24` | runtime | Cap of blocks shown per mod. |
| `legacyconnector.shotCommands` | string | `legacyconnector mods` | runtime | Semicolon list of commands the screenshot test runs. |
| `legacyconnector.shotEntities` | string | `unset` | runtime | Comma list of entity ids to show. |
| `legacyconnector.shotItems` | string | `unset` | runtime | Comma list of item ids to show. |
| `legacyconnector.shotItemsPerMod` | int | `36` | runtime | Cap of items shown per mod. |
| `legacyconnector.shotLoadWorld` | string | empty | runtime | World folder the screenshot test opens instead of creating a new world; created under that name when it does not exist yet (pack runs keep their world). |
| `legacyconnector.shotMetas` | string | `0` | runtime | Block metadata values the block survey shows. |
| `legacyconnector.shotMods` | string | `unset` | runtime | Comma list of mod ids whose blocks and items the screenshot test shows. |
| `legacyconnector.shotPace` | string | `ready` | runtime | How the screenshot test waits before a shot: ready = until the chunks around the camera are loaded and drawn (tick-driven); fixed = the old fixed tick counts. |
| `legacyconnector.shotRenderDistance` | int | `16` | runtime | Render distance in chunks of the screenshot test. |
| `legacyconnector.shotScenario` | string | `unset` | runtime | Screenshot scenario name (control, title...); setting it also turns the memory log on. |
| `legacyconnector.shotSeed` | long | `20241022` | runtime | World seed of the screenshot test. |
| `legacyconnector.shotServer` | string | empty | runtime | host:port of a remote server the screenshot test joins. |
| `legacyconnector.shotSkip` | string | empty | runtime | Comma list of mod ids or block/item ids the screenshot test leaves out. |
| `legacyconnector.shotSkipBlocks` | string | empty | runtime | Comma list of mod ids whose block showcase the screenshot test leaves out (their items and armor stands are still shown). |
| `legacyconnector.shotSound` | flag | `false` | runtime | Test clients (screenshot test) are muted from launch (every sound category at zero, for the session only); true keeps the game's sound settings. |
| `legacyconnector.shotStandsPerMod` | int | `6` | runtime | Armor stands per mod in the armor stand shot (its armor worn, its tools and weapons held); 0 leaves the shot out. |
| `legacyconnector.shotTour` | int | `6` | runtime | Number of stops of the terrain tour. |
| `legacyconnector.shotUsesFrom` | string | `unset` | runtime | The every scenario only uses items, from this number on (after a crash on the one before). |
| `legacyconnector.shotWorldType` | string | empty | runtime | World type of the screenshot test world (empty = default). |
| `legacyconnector.splashShots` | path | `unset` | loader | Directory the legacy-style early loading screen saves its frames to (screenshots of the splash). |
| `legacyconnector.standinsDir` | path | `unset` | loader | Development runs: folder the stand-in mod jars are read from (there is no distributable jar to embed them). |
| `legacyconnector.testWindow` | string | `hidden` | runtime | Test clients (screenshot test, client self test): hidden = the window is hidden and never grabs the mouse; visible = a normal window. |
| `legacyconnector.tileRoundTrip` | string | empty | runtime | place: tile entities with an inventory get a stack and are listed; check: a second run over the same world verifies them. |
| `legacyconnector.villageTestAlways` | flag | `false` | runtime | Runs the village self test even when no legacy mod registered a village creation handler (it is skipped then, with an all-zero summary). |
| `legacyconnector.worldGenSelfTest` | flag | `false` | runtime | Beta 1.7.3 world generation self test diagnostics. |
| `legacyconnector.zsCorpus` | string | `unset` | runtime | Folder of MineTweaker/CraftTweaker scripts the ZenScript corpus tests translate and run (ZenCorpusTest, ZenCorpusRunTest); unset means test-mods-zs, and a missing folder skips those tests. |
| `legacytest.autostop` | flag | `false` | runtime | Marks an unattended test run (the fixture mod stops the server; implies the real-level guard). |
| `mc.corpus` | path | `unset` | loader | Directory of the real 1.2.5 archives the corpus detection test reads. |
| `mc.issue312` | path | `unset` | loader | Directory of the jars of the placement regression test. |
| `mc125.corpus` | path | `unset` | loader | Directory of the real 1.2.5 archives of the bridge corpus test. |
| `shim.client.update` | string | `unset` | runtime | true: unit test rewrites the shim client type baseline when nothing is new; force: also adds new entries. |

### Perf (13)

| Switch | Type | Default | Read by | What it does |
|---|---|---|---|---|
| `legacyconnector.classOnlyCache` | toggle | `true` | loader | Overrides the config key perf.classOnlyCache: a translated legacy jar stores only what the layer wrote (classes, generated and changed files, META-INF); its unchanged files are read from the user's jar, which is never modified, moved or copied. false writes whole translated jars. |
| `legacyconnector.directMemoryGcMb` | long | `1024` | runtime | Direct memory in MB above which the guard requests a garbage collection. |
| `legacyconnector.displayListBake` | toggle | `true` | runtime | false turns off baking legacy display lists into GPU meshes (every call replays the recorded draws again). |
| `legacyconnector.displayListBakeMb` | int | `256` | runtime | Megabytes of GPU geometry the baked display lists may hold in all (more lists are replayed). |
| `legacyconnector.itemLock` | toggle | `true` | runtime | false turns off the render lock that item rendering forces (measurement switch). |
| `legacyconnector.perf.classPreload` | toggle | `true` | runtime | false turns off loading (without initializing) the classes of the translated legacy jars and the legacy API shim on spare cores while the game starts, ahead of the mods' own code. |
| `legacyconnector.render.uniformCache` | flag | `false` | runtime | true: the fixed-function programs of legacy drawing send only the uniforms whose value changed (experimental, off: for measuring; see UniformCache for when a value counts as known). |
| `legacyconnector.sharedCache` | path | `unset` | loader | Directory of a translation cache shared by several game directories or worktrees (read through on a local miss, published to after a translation); env LEGACYCONNECTOR_SHARED_CACHE is the fallback. |
| `legacyconnector.sharedCacheDays` | int | `14` | loader | Days a shared translation cache entry is kept after it was last published or read (0 = no age limit); pruned at most once a day, in the background. |
| `legacyconnector.sharedCacheMaxGb` | int | `20` | loader | Size cap of the shared translation cache in GiB (0 = no cap): past it the least recently used entries go first, down to 90% of the cap. |
| `legacyconnector.translationDeps` | toggle | `true` | loader | Cached translations of 1.20.1, 1.12.2 and 1.7.10 mods (and of the versions hosted as those) are kept per mod: each records what it looked up of the other mods (and of the native 1.21.1 mods), and is reused while those answers stay the same, so adding or removing a mod re-translates only the mods that used it. false keys every translation on the whole mod set again. |
| `legacyconnector.translationThreads` | int | `0` | loader | Threads translating jars at once (0 = automatic: the cores but two, one per 768 MB of heap, at most 10; the largest jars start first). |
| `legacyconnector.worldgen.lanes1122` | int | `0` | runtime | Instances of a 1.12.2 mod dimension's chunk generator that build terrain (generateChunk) in parallel: 0 = half the cores (at most 8), 1 = one instance for everything, as before. A dimension uses them only when a check in moments without chunk generation builds 64 test chunks the same on one instance and on several at once (a generator that keeps chunk state on shared objects, such as biomes, stays on one); until then one instance builds everything. The answer is kept in .legacyconnector/terrain-lanes. Population stays on the dimension's first instance, in order. |

### Compat (43)

| Switch | Type | Default | Read by | What it does |
|---|---|---|---|---|
| `legacyconnector.askedMods` | toggle | `true` | loader | false: a mod that asks FML whether another mod is there hears yes from any release of it, also from one hosted for another Minecraft version that lacks the classes the asker names; true answers no there. |
| `legacyconnector.bridges` | string | empty | loader | Comma list of library bridges to force on (replacement mod does not have to be present). |
| `legacyconnector.crossVersion` | toggle | `true` | both | false turns off the bridge between legacy versions: calls from one version's mods into another version's classes (game objects converted), the shared ore dictionary and inter-mod messages, and other-version mods whose API links counting as loaded. |
| `legacyconnector.deserializationFilter` | string | `unset` | runtime | Java deserialization filter for hosted legacy mods: enforce, log (allow, but report what enforce would refuse) or off; unset reads legacy.deserializationFilter from legacyconnector.properties (default enforce). |
| `legacyconnector.disableBackportCopies` | string | `unset` | loader | true, false or a comma list of a mod's own switches to keep on: whether legacy mods' copies of Minecraft 1.21.1 content are switched off, wins over the config key mods.disableBackportCopies. |
| `legacyconnector.fabric1165` | string | `unset` | loader | true or false: translation of Fabric 1.16.5 mods for Sinytra Connector on or off (on unless said otherwise), wins over the config key. |
| `legacyconnector.fabric1182` | string | `unset` | loader | true or false: translation of Fabric 1.18.2 mods for Sinytra Connector on or off (on unless said otherwise), wins over the config key. |
| `legacyconnector.fabric1192` | string | `unset` | loader | true or false: translation of Fabric 1.19.2 mods for Sinytra Connector on or off (on unless said otherwise), wins over the config key. |
| `legacyconnector.fabric1201` | string | `unset` | loader | true or false: translation of Fabric 1.20.1 mods for Sinytra Connector on or off (on unless said otherwise), wins over the config key. |
| `legacyconnector.forge1201` | string | `unset` | loader | true or false: 1.20.1 hosting on or off, wins over the config key. |
| `legacyconnector.forge1201.softlink` | string | `true` | loader | false: references to missing 1.21.1 symbols fail at link time instead of becoming stand-ins (wins over the config key). |
| `legacyconnector.inPlaceGuard` | toggle | `true` | runtime | false turns off the guard that keeps legacy in-place generators (huts, towers, dungeons) out of modern structures. |
| `legacyconnector.inPlaceGuard.buildMin` | int | `24` | runtime | Build writes (a block into air, water or a plant, a block removed, a block entity) a generator call needs to count as having built something. |
| `legacyconnector.inPlaceGuard.refusedMin` | int | `4` | runtime | Refused writes that make the guard undo a whole generator call that crossed a modern structure. |
| `legacyconnector.keepLegacyOreBackgrounds` | flag | `false` | runtime | Keeps the legacy ore textures as they are instead of replacing their host rock pixels with the modern stone. |
| `legacyconnector.kubejsOldScripts` | string | `unset` | runtime | KubeJS scripts written for 1.14 to 1.20.1: auto, all or none; unset reads compat.kubejs.oldScripts from legacyconnector.properties (default auto). |
| `legacyconnector.loadBackports` | string | `unset` | loader | true or a comma list of legacy mod ids: loads these back-ports of features 1.21.1 has, wins over the config key mods.loadBackports. |
| `legacyconnector.locatable.buildMin` | int | `24` | runtime | Blocks a legacy generator run must build to be recorded as a locatable structure. |
| `legacyconnector.locatable.madeMin` | int | `8` | runtime | Non-natural blocks a legacy generator run must place to be recorded as a locatable structure. |
| `legacyconnector.mc10` | string | `unset` | loader | true or false: 1.0 hosting on or off, wins over the config key. |
| `legacyconnector.mc11` | string | `unset` | loader | true or false: 1.1 hosting on or off, wins over the config key. |
| `legacyconnector.mc1102` | string | `unset` | loader | true or false: 1.10.2 source-version handling on or off (off: such jars are translated as plain 1.12.2), wins over the config key. |
| `legacyconnector.mc1112` | string | `unset` | loader | true or false: 1.11.2 source-version handling on or off (off: such jars are translated as plain 1.12.2), wins over the config key. |
| `legacyconnector.mc1132` | string | `unset` | loader | true or false: 1.13.2 source-version handling on or off (off: Forge 25 jars go to the later versions' rules again), wins over the config key. |
| `legacyconnector.mc1144` | string | `unset` | loader | true or false: 1.14.4 source-version handling on or off (off: Forge 1.14 jars are hosted as 1.16.5 jars again), wins over the config key. |
| `legacyconnector.mc1152` | string | `unset` | loader | true or false: 1.15.2 source-version handling on or off (off: Forge 1.15.2 jars are not taken as 1.15.2; those with MCP names fall to 1.16.5), wins over the config key. |
| `legacyconnector.mc1161` | string | `unset` | loader | true or false: 1.16.1 source-version handling on or off (off: Forge 1.16.1 jars are taken as 1.16.5 jars), wins over the config key. |
| `legacyconnector.mc1165` | string | `unset` | loader | true or false: 1.16.5 source-version handling on or off (off: Forge 1.16.5 jars are not taken), wins over the config key. |
| `legacyconnector.mc1171` | string | `unset` | loader | true or false: 1.17.1 source-version handling on or off (off: such jars are translated as if they were 1.18.2 jars), wins over the config key. |
| `legacyconnector.mc1182` | string | `unset` | loader | true or false: 1.18.2 source-version handling on or off (off: such jars are translated as if they were 1.20.1 or 1.19.2 jars), wins over the config key. |
| `legacyconnector.mc1192` | string | `unset` | loader | true or false: 1.19.2 source-version handling on or off (off: such jars are translated as if they were 1.20.1 jars), wins over the config key. |
| `legacyconnector.mc125` | string | `unset` | loader | true or false: 1.2.5 hosting on or off, wins over the config key. |
| `legacyconnector.mc132` | string | `unset` | loader | true or false: 1.3.2 hosting on or off, wins over the config key. |
| `legacyconnector.mc172` | string | `unset` | loader | true or false: 1.7.2 hosting on or off, wins over the config key. |
| `legacyconnector.mc189` | string | `unset` | loader | true or false: 1.8.9 source-version handling on or off (off: such jars are translated as plain 1.12.2), wins over the config key. |
| `legacyconnector.mc194` | string | `unset` | loader | true or false: 1.9.4 source-version handling on or off (off: such jars are translated as plain 1.12.2), wins over the config key. |
| `legacyconnector.modernStructures` | toggle | `true` | runtime | false: legacy structure generators keep their 1.7.10 placement instead of becoming modern structure types. |
| `legacyconnector.nativeCrossCalls` | toggle | `true` | both | false: native 1.21.1 mods' calls into classes of hosted 1.12.2 and 1.7.10 jars are left as they are (they fail where the two releases' game types differ); true converts the game objects at those calls. |
| `legacyconnector.render.fixedFunction` | toggle | `true` | runtime | false: legacy geometry keeps the core shaders' own alpha cutoff, fog and lighting (no fixed-function shader for the legacy alpha test, GL_FOG off or the legacy code's own fog parameters, or a 1.16 render type's alpha, fog, lighting and lightmap shards). |
| `legacyconnector.sideBySideLibraries` | string | `unset` | loader | true or false: side-by-side library versions on or off, wins over the config key. |
| `legacyconnector.standins` | toggle | `true` | loader | Toggle: the stand-in mods embedded in the distributable jar (false turns them all off). |
| `legacyconnector.structureVillageDistance` | int | `0` | runtime | Chunks (0 to 16) kept between a legacy structure start and a village placement chunk; 0 = off. |
| `legacyconnector.vanilla<mc>` | path | `unset` | loader | Vanilla client jar of a legacy version (key written with the version without dots, for example vanilla1122); default: config coremods.vanillaJar or the launcher's copy. |

### Workaround (7)

| Switch | Type | Default | Read by | What it does |
|---|---|---|---|---|
| `legacyconnector.exitGraceSeconds` | int | `60` | runtime | Seconds the process may stay alive after the game called System.exit (a shutdown hook that never returns); then the threads go to logs/legacyconnector-exit-threads.txt and the JVM is halted, after naming the shutdown hooks that did not return (0 = off; also turns off ending a dedicated server whose start failed). A game still stopping 120 s after it was asked to quit also writes that file, without stopping anything. |
| `legacyconnector.floorReads` | string | `unset` | loader | false: 1.7.10 reads of the block at the literal height 0 stay at y=0 instead of reading the world's bottom layer (diagnostic switch). |
| `legacyconnector.mc125.clientCallbacks` | flag | `false` | runtime | Switch for A/B checks of 1.2.5 client callbacks (read live). |
| `legacyconnector.noLegacyPackAdapter` | flag | `false` | runtime | Client: serve resource packs of pack_format 1-3 (1.6-1.12) with the game's own reader instead of LegacyFormatPacks (no lower-cased file names, no legacy sounds.json conversion). |
| `legacyconnector.noLoadContainment` | flag | `false` | runtime | 1.20.1: do not contain exceptions of a translated mod's load-phase handlers (let FML stop the start as NeoForge does). |
| `legacyconnector.openNewerWorld` | flag | `false` | runtime | true: a world saved by a newer Legacy Connector, or whose save number cannot be read, is opened after a backup without a question; a dedicated server refuses it otherwise (wiki Save-Format). |
| `legacyconnector.renderLock` | flag | `unset` | both | true: legacy renderers take the capture lock (the loader sets it when a jar has a render library with static state). |

### Tool (39)

| Switch | Type | Default | Read by | What it does |
|---|---|---|---|---|
| `gap.assumeNative` | string | `unset` | loader | 1.20.1 gap analyzer: comma list of API package prefixes of libraries assumed to exist natively on 1.21.1. |
| `gap.keepNativeLibs` | flag | `false` | loader | 1.20.1 gap analyzer: also analyzes nested jars that are native library builds. |
| `gap.limit` | int | `400` | loader | 1.20.1 gap analyzer: rows per list in the report. |
| `gap.mc` | string | `1.20.1` | loader | 1.20.1 gap analyzer: Forge version named in the report heading. |
| `gap.nativeMods` | string | `unset` | loader | 1.20.1 gap analyzer: comma list of native 1.21.1 jars or folders installed beside the set, instead of the automatic detection (native mod jars among the targets, the parent of a version folder such as mods/1.20.1/, native jars among the surveyed ones). A 1.20.1 library is taken as replaced only when its native build is among them, otherwise it is translated as the fallback its callers link against. |
| `gap.notes` | string | `unset` | loader | 1.20.1 gap analyzer: prints each jar's translation notes that start with this text ("Loss: " lists every loss). |
| `gap.runtimeClasspath` | path | `unset` | loader | 1.20.1 gap analyzer: a list file (one jar per line) of the game's runtime libraries (FML, mergetool, NeoForge's libraries), indexed as present; the gap tasks write it from the dev client's class path. |
| `gap.shimIndex` | path | `unset` | loader | 1.20.1 gap analyzer: the real shim index, so facade classes get their in-game names. |
| `gap.softlist` | flag | `false` | loader | 1.20.1 gap analyzer: lists the soft-linked references per jar. |
| `gap.source` | string | `1.20.1` | loader | Gap analyzer/transformer: source version of the jars (1.20.1; 1.19.2 runs stage C then D, offline only). |
| `gap.srgOverlay` | path | `unset` | loader | 1.20.1 gap analyzer: second SRG table whose names win (experimental 1.19.2). |
| `gap.threads` | int | `0` | loader | 1.20.1 gap analyzer: threads that translate the jars in parallel with -Dgap.translate (0 = automatic: half the cores, at least 1, so other games and builds on the machine keep the rest). |
| `gap.translate` | flag | `false` | loader | 1.20.1 gap analyzer: runs the jars through the real 1.20.1 transformer first. |
| `gap.translated.dir` | path | `unset` | loader | 1.20.1 gap analyzer: directory to keep the translated jars in. |
| `legacyconnector.check.apiLibraries` | path | `unset` | loader | A mods folder: the jars of its 1.12.2/api folder are API libraries in the offline check, as with their native mods installed. |
| `legacyconnector.check.assets` | string | `unset` | loader | false: the offline check skips the resource check. |
| `legacyconnector.check.bridges` | string | `unset` | loader | false: the offline check treats the jars as plain mods (no library bridges). |
| `legacyconnector.check.coremods` | string | `unset` | loader | true: the offline check runs the set's coremod class transformers over the jars' classes. |
| `legacyconnector.check.json` | path | `unset` | loader | File the offline check writes its result to as JSON. |
| `legacyconnector.check.keep` | path | `unset` | loader | Directory the offline check keeps the translated jars in. |
| `legacyconnector.check.layerClasses` | path | `unset` | loader | Compiled runtime classes the offline check indexes the layer's own classes from. |
| `legacyconnector.check.quiet` | string | empty | loader | -q: the offline check does not print the link report. |
| `legacyconnector.check.rate` | path | `unset` | loader | File with one jar path per line: the offline check translates and rates only these jars of its set. |
| `legacyconnector.check.vanillaJar` | path | `unset` | loader | Vanilla jar of the offline check. |
| `legacyconnector.check.verify` | string | `unset` | loader | false: the offline check skips the bytecode verification. |
| `legacyconnector.check.verify.fail` | string | `unset` | loader | true: a non-zero exit code when the bytecode verification finds anything (CI). |
| `legacyconnector.gameJar` | path | `unset` | loader | A jar of the game's classes for the offline tools, instead of the installed one. |
| `legacyconnector.machineAuditBatch` | int | `16` | runtime | Machine audit: machines placed, fed and run side by side at once. |
| `legacyconnector.machineAuditMods` | string | `unset` | runtime | Machine audit: comma list of mod ids to audit (environment MACHINE_AUDIT_MODS); unset audits every mod. |
| `legacyconnector.machineAuditOnly` | string | `unset` | runtime | Machine audit: comma list of machine item ids to rerun (environment MACHINE_AUDIT_ONLY); unset runs every machine. |
| `legacyconnector.machineAuditSprint` | int | `1000` | runtime | Machine audit: server ticks sprinted after each run round, so slow processes finish. |
| `legacyconnector.machineAuditTickRate` | int | `200` | runtime | Machine audit: server tick rate (/tick rate) while machines run. |
| `legacyconnector.machineAuditTicks` | int | `240` | runtime | Machine audit: client ticks each batch of machines runs for. |
| `legacyconnector.probe.sites` | flag | `false` | loader | Coremod hook probe prints only the hook sites, one line each. |
| `legacyconnector.targetNeoForgeVersion` | string | `unknown` | loader | NeoForge version the 1.20.1 API verifier reports against. |
| `legacyconnector.tmp` | path | `unset` | loader | Offline tools (gap analyzers, offline check): folder their temporary folders go in (default java.io.tmpdir; the Gradle property -PlcTmp or the environment variable LEGACYCONNECTOR_TMP sets it and java.io.tmpdir). |
| `legacyconnector.tmp.keep` | flag | `false` | loader | Offline tools: keep their temporary folders when they finish (by default they are deleted, on success and on failure). |
| `survey.sample` | int | `30` | loader | 1.20.1 mixin survey: number of samples per target. |
| `triage.tables` | path | `unset` | loader | 1.20.1 mixin triage: directory with the rename tables. |

### Internal (24)

| Switch | Type | Default | Read by | What it does |
|---|---|---|---|---|
| `legacyconnector.backportCopies` | string | empty | both | Set by the loader: legacy mods whose copies of Minecraft 1.21.1 content are switched off, as id or id:kept,+standing (switches the pack keeps; with a plus those whose copies only stand for the game's), separated by semicolons (mods.disableBackportCopies). |
| `legacyconnector.bridgedMods` | string | empty | both | Set by the loader: legacy libraries replaced by a modern mod (they count as loaded), as family:id when the bridge is for one version family. |
| `legacyconnector.contentPacks` | string | empty | both | Set by the loader: the content packs, one path per line, whose classes were translated with the mod that adds them to the class path. |
| `legacyconnector.coremodHooks` | string | `unset` | both | Set by the loader: files that list the coremod hook sites. |
| `legacyconnector.coremodMixinRequests` | path | `unset` | both | Set by the loader: current-run original coremod mixin requests. |
| `legacyconnector.coremodTransformEvidence` | path | `unset` | both | Set by the loader: current-run legacy coremod transform evidence. |
| `legacyconnector.crossVersionMods` | string | empty | both | Set by the loader: family:modId pairs, mods of another legacy version whose API the family's mods link to (they count as loaded for them). |
| `legacyconnector.fabric1201.mods` | string | empty | both | Set by the loader: ids of the Fabric 1.20.1, 1.19.2, 1.18.2 and 1.16.5 mods translated for Sinytra Connector (they start the 1.20.1 runtime, but are no Forge mods). |
| `legacyconnector.forge1201.leftOut` | string | empty | both | Set by the loader: ids of the translated mods left out because they broke an earlier launch (quarantine). |
| `legacyconnector.forge1201.mods` | string | empty | both | Set by the loader: ids of the 1.20.1 mods translated in place. |
| `legacyconnector.forge1201.services` | string | empty | both | Set by the loader: ModLauncher transformation service classes of 1.20.1 service jars, run by the runtime before the game reads its options. |
| `legacyconnector.forge1201.sources` | string | empty | both | Set by the loader: id=version of the translated mods of an older version hosted through the 1.20.1 pipeline (1.16.5 to 1.19.2). |
| `legacyconnector.installedFiles` | string | empty | both | Set by the loader: one line per hosted legacy mod, its mod id and the user's jar or folder it was translated from in this launch, tab separated. |
| `legacyconnector.legacyApiPackages` | string | empty | both | Set by the loader: packages of the legacy APIs found in the jars. |
| `legacyconnector.legacyApis` | string | empty | both | Set by the loader: legacy API ids and versions found in the jars. |
| `legacyconnector.legacySplash` | flag | `false` | both | Set by the loader: the legacy-style early loading screen is showing (the runtime's model loading progress follows it). |
| `legacyconnector.mc125.active` | string | `unset` | both | Set by the loader to true once a 1.2.5 jar is hosted. |
| `legacyconnector.missingDependencies` | string | empty | both | Set by the loader: mods with missing dependencies (shown in the load report). |
| `legacyconnector.nativeCalled` | string | empty | both | Set by the loader: the legacy ids of hosted mods whose classes native 1.21.1 mods call; their postInit and loadComplete run after the native mods' common setup. |
| `legacyconnector.overlayOriginals` | string | empty | both | Set by the loader: one line per class-only translated jar, the translated jar and the user's jar it reads its unchanged files from, tab separated. |
| `legacyconnector.presentLegacyMods` | string | empty | both | Set by the loader: ids of the legacy mods and APIs present in the pack. |
| `legacyconnector.presentLegacyVersions` | string | empty | both | Set by the loader: versions of the legacy mods present in the pack. |
| `legacyconnector.side` | string | `unset` | both | Set by the loader: SERVER or CLIENT, answered to coremods asking for the side. |
| `legacyconnector.unitNamespaces1122` | string | empty | both | Set by the loader: mod id=unit id pairs, 1.12.2 mods next to a newer hosted copy of the same mod, whose blocks, items and files are named after the unit id. |

<!-- switches:end -->

## Diagnostics ledgers (configuration keys, not system properties)

The runtime ledgers of [Diagnostics](Diagnostics.md) are on by default and cost next to nothing (counters and first-occurrence records). They are switched in `config/legacyconnector.properties`:

| Key | Default | What it switches |
|---|---|---|
| `diag.ledgers` | `true` | `false` turns every ledger off (a single `diag.<name>` below still overrides it) |
| `diag.swallowed` | `true` | swallowed-failure ledger (tick, render, event handler, generation, recipe failures with count and first stack) |
| `diag.census` | `true` | stub and miss census, events never posted, dropped packets |
| `diag.worldgen` | `true` | world generation audit per generator class and dimension |
| `diag.render` | `true` | render audit (renderers that draw nothing or with a missing texture, models without quads, shader problems) |
| `diag.gaps` | `true` | gameplay gaps: marks in translated mods that note their first run, `logs/legacyconnector-gameplay.txt`, `/legacyconnector gaps` |

