package org.kylebeep.legacyconnector.loader;

/**
 * Registry of the switches (JVM system properties) the loader reads or sets, one declaration each; the loader cannot see runtime classes, so
 * it has its own copy of the shape of {@code org.kylebeep.legacyconnector.core.flags.Flags}. The accessors have the semantics of the JDK
 * calls they replace and read the property on every call. Properties the loader sets for the runtime are declared in both registries.
 * {@code docs/wiki/Diagnostic-Switches.md} is generated from both.
 */
public enum LoaderFlags {
    /** Translated artifact a Beta provenance unit test inspects. */
    BETA_COMBAT_ARTIFACT("legacyconnector.beta.combatArtifact", Type.PATH, "unset", Category.TEST, "Translated artifact a Beta provenance unit test inspects."),
    /** Compiled shim index a Beta provenance unit test needs. */
    BETA_COMBAT_SHIM_INDEX("legacyconnector.beta.combatShimIndex", Type.PATH, "unset", Category.TEST, "Compiled shim index a Beta provenance unit test needs."),
    /** Set by the loader: legacy libraries replaced by a modern mod (they count as loaded). */
    BRIDGED_MODS("legacyconnector.bridgedMods", Type.STRING, "", Category.INTERNAL, "Set by the loader: legacy libraries replaced by a modern mod (they count as loaded), as family:id when the bridge is for one version family."),
    /** Set by the loader: ids of the legacy mods and APIs present in the pack. */
    LEGACY_SPLASH("legacyconnector.legacySplash", Type.FLAG, "false", Category.INTERNAL, "Set by the loader: the legacy-style early loading screen is showing (the runtime's model loading progress follows it)."),
    SPLASH_SHOTS("legacyconnector.splashShots", Type.PATH, "unset", Category.TEST, "Directory the legacy-style early loading screen saves its frames to (screenshots of the splash)."),
    UNIT_NAMESPACES_1122("legacyconnector.unitNamespaces1122", Type.STRING, "", Category.INTERNAL, "Set by the loader: mod id=unit id pairs, 1.12.2 mods next to a newer hosted copy of the same mod, whose blocks, items and files are named after the unit id."),
    CROSS_VERSION_MODS("legacyconnector.crossVersionMods", Type.STRING, "", Category.INTERNAL, "Set by the loader: family:modId pairs, mods of another legacy version whose API the family's mods link to (they count as loaded for them)."),
    AUDIT("legacyconnector.audit", Type.TOGGLE, "true", Category.DEBUG, "Toggle: the translation-time audit of each legacy jar against the shim's liveness index (report section and logs/legacyconnector-audit.json); false skips it."),
    CROSS_VERSION("legacyconnector.crossVersion", Type.TOGGLE, "true", Category.COMPAT, "false turns off the bridge between legacy versions: calls from one version's mods into another version's classes (game objects converted), the shared ore dictionary and inter-mod messages, and other-version mods whose API links counting as loaded."),
    CROSS_FIT_EVERY_GAP("legacyconnector.crossFitEveryGap", Type.FLAG, "false", Category.DEBUG, "true: the cross-version fit lists every reference that keeps a mod from counting as loaded for another version's mods (load report notes), not only the first, and skips its cache."),
    NATIVE_CROSS_CALLS("legacyconnector.nativeCrossCalls", Type.TOGGLE, "true", Category.COMPAT, "false: native 1.21.1 mods' calls into classes of hosted 1.12.2 and 1.7.10 jars are left as they are (they fail where the two releases' game types differ); true converts the game objects at those calls."),
    ASKED_MODS("legacyconnector.askedMods", Type.TOGGLE, "true", Category.COMPAT, "false: a mod that asks FML whether another mod is there hears yes from any release of it, also from one hosted for another Minecraft version that lacks the classes the asker names; true answers no there."),
    BACKPORT_COPIES("legacyconnector.backportCopies", Type.STRING, "", Category.INTERNAL, "Set by the loader: legacy mods whose copies of Minecraft 1.21.1 content are switched off, as id or id:kept,+standing (switches the pack keeps; with a plus those whose copies only stand for the game's), separated by semicolons (mods.disableBackportCopies)."),
    PRESENT_LEGACY_MODS("legacyconnector.presentLegacyMods", Type.STRING, "", Category.INTERNAL, "Set by the loader: ids of the legacy mods and APIs present in the pack."),
    PRESENT_LEGACY_VERSIONS("legacyconnector.presentLegacyVersions", Type.STRING, "", Category.INTERNAL, "Set by the loader: versions of the legacy mods present in the pack."),
    /** Set by the loader: packages of the legacy APIs found in the jars. */
    LEGACY_API_PACKAGES("legacyconnector.legacyApiPackages", Type.STRING, "", Category.INTERNAL, "Set by the loader: packages of the legacy APIs found in the jars."),
    /** Set by the loader: legacy API ids and versions found in the jars. */
    LEGACY_APIS("legacyconnector.legacyApis", Type.STRING, "", Category.INTERNAL, "Set by the loader: legacy API ids and versions found in the jars."),
    /** Set by the loader: files that list the coremod hook sites. */
    COREMOD_HOOKS("legacyconnector.coremodHooks", Type.STRING, "unset", Category.INTERNAL, "Set by the loader: files that list the coremod hook sites."),
    COREMOD_TRANSFORM_EVIDENCE("legacyconnector.coremodTransformEvidence", Type.PATH, "unset", Category.INTERNAL, "Set by the loader: current-run legacy coremod transform evidence."),
    COREMOD_MIXIN_REQUESTS("legacyconnector.coremodMixinRequests", Type.PATH, "unset", Category.INTERNAL, "Set by the loader: current-run original coremod mixin requests."),
    /** Set by the loader: ids of the 1.20.1 mods translated in place. */
    FORGE1201_MODS("legacyconnector.forge1201.mods", Type.STRING, "", Category.INTERNAL, "Set by the loader: ids of the 1.20.1 mods translated in place."),
    /** Set by the loader: id=version of the translated mods of an older version hosted through the 1.20.1 pipeline (1.16.5 to 1.19.2). */
    FABRIC1201_MODS("legacyconnector.fabric1201.mods", Type.STRING, "", Category.INTERNAL, "Set by the loader: ids of the Fabric 1.20.1, 1.19.2, 1.18.2 and 1.16.5 mods translated for Sinytra Connector (they start the 1.20.1 runtime, but are no Forge mods)."),
    FORGE1201_SOURCES("legacyconnector.forge1201.sources", Type.STRING, "", Category.INTERNAL, "Set by the loader: id=version of the translated mods of an older version hosted through the 1.20.1 pipeline (1.16.5 to 1.19.2)."),
    FORGE1201_LEFT_OUT("legacyconnector.forge1201.leftOut", Type.STRING, "", Category.INTERNAL, "Set by the loader: ids of the translated mods left out because they broke an earlier launch (quarantine)."),
    CONTENT_PACKS("legacyconnector.contentPacks", Type.STRING, "", Category.INTERNAL, "Set by the loader: the content packs, one path per line, whose classes were translated with the mod that adds them to the class path."),
    FORGE1201_SERVICES("legacyconnector.forge1201.services", Type.STRING, "", Category.INTERNAL, "Set by the loader: ModLauncher transformation service classes of 1.20.1 service jars, run by the runtime before the game reads its options."),
    NATIVE_CALLED("legacyconnector.nativeCalled", Type.STRING, "", Category.INTERNAL, "Set by the loader: the legacy ids of hosted mods whose classes native 1.21.1 mods call; their postInit and loadComplete run after the native mods' common setup."),
    /** Set by the loader: mods with missing dependencies (shown in the load report). */
    MISSING_DEPENDENCIES("legacyconnector.missingDependencies", Type.STRING, "", Category.INTERNAL, "Set by the loader: mods with missing dependencies (shown in the load report)."),
    /** Set by the loader to true once a 1.2.5 jar is hosted. */
    MC125_ACTIVE("legacyconnector.mc125.active", Type.STRING, "unset", Category.INTERNAL, "Set by the loader to true once a 1.2.5 jar is hosted."),
    /** Set by the loader: SERVER or CLIENT, answered to coremods asking for the side. */
    SIDE("legacyconnector.side", Type.STRING, "unset", Category.INTERNAL, "Set by the loader: SERVER or CLIENT, answered to coremods asking for the side."),
    /** true: legacy renderers take the capture lock (the loader sets it when a jar has a render library with static state). */
    RENDER_LOCK("legacyconnector.renderLock", Type.FLAG, "unset", Category.WORKAROUND, "true: legacy renderers take the capture lock (the loader sets it when a jar has a render library with static state)."),
    /** Comma list of library bridges to force on (replacement mod does not have to be present). */
    BRIDGES("legacyconnector.bridges", Type.STRING, "", Category.COMPAT, "Comma list of library bridges to force on (replacement mod does not have to be present)."),
    /** true, false or a comma list of a mod's own switches to keep: wins over the config key mods.disableBackportCopies. */
    DISABLE_BACKPORT_COPIES("legacyconnector.disableBackportCopies", Type.STRING, "unset", Category.COMPAT, "true, false or a comma list of a mod's own switches to keep on: whether legacy mods' copies of Minecraft 1.21.1 content are switched off, wins over the config key mods.disableBackportCopies."),
    /** true or a comma list of legacy mod ids: loads these back-ports of features 1.21.1 has, wins over the config key mods.loadBackports. */
    LOAD_BACKPORTS("legacyconnector.loadBackports", Type.STRING, "unset", Category.COMPAT, "true or a comma list of legacy mod ids: loads these back-ports of features 1.21.1 has, wins over the config key mods.loadBackports."),
    /** true or false: 1.20.1 hosting on or off, wins over the config key. */
    FORGE1201("legacyconnector.forge1201", Type.STRING, "unset", Category.COMPAT, "true or false: 1.20.1 hosting on or off, wins over the config key."),
    /** false: references to missing 1.21.1 symbols fail at link time instead of becoming stand-ins (wins over the config key). */
    FORGE1201_SOFTLINK("legacyconnector.forge1201.softlink", Type.STRING, "true", Category.COMPAT, "false: references to missing 1.21.1 symbols fail at link time instead of becoming stand-ins (wins over the config key)."),
    /** true or false: 1.2.5 hosting on or off, wins over the config key. */
    MC1102("legacyconnector.mc1102", Type.STRING, "unset", Category.COMPAT, "true or false: 1.10.2 source-version handling on or off (off: such jars are translated as plain 1.12.2), wins over the config key."),
    MC189("legacyconnector.mc189", Type.STRING, "unset", Category.COMPAT, "true or false: 1.8.9 source-version handling on or off (off: such jars are translated as plain 1.12.2), wins over the config key."),
    MC1112("legacyconnector.mc1112", Type.STRING, "unset", Category.COMPAT, "true or false: 1.11.2 source-version handling on or off (off: such jars are translated as plain 1.12.2), wins over the config key."),
    MC194("legacyconnector.mc194", Type.STRING, "unset", Category.COMPAT, "true or false: 1.9.4 source-version handling on or off (off: such jars are translated as plain 1.12.2), wins over the config key."),
    /** true or false: 1.19.2 source-version handling on or off, wins over the config key. */
    MC1144("legacyconnector.mc1144", Type.STRING, "unset", Category.COMPAT, "true or false: 1.14.4 source-version handling on or off (off: Forge 1.14 jars are hosted as 1.16.5 jars again), wins over the config key."),
    MC1132("legacyconnector.mc1132", Type.STRING, "unset", Category.COMPAT, "true or false: 1.13.2 source-version handling on or off (off: Forge 25 jars go to the later versions' rules again), wins over the config key."),
    MC1165("legacyconnector.mc1165", Type.STRING, "unset", Category.COMPAT, "true or false: 1.16.5 source-version handling on or off (off: Forge 1.16.5 jars are not taken), wins over the config key."),
    MC1161("legacyconnector.mc1161", Type.STRING, "unset", Category.COMPAT, "true or false: 1.16.1 source-version handling on or off (off: Forge 1.16.1 jars are taken as 1.16.5 jars), wins over the config key."),
    MC1152("legacyconnector.mc1152", Type.STRING, "unset", Category.COMPAT, "true or false: 1.15.2 source-version handling on or off (off: Forge 1.15.2 jars are not taken as 1.15.2; those with MCP names fall to 1.16.5), wins over the config key."),
    MC1171("legacyconnector.mc1171", Type.STRING, "unset", Category.COMPAT, "true or false: 1.17.1 source-version handling on or off (off: such jars are translated as if they were 1.18.2 jars), wins over the config key."),
    MC1182("legacyconnector.mc1182", Type.STRING, "unset", Category.COMPAT, "true or false: 1.18.2 source-version handling on or off (off: such jars are translated as if they were 1.20.1 or 1.19.2 jars), wins over the config key."),
    MC1192("legacyconnector.mc1192", Type.STRING, "unset", Category.COMPAT, "true or false: 1.19.2 source-version handling on or off (off: such jars are translated as if they were 1.20.1 jars), wins over the config key."),
    FABRIC1201("legacyconnector.fabric1201", Type.STRING, "unset", Category.COMPAT, "true or false: translation of Fabric 1.20.1 mods for Sinytra Connector on or off (on unless said otherwise), wins over the config key."),
    FABRIC1192("legacyconnector.fabric1192", Type.STRING, "unset", Category.COMPAT, "true or false: translation of Fabric 1.19.2 mods for Sinytra Connector on or off (on unless said otherwise), wins over the config key."),
    FABRIC1182("legacyconnector.fabric1182", Type.STRING, "unset", Category.COMPAT, "true or false: translation of Fabric 1.18.2 mods for Sinytra Connector on or off (on unless said otherwise), wins over the config key."),
    FABRIC1165("legacyconnector.fabric1165", Type.STRING, "unset", Category.COMPAT, "true or false: translation of Fabric 1.16.5 mods for Sinytra Connector on or off (on unless said otherwise), wins over the config key."),
    /** true or false: 1.7.2 hosting on or off, wins over the config key. */
    MC172("legacyconnector.mc172", Type.STRING, "unset", Category.COMPAT, "true or false: 1.7.2 hosting on or off, wins over the config key."),
    MC125("legacyconnector.mc125", Type.STRING, "unset", Category.COMPAT, "true or false: 1.2.5 hosting on or off, wins over the config key."),
    MC132("legacyconnector.mc132", Type.STRING, "unset", Category.COMPAT, "true or false: 1.3.2 hosting on or off, wins over the config key."),
    MC11("legacyconnector.mc11", Type.STRING, "unset", Category.COMPAT, "true or false: 1.1 hosting on or off, wins over the config key."),
    MC10("legacyconnector.mc10", Type.STRING, "unset", Category.COMPAT, "true or false: 1.0 hosting on or off, wins over the config key."),
    /** false: reads of the literal height 0 are not turned into reads of the world's bottom layer (loader pass WorldFloorReadRewriter). */
    FLOOR_READS("legacyconnector.floorReads", Type.STRING, "unset", Category.WORKAROUND, "false: 1.7.10 reads of the block at the literal height 0 stay at y=0 instead of reading the world's bottom layer (diagnostic switch)."),
    /** true or false: side-by-side library versions on or off, wins over the config key. */
    SIDE_BY_SIDE_LIBRARIES("legacyconnector.sideBySideLibraries", Type.STRING, "unset", Category.COMPAT, "true or false: side-by-side library versions on or off, wins over the config key."),
    /** Directory of a translation cache shared by several game directories or worktrees (read through on a local miss, published to after a translation); env LEGACYCONNECTOR_SHARED_CACHE is the fallback. */
    SHARED_CACHE("legacyconnector.sharedCache", Type.PATH, "unset", Category.PERF, "Directory of a translation cache shared by several game directories or worktrees (read through on a local miss, published to after a translation); env LEGACYCONNECTOR_SHARED_CACHE is the fallback."),
    /** Days an unused shared cache entry is kept (0 = no age limit). */
    SHARED_CACHE_DAYS("legacyconnector.sharedCacheDays", Type.INT, "14", Category.PERF, "Days a shared translation cache entry is kept after it was last published or read (0 = no age limit); pruned at most once a day, in the background."),
    /** Size cap of the shared cache in GiB (0 = no cap). */
    SHARED_CACHE_MAX_GB("legacyconnector.sharedCacheMaxGb", Type.INT, "20", Category.PERF, "Size cap of the shared translation cache in GiB (0 = no cap): past it the least recently used entries go first, down to 90% of the cap."),
    /** Threads translating jars at once (0 = automatic). */
    CLASS_ONLY_CACHE("legacyconnector.classOnlyCache", Type.TOGGLE, "true", Category.PERF, "Overrides the config key perf.classOnlyCache: a translated legacy jar stores only what the layer wrote (classes, generated and changed files, META-INF); its unchanged files are read from the user's jar, which is never modified, moved or copied. false writes whole translated jars."),
    INSTALLED_FILES("legacyconnector.installedFiles", Type.STRING, "", Category.INTERNAL, "Set by the loader: one line per hosted legacy mod, its mod id and the user's jar or folder it was translated from in this launch, tab separated."),
    OVERLAY_ORIGINALS("legacyconnector.overlayOriginals", Type.STRING, "", Category.INTERNAL, "Set by the loader: one line per class-only translated jar, the translated jar and the user's jar it reads its unchanged files from, tab separated."),
    TRANSLATION_DEPS("legacyconnector.translationDeps", Type.TOGGLE, "true", Category.PERF, "Cached translations of 1.20.1, 1.12.2 and 1.7.10 mods (and of the versions hosted as those) are kept per mod: each records what it looked up of the other mods (and of the native 1.21.1 mods), and is reused while those answers stay the same, so adding or removing a mod re-translates only the mods that used it. false keys every translation on the whole mod set again."),
    TRANSLATION_THREADS("legacyconnector.translationThreads", Type.INT, "0", Category.PERF, "Threads translating jars at once (0 = automatic: the cores but two, one per 768 MB of heap, at most 10; the largest jars start first)."),
    /** Vanilla client jar of a legacy version (key written with the version without dots, for example vanilla1122); default: config coremods.vanillaJar or the launcher's copy. */
    VANILLA_JAR("legacyconnector.vanilla<mc>", Type.PATH, "unset", Category.COMPAT, "Vanilla client jar of a legacy version (key written with the version without dots, for example vanilla1122); default: config coremods.vanillaJar or the launcher's copy."),
    /** Folder with the bundled-library layout used instead of the embedded resources. */
    LIBS_DIR("legacyconnector.libsDir", Type.PATH, "unset", Category.TEST, "Folder with the bundled-library layout used instead of the embedded resources."),
    /** Shim index file used instead of the one in the runtime jar. */
    SHIM_INDEX("legacyconnector.shimIndex", Type.PATH, "unset", Category.TEST, "Shim index file used instead of the one in the runtime jar."),
    /** Development runs: directory of the compiled runtime classes (coremod patches read them). */
    RUNTIME_CLASSES("legacyconnector.runtimeClasses", Type.PATH, "unset", Category.TEST, "Development runs: directory of the compiled runtime classes (coremod patches read them)."),
    /** 1.20.1: keeps the datagen code of a jar in place to measure its unresolved references. */
    KEEP_DATAGEN("legacyconnector.keepDatagen", Type.FLAG, "false", Category.DEBUG, "1.20.1: keeps the datagen code of a jar in place to measure its unresolved references."),
    /** Coremod hook probe prints only the hook sites, one line each. */
    PROBE_SITES("legacyconnector.probe.sites", Type.FLAG, "false", Category.TOOL, "Coremod hook probe prints only the hook sites, one line each."),
    /** 1.2.5: writes the unresolved names of the jar translation to this file. */
    MC125_UNRESOLVED("legacyconnector.mc125.unresolved", Type.PATH, "unset", Category.DEBUG, "1.2.5: writes the unresolved names of the jar translation to this file."),
    /** NeoForge version the 1.20.1 API verifier reports against. */
    TARGET_NEO_FORGE_VERSION("legacyconnector.targetNeoForgeVersion", Type.STRING, "unknown", Category.TOOL, "NeoForge version the 1.20.1 API verifier reports against."),
    /** false: the offline check skips the resource check. */
    CHECK_ASSETS("legacyconnector.check.assets", Type.STRING, "unset", Category.TOOL, "false: the offline check skips the resource check."),
    /** false: the offline check treats the jars as plain mods (no library bridges). */
    CHECK_BRIDGES("legacyconnector.check.bridges", Type.STRING, "unset", Category.TOOL, "false: the offline check treats the jars as plain mods (no library bridges)."),
    /** Mods folder whose 1.12.2/api jars the offline check uses as API libraries of native mods. */
    CHECK_API_LIBRARIES("legacyconnector.check.apiLibraries", Type.PATH, "unset", Category.TOOL, "A mods folder: the jars of its 1.12.2/api folder are API libraries in the offline check, as with their native mods installed."),
    /** A jar of the installed game's classes, for the offline tools: mixin repairs that read a method's locals use it instead of the installation. */
    GAME_JAR("legacyconnector.gameJar", Type.PATH, "unset", Category.TOOL, "A jar of the game's classes for the offline tools, instead of the installed one."),
    /** true: the offline check runs the set's coremod class transformers over the jars' classes. */
    CHECK_COREMODS("legacyconnector.check.coremods", Type.STRING, "unset", Category.TOOL, "true: the offline check runs the set's coremod class transformers over the jars' classes."),
    /** File the offline check writes its result to as JSON. */
    CHECK_JSON("legacyconnector.check.json", Type.PATH, "unset", Category.TOOL, "File the offline check writes its result to as JSON."),
    /** Directory the offline check keeps the translated jars in. */
    CHECK_KEEP("legacyconnector.check.keep", Type.PATH, "unset", Category.TOOL, "Directory the offline check keeps the translated jars in."),
    /** Compiled runtime classes the offline check indexes the layer's own classes from (members a stand-in lacks are reported as missing). */
    CHECK_LAYER_CLASSES("legacyconnector.check.layerClasses", Type.PATH, "unset", Category.TOOL, "Compiled runtime classes the offline check indexes the layer's own classes from."),
    /** File with one jar path per line: the offline check translates and rates only these jars of its set. */
    CHECK_RATE("legacyconnector.check.rate", Type.PATH, "unset", Category.TOOL, "File with one jar path per line: the offline check translates and rates only these jars of its set."),
    /** -q: the offline check does not print the link report. */
    CHECK_QUIET("legacyconnector.check.quiet", Type.STRING, "", Category.TOOL, "-q: the offline check does not print the link report."),
    /** Vanilla jar of the offline check. */
    CHECK_VANILLA_JAR("legacyconnector.check.vanillaJar", Type.PATH, "unset", Category.TOOL, "Vanilla jar of the offline check."),
    /** false: the offline check skips the bytecode verification. */
    CHECK_VERIFY("legacyconnector.check.verify", Type.STRING, "unset", Category.TOOL, "false: the offline check skips the bytecode verification."),
    /** true: a non-zero exit code when the bytecode verification finds anything (CI). */
    CHECK_VERIFY_FAIL("legacyconnector.check.verify.fail", Type.STRING, "unset", Category.TOOL, "true: a non-zero exit code when the bytecode verification finds anything (CI)."),
    /** 1.20.1 gap analyzer: comma list of API package prefixes of libraries assumed to exist natively on 1.21.1. */
    GAP_ASSUME_NATIVE("gap.assumeNative", Type.STRING, "unset", Category.TOOL, "1.20.1 gap analyzer: comma list of API package prefixes of libraries assumed to exist natively on 1.21.1."),
    /** 1.20.1 gap analyzer: also analyzes nested jars that are native library builds. */
    GAP_KEEP_NATIVE_LIBS("gap.keepNativeLibs", Type.FLAG, "false", Category.TOOL, "1.20.1 gap analyzer: also analyzes nested jars that are native library builds."),
    /** 1.20.1 gap analyzer: native 1.21.1 jars (or folders of them) installed beside the set; overrides the automatic detection. */
    GAP_NATIVE_MODS("gap.nativeMods", Type.STRING, "unset", Category.TOOL, "1.20.1 gap analyzer: comma list of native 1.21.1 jars or folders installed beside the set, instead of the automatic detection (native mod jars among the targets, the parent of a version folder such as mods/1.20.1/, native jars among the surveyed ones). A 1.20.1 library is taken as replaced only when its native build is among them, otherwise it is translated as the fallback its callers link against."),
    /** 1.20.1 gap analyzer: a list file (one jar per line) of the game's runtime class path, indexed as present (the gap tasks write it). */
    GAP_RUNTIME_CLASSPATH("gap.runtimeClasspath", Type.PATH, "unset", Category.TOOL, "1.20.1 gap analyzer: a list file (one jar per line) of the game's runtime libraries (FML, mergetool, NeoForge's libraries), indexed as present; the gap tasks write it from the dev client's class path."),
    /** 1.20.1 gap analyzer: threads translating the jars (-Dgap.translate); 0 = half the cores, at least 1. */
    GAP_THREADS("gap.threads", Type.INT, "0", Category.TOOL, "1.20.1 gap analyzer: threads that translate the jars in parallel with -Dgap.translate (0 = automatic: half the cores, at least 1, so other games and builds on the machine keep the rest)."),
    /** 1.20.1 gap analyzer: rows per list in the report. */
    GAP_LIMIT("gap.limit", Type.INT, "400", Category.TOOL, "1.20.1 gap analyzer: rows per list in the report."),
    /** 1.20.1 gap analyzer: Forge version named in the report heading. */
    GAP_MC("gap.mc", Type.STRING, "1.20.1", Category.TOOL, "1.20.1 gap analyzer: Forge version named in the report heading."),
    /** 1.20.1 gap analyzer: the real shim index, so facade classes get their in-game names. */
    GAP_SHIM_INDEX("gap.shimIndex", Type.PATH, "unset", Category.TOOL, "1.20.1 gap analyzer: the real shim index, so facade classes get their in-game names."),
    /** 1.20.1 gap analyzer: lists the soft-linked references per jar. */
    GAP_SOFTLIST("gap.softlist", Type.FLAG, "false", Category.TOOL, "1.20.1 gap analyzer: lists the soft-linked references per jar."),
    /** 1.20.1 gap analyzer: prints each jar's translation notes that start with this text ("Loss: " lists every loss). */
    GAP_NOTES("gap.notes", Type.STRING, "unset", Category.TOOL, "1.20.1 gap analyzer: prints each jar's translation notes that start with this text (\"Loss: \" lists every loss)."),
    /** 1.20.1 gap analyzer: second SRG table whose names win (experimental 1.19.2). */
    /** Offline chain experiments (stage C): the Forge version of the jars the gap tool translates; its stages run in order. */
    GAP_SOURCE("gap.source", Type.STRING, "1.20.1", Category.TOOL, "Gap analyzer/transformer: source version of the jars (1.20.1; 1.19.2 runs stage C then D, offline only)."),
    GAP_SRG_OVERLAY("gap.srgOverlay", Type.PATH, "unset", Category.TOOL, "1.20.1 gap analyzer: second SRG table whose names win (experimental 1.19.2)."),
    /** 1.20.1 gap analyzer: runs the jars through the real 1.20.1 transformer first. */
    GAP_TRANSLATE("gap.translate", Type.FLAG, "false", Category.TOOL, "1.20.1 gap analyzer: runs the jars through the real 1.20.1 transformer first."),
    /** 1.20.1 gap analyzer: directory to keep the translated jars in. */
    GAP_TRANSLATED_DIR("gap.translated.dir", Type.PATH, "unset", Category.TOOL, "1.20.1 gap analyzer: directory to keep the translated jars in."),
    /** Offline tools (gap analyzers, offline check): folder their temporary folders go in (default: java.io.tmpdir). */
    TOOL_TMP("legacyconnector.tmp", Type.PATH, "unset", Category.TOOL, "Offline tools (gap analyzers, offline check): folder their temporary folders go in (default java.io.tmpdir; the Gradle property -PlcTmp or the environment variable LEGACYCONNECTOR_TMP sets it and java.io.tmpdir)."),
    /** Offline tools: keep their temporary folders when they finish (deleted by default, on success and on failure). */
    TOOL_TMP_KEEP("legacyconnector.tmp.keep", Type.FLAG, "false", Category.TOOL, "Offline tools: keep their temporary folders when they finish (by default they are deleted, on success and on failure)."),
    /** 1.20.1 mixin survey: number of samples per target. */
    SURVEY_SAMPLE("survey.sample", Type.INT, "30", Category.TOOL, "1.20.1 mixin survey: number of samples per target."),
    /** 1.20.1 mixin triage: directory with the rename tables. */
    TRIAGE_TABLES("triage.tables", Type.PATH, "unset", Category.TOOL, "1.20.1 mixin triage: directory with the rename tables."),
    /** Directory of the real 1.2.5 archives the corpus detection test reads. */
    MC_CORPUS("mc.corpus", Type.PATH, "unset", Category.TEST, "Directory of the real 1.2.5 archives the corpus detection test reads."),
    /** Directory of the jars of the placement regression test. */
    MC_ISSUE312("mc.issue312", Type.PATH, "unset", Category.TEST, "Directory of the jars of the placement regression test."),
    /** Toggle: the stand-in mods embedded in the distributable jar (false turns them all off). */
    STANDINS("legacyconnector.standins", Type.TOGGLE, "true", Category.COMPAT, "Toggle: the stand-in mods embedded in the distributable jar (false turns them all off)."),
    /** Development runs: folder the stand-in mod jars are read from (there is no distributable jar to embed them). */
    STANDINS_DIR("legacyconnector.standinsDir", Type.PATH, "unset", Category.TEST, "Development runs: folder the stand-in mod jars are read from (there is no distributable jar to embed them)."),
    /** Directory of the real 1.2.5 archives of the bridge corpus test. */
    MC125_CORPUS("mc125.corpus", Type.PATH, "unset", Category.TEST, "Directory of the real 1.2.5 archives of the bridge corpus test.");

    /** How the value is read. FLAG: true only for the text "true"; TOGGLE: on unless the text is "false". */
    public enum Type { FLAG, TOGGLE, INT, LONG, STRING, PATH }

    /** What the switch is for. INTERNAL ones are set by the loader for the runtime. */
    public enum Category { DEBUG, TEST, PERF, COMPAT, WORKAROUND, INTERNAL, TOOL }

    private final String property;
    private final Type type;
    private final String defaultText;
    private final Category category;
    private final String description;

    LoaderFlags(String property, Type type, String defaultText, Category category, String description) {
        this.property = property;
        this.type = type;
        this.defaultText = defaultText;
        this.category = category;
        this.description = description;
    }

    public String property() { return property; }
    public Type type() { return type; }
    public String defaultText() { return defaultText; }
    public Category category() { return category; }
    public String description() { return description; }

    /** Whether the feature is on, as {@link Type} says: a FLAG only for the text "true", a TOGGLE unless the text is "false". */
    public boolean on() { return type == Type.TOGGLE ? !"false".equals(get()) : Boolean.getBoolean(property); }

    /** {@code System.getProperty}: the value, or null when unset. */
    public String get() { return System.getProperty(property); }

    public String get(String def) { return System.getProperty(property, def); }

    /** {@code Integer.getInteger}: null when unset or not a number. */
    public Integer getInt() { return Integer.getInteger(property); }

    public int getInt(int def) { return Integer.getInteger(property, def); }

    public long getLong(long def) { return Long.getLong(property, def); }

    public void set(String value) { System.setProperty(property, value); }

    public void clear() { System.clearProperty(property); }

    /** For {@link #VANILLA_JAR}: the value of the property of one legacy version, e.g. {@code legacyconnector.vanilla1122}. */
    public String getFor(String suffix, String def) {
        return System.getProperty(property.replace("<mc>", suffix), def);
    }

    /** The value when the switch is set and differs from its default, else null. */
    public String nonDefaultValue() {
        String v = System.getProperty(property);
        return v == null || v.equals(defaultText) ? null : v;
    }

    /** "name=value, ..." for the switches set to something other than their default (internal ones left out); empty when none. */
    public static String nonDefaultSummary() {
        StringBuilder sb = new StringBuilder();
        for (LoaderFlags s : values()) {
            if (s.category == Category.INTERNAL) continue;
            String v = s.nonDefaultValue();
            if (v == null) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(s.property).append('=').append(v.length() > 80 ? v.substring(0, 77) + "..." : v);
        }
        return sb.toString();
    }
}
