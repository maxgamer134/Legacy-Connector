# Development

Building and testing Legacy Connector. Back to [Home](Home.md).

`JAVA_HOME` can be a JDK 21 or a JDK 25: the build compiles with the one it finds there. The classes are for Java 21 either way, and the game, the
tests and the helper tools run on a Java 21, which Gradle finds on the machine or downloads. With another JDK that Gradle can run on, a JDK 21 compiles.

```sh
./gradlew build                 # runtime mod + loader (also builds the distributable jar)
./gradlew test                  # self-contained unit tests; no local mod corpus is required
./gradlew actualModTest         # opt-in JUnit checks against locally supplied original jars
./gradlew bundleJar             # single distributable jar: build/dist/legacyconnector-<ver>.jar, the ONLY jar for a mods folder
                                # (build/libs/*-runtime-only.jar has no loader: every legacy mod is then rejected as built for an old Minecraft)
./gradlew runClient             # dev client, mods from run/mods
./gradlew runServerTest         # headless smoke test with run-servertest/mods; the fixture mod self-tests and stops
LEVELTYPE=biomesoplenty:biomesop tools/dev/run-subset.sh biomesoplenty   # same, in a mod's world type
tools/dev/run-subset.sh hbm thaumcraft     # server test over a few mods only, with the
                                # block/item/entity self tests; the whole corpus takes minutes
PARTS=blocks,entities tools/dev/run-subset.sh hbm   # only those self tests (-PselfTestParts=... on runServerSubTest): skips the
                                # dimension, worldgen and village tests, about 6 of the 11 minutes of a pack run
./gradlew runClientTest         # client smoke test (run-clienttest, mods linked from run/mods): reports per mod
                                # which models show the missing texture, then quits
tools/dev/run-screenshot-test.sh agricraft appliedenergistics   # graphical test: creates a world (WORLDTYPE=biomesoplenty:biomesop
                                # for BoP), builds block/item showcases, writes screenshots to run-screenshots/shots
SCENARIO=village tools/dev/run-screenshot-test.sh witchery agricraft   # flies over the nearest village (legacy village components)
SCENARIO=gui MODS=rftools tools/dev/run-screenshot-test.sh rftools mcjtylib   # right-clicks each block of the mods and
                                # screenshots the screens that open (custom GUIs); SCENARIO=portal tests a Twilight Forest portal
SCENARIO=machines WORLD=minecraft:flat tools/dev/quick-shots.sh   # machine audit: every recipe category whose machine is a legacy
                                # block (or placed by a legacy placer item) is placed, fed a recipe it accepts through the item/fluid
                                # capabilities, powered (energy capability, coal, water, shaft power and per-element energy through the
                                # machine's own receiver methods) and run at tick rate 200, 16 machines side by side per batch
                                # (-Dlegacyconnector.machineAuditBatch); one MACHINE TEST PASS/MANUAL/OTHER/SUPPLY/FAIL line each, its GUI photographed.
                                # The recipes come from the viewer's data; the machine's own slots and tanks say which it takes. One that
                                # makes nothing starts over, up to four times: with what its slots ask for besides the recipe (a capacitor,
                                # fuel), then with other recipes. OTHER = made something its recipe does not list, SUPPLY = the category
                                # only names something the machine uses up
                                # MACHINE_AUDIT_LIST=1 lists the categories only, MACHINE_AUDIT_MODS=ns,... and MACHINE_AUDIT_ONLY=item ids narrow it
CLIENTS=3 tools/dev/every_content.sh --jars <pack jars> --native <recipe viewer...> --out <results>   # one client per mod with only
                                # what it needs, several side by side, each through everything the mod adds: every item stack in open
                                # double chests, armour and tools on armour stands, every block with its screen, every machine, every item
                                # used once. Finished mods are skipped on a rerun; --plan lists the clients, --only a,b narrows, --report
                                # prints the table. A block's screen that no recipe category names is listed (screens_without_recipes)
tools/dev/docker-headless.sh run-screenshot-test.sh ...        # same, inside a Linux container with a virtual display
                                # (Xvfb + Mesa; needs `colima start`), so no window opens on the desktop;
                                # also works for run-client-test.sh
tools/dev/session.sh start <jar fragments>   # one long-lived headless client you drive without restarting it:
tools/dev/session.sh send cmd "legacyconnector dim 7"   # run a command / open GUIs / `mouse x y` / `click x y` / `useitem` / `inv` / `info` ...
tools/dev/session.sh shot name                 # screenshot -> ~/.cache/legacyconnector-docker/work/run-screenshots/control/out/name.png
tools/dev/survey.sh <namespace> <name>         # places every block of a mod on a sky platform and screenshots it
./gradlew checkLegacyMod -PlegacyJar=/path/a.jar,/path/b.jar   # e.g. every jar in test-mods/
                                # translate offline as one modset, list unlinkable references,
                                # generate + JVM-verify the synthesized API (no game launch)
                                # 1.13.2 to 1.20.1 jars: a game member the mod uses that is not open to it is unresolved too (AccessCheck)
```

Local builds use `<base>-snapshot.<UTC timestamp>` for the distributable JAR and the NeoForge mod version, for example
`legacyconnector-0.5.2-snapshot.20261126T061500Z.jar`. Pass `-Pmod_version=0.5.2` to `bundleJar` to use that exact version.

### Downloads the build reads

The old Forge and MCP archives, Mojang's published names and the Ornithe, Babric and Fabric name tables are listed in `gradle/pinned-downloads.tsv`, each
with its SHA-256 and the servers that have those very bytes. `gradle/pinned-downloads.gradle` fetches a file when a task first needs it (four rounds over its
servers, with pauses), checks it and keeps it in `<Gradle user home>/legacyconnector-downloads`, shared by all checkouts; `-PdownloadsDir=<dir>` or
`LEGACYCONNECTOR_DOWNLOADS` names another folder. One file that cannot be had does not keep the others from being fetched, and the error names each one and
what its servers answered. They are not Gradle dependencies because Gradle keeps a "not found" for a file of a module it knows for 24 hours
(`DEFAULT_MISSING_ARTIFACT_RULE` in `DefaultCachePolicy`, Gradle 9.9.0), also in a cache saved by a CI job.
`./gradlew :loader:fetchPinnedDownloads` fetches all of them. On GitHub the action `.github/actions/pinned-downloads` keeps them in a cache of their own,
whose key is the list. They are never committed or published.

`bundleJar` fails when it cannot make a name table of `tools/release/name-tables.txt`. For a local jar while a server is down, `-PallowMissingTables` goes on
without the tables of Minecraft 1.0 to 1.3.2, 1.4 to 1.4.6, 1.5, 1.5.1 and 1.6.1 to 1.6.3 and warns about each. `python3 tools/release/check_tables.py <jar>`
checks any jar; the nightly, release and store workflows run it before they publish.

Normal `test`, `check` and `build` exclude JUnit tests tagged `actual-mod`. These checks run only through
`actualModTest`; unavailable local fixtures are reported as skipped. This task deliberately does not cache results because
it discovers developer-supplied archives and translated jars dynamically.

The current original-jar checks use the sibling `Minecraft Beta 1.7.3 Mods Archive - 1000+ Mods` directory for audio,
translated Mo' Creatures/More Creeps fixtures under `run-b173-single/` for renderer capture, and
`build/devtools/b1.7.3/client.jar` for Beta model comparisons. None of these files is required by the normal build or shipped
in the repository. The `testmods` fixture jar is generated from the API stubs and Forge/MCP metadata resolved by Gradle;
`build/devtools/legacy-1.7.10.sig` is not a build prerequisite.

In-game self-tests under the runtime sources are compiled normally, but execute only when their self-test flag is enabled.
The explicit server test tasks enable `legacyconnector.entitySelfTest`; ordinary builds do not launch them.

Development commands (operator, any world): `/legacyconnector mods` lists the loaded legacy mods;
`/legacyconnector dim list|<id> [pos]` switches to a legacy dimension; `/legacyconnector gui <mod> <id> [pos]` opens a mod
GUI by its `IGuiHandler` id; `/legacyconnector place <block> [meta]`, `give <item> [meta] [count]` and `spawn <entity> [count]`
create legacy content with metadata; `/legacyconnector list <blocks|items|entities> <mod>` prints a mod's ids; `/legacyconnector biome <id>` jumps to a legacy biome; `/legacyconnector inspect`
describes the block or entity you look at (legacy class, metadata, tile entity, render type). Ids tab-complete.

Project layout:

| Path | What |
|---|---|
| `loader/` | FML locator service: jar inspection, translation, linking, API synthesis, caching, report |
| `src/main/java/legacyconnector/v1_7_10/` | 1.7.10 shim (legacy package names, relocated) |
| `src/main/java/org/kylebeep/legacyconnector/` | runtime: bootstrap, bridges to NeoForge, JDK/library compat, synth runtime |
| `testmods/` | fixture mod compiled against legacy API stubs, built like a real 2014 jar |
| `tools/` | developer scripts: reference data download, signature/hierarchy extraction, API lookup, shim hierarchy audit |
| `tools/docker/`, `tools/dev/` | headless-display container image; dev test scripts (subset server test, client/screenshot tests) |
| `test-mods/` | (not committed) local corpus of real legacy mods for `checkLegacyMod` / `runServerTest` |

Reference data (MCP mappings, Forge userdev sources, Mojang client jars) is downloaded into `build/devtools/` by
`tools/fetch_devtools.sh` and the extraction scripts; none of it is committed. Only class names and supertypes
(`hierarchy.txt`) and MCP name tables are shipped.

To regenerate the 1.7.10 hierarchy data:

```sh
tools/fetch_devtools.sh
python3 tools/extract_legacy_signatures.py 1.7.10   # needs build/devtools/mojang/client-1.7.10.jar
python3 tools/extract_legacy_hierarchy.py 1.7.10
```

## Test workflow notes

- `./gradlew compileJava` is the compile check. It is incremental (a change recompiles the changed sources and what depends on them):
  javac's output (`build/classes/java/main`) stays as compiled, and `widenShimClasses` copies it to `build/classes/java/widened` and makes
  the shim public and non-final there (`ShimAccessWidener`); that copy is the main source set's classes (runs, jars, the shim index).
  The widening is incremental too (`build/widen-state.txt`): while the widener's own classes are unchanged, only the changed (by content: javac rewrites unchanged classes too) and added
  class files are copied (removed ones deleted), and `ShimAccessWidener --incremental` widens them plus every class they can affect: its
  subclasses (event constructors read the superclass chain) and the shim classes with a legacy field of their type. A changed widener or a
  missing state widens everything again. "The widener's own classes" are the ones `ShimAccessWidener` reaches (class references followed
  through the loader jar and its libraries) plus the MCP tables it reads, hashed by content, so other loader changes (forward tables,
  passes) keep the incremental path.
  A test that needs the widened game cannot run against the plain merged jar: it fails with `IncompatibleClassChangeError: ... cannot inherit from final class` (run it through Gradle).
  `--rerun` forces a full recompile, needed only if the incremental state is suspect. Then
  `./gradlew generateShimIndex`, which catches "phantom field access" errors: shim code must read legacy fields that exist only as virtual
  fields through the `mcc$get$`/`mcc$set$` accessors.
  `widenShimClasses` opens only the class files whose size or time changed since its last run (`build/widen-state.txt`); delete that file to have all read again.
- The runtime and loader tests run in two JVMs each (`maxParallelForks`, capped by `--max-workers`; `-PtestForks=N` changes it): a
  test class always stays in one JVM, so a test must not share a fixed file with another class.
- `./gradlew checkShimMembers` (part of `check`) compares the public/protected members of the shim with `tools/dev/shim-members.txt.gz`:
  members may be added, never silently removed or changed (name, descriptor, static or instance), because a mod that linked against one turns
  into an unresolved reference (`gap_shim` in the probe). Accept an intended removal or record additions with
  `python tools/dev/check_shim_members.py --update` and say so in the commit.
- `tools/dev/run-corpus.sh [dir]` runs the server self test over a whole directory of jars. Run only one server at a time and never compile
  while one runs.
- Translation results are cached per jar and mod set (`run-*/.legacyconnector/cache`). The key holds the loader build id (the compiled
  loader plus every table under `loader/src/main/resources/legacyconnector`, so a new call, class or library row re-translates too), the runtime's
  digest and the shim index digest, so a rebuilt loader, linker, stubber or shim re-translates by itself and no cache has to be deleted by
  hand. Unused entries are pruned. Translation reads only the runtime classes that legacy coremods patch against
  (`LegacyCoreModTransformers.ShimLoader`) besides the shim index, so a translating launch records those entries in
  `cache/runtime-reads.txt` (`RuntimeReads`; a union over mod sets, kept by the pruning) and later launches hash just those entries, from the
  embedded runtime jar in a game ("runtime keyed on the N class files legacy coremods read") or from the build folders in a development run
  ("development runtime keyed on ..."), tens of ms. A new build that changes none of them and no shim member keeps every cached jar (before,
  every game build re-translated all legacy jars, about 2 minutes for an 85-jar pack). Without the list (a new cache folder) the whole
  embedded jar is hashed, or in a development run the `legacyconnector%%<dir>` entries of `fml.modFolders` ("development runtime hashed",
  about 1.3 s); the launch that writes the list and the one after it translate again, once. Versions without legacy coremods (1.20.1) leave
  the runtime part out of their keys: their translation reads no runtime class file.
- **1.20.1 translations are cached per jar, not per mod set.** Their key holds the jar and the launch-wide inputs (`SetAnswers1201.launchKey`: bridges,
  side, renamed ids, side-by-side plan, library fallback roots, aliases) but not the bytes of the other jars. What the translation asked about the rest of
  the set is written beside it as `<entry>.deps.txt` (`TranslationDeps`): each class of another legacy jar it looked up (with the jars that define it),
  what the other jars' mixins add to a class (`PeerMixins`), each question to the native 1.21.1 mods (`NativeClasses1201`), each dependency it kept
  required. A later launch reuses the entry while every answer is the same, so changing, adding or removing a mod re-translates only the jars that used it
  ("X is translated again: what it used of the mod set changed (...)"). `SetAnswers1201` gives the answers without reading the jars' code (what it needs of
  it is kept in `cache/mixin-facts/` and `cache/runtime-providers/`) and says for each kind why its answer is complete. **A new question about the set needs
  a kind there**: read by name and record it; walking the peer map marks the translation `whole`, and it is then valid for the unchanged set only (until
  2026-12-23 every translation was, so one changed jar translated the pack again). `-Dlegacyconnector.translationDeps=false` keys every translation on
  the whole set. Check with `tools/CacheCheck1201` (loader): it plays launches on a list of jars offline; an entry reused after a change has to equal the one
  an empty cache gives, byte for byte. The shared cache (`LEGACYCONNECTOR_SHARED_CACHE`) carries the dependency file; `tools/dev/corpus_run_1201.py` points
  every start and shard at one shared cache (`--shared-cache`, default `legacyconnector-corpus-cache` in the temp folder), since its run folders are wiped
  per start.
  That file and `<entry>.synth.txt` are removed before a jar is written over an older translation and written again last, so a start that is broken off half way
  leaves an entry that is translated again. `coremod-lists-<mc>.txt` names the mod set the coremod lists beside it belong to (`CoremodLists`); for another set they
  are written again, also when every translation is there.
- **1.7.10 and 1.12.2 translations are cached per jar too** (with the versions hosted as those; 1.4.7 to 1.6.4 stay tied to the whole set, their name
  tables walk it). The difference to 1.20.1 is where the answers come from: legacy coremods change the classes of every jar and may look at anything, the
  list of installed files included, so nothing is assumed about them. The second line of the dependency file (`set`) names the mod set and the runtime
  classes the entry was last found right for. The same set at the next start: accepted at once, nothing is read. Another set: the jars are read and
  the coremods run over their classes as for a translation, and `SetAnswersHosted` compares what came out: the jar's own classes (`self`), each class of
  another jar it looked up (`peer`), names it asked for (`SetView`), installed mods, classes of other legacy versions. Only the translation itself is saved
  then, for every jar whose answers are all the same; the entry is noted for the new set. In shared code a new look at the set goes through `SetView`,
  `TranslationDeps.asked` or `TranslationDeps.record`, with its answer in `SetAnswersHosted` or `LegacyJarTransformer.answer`. The shared cache and the
  donors' copies keep the whole set in their names. Other versions served by an active legacy coremod API are part of the fast-path key: both the
  transformer code and references from its peers can change how it patches this version's classes. So are the access transformers of all jars and, while
  calls between versions are bridged, the jars of the other families: a bridged call is written after what the called class declares. Check with
  `tools/dev/perf/translation-changes.sh <jars> <mc> <heap> <step ...>`: it takes jars out,
  puts them back or changes them, starts a server with the cache as it was left and with an empty one, and compares the two caches byte for byte.
- **API-only libraries beside native 1.12.2 replacements.** Put the original Forge 1.12.2 API jar under `mods/1.12.2/api/` and set
  `mods.alias.<legacy-id>=<native-id>` in `config/legacyconnector.properties` (for example, `mods.alias.tconstruct=modernfoundry`). The
  loader isolates classes under each declared mod's main package, strips Forge entrypoint/config annotations, and exposes the original
  API under relocated package names to legacy callers while the native mod owns runtime content. Duplicate legacy mod jars take precedence
  and disable the API-only copy. Keep these source jars user-supplied; do not commit them. This is a linkage/API bridge: content callbacks,
  native data formats and behavior still need explicit adapters and runtime verification.
- **Shared translation cache (optional, off by default).** Worktrees that run the same suites each retranslate the same jars. Set
  `LEGACYCONNECTOR_SHARED_CACHE=<dir>` (or `-Dlegacyconnector.sharedCache=<dir>`; `build.gradle` forwards the variable to every game run, so
  `verify.sh`, `run-subset.sh` and `quick-shots.sh` pick it up) and a local cache miss is first looked up there by the full 256-bit key (jar bytes, mod-set digest,
  loader build id, runtime and shim index digests, side, 1.2.5 hosting, and the compat/workaround/debug switches set to a non-default value); a
  local translation is published there. An entry is a directory `<key>/` with the translated jar, its `.synth.txt`/`.links.txt`/`.risk.txt` and a manifest of
  sizes and SHA-256 hashes; it is built under a `.tmp-` name and renamed into place atomically, never overwritten, verified on every read (a corrupt entry is
  logged and ignored) and restored by hard link when the volume allows it, else copy. A jar whose own legacy coremod runs also carries the mod set's coremod lists of its version
  (`coremod-hooks-<mc>.txt`, `coremod-structure-`, `coremod-swaps-`, `coremod-state-`, written only while the coremods load during a translation, read by the run time's
  `CoremodSites` and class swaps) and a `coremods` marker; a fetch puts them back beside the folder's own lists. An entry published before 2026-12-21 lacks the
  marker, and such a jar is translated locally instead (a hit there would have left the coremod's hooks out). Processes of several worktrees can share one directory (no lock is held
  while translating; the loser of a race discards its copy). Publishing runs on one low-priority background thread, so the game does not wait for the copy (after a loader
  rebuild every jar of a big pack is published again, which took about a minute in line); a launch that ends first leaves only `.tmp-` folders, which readers ignore.
  The log has one line per hit and publish and a summary line (`shared cache ...: N hit(s), M miss(es), K published`, plus the count still publishing)
  after the translation. The directory only grows: delete it to reset. To measure the gain: run one suite in worktree A, then the same suite in worktree B (both with the variable set); B logs hits instead of `translated ...` lines.
- **Class-only cache** (`perf.classOnlyCache`, on by default; `-Dlegacyconnector.classOnlyCache=false` or `-PclassOnlyCache=false` writes whole
  jars). A translated jar in `.legacyconnector/cache` keeps what the layer wrote: every class (also the few it left unchanged, so the split
  package resolver, the audits, coremod evidence and donors keep reading one file), every file it generated or changed, and all of `META-INF`.
  The files it took over byte for byte from the user's jar are left out and listed in `META-INF/legacyconnector/original-files.tsv` (CRC, size,
  name); `LegacyJarTransformer.write` decides while the bytes are in memory (`OverlayJars.servedByOriginal`). The game reads one mod from
  both files: `OverlayJars.contents` builds FML's `JarContents` from the translated jar first and the user's jar second, with a union
  filesystem filter that lets through only the listed files of the user's jar and their folders (two hash-set lookups); the translated jar is
  the mod file's primary path. So the user's classes, manifest, signature files and anything the layer dropped stay hidden. The user's jar is
  only read: never modified, moved or copied.
  - Renamed files: a file the layer only renamed (1.7.10's asset folders and file names written in lower case) is matched by its bytes
    (a same-named-but-for-case file first) and listed with the original's name (a fourth column in the index). `RenamedFiles`, a small
    read-only filesystem, shows those files under their new names, read from the user's jar; it is the union's third base path. The old
    name stays hidden.
  - Kept whole: a jar whose code asks for its own file (`ModContainer.getSource`, `FMLPreInitializationEvent.getSourceFile`,
    `ModCandidate.getModContainer`, `ProtectionDomain.getCodeSource`, `IModFile`/`ModFile.getFilePath`, `SecureJar.getPrimaryPath`, Guava
    `ClassPath.from`) or opens a resource's URL with `FileSystems` by URI: it may open the file as a zip and
    list it. Also kept whole: donors, jars inside the layer's own folder (unpacked
    folder mods, nested jars), and a jar that would save under 64 KiB. A file stays in the translated jar when it sits in a folder with
    classes (data files move with their package), the original holds its name twice, or the zip filesystem would spell the name differently.
  - Validity: the cache key already holds the jar's content digest. On top of that, each launch checks every listed file's CRC and size in
    the user's jar's central directory (`OverlayJars.matches`); a missing or changed jar translates again ("files it reads from ... changed").
    The pairing is taken from the jar found at launch, so a Prism instance copy, another drive or a shared-cache entry (hard links and pruning
    unchanged) all work with their own copy. Turning the switch off translates the overlays again, whole; split copies are keyed on their
    inputs' size and time, so they follow.
  - Runtime code that opens a translated jar as a zip goes through `core/TranslatedJars.open` (a `ZipFile` that joins both, from
    `legacyconnector.overlayOriginals` set by the loader): texture modernizer, modern leaves, the legacy `FileResourcePack`, 1.12.2 add-on
    advancements. `LegacyMod.file()` (addon API) answers the installed jar for such a mod. Known limit: Guava `ClassPath.from` over the
    legacy jars (`GuavaCompat`) lists the classes and changed files of other mods' class-only jars, not their unchanged resources (they
    still load by name); the scanning jar itself is kept whole.
  - Legacy code that opens ANOTHER mod's file by path (`ModFile`/`IModFile.getFilePath`, `SecureJar.getPrimaryPath`, a code source: Patchouli 1.16
    walking every mod's `data/<id>/patchouli_books`, KubeJS 1.16 reading every mod's `kubejs.plugins.txt`) sees that mod whole:
    `FileSystems.newFileSystem` (path and `jar:` URI forms), `new ZipFile` and `new JarFile` in legacy jars go to `compat/jdk/ModJarFiles`
    (`JavaCompatRedirects` for 1.12.2 and older, `java/` rows of `forward/1.20.1/mc-calls.tsv` for 1.16.5 to 1.20.1). For a class-only
    translation it answers the same union the game reads (`OverlayJars.fileSystem`, listing absolute folders as absolute paths like the
    JDK's zip filesystem), `TranslatedJars.open`/`openJar`; any other file opens as before. Not covered: a raw byte stream of the jar
    (`JarInputStream` over `Files.newInputStream`); none of the ATM 6 jars reads another mod's file that way.
  - Resource URLs: `compat/jdk/ResourceCompat` turns the `union:` URL of a resource into a `jar:file:` URL into the file that holds it, the
    translated jar or, for an unchanged file, the user's jar (under its name there). Mods branch on the scheme and refuse `union`. Only a
    resource neither file holds keeps its `union:` URL. `JarURLConnection.getJarFile()` on a class-only jar answers the joined jar. Tests: `ResourceCompatClassOnlyTest`, `ResourceCompatUnionEntryTest`, `OverlayJarsListsByUrlTest`. Up to 1.16.5
    Forge gave `modjar://<mod id>/<path>`; a class of such a jar that names `modjar` gets the old scheme and mod id as answers and may open such an address
    (`ModJarUrls1165Pass`, `compat/jdk/ModJarUrls`), every other class keeps the `jar:file:` one.
  - `sun.misc.Unsafe` methods the JDK removed go to `compat/jdk/UnsafeCompat` (`JavaCompatRedirects`): `fieldOffset` (Java 11), `defineClass`
    (Java 11; the loader's own `defineClass` through the trusted lookup, as Objenesis and cglib bundled in a mod call it, Valkyrien Skies) and
    `defineAnonymousClass` (Java 17; a hidden class of the host). A null loader (the bootstrap loader) and constant pool patches are refused
    with an exception. Tests: `UnsafeCompatTest`, `JavaCompatRedirectsTest`.
  - Tests: `ClassOnlyTranslationTest` (loader: a texture from the original, a class from the translation, through the real union
    filesystem), `SplitPackageResolverTest`, `TranslatedJarsTest` (runtime), `ModJarFilesTest` (runtime: a library opening another mod's
    class-only file by path finds its unchanged data files), `ModJarFileRows1201Test` (loader).
  - Measured 2026-12-18 (compressed bytes in the cache; "overlay" is what the class-only cache keeps):

    | Set | translated jars | unchanged resources | changed or generated resources | classes | overlay | saved |
    |---|---|---|---|---|---|---|
    | 1.7.10, 39 jars (Modrinth top content mods) | 211.2 MiB | 109.1 MiB | 61.8 MiB | 31.7 MiB | 93.6 MiB | 56 % |
    | 1.12.2, 189-jar corpus | 530.7 MiB | 382.5 MiB | 24.2 MiB | 89.2 MiB | 116.3 MiB | 78 % |
    | 1.19.2, ATM8 pack, 356 jars | 761.8 MiB | 495.1 MiB | 46.2 MiB | 125.3 MiB | 177.9 MiB | 77 % |
    | 1.20.1, ATM9 slice, 132 jars | 357.4 MiB | 256.9 MiB | 13.8 MiB | 46.6 MiB | 64.7 MiB | 82 % |

    Most of 1.7.10's "changed" resources were byte-identical files the layer only renamed (lower-cased asset folders); since the rename map
    they are read from the user's jar too: the 1.7.10 set (42 jars matched) went from about 212 MiB whole to 66.4 MiB, 69 % saved instead of 56 %; 7148 renamed files, 44.9 MiB compressed, are no longer stored. Jars kept whole for asking for their own file: 18 of 189 in the 1.12.2 corpus, 10 of 43 in the 1.7.10 set.

    Regression suites, whole cache folder after a fresh run, switch off then on (all verified counts equal between the two runs; Quark
    asks for its own jar, so it stays whole):

    | Suite | before | after | saved |
    |---|---|---|---|
    | bloodmagic1122 | 15.9 MiB | 6.3 MiB | 60 % |
    | botania1122 | 28.4 MiB | 7.3 MiB | 74 % |
    | cofh1201 | 1.5 MiB | 1.1 MiB | 26 % |
    | erebus1122 | 23.8 MiB | 5.0 MiB | 79 % |
    | hos1122-10 | 90.3 MiB | 33.2 MiB | 63 % |
    | hos1122-14 | 194.1 MiB | 99.0 MiB | 49 % |
    | mc1165 | 5.4 MiB | 3.0 MiB | 45 % |
    | quark1122 | 8.0 MiB | 8.0 MiB | 0 % |
    | smoke-small1201 | 6.3 MiB | 3.6 MiB | 44 % |
    | tconstruct1122 | 9.9 MiB | 5.5 MiB | 45 % |
    | thaumcraft1122 | 29.4 MiB | 14.2 MiB | 52 % |
    | twilight1122 | 55.6 MiB | 6.0 MiB | 89 % |
    | witherstorm1201 | 45.2 MiB | 4.2 MiB | 91 % |
    | worldtypes1122-quark | 8.0 MiB | 8.0 MiB | 0 % |
    | total, 14 suites | 521.9 MiB | 204.3 MiB | 61 % |
- On a Windows desktop (no Docker) `tools/dev/quick-shots.sh` runs the graphical test directly in about a minute (superflat world, short render
  distance, a dozen blocks and items per mod); mods go in `run-screenshots/mods`.
- **Pack mode (a whole modpack, one command).** `PACK=<mods folder or instance folder> tools/dev/pack-shots.sh` (Windows desktop, no Docker)
  runs the graphical test on every mod of a pack: a hidden, muted client, a superflat world, 6 blocks and 6 items per mod spread over each mod's
  registry, then `tools/dev/perf/shot_timeline.py` prints where the time went. Details:
  - The pack is only read. `tools/dev/pack_sync.py` mirrors its jars (sub folders kept, so `mods/1.20.1/` stays) into `run-pack-<name>/mods`, copying
    only changed jars (hard links on the same volume), and copies the files of its `config/`, `defaultconfigs/` and `kubejs/` that the game folder lacks.
    `MC=1.20.1` puts top-level jars that are not NeoForge mods into `mods/1.20.1/` (a plain Forge pack folder). The performance mods of `run-perfmods/`
    are added unless the pack already has them or a mod they cannot run beside (Embeddium keeps Sodium out; `perfmods_filter.py --skip-present`).
  - One Gradle run (`writeScreenshotTestLaunch`) writes the client's java command to `build/moddev/screenshotTestLaunch.txt`; every run after that
    starts java directly with its own heap and `legacyconnector.shot*` properties (`BUILD=1` writes the command again after code changes). It is
    written with `-PembeddedLibs`: the legacy-era libraries (Scala 2.11...) are read from `build/legacy-libs` as in the release jar, because on the
    class path they clash with a pack's own copies (`Modules kotori_scala and scala.library export package scala.runtime`).
  - The world is kept: the first run of a mod set creates `saves/pack-<hash of the mod set>`, later runs open it (`legacyconnector.shotLoadWorld`
    creates the named world when it does not exist yet). `FRESH_WORLD=1` makes a new one.
  - The translation cache of the game folder is reused, and the shared cache (`LEGACYCONNECTOR_SHARED_CACHE`, default `~/.cache/legacyconnector/translations`)
    fills a new game folder or worktree.
  - Settings: `BLOCKS`/`ITEMS` per mod, `MODS` (only these mod ids), `SKIP` (`shotSkip`), `TOUR`, `RD`, `WORLD`, `SEED`, `SCENARIO`, `WIDTH`/`HEIGHT`, `HEAP`
    (default 10G; the run does not start unless the heap plus 2 GB is free), `NOPERF=1`, `JVM_EXTRA` (for example a JFR recording), `PACE=fixed`.
    The client runs below normal priority and without a sound device (`ALSOFT_DRIVERS=null`; the test also sets every volume to zero for the session);
    it is stopped (by its logged process id only) on a failure marker, after `STALL` seconds (600) without a new log line, or after `MAXRUN` seconds. The layer's timed memory and census lines do not count as
    progress, so a game that sits on the mod-loading error screen is stopped too; NeoForge's "Crash report saved to" is a failure marker.
  - **Tick-driven waits** (`legacyconnector.shotPace=ready`, the default for every screenshot test): a step waits until the client has every chunk within
    the render distance around the camera and every visible section is compiled (three ticks in a row), a showcase until the client has the placed
    blocks and the camera arrived, an item page until the inventory holds exactly the given items; each with a cap that is logged
    (`Screenshot wait: ...`). Screenshots are encoded and written off the render thread. `shotPace=fixed` restores the old fixed tick counts (to compare
    shots of both paces). The watchdog counts 25 minutes from the last screenshot, not from the start, so a long pack run is not cut off.
  - The shot list is the same in every run of a mod set: each mod's blocks and items are taken in registry id order (a registry's `entrySet()`
    follows identity hash codes, so the sample used to change from launch to launch), which makes screenshots of two runs comparable.
  - A test run marks Jade's development-only translation check as done (`compat/jade/JadeDevCheck`): in a development game a missing plugin
    config translation throws an `AssertionError` when the first screen opens, Minecraft rolls the resource packs back and loads every resource a
    second time (about 80 s in ATM 9). A production game never runs that check.
  - Every run tests the whole mod set: the script deletes `.legacyconnector/quarantine.tsv` before each launch, so a mod that failed in the previous
    run (which a player's game would leave out at the next launch) is loaded and reported again.
  - ATM 9 (1.20.1, 436 jars, 6 + 6 per mod, about 142 shots): 845 s before, 338 s after on the same desktop; the table is in
    `docs/agent-notes/atm9-visual-test-speed-2026-12-14.md`.
- `tools/dev/perf/shot_timeline.py <latest.log>` reads any graphical test log: time to mod construction, title screen, data packs, spawn, first and
  last shot, the time per shot kind, a resource reload rolled back after an error, recipe parse errors (and the time `StackOverflowError` ones
  took) and translation cache hits/misses.
- Headless server probing (no window): `./gradlew runServerSubTest -PautostopTicks=0 -PserverScript=probe -PserverScriptMod=<legacy mod id>` runs a long-lived server that executes
  the `*.js` files dropped into `run-subtest/probe` on the server thread (Nashorn, `core/ServerScript.java`); `tools/dev/server-script.sh -f file.js` submits one and prints the answer
  (globals persist; a function `onTick(n)` runs every tick). `tools/dev/fisk/lib.js` is a library for it: it joins fake clients (a captured connection that answers keep-alives and
  summarises every packet the server sends, so data syncing and custom packets can be checked), puts a hero suit on, drives data vars and interactions and runs multi-tick scenarios
  (`scenario([step, ...])`, a step may return the ticks to wait; `tools/dev/fisk/wait.sh` waits and prints). The `probe-*.js` and `*-sweep.js` files there are the Fisk's Heroes
  ability checks (damage, beams, web, shield throw, sizes, gravity, healing, recipes, machines, items). A fake client never moves its chunk view by itself: `tp()` tells the chunk map.
  `tools/dev/fisk/probe-client-keys.js` is the client-side counterpart (run with `tools/dev/js.sh -f` in a control session wearing the Mk50 chest piece): it records, per client tick, every change of the worn suit, the nanites data, sprint/sneak state, the ability keys and the key hint list the HUD draws, and `FLK.report()` prints them (the key hint flicker and the dead Iron Man blade/cannon of issue #118).
- Live probing: start a session with `SCENARIO=control tools/dev/quick-shots.sh`, then `tools/dev/js.sh '<JavaScript>'` evaluates in the running
  game (bindings `mc`, `server`, `log`; any class via `Java.type(...)`). Scripts run on the render thread: send commands as the player
  (`mc.player.connection.sendCommand("...")`) or queue server work with `server.execute(...)`. A server command called directly from a script
  (`server.getCommands().performPrefixedCommand`) runs on the render thread, and a cross-dimension teleport from there throws C2ME's
  `ConcurrentModificationException: Async entity unload` (a defect of the script, not of the game).
- Headless server probing: `./gradlew runServerSubTest -PserverTickScript=<file.js> [-PserverTickScriptFrom=200]` evaluates the file on every server tick
  (bindings `server`, `tick` counted from the first run, `log`; globals persist, so place on one tick and read on the next); output is logged as
  `SERVERSCRIPT:`. Example: count a mod's blocks per height over the loaded overworld chunks.
  `tools/dev/server-scripts/lib.js` (prepend it: `cat lib.js script.js > run.js`) adds `realPlayer(name)` (a real, non-fake `ServerPlayer` on an embedded
  channel, so mods that skip fake players keep progression data), `placeTile` (right-click placement with the item), `P(label, fn)` (catch + short stack) and
  `legacy(...)`/`lworld(...)` wrappers; `chromaticraft-*.js` there are worked examples (research walk and a finished casting-table cast, dimension 60 stay, machines).
- `tools/dev/thaumcraft/lib.js` (fake player, `scanAt` = what the Thaumometer computes for a block) and `scan-thaumometer.js` (real `ItemThaumometer.doScan` on placed blocks, PASS/FAIL per block) run on a `-PserverScript=run-subtest/probe -PserverScriptMod=thaumcraft` server (submit `lib.js` first; the directory is relative to `run-subtest`). Place blocks inside chunk 0,0 only: a block in an unloaded chunk makes the script block the server thread on chunk generation.
  `SERVERSCRIPT:`. Example: count a mod's blocks per height over the loaded overworld chunks. Ready-made gameplay rigs live in `tools/dev/server-scripts`
  (`lib.js` places items through a fake player's `useOn`, forceloads the area and reads tiles/fields; ElectriCraft generator -> wire -> motor/battery/RF cable
  chains and ReactorCraft fission reactor, steam turbine -> shaft and radiation rigs). Gotchas: `forceload add` takes block coordinates, not chunk coordinates
  (otherwise the rig unloads after one tick); legacy mods that kill entities outside y 0..256 (DragonAPI particle entities such as ReactorCraft neutrons) need
  rigs at y >= 0; calling methods on a tile whose class mentions an absent optional API (BuildCraft) from Nashorn throws `NoClassDefFoundError`, so read fields via `f()`.
- Gameplay scenarios without a window: `tools/dev/run-server-script.sh <scenario> [autostopTicks] [firstScriptTick] [--fresh]` runs a file of
  `tools/dev/server-scripts/scenarios` with the helpers of `lib.js` (platform, placement through the real item use with a fake player, field access,
  a task scheduler) and `rig.js` (engine, shafts, machine in a line, also machines fed from below through a bevel gear). The RotaryCraft set builds
  real engines, gearboxes, clutches and machines, powers them and asserts power, fluids, items, GUIs (containers and shift-click), capabilities
  (items, fluids, RF), persistence across a restart (`persist`, run twice) and the handbook data. Jars go in `run-subtest/mods/1.7.10`.
- Legacy mod jars are supplied by the developer and never committed (`test-mods/` is gitignored).

## Coremod probes

Server scripts that check the coremod places of [Coremods](Coremods.md) without a player (run one server at a time, with the coremod jars of one version in
the sub-test directory, and `-PcoremodReport` to list the places without equivalent):

- `tools/dev/coremod-sites-1122-probe.js` (1.12.2 round 4 and 5 places: AppleCore, AutoRegLib, Charm, Quark, RandomThings),
  `tools/dev/coremod-sites-1710-probe.js` (1.7.10 round 3, Fisk's Heroes first) and `coremod-sites-1710-probe2.js` (round 6: checks the hook mixins applied,
  drives collision boxes and the light probe, times the hot paths with `CoremodHotPathBench`, `-Dcm.bench=false` skips that). Each loads every mixin target
  (a mixin that does not apply throws there) and drives what a server can reach. Run:
  `./gradlew runServerSubTest -PsubTestDir=run-cm -PserverTickScript=<abs path of the script> [-PautostopTicks=1500]`. With no player in the world,
  chunks only tick when forced: the 1.12.2 probe calls `level.setChunkForced(0, 0, true)` first.
- `./gradlew probeCoremodHooks -PlegacyJar=a.jar,b.jar [-Psites=true] [-PvanillaJar=client-<mc>.jar] [-PforgeJar=forge-<ver>-universal.jar]` (with -PforgeJar the classes are scanned as Forge patched them, as at run time) lists what each coremod's transformers change; results
  go to `tools/dev/agent-tasks/coremod-sites-*.md` and `coremod-structural-additions.md`.
- Gameplay probes of single issues, in the same style (`-PserverTickScript`, optionally `-PserverTickScriptFrom=<tick>`; they load `lib.js` or
  `lib-reika.js` of their folder): `tools/dev/server-scripts/traincraft-diagonal.js`, `traincraft-slope.js`, `traincraft-fluids.js` (Traincraft, #105) and
  `tools/dev/thaumcraft/` (`bone-bow.js`, `node-jar.js`, `node-jar-create.js`, `crucible-*.js`, `golem-gather.js`, `scan-thaumometer.js`; submit `lib.js`
  first, read the result with `tools/dev/server-script.sh '<expression>'`; #152).
- The link probe checks its own run matching with `python tools/compat/probe.py --self-test` (see Link probe below).
- `run-perfmods/irisveil-0.4.0.jar` (Iris Veil Compat) crashes the client at start-up without the Veil library
  (`ClassNotFoundException foundry.veil...`). `quick-shots.sh` and `verify-client.sh` therefore copy the performance mods through
  `tools/dev/perfmods_filter.py`, which skips (with a printed line) every jar whose mandatory dependency (`neoforge.mods.toml`, `type="required"`)
  no jar of the set or the game's mods folder provides; Veil, which the jar's toml only lists as optional although its mixins need it, is
  listed in `EXTRA_REQUIRES`. Nothing is deleted from `run-perfmods/`. Unit tests: `python -m unittest test_perfmods_filter` in `tools/dev`.
- Test runs never touch the desktop. EuphoriaPatcher copies a download link to the system clipboard at start-up whenever the Complementary
  shaderpack is missing, and has no setting to stop it (its clipboard copy is hard-wired on for NeoForge and Forge). `perfmods_filter.py` therefore
  copies it only when the game folder's `shaderpacks/` has an entry whose name contains "Complementary" (`NEEDS_SHADERPACK`; the same printed
  skip line). Both `quick-shots.sh` and `pack-shots.sh` go through the filter.
- The jars of `run-perfmods/` must match each other: Iris pins one Sodium build (Iris 1.8.14-beta.1 for 1.21.1 is built against Sodium 0.8.13)
  and every Sodium Extra build requires exactly one Sodium version (0.9.5 -> 0.8.13, 0.9.6 -> 0.8.14, 0.9.7 -> 0.8.15). With Sodium
  0.8.14-beta.1 beside that Iris and Sodium Extra 0.9.7, Sodium's own `BakedQuadMixin` failed (`@Shadow sodium$getSprite`) and the first resource
  reload rolled back; Sodium 0.8.13 with Sodium Extra 0.9.5 started cleanly. Check the pins on Modrinth before replacing one of them.
- Lithium (`lithium-neoforge-0.15.4+mc1.21.1`) is in `run-perfmods/` since 2026-12-21 (#701). It overwrites about 70 vanilla methods (`Entity.collideBoundingBox`, `BlockGetter.clip`, `LevelChunk.getFluidState(III)`, ...), and Mixin refuses an injector of the same priority (1000) into a method another mixin merged, whatever its `require`: the layer's mixin then fails to apply as a whole, and a `@WrapOperation` with `@Local` left a bridge that failed to verify at bootstrap. Layer mixins that inject into such a method use priority 1100. Radium (a NeoForge port of Lithium, `provides=["lithium"]`) cannot sit beside it; Canary has no NeoForge 1.21.1 build. Radium 0.13.1 overrides `LevelChunk.getSectionYFromSectionIndex` with a read of `level`, which the `ChunkAccess` constructor runs before `LevelChunk` sets it: layer code in a chunk constructor reads the chunk's `levelHeightAccessor`, never the chunk's own overridable height methods. In a development run (no production names, assertions on) Radium's `EntityClassGroup` looks for the Fabric name `collidesWith` and fails its own assertion at the first entity collision, so the server self test cannot finish with Radium there; a real game is not affected.
- `quick-shots.sh` turns on ModernFix's dynamic resources (`mixin.perf.dynamic_resources=true`: models load when first needed, which cuts the
  longest part of a large pack's start) in the test folder's `config/modernfix-mixins.properties` whenever ModernFix is among the performance mods.
  `DYNRES=0` leaves the option alone, for example to tell a missing model caused by on-demand loading from one the layer caused.

## Mixed-in interfaces (`tools/compat/check_mixin_interfaces.py`)

`python tools/compat/check_mixin_interfaces.py <neoforge-merged.jar> <translated jars or folder> <layer runtime.jar> <forgified-fabric-api folder>` reads every mixin and
resolves, on each concrete game class, the methods of the interfaces the mixins add: `CLASH` (two defaults, no class method: the call throws) and `MISSING`
(no implementation: `AbstractMethodError`). Such a fault otherwise shows only when the game first calls the method. It reads a mixin a plugin switches off as
applied, and a `MISSING` can be the mod's own (compare its original jar).

## Quiet merge gate

`tools/dev/gate.sh [compile|index|check ...]` runs the steps in one Gradle invocation with `--continue` (one run reports every failing
task), finds a JDK 21 by itself (`JAVA_HOME_21`, a `JAVA_HOME` that is 21, or the usual install folders) and ends with an unmistakable last line, `gate: ok` or
`gate: FAILED (<stage>)`, and exits non-zero on failure. Pipes hide exit codes (`bash tools/dev/gate.sh | tail -3 && next` runs `next` even when the
gate failed): check the last line, do not chain after a pipe (or use `set -o pipefail`).

## Quick check before a hand-back

`python tools/dev/test_tools.py [name ...]` runs the unit tests of the Python tools (`tools/**/test_*.py`), several at a time; `./gradlew check` runs it too.

`python -I tools/dev/shim_answers.py 1.7.10|1.12.2 --vanilla <run dir>/.legacyconnector/vanilla --classes build/classes/java/main --mappings <mappings> --mods <jars>` lists
the shim methods that return a constant or never read a parameter although the original (the game with Forge's patches, read from the user's own copies) did more,
ranked by the mod jars that call them. A finding is a question, not a defect: the layer may do the work elsewhere. Those answered that way are in
`tools/dev/shim-answers-cleared.tsv` (version, `Class.method`, one line of reason) and hidden, so a run shows what is still open; `--all` prints them too.

`python -I tools/dev/shim_bodies.py 1.4.7|1.7.10|1.12.2|b1.7.3 --vanilla <run dir>/.legacyconnector/vanilla --mappings <mappings> --mods <jars> --classes World,Entity,...`
goes one step further: it ranks the members of those classes by the mod jars that call them and prints each original body as a short listing with MCP
names, followed by the shim's source for it (`--list` for the ranking alone, `--show Class.method` for single ones, `--top`/`--skip` to page). Read the
pairs for what no script sees: a value asked without the stack or the provider, a missing delay, who hears a sound, side checks, the order of events.
Members already compared are in `tools/dev/shim-bodies-reviewed.tsv` (version, `Class.method/parameters`, `ok`, `differs` or `fixed`, a note) and left
out; add a line for each one you read. The mappings are the `legacyconnector/mappings` folder of the loader jar.

For Beta it reads `client-b1.7.3.jar` (your own copy, in the vanilla folder) and `mappings/b1.7.3/official-named.tsv`; `--classes all` ranks every class.
1.4.7 mods run on the 1.7.10 shim behind the forward tables, so there the tool lists only the members whose body differs between `client-1.4.7.jar` and
`client-1.7.10.jar`, paired by SRG id (also where the member moved to the superclass, as from `EntityLiving` to `EntityLivingBase`): what only one of the two does,
the row of `forward/` that translates the call, and the shim's source. Those ids stay the same up to 1.6.4, so jars of 1.5.2 and 1.6.4 may be counted too.

`python tools/compat/forward_gaps.py 1.7.10|1.12.2 <jar dir> --names <mappings>/<version> --index <folder with shim-index.txt and shim-liveness.txt>` ranks by jars what mods of these
versions use or override that the shim lacks, leaves empty or never calls. Leads, not verdicts: a method a mod overrides for itself is listed too.

`python tools/compat/hook_callers.py 1.7.10 <jar dir> --names ... --index ... --runtime <runtime.jar or classes folder>` lists, per shim method that mods override, how many jars
do and which classes of the layer call it (those of the shim marked with a dash). It is for the hooks the list above misses because one place calls them: a method only
shim classes call never runs where the modern game took the old class's place. Compare with where the old game called it.

`tools/dev/check_former_enums.py` (part of `./gradlew check` and of `quick_check.py`) keeps what was an enum in a mod's version an enum in the layer:
`EnumSet`, `EnumMap`, `Enum.valueOf` and switches refuse a class with a hand-written `values()`. It compares the shims with the legacy class lists and the
stand-ins of the forward tables with `tools/dev/former-enums.tsv`. Constants are added with `LegacyEnums.add` (EnumHelper) or `create` (Forge's `create`).

`python tools/dev/quick_check.py [base]` reads the files changed since `base` (default: where the branch left origin/master; uncommitted and new files
count) and reports in 10 to 20 seconds, without Gradle, what a javac of the changed files does not show but the gate rejects.
It is also the first step of the `check` job on GitHub (a pull request fails on a finding, a push only gets a warning):

| Name in the output | What it finds | Fails in the gate |
|---|---|---|
| `phantom` | layer code uses a shim field that exists only as `mcc$get$`/`mcc$set$` | `generateShimIndex` |
| `clinit` | a helper of the forward tables touches a Minecraft class in its static initialiser | `HelperStaticInitTest` |
| `standin` | a stand-in without an entry in `Mc1201Hierarchy.STAND_IN_SUPERS` | `StandInSupers1201Test` |
| `targets` | the rows of `forward/1.20.1/stand-in-mixin-targets.tsv` are not the members its stand-ins declare (it prints the rows to add) | `StandInMixinTargets1201Test` |
| `helper` | a forward table row gives a helper that does not exist as a public static method with that descriptor, or a stage 3 row of `forward/1.19.2` gives no descriptor (it prints the one declared) | `Client1192HelpersTest` |
| `switches` | the switch page differs from the registries (it prints the line expected) | `SwitchRegistryTest` |
| `members` | a test names a field or method its class no longer declares | that test |
| `lambda` | a lambda or method reference for one of our interfaces that had one abstract method and now has none or several, in any file | the compile step |
| `access` | a test class overrides a shim method that the build widens to public | `compileTestJava` |
| `removed` | a shim member listed in `shim-members.txt.gz` is gone or has other types | `check_shim_members.py` |
| `duplicate` | the same method twice in a class, after a merge | `compileJava` |
| `unknown` | a method of a changed file uses a plain lower-case name nothing declares (a parameter was renamed, a use was not); classes with a super class that has no source here are left out | the compile step |

It lists the unchanged tests that use a class whose declarations changed (`compile too`): compile those with the changed files.

It also runs the scripts of `check` that need no build (forward tables, mod names, block and projectile hosts, mixin targets and wrap types, layer
priority, name lists, runtime resources); a script it had to leave out is printed as `skipped`. The runtime resources
check counts a file as present when `processResources` will bring it with a folder it copies whole (read from `build.gradle`), because `build/resources/main`
of a worktree can be older than the sources; the gate's own run still wants the copied file. It reads the sources with `tools/dev/javasource.py`, which
is not a compiler: an expression it cannot type (an untyped lambda parameter, a generic result) is left out. So `ok` does not replace the gate.
`--all` reads every file (about a minute; `removed` still compares changed files only).

## Headless NeoForge server smoke test

The `Check` workflow runs a separate **NeoForge Server Smoke Test** job for pull requests. It launches a dedicated NeoForge 1.21.1
development server with Legacy Connector, generates a fresh flat world, runs 100 ticks, and checks that the server saves and exits.
It needs no legacy mod jars. On failure, the workflow uploads the Gradle log, server log, and any crash reports.

To run the same check locally with JDK 21, review the [Minecraft EULA](https://aka.ms/MinecraftEULA) and, if you accept it, run
`MINECRAFT_EULA=true bash tools/dev/server-smoke.sh`. Each run keeps its world and logs in a fresh directory under
`build/devtools/server-smoke/`. Use the regression suites below to verify individual legacy mods.

## Packaged jar smoke test

Development runs load the loader and the runtime from the build folders. `MINECRAFT_EULA=true bash tools/dev/packaged-smoke.sh` (Linux or macOS;
job **Packaged Jar Smoke Test** of the `Check` workflow) tests the jar players get: it builds `bundleJar`, installs the NeoForge server of
`gradle.properties` with the official installer into a new folder under `build/devtools/packaged-smoke/`, and starts and stops it three times: with an
empty `.legacyconnector` folder, again with what the first start kept, and with the jar in a game folder named with a space, a `#` and an accented letter.
The repository's own 1.7.10 fixture mod (`testmods`) is in `mods`, so a legacy jar is translated by the packaged loader too.
It fails when the server does not come up or save, on a crash report, when the unpacked runtime is missing, not loaded or unpacked again on
the second start, when the jar lacks a name table of `tools/release/name-tables.txt`, when the fixture mod does not load or a check of its self test fails, and on errors of the loader. It prints the start times and the unpacking time. `SMOKE_JAR=<jar>` tests a jar built before.
TerraBlender, which players are advised to install, is next to it, the jar the build compiles against (task `syncOptionalMods`).

## Dimension tour (would the watchdog have fired?)

`-Dlegacyconnector.dimensionTour=true` on a server run visits every dimension in turn for `legacyconnector.dimensionTourSeconds` (75)
the way a sprinting player would: a view-distance chunk ticket that moves 5.6 blocks a second in a straight line from spawn (0,0 outside
the overworld), so chunks generate, load and tick as on a visit. Every gap between two server ticks is timed against the watchdog limit
(`max-tick-time`, 60 s by default). While one tick runs past 10 s, 30 s and the limit, the server thread's stack is logged. At the end,
one line per dimension ("longest tick gap", chunks loaded, `ok` or `WOULD WATCHDOG`) and the server stops. Set `max-tick-time=-1` in the
run's server.properties, so a stall is measured instead of ending the run (`core/DimensionTour`).

## Regression suites

The suites `b173-mobs-*` (scene `beta-mobs.js`) make one of each living kind the installed Beta 1.7.3 mods register, watch it for 30 seconds and look for the same
mob after a restart. State on 2026-12-25, server only: The Aether 14 kinds the same after the restart (3 more are shots or helpers that end by themselves), Baby
Animals, Fossil and Mars 17; Mo' Creatures' second launch did not finish, Clay Soldiers was not run.

`tools/dev/verify.sh [--update] [suite ...]` runs the headless server self test unattended over named jar sets and compares the result with a
committed baseline (no argument runs every suite; about 2 to 5 minutes per suite, 15 minutes at most).

- **Suites** are `tools/dev/verify/suites/<name>.txt`, one `<version-folder> <jar-name-fragment>` per line (`1.7.10`, `1.12.2`, `1.6.4`, `1.5.2`,
  `1.4.7`, `1.20.1`, `b1.7.3`; the fragment is matched case-insensitively against jar file names; `#` starts a comment). Use a version in the
  fragment when other versions ship the same mod name (`CodeChickenCore-1.7.10`).
- **Unstable metrics.** A suite file line `# unstable: <metric> — <reason>` (the reason is required) exempts that one metric of that suite from the
  comparison: it is still measured and printed ("measured, not compared (unstable)"), and every other metric of the suite is compared as usual.
  Only for a value the mod itself makes random, never to hide a drop: `prehistoric1122` marks `village_blocks` (Lepidodendron's village houses
  roll `Math.random()` on every call). The village count itself is the blocks of mods each legacy village piece set while it was placed, not a
  scan of its box afterwards, which also holds what neighbouring chunks' features wrote into it (`core/worldgen/VillagePieceCount`).
- **A suite's own checks.** `# expect: <metric> <op> <number>`, `# expect-log: <regex>`, `# reject-log: <regex>` and `# control-log: <regex>` lines of a suite file are judged by
  `verify.sh` after the run and count like a regression, also without a baseline. `verify.sh` does not start a suite's
  `# script:` itself: when the log has no output of the script, only the `# reject-log:` lines are judged and the suite counts as SKIP (exit code 3, not tested; `--update` records nothing); `ci_suite.py` runs the script and judges all.
- **Expected failures.** `# expected-failure: <mod id> /<regex of the cause>/ - <reason>` names an in-place mod (1.13.2 to 1.20.1) that cannot load on a
  dedicated server on its own loader either (`mc1132`: a main class that links a client class). Only that mod with that cause is taken out of
  `mods_failed_1201`; another failing mod, or that one with another cause, fails the suite. A line whose mod did not fail is reported, so it can be removed.
- **Villages per village are recorded, not compared.** The village test stops once every handler has built something, so it visits 6 to 14 villages and
  the totals can change with the test. A run therefore also stores `village_count`, `village_pieces_per_village` and `village_blocks_per_village`: when a
  total drops, look at these first. The comparison stays on the totals: within one run of 14 villages the first 6 differ from the whole by up to a
  quarter, so the ratio needs a tolerance of its own, which takes several runs of one suite with different counts to measure.
- **Jars** are never downloaded or committed. They are looked up in the gitignored folders of the main checkout
  (`JAR_ROOT` overrides it: `test-mods*`, `run-subtest/mods`, `run-screenshots/mods`, ...; the list is `SEARCH` in the
  script; jar folders elsewhere, e.g. on another drive: absolute entries of `SEARCH_EXTRA`, `VERIFY_JAR_DIRS` (separated by newlines or `;`, so
  names may hold spaces) or the gitignored `tools/dev/verify/jar-dirs.local`, one folder per line, see `jar-dirs.example`; a worktree without one
  reads the main checkout's) by `tools/dev/verify/picker.py`. Each jar has an inferred Minecraft version (a version token in its file name. A mod's own version can read as one, as in `Baubles-1.12-1.5.2` or `twilightforest-1.20.1` for 1.6.4: a version folder that agrees with the token settles it; else the jar's `mcmod.info` `mcversion` decides when it names another Minecraft line (1.12 against 1.5.2; within one line, 1.7.2 against 1.7.10, the name wins, since those files are often left from an older build), then a version folder the name also carries, then a Minecraft major.minor written before the token. Without a token, its folder such as
  `test-mods-164` or `1.12.2 test mods`; a jar of an unlabelled folder named for a version the layer does not host, such as `1.21.1`, is never picked); a line's version prefers jars of that version, never takes a jar of another version, and the picker
  reports SETUP (the suite is not run and counts as a failure) when the pick is ambiguous (differently named unlabelled jars compete, or a `lib` line
  matches several versions). `tools/dev/verify.sh --list [suite ...]` is the dry run that prints the pick per line without starting anything; a name without a suite file makes both fail (exit code 2, also when every other suite passed); a
  real run prints the picks into the suite log (`build/devtools/verify-<suite>-jars.txt`, `run-verify/<suite>/logs/verify-jars.txt`). A suite
  with a missing jar is reported as SKIP with the missing fragment, not as a failure and not as a pass: the last line counts and names the skipped suites, and the run ends with exit code 3 when nothing failed. A jar whose name starts with the fragment (a leading
  `[1.7.10]` tag or version aside) wins over one that only holds it inside (`Baubles` is not `ActuallyBaubles`), which stays the fallback and is
  named in the NOTE. Fragments take `*` and `[`/`]` as wildcards.
- **Run:** each suite gets a fresh game directory `run-verify/<suite>` (mods copied into `mods/<version>/`, eula and `server.properties` taken from the
  main checkout's `run-subtest` with a free port, no world, no translation cache) and runs `./gradlew runServerSubTest -PsubTestDir=... -PautostopTicks=700`
  (`AUTOSTOP`, `SUITE_TIMEOUT` override). Only the server of this checkout is killed on a timeout (`verify/kill-server.ps1`).
  Gradle runs once per `verify.sh` call: `./gradlew writeServerSubTestLaunch` builds the game and writes the server's java command
  (`build/moddev/serverSubTestLaunch.txt`), and every suite starts that command in its game directory (a Gradle start per suite cost about 35 s).
  The ticks left after the self tests unfreeze the world run at full speed (`-PautostopSprint`, switch `legacyconnector.autostopSprint`): the same
  ticks, less waiting. `VERIFY_GRADLE=1` runs Gradle per suite as before, `VERIFY_SPRINT=0` turns the sprint off; 1.2.5 suites always go through Gradle.
  `VERIFY_JOBS=N` runs up to N suites at once (each takes one of the machine's server slots and its own port; a timed-out parallel suite stops
  only its own server); a suite that needs a Gradle run (1.2.5) waits for the others and runs alone. Use it only where there is memory for N
  servers. The village self test (about 40 s) runs only when a legacy mod registered a village creation handler (its summary line then reads all
  zeros; `-Dlegacyconnector.villageTestAlways=true` runs it anyway), and a development launch remembers the digest of the runtime build
  folders by their file names, sizes and times (`.legacyconnector-runtime-digest-*` beside them), so an unchanged build is not read again.
- **Metrics** are parsed from `logs/latest.log` by `tools/dev/verify/verify.py` (`python verify.py parse <log> <crash-dir>`; unit tests:
  `python -m unittest discover -s tools/dev/verify`): failed mods, block self test (placed, still there, with problems), entity self test, silent
  failure checks, 1.12.2 item placement, legacy content counts, crash reports, `VerifyError` count and whether the block self test was reached. The placement test puts the level back after
  each item, stops an item after 50,000 blocks (listed as "wrote more than"), and names an item that has not returned after 30 s (`has not returned`). A block that builds something and removes itself counts as placed and is listed apart.
  What stone, soil, ice, water, a wall and a ceiling refuse is tried on, under and beside the full blocks of the item's own mod; the log lists it with the block that took it
  (`placed on its own mod's ground only`).
  Mods hosted in place (1.13.2 to 1.20.1) have a test of their own (`SelfTest1201`, same parts `blocks` and `entities`): one at a time, each block is placed on a spot of its own,
  saved, loaded, ticked, right-clicked and broken, each entity made, saved, loaded, spawned and ticked 20 times, with the test calling the ticks, so an
  exception is listed under the block or entity (`IN-PLACE BLOCKS:`, `IN-PLACE ENTITIES:`; metrics `inplace_blocks_*`, `inplace_entities_*`) instead of
  stopping the server. A baseline compares them once it holds them (`--update`).
  The block self test places each legacy block (metadata 0 and 1) on an 80 by 80 grid around spawn and counts those still there after 60 ticks.
  Its chunks are force-loaded for the test (a server with no player ticks only the chunks around spawn, so a block further out was counted as kept
  without ever ticking), and each legacy fluid block's cell is walled with glass (a denser neighbour's flow displaced it, as Forge 1.7.10 does). The
  blocks gone after 60 ticks are listed (`Blocks gone after 60 ticks:`) and split by why (`BLOCK SELF TEST GONE:`), decided by the block's class and
  behaviour, never by mod or name, for 1.7.10 and 1.12.2 alike:
  - `blocks_fell`: a falling block entity left the spot with that block, or a `BlockFalling` rests below the grid;
  - `blocks_flowed`: the fluid was not a source when placed (flowing level), or the same fluid stands next to or above the spot;
  - `blocks_unsupported`: the block's own `canPlaceBlockAt` / `canBlockStay` refuses the empty spot (a plant without soil, a torch without a face);
  - `blocks_lost`: everything else, without a reason. This one is compared (a baseline can hold it at 0); read the names on the line. A few
    original behaviours land here too (a self-removing marker or light, one half of a two-block piece, a mod's fluid class that reports a level
    that drains as a source). A falling block of a class of its own that uses its own entity also does.
  `blocks_ok` (still there) stays compared as before, so a block that starts to fall or to refuse its spot still shows. Beta 1.7.3 and 1.20.1 have no such count.
  The village test counts a legacy building overlapping another building or a street; the water tiles under a
  village with legacy buildings (`LegacyMarkerPiece`, they place nothing) do not count, and an overlap names the pieces it hits.
  When the server stops, the self test logs one `LEDGER SUMMARY:` line (`LedgerSummary`) with the diagnostics ledgers' totals as
  `name=keys/occurrences` (swallowed exceptions, stub hits, missed classes/names, events never posted, dropped packets, generation writes
  dropped, tile entities lost and entity spawns refused during generation, empty renders and models, shaders) and the number of probes the
  self tests wrote (`logs/legacyconnector-probe-selftest/<label>.txt`, the `/legacyconnector probe` text of each failing entity or block,
  at most 40). verify.py reads them as `ledger_<name>` and `selftest_probes`. Besides, `ledger_event_never_posted_pairs` counts the
  (mod, event) pairs listed in the end-of-session `logs/legacyconnector-degraded.txt` (a file older than the run's log is ignored): the
  summary line is written before the session's last events are posted, so its `event_never_posted` count moves between identical runs.
  A baseline compares the keys it holds; `--update` stores the pairs and drops the summary count, so older baselines move over on their
  next update.
- **Baseline:** `tools/dev/verify/baseline.json`. A suite FAILS when a "bad" metric (failed mods, problems, failed or unspawned entities, silent
  failures, crash reports, VerifyErrors, blocks gone without a reason, 1.20.1 entries replaced by stand-ins) is higher than the baseline, when a "good" metric (blocks still there, entities alive, placed items, content
  counts) is more than 2 percent lower (10 percent for entities alive, which varies between identical runs; a drop of one entity never counts,
  since the self test places them at random spots; a suite whose count spreads wider keeps `entities_alive_min` in its baseline, the
  lowest count of several identical runs, and then fails only below that floor, which `--update` keeps), when a ledger other than missed reflection and missed names rises by more than
  max(2, 5 percent) keys, or when the self test was not reached. A suite without a baseline entry is NEW. After an intended change run
  `tools/dev/verify.sh --update [suite]` and commit `baseline.json`. A jar the run placed that neither the log nor `legacyconnector-report.txt` names (`jars_not_located`: the layer never
  looked at it, for example in a folder it does not scan) fails too, baseline or not; `lib` lines are not checked, and a jar skipped on purpose is named
  with its reason. An archive that holds no mod, only API code (decided from its contents: `ApiOnlyArchive` / `api_only`), is
  only a note; the loader also reports it. A server that ran out of memory (`out_of_memory`, any
  `OutOfMemoryError` in the log) always fails, baseline or not, and `--update` does not store it. Under a NEW or FAIL row the table names what did
  not load: failed and partly loaded mods, the count of stand-ins (`stand_ins`), out of memory. Read that line before accepting a new suite. The table is also written to `build/devtools/verify-report.txt`; the exit code is
  non-zero when a suite failed.
- **Resumable runs:** every run has an id (`YYYYMMDD-HHMMSS`, printed first with the git revision). Each suite writes
  `build/devtools/verify-<suite>-result.json` the moment it finishes, so a run that dies midway (Git Bash fork errors, RAM pressure) loses
  nothing. `tools/dev/verify.sh --resume <run-id> [same suites]` skips suites that finished in that run at the same revision (SETUP, SKIP
  and timed-out suites run again) and prints the table of all named suites at the end. `python tools/dev/verify/verify.py report [baseline.json]
  --run <id> [--dir build/devtools] [--update]` rebuilds the table of a run, also a dead one, without running anything. The old form
  `verify.py report <baseline.json> <results.json>` still works. Test hooks: `VERIFY_FAKE=<dir>` reads `<dir>/<suite>.log` instead of starting
  a server, `VERIFY_FAKE_DIE_AFTER=<n>` exits abruptly after n suites.
- **Watchdog:** `verify.sh`, `run-subset.sh` and `run-corpus.sh` write `max-tick-time=-1` into the `server.properties` of the run directory:
  the dimension self test of big packs blocks the main thread for more than the 60 s watchdog, which killed the run. (A hand-made run directory
  needs the same line.)
- **A server that seems to hang in the self tests** says what it does (`SelfTestStalls`, lines `SELF TEST STALL`): when a tick runs for more than 10 s, the server
  thread's stack, and at its end the mods' methods the time went to (four stack samples a second); the same when 10 s pass with fewer than 5 ticks a second.
  The CI report names how many such lines there are.
- **`DIMENSION SELF TEST`** counts a dimension of only air apart: `void by the mod's own generator` when the generator ran without an error (a void world on
  purpose), `EMPTY` with the reason when it did not (metric `dimensions_empty`, shown in the report, not compared with the baseline).
- **Entity self test determinism:** the test pins the world to night with the daylight/weather cycles and mob griefing off (undead no longer burn
  in sunlight, whose timing made `entOk` vary between identical runs); the AI still runs, so an entity that dies from its own code counts as removed.
  Test spawns cannot hurt each other: damage with another entity behind it (a neighbouring mob, what it threw) and explosions are refused for them
  while the test runs (`ENTITY SELF TEST SHIELD:` logs how many, metric `entity_hits_blocked`, not compared). Who reached or hit whom differed
  between identical runs. `SUITE_SLACK` in `verify.py` is for older baselines only: it does not apply to a suite whose baseline holds that metric.
- **Entity self test in a void level:** the entities spawn in `legacyconnector:selftest_void` (made at runtime: overworld dimension type, void
  biome, no terrain, features or structures) on a stone floor walled with barriers, at x 1000. Mods' explosives and bosses read and clear
  blocks far around them (a Shadow World asteroid's impact, Alfheim's Flügel arena around 0,0,0); in the real world that made the server
  generate each chunk they touched, with the whole pack's decoration, one at a time on the main thread. The overworld is the fallback when
  the level cannot be made.

- **Launches.** A suite file line `# launches: 2` starts the same run folder again after the first launch; `# place: root` puts the jars into
  `mods/` itself, so the layer sorts them (1.7.2 jars, which are never sorted, go to `mods/1.7.2/`). Launch 1 starts with no config, world or cache
  (only the downloaded vanilla files stay). Each launch fails the suite, baseline or not, on a failed discovery, a failed mod, a placed jar never
  named or a server that did not reach its self tests; a later launch also when its mods differ from launch 1's, and a root-placed jar when it is
  not in its `mods/<version>/` afterwards. Jars translated again are listed with the logged reason. The baseline compares launch 1.

### Suites on GitHub's runners

`.github/workflows/suites.yml` (Actions > **Regression suites** > Run workflow; started by hand only) runs suites as one job each. Input `suites`: names
separated by spaces or commas; `default` is `tools/dev/verify/jars/default.txt`, `owed` is every `owed-*` suite (small sets without a baseline that answer
owed checks of the notes, partly with other builds or mods than the note names: each file's header says what differs and what it does not cover).
This workflow and the client one build through `tools/dev/verify/ci_build.py`: a repository that answers 429 or 5xx, or not at all, is asked again
after a pause (at most 4 tries); a compile error, a missing artifact and everything the suite or scenario itself finds are never retried.

- **Jars** come from Modrinth at run time, and from MCArchive (`b2.mcarchive.net`, its address names the SHA-256) when Modrinth does not have the file, else from CurseForge's
  download server for the files that `tools/dev/verify/jars/curseforge.txt` names by number, and from a GitHub release (`jars/github.txt`: repository, tag, asset) for a mod published nowhere else; no other host is accepted. Each is the exact file pinned in `tools/dev/verify/jars/<suite>.json` (project, version id, size, SHA-512). They are
  never cached, uploaded or committed. Jars without that source are listed under `missing`: the suite then runs without them, the report names them, and
  neither the baseline nor an owed check is applied (`NOT COMPARED`). A suite with less than half of its jars there has no manifest and cannot be named.
- **A wrong name** (unknown, without a manifest, or with one that no longer fits) is left out, here and in the client workflow: the others run, and the job
  "Names left out" says which and why and fails, so the run is not green.
- **Verdict** (`tools/dev/verify/ci_suite.py`): besides the baseline comparison, a missing result, a timeout, an exit code other than 0, a crash report, or
  a server that did not finish its self tests and save is a failure, also when a baseline holds that value. The `owed` checks of `docs/agent-notes/worker-*.md`
  that name the suite, or whose jars are all in it, are judged on the same run and listed in the job's summary.
- **Header lines** only this runner reads: `# script: [lib+]<name> <autostop ticks> <first tick>` (a file of `tools/dev/server-scripts`, run without the sprint),
  `# answers: <note> / <check>` (that check is judged on this run although it names other jars), `# expect:`, `# expect-log:`, `# reject-log:`, `# control-log:` (a
  check of the suite itself).
- **Two worlds, one seed** (`owed-samegen1122`, `owed-samegen1710`, the same with a player in the middle as `owed-samegen-player1122` and `owed-samegen-player1710` (`# env: LC_FINGERPRINT_PLAYER=1`), and `owed-samegen-control` with `# no-mods: yes`, the game with no mod at all): `# launches: 2` with `# fresh-world: yes` gives each launch a new world of the same seed;
  the script `world-fingerprint` writes the block counts per chunk and the structure starts of a fixed area (`LC_FINGERPRINT_NETHER=1` adds the Nether,
  `LC_FINGERPRINT_MORE=1` the biomes and the kinds of block entities of each chunk), and `tools/dev/verify/world_compare.py` lists what
  differs in the job's summary (also after a local run: `world_compare.py run-verify/<suite>/fingerprint <log 1> <log 2>`). A difference is no failure
  ([World generation](World-Generation.md), "Same seed, same place?"); a chunk that never gets finished or a missing fingerprint is.
  What the control run differs in is recorded with `world_compare.py record <its metrics.json>` in `tools/dev/verify/world-control.json`; reports then say whether more
  chunks differ than without mods (5 % margin) and list only blocks that never differed there. Record again after a NeoForge update. `# env: LC_NAME=value` (here
  `LC_POPULATE_AUDIT=1`) sets a diagnostic variable for the game.
- **A village, and coming back, on a fixed seed**: `samegen-village1122` and `samegen-village1710` (`# env: LC_FINGERPRINT_VILLAGE=1`) make two worlds of one seed around the village nearest to
  0,0 and list every building and street with its place; they say whether these agree, not whether the village is the old game's (the hosted overworld has other
  ground). `samegen-return1122` and `samegen-return1710` (`# env: LC_FINGERPRINT_RETURN=1`, two launches with one world) let the chunks of the mods' dimensions be
  saved and unloaded, ask for them again and compare every block, state and tile entity place, then once more after the restart: a difference fails the suite. No
  player goes there, so what a player's arrival does is not covered.
- **A library of the wrong version**: `library-mismatch1201` runs a 1.20.1 mod with the 1.21.1 build of its library and checks the console message, that each
  dropped handler is named once (a `# reject-log:` may span lines and refer back, `(...)[\s\S]*\1`), and that mobs jump and tick (`server-scripts/jump-handlers.js`).
- **Fabric mods**: suite lines `fabric-1.20.1 <jar>`, with Sinytra Connector and Forgified Fabric API as `lib` lines ([Fabric 1.20.1](Fabric-1.20.1.md), "More mods").
- **Published** per job: `metrics.json`, `report.md`, and `log.txt` (the layer's lines, errors, first frames of each trace). A failed job also uploads the
  whole `latest.log` and game output, gzipped, as `suite-<name>-full-log` (kept 5 days).
- **A new or changed suite**: `tools/dev/verify.sh --list <suite> > list.txt`, `python tools/dev/verify/suite_jars.py pin list.txt` (asks Modrinth, then MCArchive,
  by file hash, and compares the bytes of the files `jars/curseforge.txt` names; `tools/compat/fetch_curseforge.py <slug> --mc <version> --list` finds a number; look into a jar first: classes and resources only), then `suite_jars.py check` and `suite_jars.py table`. `check` also runs before every workflow run: a changed suite file needs a new manifest.
- The baselines were recorded on Windows: a difference seen only on the runners may be the platform's, so compare with a local run before calling it a defect.

### Client scenarios on GitHub's runners

`.github/workflows/client-scenario.yml` (Actions > **Client scenarios**, started by hand, input `scenarios`: names, a Minecraft version such as `1.16.5`
for all pinned scenarios with a jar of it, or the groups `default`, `more`, `new`, `all`; at most 120 clients in one run, so `all` is refused by now) runs scenarios
of `tools/dev/verify/scenarios` under Xvfb with Mesa's software OpenGL, OpenAL's null device and `NOPERF=1`, five clients at a time. Groups are
`tools/dev/verify/jars/client/<group>.txt`: `new` holds scenarios of fixes nobody has seen in a game; move one to `more` once it passed, or to `default` (about 130 runner minutes, 28 on the clock) when it covers something that list lacks. `attack` mines there too: a hidden test client counts as focused.

- The original servers of the `original:` scenarios are installed first, with three tries per download, and kept in the Actions cache (key: Forge
  versions and installer hashes; no mod, no world, never an artifact). "original server could not be downloaded" (result `NO-SERVER`) means nothing was tested.
- Jars are pinned as for the suites, in `tools/dev/verify/jars/client/<scenario>.json` (`suite_jars.py pin-client <list>`; `ci_client.py --check [<scenario>]` tells offline
  whether they fit and can run there). Up to six scenarios with the same jars and world type share a client, each in a new world (as in "One client per group").
  Scenarios with different jars never share one: a scenario's jars are part of what it proves.
- One job plays up to three clients one after the other, each with its own jars and game folder (`ci_client.py`, `pack`), because a job's setup and build took longer (about
  2.7 minutes) than a client (about 2). Such a job is named after its first scenario "and N more"; the verdict stays per scenario (`result.json`, `report.md`), a scenario
  that was not reached is a failure, and re-running a failed job plays all of its scenarios again. Original worlds and dedicated servers keep a job of their own.
- Scenarios with `server:` or `script:` lines run there too (the server's EULA line is the one of the server smoke job); those with `data:` do not, their archives have
  no public source. A header line `prop: legacyconnector.<name>=<value>` sets a system property for the game (and the server), and such a scenario gets a client of its own.
  Fabric jars go in `mods: fabric-1.20.1 <fragment>` (`client.py` then builds with `-PvanillaClean`, see [Fabric 1.20.1](Fabric-1.20.1.md)), native NeoForge jars in `mods: . <fragment>`.
- A scenario without a manifest has a mod that is not on Modrinth from its author for that Minecraft version (a re-upload or a fork does not count:
  CustomOreGen's page is not its authors', "RTG Plus" is a fork of RTG). Where only the bytes differ from a local jar, the author's Modrinth file of the
  same or a neighbouring version is pinned. Left out of the fork's scenarios as of 2026-12-25, by the mod that is missing:
  CoFH Core and the Thermal mods of 1.4.7 and 1.7.10: artifice1710-limestone-shading, artifice1710-ores-in-their-rock, names-every-item, te147-furnace-jei, thermal1710-tank-cache, oldart1710-grounds.
  ChromatiCraft/DragonAPI: chromaticraft1710-* (five), own-names-and-fluids, own-eggs-and-buckets (also LOTRMod, Twilight Forest), old-names-in-a-pack.
  Thaumcraft, Witchery: thaumcraft1710-* (four), witchery1710-* (three), biomes-opencl (also a `data:` archive without a public source).
  Twilight Forest (before 1.20): twilight147-portal, twilight152-portal, twilight1710-wide-path, twilight1122-swamp.
  LLibrary: noai-despawn, gear-drops-reopen, fossils1122-mammoth-trunk. Baubles: botania1122-click-armour-on, botania1710-pink-wither.
  EnderIO/EnderZoo/Railcraft 1.7.10: enderio1710-anvil, enderzoo1710-splash-and-skull, railcraft1710-anvil. CTM 1.12.2: ntm1122-bomb, ntm1122-cables.
  Thaumcraft 3 (1.4.7): thaumcraft147-warded-glass.
  One mod each: abyssalcraft1122-structure-files, atg1710-world, avp1122-marine-heard, betweenlands316-* (two), cog1122-command-list,
  coloredredstone1122-vanilla-items, dh1710-far-land, huajiage1122-chest-loot, ic2125-macerator, manametal1710-biome-map, morph1710-kill-and-change,
  otg1122-world, portalgun1710-walk-through, projecte1710-katar, riov1710-plants, rivalrebels1710-every-weapon, rtg1122-world,
  runicdungeons1710-portal, shadowworld1710-structure-files, tconstruct164-smeltery, tconstruct164-tool, vytra1122-ender-staff.
- `client.py` ends a start about ten seconds after the log says that mod loading failed ("Cowardly refusing to send event ... to a broken mod state", "Failed to wait for future ..., N errors found"), with the cause
  logged before it as the result; a crash report written in that time is used instead.
- `ci_client.py` passes a scenario only when `client.py` says `PASS` and every `expect` line has its answer in the output; SKIP, a timeout, a crash report or a missing
  result or game log fail.
- Artifacts per job: `client-<first scenario>` (`result.json`, `report.md`, trimmed `log.txt`, 30 days) and `client-shots-<first scenario>` (the screenshots, PNG only, 3 days; only when the run is started with `-f screenshots=true`, because they show mod textures). A PASS says
  nothing about looks: open the pictures of a scenario that takes them. Better let an `expect` decide: `gc1122-sensor-overlay` and `botania1144-world-last` read the frame's
  pixels back, and a comment says what only a picture shows. Jars and translated classes never leave the runner.

Who keeps a closed world in memory: a scenario with the header `heap: <class> ...` (the owner first, then what belongs to it: `world-a-then-b` names the
integrated server and its levels) that fails a count of the heap (an `expect` with `gcClassHistogram`) writes a heap dump in the job, and
`tools/dev/HeapPaths.java` turns it into `heap-<scenario>.txt` in the artifact: every way of classes and fields from a static field, a thread or a native handle to
an instance that is not the live one, and whose classes are on it. The dump itself is deleted in the job. By hand:
`java -Xmx6g tools/dev/HeapPaths.java <dump.hprof> --live net.minecraft.client.Minecraft.instance.singleplayerServer <class> ...`.

### Release pre-flight and startup smoke suites

`tools/dev/release-preflight.sh [--quick] [--no-gate] [--suites "a b"]` runs the gate, the check against [older NeoForge builds](#older-neoforge-builds), then the `smoke-*` suites, then every regression suite
whose jars are on this machine, and prints one PASS/FAIL table (also `build/devtools/release-preflight.txt`); the exit code is non-zero when the gate, the older builds or a suite failed.
A suite with a missing jar is listed as MISSING-JARS (`verify.sh --list <suite>` shows which), not silently skipped. `--quick` is gate plus smoke suites only.
A stable release needs a passing pre-flight (0.5.7 went out without one and shipped two startup regressions).

The startup smoke suites (`tools/dev/verify/suites/smoke-*.txt`) are small, stable jar sets that must come up cleanly, so a launch the layer itself broke fails loudly:
`smoke-coremods1710` (coremods that touch global state while jars are translated: INpureCore, CodeChickenCore, CoFHCore, NEI, AE2 rv3),
`smoke-old` (1.6.4, 1.5.2, 1.4.7 and 1.2.5 together), `smoke-small1710`, `smoke-small1122`, `smoke-small1201`,
`smoke-launch-versions` (one mod per version folder, placed in `mods/`, two launches), `smoke-launch-mixinbooter` (a mixin booter that writes its
config during translation, two launches; #717). The two launch suites need their pinned jars in the gitignored `test-mods-launch/` of the main
checkout; without them the pre-flight lists them as MISSING-JARS. Two metrics make them strict:
`launcher_fatal` (lines with `!![Fatal]` or `Exception caught from launcher`; never allowed, with or without a baseline entry) and `server_done` (the server logged
`Done (...)!`); together with `mods_failed` 0 and the baselined block/item/entity counts they catch a launch that stops or a mod that no longer loads.

On Windows (Git Bash) nothing else is needed: `JAR_ROOT` defaults to the main checkout (the parent of the shared `.git`, also from a worktree), the picker searches
`test-mods*`, `test-mods-audit/<version>`, `test-mods-1201-corpus`, `run-servertest/mods`, ...; `ATM9_MODS` falls back to the 1.20.1 corpus folder. Each server start takes one of
the three shared slots `/tmp/legacyconnector-server.lock[.2|.3]` (`VERIFY_SLOTS` overrides, `VERIFY_NOLOCK=1` skips it) and releases it when the suite ends; the slot's `owner` file names the run, so a slot left by a killed run is taken over (a slot without that file is not: remove it by hand once its owner is known to be gone); the server is stopped by
`kill-server.ps1` (only the java of this checkout). Set `VERIFY_PORT_BASE` per worker. Baseline numbers depend on which jar versions the picker takes: when a jar name matches several files,
the first in folder order is used (the NOTE column of `--list`); differences of a few percent in one suite can be a different jar, so compare against a run of the previous release (`git worktree add ../x v0.5.6`) with the same jars.

**Owed server checks.** Parallel workers do not wait for a server: they write what a run would have shown into their notes (format:
`tools/dev/agent-tasks/BRIEF.md`, "Server checks owed"). `python tools/dev/owed_checks.py <notes ...>` runs them all in as few server starts as
possible and prints PASS, FAIL, INVALID (a control failed), NOT RUN or MANUAL (free text); `--list` shows the plan and the commands first.

### Drawing survey

The scenario step `survey entities` (or `survey blocks`) puts every living entity type (every block with a block entity renderer) of the installed
mods in front of the camera, one after the other, and compares the picture with the one without it. It needs no list of names, so it works for any
lane. A finding is a type that changes nothing (`INVISIBLE`), whose translated renderer throws (`THREW`), that cannot be made (`SPAWN-FAILED`), or
during which an error is logged (`ERRORS`), or that asks for a texture or a sprite that is not there (`MISSING-TEXTURE`, with its name; for blocks
the models of all the mods' blocks are searched too); the step fails and names them, every type is also a `[survey]` line of the log, and
`survey-entities.png` / `survey-blocks.png` show all of them (uploaded with `screenshots` ticked). "Adds nothing" notes are renderers that draw
nothing beyond the block's model in its default state, which can be right. A new set is a scenario of `mods:` lines, one `expect` that they loaded,
and the two steps (`tools/dev/verify/scenarios/survey-mobs1152.txt`). Options: `mods=a,b`, `only=ns:id`, `skip=ns:id` (after a type that ends the
game: the log's last `[survey]` line is the one before it), `known=STATUS@ns:id` (a finding the mod brings itself: listed, but no failure; write
the reason above the step), `max=n`. Open the sheet: a picture can change without looking right.

## Members older jars cannot have (`tools/compat/missing_interface_members.py`)

The shim carries the newest shape of its version family, so a jar of an older hosted version can leave an abstract member without a body: an
`AbstractMethodError` at its first call. The tool reads translated jars (the translation caches by default) and lists such members per source
version; `--shim <runtime.jar|classes>` names the shim. Each real finding gets the old version's answer: a default body in the shim, or a row in
`bridge-methods.tsv` when the old method has another name or shape.

## Re-rating stale rows (`tools/compat/rerate.py`)

Rows of `docs/data/mods.json` rated "fails" long ago often predate fixes, and probe results never override client or corpus rows. `rerate.py`
re-tests them: `python tools/compat/rerate.py --mc 1.12.2 --status fails [--source client,corpus,probe,none] [--name frag] [--limit N]`.
It selects the rows, finds each mod's jar with `tools/dev/verify/picker.py` (the folders of `verify.sh`, the same version rules) and the
dependencies the row's notes name (`requires X`, the package of a `NoClassDefFoundError`; `--deps file.tsv` adds `mod name<TAB>fragment,fragment`),
and plans groups of at most `--group-size` (3) mods of one Minecraft version. Each group becomes a temporary suite run by `tools/dev/verify.sh`
(own port, `run-verify/zz-rerate-*`), after waiting until `--min-free-gb` (6) of RAM is free; the log goes to `from_client.py` with the label
`rerate <date>` (new "client" rows; the old rows stay and rank lower). `--plan` prints the groups and the rows it cannot test (no jar, a required
dependency missing) and starts nothing; `--dry-run` runs but rates into a scratch copy. The old -> new table is printed and written to
`build/devtools/rerate-<date>.txt`. Unit tests: `python -m unittest tools/compat/test_rerate.py`.

### What a world can never show (reach check)

`tools/dev/verify/reach.sh <suite ...>` starts the server of each named suite once, without the self tests, and lists per mod the biomes, dimension types, structures, placed
features, naturally spawning mobs and items that nothing in the world places, spawns, crafts or lists (`verify/reach/reach.js`). Results: `build/devtools/reach/<suite>.txt`, one
`REACH <kind> <mod> <reachable> of <all> | <names>` line each. A name in the list is a question, not a fault: look in the original mod first. Mods that spawn from
their own spawner, list a mob without any biome, or keep things for commands are the same there. The kind `spawn_asked` names the mobs a 1.7.10 or 1.12.2 mod did put on a
biome's spawn list and no biome of the running world has: those are the ones to look at first.

## Practices learned on 2026-11-16

- **Wiki links.** `python tools/dev/check_wiki_links.py` checks every relative link and anchor in `docs/wiki` and `README.md` and lists pages Home.md does not link; run it after adding a page.
- **A client that fails mod loading stays open.** NeoForge shows its error screen and the process never exits, so a script that only waits for the game to quit hangs. Poll
  `logs/latest.log` (and the process) for the failure or success line, then stop the game yourself. `tools/dev/client-once.sh` is not on master yet; until it is,
  the rule applies to every ad hoc client script (`verify/client.py` already kills the game after its steps).
- **Combined suites find defects single suites miss.** `atm9-1201-all` (every mod of the ATM 9 batches together) found defects that the single suites (`atm9-1201-1` to `-7`) did not (for example a capability lookup recursing to a stack overflow in the server tick, commit 5bf6309c1).
  Run a combined suite before judging a batch of 1.20.1 changes; it has no baseline entry yet.
- **Port clashes between parallel runs.** `verify.sh` derives `server-port`, `query.port` and `rcon.port` from `VERIFY_PORT_BASE` (default 25570, plus the suite index). Two verify runs
  at once (two worktrees) must use different bases, for example `VERIFY_PORT_BASE=25770`, or the second server fails to bind.
- **The entity count of `mixed` varies.** `entities_alive` of that suite has been seen between 462 and 531 against a baseline of 526 on identical code (random spawns, AI deaths).
  Re-run once before reading a drop as a regression; the other metrics of the suite (failed mods, problems, crash reports) do not vary.
- **A server that exits with -1 during mod loading** (no crash report, log ends mid-load) may have been killed by another run: `pkill`-style cleanups, a timeout of a parallel
  `verify.sh`, or `kill-server.ps1` of a second checkout. Check for a concurrent run before looking for a defect, and run one java at a time per machine as far as memory allows.

## Client scenarios

`tools/dev/verify-client.sh [scenario ...]` runs scripted checks in a real client (a game window opens for a few minutes per scenario; one client at a
time; no argument runs every scenario). Scenarios are `tools/dev/verify/scenarios/<name>.txt`:

```
mods: 1.7.10 Thaumcraft-1.7.10        one line per jar: <version-folder> <jar fragment>, looked up in SEARCH (verify/client.py) for that version (below); folder . = mods/ itself
world: minecraft:flat                 optional (default flat)
player: mortal                        optional: mortal (takes harm), falls (falls) or real (both). Otherwise the test player takes no harm and hovers where there is no ground within four blocks
                                      below it, in survival too; a scenario whose steps look at health, damage, effects, falling or flight gets the matching mode by itself
script: 1.12.2 zen-client-forms.zs    a legacy script beside the scenario, copied to legacy-scripts/<version>/ (with KubeJS among the mods; version `.`: to scripts/, where the original CraftTweaker reads without a native one beside it)
kubejs: old1201                       the folder tools/dev/verify/scenarios/kubejs/old1201 is the game's kubejs/ folder from the start (startup scripts included)
data: Millenaire_0.9_data_b173        a zip found like the jars, extracted into the game directory (a mod's "put in the minecraft folder" part; empty folders kept)
server: [port]                        optional: a dedicated server with the same jars (port VERIFY_SERVER_PORT, default 25760) for the scenario to join
steps: smartmoving1710                the steps of another scenario run here, with this file's jars and world (one check list for two jar sets); logged as "steps from <name>"; a missing or circular reference fails
connect                               joins it (connect host:port joins another server); the step waits until the player is in the server's world
cmd /give @s thaumcraft:itemthaumonomicon   any RemoteControl verb as is (cmd, wait n, slot n, look yaw pitch, use, useitem, holduse n, button 0|1|2 [n] (a real mouse click, input events included), forcekey/forcebutton n on|off, ...)
open <folder>                             opens that world of saves/ (one the scenario wrote), answering yes to the layer's question; waits until the player is in it
restart [+<jar fragment>|-<jar fragment> ...]   saves and quits, puts jars of the mods: lines in the mods folder (+) or takes them out (-), starts the game again and opens the same world, the player where it was; `later: <jar fragment>` in the header leaves a jar out of the first start (twoversions1122-world: a second version of a mod comes and goes). The logs of the earlier starts are start<n>-latest.log beside the pictures
reload                                    saves, closes and opens the singleplayer world again (what quit and rejoin does to chunks, entities and block entities); the step waits until the player is back
expect LegacyScreen :: mc.screen == null ? "none" : mc.screen.getClass().getName()
shot tc4-book                         screenshot
logabsent StackOverflowError          fails when logs/latest.log contains the pattern
serverexpect ^1$ :: server.getPlayerCount()   an expect evaluated on the dedicated server's thread (binding `server`; needs server:)
serverlogabsent Server thread/ERROR   the same for the dedicated server's logs/latest.log, of every start of it (needs server:)
crashes: allowed                       the scenario wants a crash report; without this line one (game or server, also written on leaving) fails it
serverrestart                         the client leaves, the dedicated server saves and stops, a new process opens the same world and the client joins again (needs server:); its earlier logs are server-start<n>*.log
```

`expect <regex> :: <JavaScript>` evaluates the JavaScript in the game (`js` verb, bindings `mc`, `server`, `log`, Nashorn: numbers come back as `15.0`)
and passes when `re.search(regex, answer)` matches; it is retried for 15 s. `expect within <seconds> <regex> :: <JavaScript>` asks once a
second for up to that long: use it instead of a `wait` that only gives something time to happen (a quarry to dig, mobs to spawn, a world to
generate), so the step ends as soon as the game is there; keep a plain `wait` where the time itself is the point (a check that nothing
happened over a while, a timing measurement, a fixed settle before a snapshot or shot), the pattern would match before the event, or the
JavaScript changes the game (places, spawns, switches, teleports: asked once a second, it would do that every second, and sooner); the parser
refuses such an `expect within` (`ACTING_CALL` in `client.py`), and `python tools/dev/verify/client.py check [scenario ...]` checks files without
a game. A step whose answer starts with `error:`, `unknown command` or
`use: no block` fails too. A jar is looked up for the line's version: in the first search root with a matching file name, a jar marked
for that version wins over a jar that names no version. A jar is marked by its file name's first whole dotted Minecraft version
(`forestry_1.12.2-5.8.2`; `1.12` serves 1.12.2; a mod's own version such as Citadel's `1.8.1` does not count), else by a folder named for one
(`1.4.7/`, also spelt `1_4_7/` or `1-4-7/`): the file name comes first, so a native `jei-1.21.1-...` filed in `1.12.2/` is a 1.21.1 jar. A jar
marked for another version is never taken (`forestry` in a 1.4.7 line took Forestry 1.12.2 before) and the next root is searched; for `.` a jar
marked 1.21.1, then one marked nowhere, is taken. The run prints `jar: <version> <fragment> -> <path>` per line (what a PASS ran on), a line when several different jars tie (the sorted
first is taken), and one when only other versions' jars match (the jar then counts as missing). A missing jar gives SKIP: the last line counts and names what was skipped, and the run ends with exit code 3 when nothing failed (0 only when every scenario ran and passed). The first failing step gives `FAIL step line N '<step>': <answer>` and a `failure.png`.

The runner (`tools/dev/verify/client.py`, unit tests `python -m unittest discover -s tools/dev/verify`) prepares `run-verify-client/<scenario>`
(gitignored: jars in `mods/<version>/`, the jars of the main checkout's `run-perfmods/` except Iris Veil Compat, which needs the Veil library; `NOPERF=1`
leaves them out; no translation cache, no world), starts `tools/dev/quick-shots.sh` with `SCENARIO=control`, polls until the player is in the world
(8 minutes), runs the steps through `control/in/*.cmd`, then quits the game and kills only the java process of this checkout and game directory
(`verify/kill-client.ps1`). Results: `build/devtools/verify-client/<scenario>/` (screenshots, `latest.log`, `gradle.log`, and `report.txt` one level up);
exit code non-zero when a scenario failed.

**One client per group.** Scenarios given in one run that load the same mods in the same world type share one client: the first runs in the
world the client starts in, each next one in a new world (RemoteControl `newworld`, set up like the first: creative, noon, no daylight, mob or
weather cycle, `tp @s 0 150 0`), so no scenario sees another's world. The player hovers there: `/gamemode survival` before it stands on something drops it 210 blocks to its
death, and a dead player neither walks nor keeps items (`client.py check` prints a note; a failed step says `[player: DEAD ...]`). A group holds at most `VERIFY_GROUP_MAX` (default 8). A scenario runs in a
client of its own when it has `server:`, `script:` or `data:`, or its steps change what a new world does not reset (`mc.options`, system
properties, config or other files of the game folder, `title`, `connect`, `quit`, `forcekey`, `forcebutton`); `--no-group` (or
`VERIFY_NO_GROUP=1`) runs every scenario alone, and so do runs with `VERIFY_KEEP_SAVES` or `-PshotLoadWorld`. Results stay per scenario: a
scenario's `logabsent` reads the launch part of the log and its own part, its folder gets its screenshots, the group's `latest.log` and
`group.txt`. The first failure ends the group: the scenarios after it run again alone, each in its own client. A launch is about 60% of a
scenario's time (36 s median on a Linux machine), so a group of n saves about n-1 launches.

Shipped: `tc4-book`, `tc4-bow`, `fluid-bucket`, `te147-gauge`, `zen-client-forms`
(legacy ZenScript on KubeJS with TConstruct 1.12.2: a liquid's tooltip on its bucket, a `setLocalization` name, an ore-tag fuel burning, a script-hardened
block digging slower; KubeJS, Rhino and Architectury found through `SEARCH_EXTRA`), `create1165-chunk-unload` (1.16.5 Create's replaced `FULL` status:
`/create util chunk unload` keeps a chunk from loading until `/create util chunk clear`). Scenario JavaScript that reads block entities or calls legacy block code
runs it on the server thread (`server.submit`): `Level.getBlockEntity` answers null on any other thread. The player spawns in
the air at y=150: scenarios that need ground fill a stone floor at y=148 and `tp @s 0.5 150 0.5` first.

**Original worlds.** With `original: <spec>` the runner first lets the original game's server make a world (`original_world.py`, spec
`tools/dev/verify/original/<spec>.json`: Minecraft and Forge version, level type, seed, console commands, positions of the tile entities whose saved
NBT goes to `expected.json`; `<modid:name>` in a 1.7.10 command is the number that world gave the name, `<x+n>` and `<z+n>` count from the spawn
chunk's corner; `sample` surveys the columns of the chunks around the spawn into `expected.json`) with the scenario's jars, as
`saves/original-<spec>`, which the steps `open`. Needs `JAVA8_HOME` (or `JAVA_HOME_8_X64`) and `MINECRAFT_EULA=true`.

**Multiplayer.** With `server:` the runner starts a dedicated server before the client: folder `run-verify-client/<scenario>-server`, the scenario's jars in
`mods/<version>/`, offline mode, the scenario's world type (flat layers for `minecraft:flat`), survival, ops.json for the dev client's offline name
(`VERIFY_SERVER_OPS`, default `Dev`). The java command comes from `./gradlew writeServerSubTestLaunch` (no Gradle for the server's lifetime), with the
self tests and the autostop turned off (`legacyconnector.entitySelfTest`, `assetsSelfTest`, `autostopTicks`, `legacytest.autostop` set after the JVM
argfile: the last `-D` wins; the self tests register test content the client does not have, which the client refuses at login). The client starts in its
singleplayer world as usual and `connect` (RemoteControl verb `connect [host:port]`, default `127.0.0.1`: `localhost` may resolve to `::1`, where the
server is not bound) leaves it and joins; a disconnect on the way shows the title screen, not the end of the run. `stop` on the server's stdin ends it
after the scenario; the logs land as `server.log` and `server-latest.log` beside the client's. Shipped: `b173-join-server` (Rei's Minimap and
TooManyItems on a dedicated server; generator `tools/dev/verify/gen_b173_join_server.py`).

The window stays hidden (`legacyconnector.testWindow`) and the client is silent: `runClientTest` and `runScreenshotTest` start the game with OpenAL Soft's
null backend (`ALSOFT_DRIVERS=null`) and set `soundCategory_master:0.0`, `narrator:0` and `pauseOnLostFocus:false` in the test game directory's
`options.txt` (`-PtestSound=true` keeps the sound). To keep jars and game directories off the system drive: `SEARCH_EXTRA` (jar folders searched first, separated by `;` on any system)
and `VERIFY_CLIENT_DIR` (where the game directories go; no spaces in the path); `VERIFY_WORLD_TIMEOUT` (seconds, default 480, the build
included) gives a slow first start more time; `VERIFY_KEEP_CACHE=1` keeps the translations of the previous run (a player's second start); `VERIFY_KEEP_SAVES=1` keeps the game directory's saves from the previous run (a scenario that reopens a world saved by another build or setting, `id-prefix-world`); `VERIFY_EXTRA` adds Gradle properties to the client (`-PembeddedLibs` for a scenario with
a native Scala language provider: without it the layer's own Scala library on the development class path clashes with its module). A crash report written during the run (a crash at mod loading leaves the game open on its error screen) fails the scenario at once with the report's path and failure message, instead of after the world timeout. `JAVA_TOOL_OPTIONS` reaches the game JVM: `-Xlog:exceptions=info` logs every
exception with each frame it unwinds through, which finds the caller of an exception mod code swallows (with `-Djoml.debug=true`, JOML throws
on a heap buffer instead of reading its raw address; that found the xycraft147 crash). The 1.16.5 smoke test `botania1165` (Botania, Patchouli and Curios from
ATM 6) places Botania blocks, checks their block entities, opens the lexicon (Patchouli's book) and the inventory:

```
NOPERF=1 LEGACYCONNECTOR_TMP=<temp-folder>/<worktree> SEARCH_EXTRA=<folder-of-test-jars>/<worktree>/test-mods-1165-client \
  VERIFY_CLIENT_DIR=<temp-folder>/<worktree>/verify-client tools/dev/verify-client.sh botania1165
```

**Missing blocks and items.** A world saved with mods that are gone is asked about before it opens ([Configuration](Configuration.md#worlds-with-missing-mods)), which
would stop an unattended run. Every Gradle run except `client` and `server` therefore presets the answer (`-Dfml.queryResult=confirm -Dfml.doNotBackup=true`).
`-PworldQuestion=ask` asks as in a game (scenario `missing-content`), `-PworldQuestion=confirm` or `cancel` presets that answer and keeps the backup.
A server started without Gradle (a packaged jar) needs the two options itself when its world outlives a change of mods.

## Silent-failure checks

The server self test (`-Dlegacyconnector.entitySelfTest=true`, on in `runServerSubTest`) also runs `core/SilentFailureChecks` once at server start. They are read-only and target bugs that crash nothing and log nothing, which link and translation checks cannot see (Sinytra Connector's "attribute registration bypassed, SWIM_SPEED stayed 0, nobody can swim" class). Output: `SILENT FAILURE CHECKS: N passed, M failed`, then one `SILENT FAILURE CHECK FAILED: <check>: <offenders by registry name>` line at ERROR level per failing check (`tools/dev/run-subset.sh` prints them). Add `-Dlegacyconnector.selfTestFailFast=true` to halt the JVM with exit code 3 on any failure.

What is asserted:

- Attributes: the default attribute map of every legacy living-entity host type of both versions (and the player map) exists and has a positive base value for max health, movement speed, step height, gravity, safe fall distance, fall damage multiplier, scale, NeoForge `SWIM_SPEED` and `NAMETAG_DISTANCE`, plus follow range and attack damage for mobs (attack damage and block break speed for the player).
- Network: no `legacyconnector` payload is registered for the configuration phase (login-phase payloads are not possible through NeoForge's registrar; a handler in either early phase would break proxies and vanilla-compatible joins), the play-phase `LegacyPayload` is registered, encoding a `LegacyPayload` twice gives identical bytes (NeoForge's packet splitter may run an encoder more than once), encoding does not mutate the payload, and decode(encode(p)) equals p.
- Registries: every host entity type is registered under its host id; every non-vanilla block has a default state, every non-vanilla item is not air and has a non-empty default stack, block items place registered blocks, and every non-vanilla sound event resolves to its own location.

Not covered: music and sound playback (client only; a global hook that cancels or swallows sound events cannot be seen on a dedicated server), proxy login (Velocity modern forwarding needs a real proxy), client rendering (missing models, renderers, textures; see the screenshot tests).

## Original against ours (pure members, values only)

Many functions of the old game need no world: `MathHelper`, `BlockPos`, `Vec3`, NBT, texts, noise, and, once the original's own `Bootstrap` has filled the
registries, the values of blocks, items, stacks, enchantments, effects, tabs, biomes and recipes. The check
"original against ours" calls each of them in the official client jar and in the shim with the same generated inputs (fixed seed, edge cases first) and
lists every answer that differs: member, input, the original's answer, ours. Nothing of the jar's code is written or printed.

```
bash tools/dev/original-check/run.sh                # fetches the official jars from Mojang, compares 1.12.2, 1.7.10 and Beta 1.7.3, deletes the jars
bash tools/dev/original-check/run.sh 1.7.10
./gradlew originalCheck -PoriginalVersion=1.12.2 -PoriginalJar=/path/to/client.jar -PoriginalFilter=MathHelper    # a jar of your own, one class
```

On GitHub it is a step of the Check workflow, after the gate. The jars are checked by their SHA-1 and are in no cache and no artifact.

**The last line is the result.**

| Line | Exit code | Meaning |
|---|---|---|
| `original check 1.12.2: ok` | 0 | every compared member answers as the original, or differs in the way `known.tsv` says |
| `original check 1.12.2: FAILED` | 1 | a difference nobody has explained (`DIFFERS`), or a line of `known.tsv` whose difference is gone (`GONE`: delete it) |
| `original check 1.12.2: NOT RUN (...)` | 3 | nothing was compared: no jar, another SHA-1, or the check found no difference between two classes made to differ |

The line before it counts what was compared **and what was not**. The full list is `build/devtools/original-check/<version>.tsv`: `ABSENT` (the shim has
no such member), `NO_INPUT` (nobody makes such an argument yet), `ORIGINAL_FAILED` / `OURS_FAILED` (needs the running game), `TIMEOUT`. "Compared in part": an
object in the answer shows something that cannot be read on both sides. "Only by their exceptions": no input got an answer from the original, so the
member is as good as untested.

**A difference** is a defect of the shim: fix it there from the values (never by copying the game's code) and put the value into a unit test
(`OriginalValues1710Test`, `OriginalValues1122Test`, `OriginalValuesB173Test`). If it is meant to be, add a line to `tools/dev/original-check/known.tsv` (tab separated: version, member,
a pattern that every difference of the member has to match, the reason, and if the pattern is `.` the number of calls that differ: more than that fails, and the report then lists every
one of them as a `CALL` line). Keep the pattern narrow: it is what still finds a new difference in that member.

**The jar is the game without Forge.** Where Forge changed the answer, mods got Forge's: such a difference is a line in `known.tsv` with that reason, never a "fix".

**Beta 1.7.3** is compared under the names the loader gives its mods (`BetaMappings`): vectors, boxes, `MathHelper`, noise, NBT, materials and biomes. Its blocks and
items are not started, so nothing that needs them is in the list.

**What cannot run alone** and is not in the lists: worlds, chunks, entities, containers, tile entities in a world, loot tables with a manager, rendering. A call that
gets `null` for its world counts only if the original answers all the same; a member without one such call is `NEEDS_WORLD`. Icons, language keys and biome colours
are there, but the original has no textures, today's language file and no colour map in this check.

**Which class next:** `python3 tools/dev/original-check/rank.py <version> <mappings folder> <report of the check> <folder with mod jars>` ranks the members by the number of mods that call them. **The value tables:** `BlockTable` (1.12.2,
`vanilla-1122.tsv`) and `BlockTable1710` (`v1_7_10/vanilla-objects.tsv`) in `src/originalCheck` write the table columns anew from the official jar: numbers and flags only.

**Mojang cannot be reached:** `run.sh` asks four times, with pauses of 20, 60 and 120 seconds, before it says `NOT RUN`.

**More classes:** add the name to `tools/dev/original-check/classes-<version>.txt`. If its members end as `NO_INPUT`, teach `Inputs` (in `src/originalCheck`) to make
the type. For whole blocks and items in a world see the vanilla oracle below.

**A shim filled with original bodies:** `-PoriginalOurs=<folder or jar>` puts those classes in front of the built shim. A body that runs inside the shim is then
compared with the same body in its own world.

## Vanilla oracle (1.7.10's own classes against the shim)

`tools/dev/scan_vanilla_overrides.py` finds vanilla queries the shim does not override at all. It cannot see a method that exists
but answers differently from 1.7.10 (stairs that lost the model's explosion resistance). The oracle covers that: it runs 1.7.10's
**real** block, item and tile entity classes on top of the shim, and compares their answers with the shim's vanilla objects.

- Build: `sh tools/dev/oracle/build_oracle.sh` (needs the devtools: `tools/fetch_devtools.sh`; set `DEVTOOLS=` to use another checkout's
  `build/devtools`). `BuildOracle.java` remaps the vanilla client jar to SRG names and copies every `Block*`/`Item*`/`TileEntity*` class
  below its base (and their inner classes) to `lcoracle/...`. It points a copy's own calls (`this`, `super`, its statics) at the copies,
  while references to other game classes keep their API names. It copies `Block.registerBlocks` and `Item.registerItems` into
  `lcoracle/Registry`, so the oracle objects get vanilla's constructor arguments and setters. Their registries are collected by
  `OracleRegistry`, which also answers `getItemFromBlock`/`getBlockFromItem` for oracle objects. It adds an empty `@Mod` (`lcoracle`)
  so that the loader translates the jar like any 1.7.10 mod. Before writing, it verifies every method the way the JVM will, using
  1.7.10's hierarchy with the copies under their originals:
  - a setter that returns `this` under its 1.7.10 type gets the copy's type;
  - a method that hands the copy to game code typed with the original class (a rail's shape update, a chest's neighbour check) throws
    instead.

  The build prints both lists. The jar holds Mojang's code: it stays in `build/devtools/oracle`, is never committed and never shipped.
- Run: put `vanilla-oracle-1710.jar` in `<run>/mods/1.7.10/`, then run
  `./gradlew runServerSubTest -PsubTestDir=<run> -PselfTestParts=oracle`. `OracleSelfTest` asks every block, item and tile entity the
  same questions on both sides, with the same arguments:
  - pure queries: per metadata the block keeps;
  - world queries: at a scratch position over stone, after `setBlockBoundsBasedOnState`, as 1.7.10's callers did;
  - item queries: per subtype 1.7.10 listed;
  - inventory queries for the container tiles.

  Each difference becomes `ORACLE MISMATCH <kind> <name> <query>: 1.7.10=<value> shim=<value>` (first 500 in the log). The summary line
  is `ORACLE SELF TEST: N blocks, M items, T tile entities, A answers compared; X mismatches (Y allowed)`, and the full list goes to
  `<run>/oracle-report.txt`. Without the jar the test logs that it was skipped.
- Intended differences (the modern game's shapes, stack sizes, drops from loot tables) are regular expressions in
  `src/main/resources/legacyconnector/oracle-allow.txt`, each with its reason.
- The run also writes `<run>/oracle-vanilla-1710.tsv`, which is what 1.7.10's vanilla objects held:
  - per block: hardness, resistance, light, opacity, slipperiness, sound, material, tab, neighbour brightness, random ticks, and per
    metadata the map colour, dropped item and damage, plus the usual quantity, and whether it is an opaque cube and a normal block, its
    render type and render pass;
  - per item: tab, 3D, enchantability, and rarity per metadata.

  The shim's vanilla shells load it from `src/main/resources/legacyconnector/v1_7_10/vanilla-objects.tsv` (`VanillaObjects1710`).
  After changing what the table records, copy the file there and run again.
- Limits:
  - The oracle uses the vanilla jar without Forge's patches. Where Forge changed a vanilla class (stairs and top slabs solid on their
    full sides, logs `isWood`), the oracle side shows the shim base class's default; the allowlist names those.
  - It also uses the shim's `Material`/`MapColor` objects, so a mismatch can expose a shim constant (`Material.web` blocking movement
    was one).
  - Copies handed to game code under the original type (see the build) are not compared.
- State (2026-12-08): 71,288 answers compared, 753 allowed. The 37 left are item unlocalized names: records (`item.record`), skull per
  metadata, sandstone normal/carved, the tallgrass shrub, brewing stand, flower pot, cooked fish. They are open because the shim's
  display names depend on the modern names. Fixed through the oracle: the table above; `Material.web`; obsidian's map colour; carpet;
  carrot and potato drops (`BlockCarrot`, `BlockPotato`); dirt and stone brick drop damage; air, spawner and snow-layer answers;
  dropper and brewing stand names; weighted pressure plates; the ender chest and daylight detector
  tile views; armour render indices; beacon payments; and the lit redstone torch, which compared the bare legacy name with the
  namespaced one and gave no power.

### 1.12.2 oracle

The same test for the 1.12.2 shim: 1.12.2's real `Block*`/`Item*`/`TileEntity*` classes against the shim's vanilla objects.

- Inputs (never committed): `build/devtools/mojang/client-1.12.2.jar` and `build/devtools/mcp/srg1122.zip` (mcp_config-1.12.2,
  `config/joined.tsrg`).
- Build: `sh tools/dev/oracle/build_oracle_1122.sh` writes `build/devtools/oracle/vanilla-oracle-1122.jar`. `BuildOracle1122.java` works like
  the 1.7.10 builder, with these differences:
  - It reads TSRG and copies to `lcoracle1122/...`. Its `@Mod` is `net.minecraftforge.fml.common.Mod` (`lcoracle1122`,
    `acceptedMinecraftVersions="[1.12.2]"`), so the loader translates the jar as a 1.12.2 mod.
  - Inner classes are copied with their enums. 1.12.2's state properties need the real `BlockStone.EnumType`, because a `PropertyEnum` takes
    only `IStringSerializable` values. Every copy and the registration point at the copied inner classes. A copy's own statics move with
    it, its state properties among them, and so do the block registration's reads of them (`BlockPlanks.VARIANT`). The private
    constants of `Block`/`Item` that the registration reads (`Block.AIR_ID`) are made again in the Registry from their initializers.
  - `lcoracle1122/Registry` copies `Block.registerBlocks` and `Item.registerItems`, plus every static helper of the same class that is
    private or touches the registries (`registerBlock`, `registerItem`, `registerItemBlock`). It also copies the anonymous classes the item
    registration constructs (the `ItemMultiTexture` mappers).
  - `Block.REGISTRY`, `Block.BLOCK_STATE_IDS`, `Item.REGISTRY` and `Item.BLOCK_TO_ITEM` become fields of the Registry. The registries'
    calls (`register`, `putObject`, `getObject`, `getNameForObject`, `getIDForObject`, `getObjectById`, `containsKey`, `getKeys`,
    `iterator`, `validateKey`, `getRandomObject`) go to `OracleRegistry1122`. Because of this, no oracle block or state ever reaches the
    game's registries or state ids.
  - Synthetic accessors (`access$000`) read the copy's own members.
  - A cast to a class of the copy's own chain (`(BlockSlab) state.getBlock()`) casts to the copy, and an `instanceof` of such a class
    accepts the copy or the game's class.
- Run: put the jar in `<run>/mods/1.12.2/`, then run
  `./gradlew runServerSubTest -PsubTestDir=<run> -PselfTestParts=oracle`. `OracleSelfTest1122` (registered in `Platform1122.afterPostInit`)
  compares the following:
  - Per block, without a world: the metadata it keeps (`getMetaFromState(getStateFromMeta(m)) == m`). Per kept metadata it then compares
    each side's state by property names and values, the metadata round trip, the opaque/full/normal cube family, render type, light,
    opacity, material, map colour, push reaction, power, the comparator flag, `hasTileEntity` and drops (`getItemDropped`, `damageDropped`,
    `quantityDropped`).
  - Per block, in the world: the shim's state is placed over stone at a scratch position. The oracle sees its own state there (an
    `IBlockAccess` view over the real world), so 1.12.2's code reads its own properties. Compared: the actual state, bounding and collision
    boxes, replaceability, hardness, comparator output, and per face the block face shape, `isSideSolid` and weak and strong power.
  - Per item: stack size, damage, subtypes (search tab), enchantability, names, tab, container item, main-hand attribute modifiers, and per
    subtype the use action and duration, rarity, glint and enchantability. Dig speed and harvestability are compared against sample blocks.
  - Per tile entity: the inventory and sided-inventory queries, like the 1.7.10 test.

  The output takes the 1.7.10 forms with a 1.12.2 suffix:
  - `ORACLE MISMATCH <kind> <name> <query>: 1.12.2=<value> shim=<value>` lines;
  - the summary line `ORACLE SELF TEST 1.12.2: N blocks, M items, T tile entities, A answers compared; X mismatches (Y allowed)`;
  - the files `<run>/oracle-report-1122.txt` and `<run>/oracle-vanilla-1122.tsv`. The second holds what 1.12.2's objects answered per
    block and metadata, and per item and subtype (rows `B|I <name> <meta|*> key=value...`; the `*` row holds the wide values and metadata
    0's, a metadata row only what differs; plain values: constant names, map colour indexes, tab labels, 1/0).

  The first stack trace per query and exception (either side) goes to `<run>/oracle-throws-1122.txt`; it tells an oracle defect from a
  shim one. The allowlist is `src/main/resources/legacyconnector/oracle-allow-1122.txt`. Without the jar the test logs that it was skipped.
- The vanilla table. `src/main/resources/legacyconnector/vanilla-1122.tsv` is a copy of `<run>/oracle-vanilla-1122.tsv`.
  `bridge/VanillaTable1122` reads it, and the shim's vanilla blocks and items answer from it before their defaults; the table holds
  plain values only, no Minecraft code. `Vanilla1122` and `VanillaBlocks1122` give each vanilla object its row by its 1.12 name
  (`Block.mcc$vanilla`, `Item.mcc$vanilla`). The row also sets the fields 1.12.2's constructors set (hardness, resistance, light,
  sound, name, stack size...). Mod blocks and items have no row.
  - Per state from the table: material, map colour, the cube family, light, opacity, push reaction, power flag, face shapes, drops
    (only answers that are the same for every random seed) and passability.
  - Boxes: the table holds a state's outline and collision box (`bb`, `cbb`) only when 1.12.2 computed it without reading the world (the
    oracle watches the world view it hands over). Boxes that read the world (doors, fences, walls, panes) and redstone power come from
    `VanillaGeometry1122`, which asks the modern state the block and metadata flatten to (the world's own state at the position when it
    is that state). `isSideSolid` stays the modern sturdy face.
  - Items: translation keys, subtypes, tab, stack size, damage, rarity, glint, enchantability, use action and duration, and the
    container item. A block item's key is its block's key with the item's per-metadata suffix, as 1.12.2's `ItemBlock` asked its block.
  - Blocks that had a tile entity in 1.12.2 but have no block entity now (note block, flower pot): the table names the 1.12.2 class
    (`te`), and `World.getTileEntity` hands out a view of that class (`TileViews1122.blockView`).
  - Refresh after an oracle or shim change: rebuild the oracle jar, run the oracle, copy `<run>/oracle-vanilla-1122.tsv` over the
    resource, and run the oracle again; the second run measures the shim with the new table.
- Limits: the same as the 1.7.10 oracle (no Forge patches; oracle classes inherit the shim's `Block`/`Item` for what vanilla did not override;
  methods that hand the copy to game code throw). In addition, oracle code that casts its world argument to `World` sees the view, which
  is no `World`.
- State (2026-12-11, with the vanilla table): 254 blocks, 411 items, 18 tile entities, 128872 answers compared; 1902 mismatches, 1664
  allowed (block 1832, item 65, tile 5; before the table: 8561). Of the rest, 1252 are `isSideSolid` (the modern sturdy face, by design)
  and 137 are states the test world cannot place. The smaller groups: map colours of shulker boxes and of mushroom-block metadata the
  modern stem folds, boxes that read the world, leaves (opaque and solid on the oracle server, which renders fast graphics),
  and oracle copies that compare `this` with `Blocks.X` (ore drops, the axe on vines).

## World generation simulator

`./gradlew worldSim -PsimJars=<folder>` runs the game's own overworld generator with the terrain code of legacy mods on it, without a game. The folder holds
translated jars (`checkLegacyMod -PkeepDir=<folder>`). Options: `-PsimVersion=1.12.2`, `-PsimSeed`, `-PsimChunks`, `-PsimRadius`, `-PsimBiome=<part of a biome
class name>` (`none` for no biome), `-PsimOut=<folder>`. The run writes maps and side cuts as pictures and prints `SIM ...` lines, among them `wrongAhead`: columns
whose height known ahead (`worldgen.oldLandAhead`) differs from the finished land. `java @build/worldsim.args` repeats it without Gradle.

- A `setup.txt` beside the jars names what a mod would have set up at start: `<static field> <method>`, `<array field> = <field>`, `<field> new`, or a class alone.
- `-Dsim.generators=<part of a class name>` also runs registered generators (`IWorldGenerator`) and draws the land after them; `-Dsim.trace=true` logs the steps.
- It is an offline result: it shows the land the code makes, not that a game loads or draws it.

### Biome maps against the original

`BiomeLayers1710Test` and `BiomeLayers1122Test` compare a hash of the old biome map of one seed with the number the original classes of that version give. When a
test fails after a change to the layers, the layers are wrong: never replace the number with the result of our own code.

## Modern vanilla oracle (1.16.5 to 1.21.1)

What vanilla Minecraft itself answers, for every version from 1.16.5 to 1.21.1, so stand-ins of removed classes (enchantment classes, `Material`,
damage sources, creative tabs) are written from the version they replace instead of from memory, and so the differences between versions can be
looked up.

- Build: `sh tools/dev/oracle/build_modern_oracle.sh [version ...]` (default 1.16.5 1.18.2 1.19.2 1.20.1 1.21.1).
  - `fetch_modern.py` downloads Mojang's dedicated server jar and official server mappings of each version, checked against the SHA-1 of
    Mojang's version manifest, into `build/devtools/mojang/<version>/`. From 1.18 the jar is a bundler: its inner jar and libraries are unpacked.
  - `RemapMojang.java` remaps the jar to Mojang's names (members looked up along the class hierarchy).
  - `ModernOracle.java` boots it headless (`Bootstrap.bootStrap()`, no world) and writes `build/devtools/oracle/modern-<version>.tsv`, about
    10 s and 100,000 to 160,000 answers per version. It uses reflection only, so one source serves every version.
  - The jars and the answers are Mojang's game and data: they stay in `build/devtools`, are never committed and never shipped.
- What is asked:
  - Every public no-argument getter of the registry objects (blocks, block states, items, item stacks, enchantments, mob effects, entity
    types, attributes, potions, sound events, and the rest of the built-in registries) that returns a value. Getters that take only a level
    and a position get an empty level and the origin.
  - Their fields of value types, and one level into value objects (block properties, food, entity dimensions).
  - Enchantments: costs per level, compatibility, and the items each one can enchant.
  - The static tables of the classes 1.21.1 dropped or changed: `Material`, `MaterialColor`/`MapColor`, `SoundType`, `DamageSource`, `Foods`,
    `Tiers`, `ArmorMaterials`, `CreativeModeTab`/`CreativeModeTabs`, `EnchantmentCategory`, `MobType`.
  - The data files that replaced code (damage types, enchantments, trims, chat types, banner patterns), and the file count per data folder.
  - A registry object prints as its id and a named constant as `Material:STONE`, so a 1.19.2 block's material reads as one.
- Read it with `python -I tools/dev/oracle/compare_modern.py`:
  - `get <kind> <id> [query-regex]` shows one object across the versions (`get enchantment minecraft:looting Cost`,
    `get block minecraft:oak_planks material|destroyTime`, `get static:DamageSource IN_FIRE`).
  - `report <out.md>` lists, per neighbouring pair of versions, the objects added and removed, the getters and fields that appeared or went
    away, and the answers that changed.
  - `stand-ins <version> <file.tsv>` checks expected answers (same four columns) against one version.
- First result (2026-12-13): the 22 enchantment stand-ins added for 1.20.1 match vanilla 1.20.1. Three older ones did not and were fixed:
  knockback's minimum cost (20 per level, not 25), piercing's maximum cost (always 50) and loyalty's minimum cost (5 + 7 per level).
- Query names are Mojang's names of each version, so a renamed getter shows as one query gone and one new. The oracle is vanilla without
  Forge's patches, like the 1.7.10 and 1.12.2 oracles.

## Rendering oracle (GL emulation against a CPU reference)

The legacy GL calls go through an emulation (`RenderContext`, the shim's `GL11`..`GL30`, 1.12.2's `GlStateManager`, the Tessellators,
`Framebuffer`) that batches geometry into modern render types. The rendering oracle finds where that draws something different from what
real fixed-function OpenGL drew for the same calls. Code: `org.kylebeep.legacyconnector.client.renderoracle`.

- **Recorder** (`RenderTrace`): every legacy GL entry point starts with a one-line hook `if (RenderTrace.on) RenderTrace.op(...)` (GL11 and
  `GL11Guard`, GL13, GL14, GL30, both `OpenGlHelper`s, `GlStateManager`, both Tessellators, 1.12's `WorldVertexBufferUploader` and
  `VertexBuffer.drawArrays`, both `TextureManager.bindTexture`s and both `Framebuffer`s; `tools/gen_gl_guard.py` emits the hooks of the
  generated files). Off, a hook is one static field read. On, only calls made from outside the emulation are kept (GlStateManager calling
  GL11 is the emulation's business), so a call the emulation drops still shows. `RenderContext.flushBatch` records an event (not drawn).
- **Reference** (`RefGl`, `RefDriver`): a CPU OpenGL 1.x pipeline (matrix stacks, immediate mode and client arrays, every filled primitive,
  clipping, perspective-correct texturing nearest/linear repeat/clamp, texgen object/eye linear with q, texture matrix, flat/smooth
  shading, culling, scissor, viewport, fog linear/exp/exp2, alpha test, blending with separate factors, equations and the constant colour,
  colour/depth masks, depth test stored as a 24 bit depth buffer stores it, clears, display lists, push/pop attrib). The legacy helpers are modelled after the original code (1.7.10
  Tessellator, 1.12.2 GlStateManager without its cache, both Framebuffers: creation leaves depth testing on and the window bound, a clear
  returns to the window, `framebufferRender` leaves its orthographic matrices). Lighting, stencil, logic ops, sphere maps, programs and
  other texture environments are not modelled: a scenario that needs them is reported SKIP.
- **Scenarios** (`OracleScenarios`): short legacy drawing sequences through the 1.7.10 path (`v7.*`) and the 1.12.2 path (`v12.*`), in a
  world frame and some also in a GUI frame (`@gui`) or a sky renderer's frame (`@sky`), each setting all the state it relies on. They
  include the regressions the oracle was built for: `texgen_screen*` (texgen through GlStateManager), `fb_alpha_carve*` (separate alpha
  blend factors), `fb_switch_batch`, `clear_after_batch`, `mask_clear_after_batch` (an alpha-only clear after batched geometry: the
  Betweenlands' sky rift), `texgen_projected_cube` (eye-linear texgen through a projective texture matrix, divided per fragment),
  `fog_linear_textured` (legacy fog parameters on textured geometry, also in a sky frame) and `program_units` (a GLSL program reading
  three texture units; the reference models it with the scenario's `RefGl.ProgramModel`, any other program is skipped).
- **Edge-case matrix** (`OracleMatrix`, `v7.m.*` and `v12.m.*`): each case is written once against a small `Leg` interface and runs through
  both legacy paths: every source blend factor against every destination factor, separate alpha factors into a framebuffer, every blend
  equation, every depth and alpha function with masks and references, the three fog modes and degenerate fog parameters, texgen modes and
  coordinates, every wrap mode pair under each filter (magnified and minified), every primitive mode with flat shading, culling and line
  widths, all sixteen colour masks (draws and clears), scissor and viewport boxes off screen or empty, colours and depths out of range,
  rotated, mirrored and sheared matrices, texture matrices, framebuffer variants, state changed between draws of one batch; 1.7.10 only:
  `glPushAttrib` per bit and display lists per kind of recorded state.
- **1.20.1 scenarios** (`v20.*`, frame `MODERN`): no trace; each scenario draws once with the native 1.21.1 API (the reference) and once
  through the 1.20.1 vertex adapters (`CompatBufferBuilder`, `VertexCompat`, `SharedBufferCompat`), and the two read-backs are compared. An
  exception in the adapters fails the scenario. `v20.m.*` covers every vertex format, primitive mode and writing style (chained, on the
  builder, raw element writes, bulk data, the one-call vertex), every colour overload, absent elements and the default colour.
- **Known differences** (failing scenarios that are not defects): wide lines land a pixel or two apart (the host draws lines as screen-space
  quads; `*.lines`, `*.prim_line*`); the host's shaders discard fragments with alpha 0 even with blending off (`*.color_range`);
  `glBlendFunc(SRC_ALPHA, ONE_MINUS_SRC_ALPHA)` writes vanilla's translucent alpha into a framebuffer (`*.blend_alpha_src_src_alpha`);
  minification without mipmaps differs by a few levels (`*.wrap_min_*`); a one pixel seam on a shared triangle edge (`v12.buffer_modes`).
- **Run**: `SCENARIO=renderoracle NOPERF=1 EXTRA="-PshotDir=run-shots-renderoracle" tools/dev/quick-shots.sh` (title screen, scenarios,
  quit; `-PrenderOracle=<name fragments>` in `EXTRA` runs a subset). The log line is `RENDER ORACLE: N scenarios, M passed, K failed`;
  `<game dir>/render-oracle/report.txt` lists each scenario, and each failing one has `main-` / `fbN-` `reference.png`, `emulated.png` and
  `diff.png` (magenta = differs). Pixels count as equal within 6/255 per channel or when a neighbour matches (edges); the main target is
  compared in RGB, framebuffers in RGBA; a scenario fails above max(16 pixels, 0.2 %). In a control session the same runs with
  `tools/dev/js.sh "Java.type('org.kylebeep.legacyconnector.client.renderoracle.RenderOracle').run('')"`.
- **Live trace of a real frame**: in a control session, `tools/dev/js.sh "Java.type('org.kylebeep.legacyconnector.client.renderoracle.RenderOracle').traceFrames(1)"`
  writes the legacy calls of the next frame to `<game dir>/render-oracle/trace-<time>.txt`, each with the bound draw framebuffer, colour mask,
  viewport and emulated quad count at that moment, and every batch flush with its callers.
- Not covered yet: real vanilla renderers through the oracle jars (the 1.7.10 client jar is not in `build/devtools`; `tools/fetch_devtools.sh`).

## Link probe (automated compatibility results)

Like the Sinytra Connector checker, `tools/compat/probe.py` translates mod jars offline, without starting the game, and records whether every
reference links:

```
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
python3 tools/compat/probe.py test-mods2 --mc 1.7.10 --version 0.3.18      # --dry-run to preview, --json out.json keeps the raw records
python3 tools/compat/probe.py --from-json out.json --mc 1.7.10             # convert an earlier run
```

When the folder holds several builds of one mod, only the newest is probed and the others are listed as "left out": in one mod set their classes would
answer for each other, and a mod would be rated by a field its other build lacks. A fork with the same classes under another name (JEI and Had Enough
Items) is a mod of its own: its newest build is rated in a further pass, in the same set without the archive it clashes with, and gets its own entry.
In the first pass the project with the most classes stands, because the other mods of the set link against it (a fork counts its versions its own way,
3.3 of a fork is not newer than 1.0.27 of the mod), and a server archive only when there is no other. Two mods that merely bundle one library stay both.
Such a pass translates only the forks (`checkLegacyMod -PcheckRate=<file with one jar path per line>`), and the output says how many passes ran.
An old library the layer replaces by a modern mod (JEI 4, Waila, Baubles) has no link result; its record names that mod (`bridge`) and the site says to
install it (`native`, not in `probe.json`). `--all-builds` probes everything in one set anyway;
`--only <regex>` probes a left out build alone. The 1.13.2 to 1.20.1 probes use the gap report, which this does not change.

- `--mc 1.20.1` (Forge 1.20.1 jars) runs `./gradlew gap1201` instead (no shim to link against: the jar is renamed like the layer does and every reference is resolved against Minecraft 1.21.1 + NeoForge + the other jars) and records the same kinds; corpus: `tools/compat/corpus1201.py test-mods-1201`, ranking: `tools/compat/gap1201_rank.py`, results in [Legacy-1.20.1-Corpus](Legacy-1.20.1-Corpus.md).
- **Fabric.** `--mc "1.20.1 Fabric"` (also 1.19.2, 1.18.2; 1.16.5 once the lane has it) runs `./gradlew gapFabric`: the folder's Fabric jars go through the lane's own
  translator as one set (`FabricSurvey`, the rules of `FabricLane`) and what is left is checked like the Forge jars, against Minecraft 1.21.1, NeoForge, the
  layer's helpers, Sinytra Connector and Forgified Fabric API, Kotlin and Cardinal Components for 1.21.1 (`fabric_probe.py` downloads the builds the
  regression sets pin, SHA-512 checked, into `build/fabric-probe`). The jars inside a jar count as its code. `<report>.status.tsv` has a line for every jar without a
  link result (`refused`, `version`, `failed`), for a needed mod nobody provides (`needs`: rated `missing-dependency`, Connector stops the game at it, so the mod is not listed) and for
  what the translation took out (`lost`: in the mod's note, not in the rating). A failed or missing jar is a layer gap, never "links"; the Forge reports write the
  same file. `fetch_probe_mods.py "1.20.1 Fabric" <dir>` takes content mods and libraries that no Forge build and no 1.21.1 build covers (`fabric_only_mods.py`).
- A 1.13.2 to 1.20.1 probe (and `tools/compat/atm9_run.py`, which calls it) needs `build/moddev/artifacts/neoforge-*-merged.jar` and the layer's classes: in a
  checkout without an earlier build (a fresh clone, a remote job's worktree) run `./gradlew -q createMinecraftArtifacts compileJava generateShimIndex` first, or the
  probe stops with "no build/moddev/artifacts/neoforge-*-merged.jar" (wiki [ATM 9 run](Legacy-1.20.1-ATM9-Run.md), "How to re-run").
- It runs `./gradlew checkLegacyMod -PlegacyJar=... -PcheckJson=<file>` on all jars as ONE mod set (mods that extend each other link), then
  merges the per-jar records into `docs/data/mods.json` with source `probe`.
- **What is not listed** (2027-01-01). A mod that needs a mod or library the set does not hold (`gap_dep`, every version, also when it links otherwise), what the
  layer skips for a native build (`native`) and what it does not translate (`obsolete`) have no row or count in `probe.json`; `mods.json` has no entry for
  `gap_dep` and `obsolete` (an earlier probe entry of that mod and version is removed) and keeps the `native` ones, which tell a searcher to install the
  native build. The run prints how many were left out and why. Engine mods stay listed.
- **Declared dependencies** (1.13.2 to 1.20.x; Fabric `depends` through the gap tool): a mandatory `mods.toml` dependency off the client, also of a nested
  mod, that no jar of the set declares or provides and that is not the game's, the layer's or a library of `libraries.tsv` makes the mod `gap_dep` even
  when it links.
- **Where a missing reference comes from** (`tools/compat/gap_origin.py`, stored in the record as `gapOrigin`, judged against the classes of every jar of the
  folder, jars in jars included, and for Fabric the native mods beside the set): ours (Minecraft, Forge, NeoForge, the layer, or code the jar ships that did not
  survive the translation: `gap_shim`, whatever else is missing), another mod's build without that member or class (`gap_mod`), an absent mod or library
  (`gap_dep`), removed Java code (`gap_lib`), or the mod's own defect (a class of its own it never shipped, `mod-defects.tsv`).
- **Wanted dependencies.** `docs/data/probe-wanted.json` (kept on `site-data` with the other data) lists per Minecraft version the missing mod ids and packages, who
  needs them, since when and in how many runs. With `--resolve-deps` the next run downloads them before its first pass. Dependencies the Modrinth search does not
  find by name go into `tools/compat/probe-deps.tsv` (version, id or package root, project slug or https URL with SHA-256). An entry goes when the dependency is found.
- **Another version of another mod** (`other_builds.py`, with `--resolve-deps`). The set holds the newest build of every mod, and a mod rated `gap_mod` because the
  newest build lacks what it uses is probed again in a small group: the mod, the other build and the jars its classes name, never two jars with the same classes.
  The other build is a pin of `probe-builds.tsv` (URL and SHA-256), else up to two older Modrinth builds of the same project that declare the missing members; a set
  with two copies of one package is tried without the copy that lacks the member. The better result counts and its note names the build; without one the row says
  `needs <mod> in another version; none found`. At most four groups per version, none after `PROBE_OTHER_BUILDS_UNTIL` (epoch seconds).
- **Cleaning published data** from before these rules: `python tools/compat/clean_site_data.py [--data DIR] [--write]` (local-pack runs, native and obsolete rows and
  counts; dry run by default). A local pack run (`atm9_run.py`) is no site data: `--write` records it in `tools/dev/atm9-probe.json`, which `gen_suites_1201.py` reads.
- `links` (every reference resolves; missing legacy API is synthesized) becomes status `loads`, `unresolved` becomes `fails` with the first
  unresolved references in the note. Library jars without a mod are not listed; a coremod jar listed by its plugin's mod container
  (`CoreModContainers`, Player API) counts as a mod: its record's mod has `"source": "coremod container"`, and the site note says so.
- **Three more kinds, in no percentage or two of them** (since 0.5.2; the site shows `native` and `engine` as non-rating statuses, left out of every
  percentage, every card's mod count and the pie chart's total, but still searchable and filterable):
  - `engine` ("Engine mod: not needed"): a renderer, performance, bug-fix, ID-extender, mixin-loader or profiler mod the layer never hosts, on ANY version. The list is
    `loader/src/main/resources/legacyconnector/engine-mods.tsv` (id, Minecraft versions, display names, modern replacement, reason): `LibraryBridges` skips those jars by it
    (a coremod with no `@Mod` class by its mcmod.info ids; one that a loading mod requires, `required-after:`, is hosted as a library instead: its classes and API load,
    its coremod, mixins, tweaker and access transformer stay off, and the log says so) and `tools/compat/engine_mods.py` feeds the site, so the two cannot drift. Client conveniences (Inventory Tweaks, JourneyMap...) are never in it. To add one, add a row
    (check it is engine-only), then `python tools/compat/migrate_engine_status.py` applies it to the existing `docs/data` files. An `engine` entry outranks a probe or startup-test
    result; a maintainer, client or community rating of works/partial (the mod really runs when hosted) outranks it.
    An engine mod's add-on that only works through it (Colorwheel for Oculus) goes on the list too: a required dependency on the engine mod would
    otherwise host it as a library with its mixins off, while the add-on's mixins still run into its half set-up classes (Oculus' batched entity
    rendering, null segments in a client's world rendering). An optional 6th column, `<native mod id>:<file>><file>` (comma separated, under
    `config/`), names settings the installed native replacement reads under another name: the layer copies the old file once when the new one does
    not exist (Oculus' `oculus.properties` to Iris' `iris.properties`, so the pack's shader pack choice carries over); without the replacement
    nothing is written. A pack without native Iris has no shaders: Oculus replaces the 1.20.1 renderer and cannot run translated.
    Finding candidates: `EngineSignature` (loader) flags 1.16.5 to 1.20.1 jars that look like engine mods but are not on the list. Such a jar registers no content
    (no Forge, FML or Architectury registry calls) and ships no gameplay data (recipes, loot tables, world generation, block/item tags). Many of its classes are mixins,
    and most of those mixins target the engine (renderer, chunks, lighting, storage, networking, the chat and connection machinery, data fixers), not gameplay classes.
    A jar needs at least two engine mixins (single-hook jars are too often client conveniences or one gameplay rule). It is only a flag: the jar
    still loads, since a client convenience can match too (known false positives: a GUI recolour and a light-level overlay, each with two to three
    render mixins). The game logs "looks like an engine/performance mod"
    when it translates such a jar. The gap tool writes `<report>.engine.tsv`, and `tools/compat/probe.py` lists the flagged jars as "engine suspects" and records
    `engineSuspect`. Check each flagged jar by hand before adding a row. `java -cp <loader classes + asm> org.kylebeep.legacyconnector.loader.EngineSignature <jar or dir>...`
    surveys a folder.
  - **Since 2026-12-21 `native` is no longer a rating**: a mod with a native NeoForge 1.21.1 build is rated by its own link result like every
    other mod (the maintainer wants the 1.16.5-1.20.1 numbers to cover every jar) and only carries the `nativeUrl` hint; only the libraries the layer itself skips for
    their native build are `native` (in `mods.json` alone since 2027-01-01), and so is an old library the layer replaces by a modern mod (NEI, JEI 4, Waila, Baubles, The One Probe,
    Patchouli; `bridge` in its record names the mod to install). Runs recorded before that date keep their `native` counts, and the site still draws them. What follows
    describes the lookup, which is unchanged, and the old status.
  - Packages several jars of the set ship (a fork beside the original mod, two mods shading two versions of a library): every jar is linked against its
    OWN copy, because the set is a download and no pack. What a game with both jars would break is listed beside the rating, never in it
    (`SplitPackageResolver.conflicts`: the launch's own choice of the copy, only members the jar really uses): `sharedConflicts` in the records, a
    "Conflict:" sentence in the mod's note, and a list in the probe's output. Jars with a common mod id are alternatives; only the first takes part.
    `checkLegacyMod` prints the same lines (`shared packages: A together with B: ...`) for a pack.
  - `native` ("Use the native 1.21.1 version", 1.20.1 only for now: `native_lookup.NATIVE_MC`): a NeoForge 1.21.1 build exists on Modrinth (lookup by file hash, then by project slug = mod
    id; `loaders=neoforge`, `game_versions=1.21.1`). Answers are cached in `tools/compat/native-modrinth.tsv` (sha1 or `id:<modid>` to project, slug, yes/no), so a probe
    runs offline with `--no-native` and does not hammer the API (one request at a time, own User-Agent); `--refresh-native` asks again. A mod that has a better-sourced rating keeps
    it and only gets the `nativeUrl` hint (shown on its page).
  - `soft` (1.20.1, shown as status `loads` with a note): every unresolved reference sits where nothing runs. `tools/compat/soft_links.py` reads the class files of the translated jar
    (`-Pgap.translated.dir`, the names the report uses), walks class references from the entry points (`@Mod` classes, event subscriber classes, service providers and mixin
    classes, which always count as reachable) and calls a symbol hard when a reachable class that is not an integration class holds it; another mod's API is soft only when `mods.toml`
    declares that mod as not mandatory. A Minecraft/Forge member no class holds is hard (cannot be shown to sit in dead code). `probe.py --detail <file>` also writes `<file>.soft.tsv`: per
    unresolved reference its holder class and verdict. The layer's `SoftLink1201` stand-ins only throw when executed, which is why such a jar can start.
  The soft verdict was checked on a server with 10 jars (8 loaded; the two failures were not unresolved-reference failures, see [Legacy-1.20.1-Failure-Classes](Legacy-1.20.1-Failure-Classes.md)).
  `python tools/compat/test_rating.py` tests the rules, `python tools/compat/card_numbers.py` prints the numbers of the site's version cards from `mods.json`.
- A probe proves only that a jar translates and links, never that it works in game. The site ranks it below player reports, maintainer, client
  and startup-test results, and the script never overwrites those. Re-running refreshes earlier probe entries.
- **Player reports and which entry decides a row** (site data, 2026-12-11). `tools/compat/build_reports.py` (workflow `compat-data.yml`) turns the issues labelled `compatibility`
  into `docs/data/reports.json`. The status is the issue's LABEL: `status: works|partial|loads|fails|crashes on startup|crashes in game` (`status: crashes` alone: not known when; startup = before the main menu); without one, an issue closed as completed counts as works ("closed as fixed"),
  else the status chosen in the form; closed as duplicate or not planned is left out. The label `awaiting retest` (a fix is released, the reporter has not confirmed) becomes
  `awaiting_retest` and a badge on the row. Name, version and Minecraft version come from the form, else from the `[Compat] <Name> <Version> (<MC>)` title;
  `tools/compat/report_names.py` resolves the name to the one listed for that version (rules in its docstring; special cases in `tools/compat/report-aliases.tsv`), the reporter's text is kept as
  `reported_as`, so several issues about one mod are entries of one row. `tools/compat/propose_issue_labels.py` proposes labels for existing issues (read-only, writes `build/devtools/issue-status-labels.tsv`).
  Rule of `merge()` in `docs/assets/site.js`: best tier first (player report, maintainer, in-game, startup test, offline check), except that a maintainer or in-game entry NEWER than the newest report
  decides instead; inside the winning tier the newest entry decides (same date: the better status). The row shows that entry's date, Legacy Connector version and kind of check.
  `tools/compat/compact_mods.py` (called by `probe.py`, `from_corpus.py`, `from_client.py`) keeps one `mods.json` entry per (mod, Minecraft version, source, mod version), the newest, and one spelling per mod.
  Tests: `python3 -I tools/compat/test_report_names.py`, `node tools/compat/test_site_merge.js`, `python3 -I tools/compat/test_site_data.py`.
- Every run is also appended to `docs/data/probe.json` (counts per result plus the per-mod list of the last 10 runs per version), which the
  pie chart page `docs/probe.html` ("Automated results" on the compatibility site) shows with a run selector and a history table.
  Site routes (hash, `docs/assets/site.js`): `#/` search across all versions (filters in the query: `#/?q=thaum&mc=1.7.10&s=works`), `#/mod/<mc>/<name>` one mod with every result and a prefilled report link, `#/automated[/<mc>]`, `#/resources[/<mc>]`, `#/about`; the old `#/mods[/<mc>]` and `#<mc>` links redirect to the search.
  Runs carry a `source` (the jar population: `modrinth` in CI, `mcarchive`, none = the maintainer's local corpus). The page shows one source per
  Minecraft version with a source switch (default: the source whose latest run has the most mods), and `probe.py` compares a run (`vs`,
  `--fail-on-regression`) only with the previous run of the same version and source. Scheduled and manual CI runs record a nightly-style version
  (`<latest release>-nightly.<run>.<sha>`); the workflow skips `b1.7.3` when Modrinth yields fewer than 20 jars. `python tools/compat/probe.py --self-test` checks the run matching.
- **1.2.5** (`--mc 1.2.5`, alpha) passes `-Pmappings125` to `checkLegacyMod`; the jars are hosted through the 1.4.7 chain, so the records come back labelled 1.4.7 and `probe.py`
  relabels them. Its history runs carry `stubCounts` (per mod: synthesized empty members it uses), `stubMembers` and `stubDistinct`, which the site shows in the Detail column and in a note on the 1.2.5 tab:
  "Ready to test" there includes calls of empty placeholders, so it is weak evidence. `python -I tools/compat/test_site_data.py` checks that every version in the data files is known to `site.js`, the issue template and the probe workflow.
- **Corpus results.** `tools/compat/from_corpus.py <report> <latest.log> <mc> [date] --dry-run` prints what a run would change; without `--force` it refuses to write when entries of other mod versions would be
  refreshed (a run of another mod set once overwrote about 150 entries).
- **Jar sources.** `tools/compat/fetch_probe_mods.py <mc> <dir> [--limit N]` downloads the most downloaded Forge mods of a version from Modrinth's
  public API (SHA-1 checked). The jars are only for the probe: keep them in a gitignored or temporary folder, never commit or redistribute them.
  Mods only on CurseForge: `tools/compat/fetch_curseforge.py <slug>[@fileId] ... --mc <version> --out <dir> [--all] [--list]` takes the
  project's file list from cfwidget and the jar from CurseForge's CDN (no API key; size and zip checked). Same rule for the jars.
- **CI.** `.github/workflows/probe.yml` runs fetch + probe for every supported version (1.2.5 in a separate, non-failing step: MCArchive jars, mapping download at build time; 1.15.2, 1.14.4, 1.13.2, the Fabric versions, 1.3.2, 1.1 and 1.0 in the second job `probe-new`, which starts after the first because both write the same data files) on every published release, weekly and on demand
  (`workflow_dispatch`, input `limit`; the input `versions`, e.g. `1.20.1 Fabric, 1.19.2 Fabric`, probes only those and skips the first job; one version is
  `tools/compat/probe_ci.sh <version>`), then pushes `docs/data/mods.json`, `probe.json` and `probe-wanted.json` to `site-data`. The jars exist only on the runner.
  Local runs against your own corpus (`test-mods2`) work the same way, only the committed results matter.

## Copy survey (could the old game's own code fill the stubs?)

`tools/compat/copy_survey.py --mc 1.12.2 <probe records>... --client <old client jar> --forge <Forge universal jar> [--limit 40] [--tsv verdicts.tsv] [--out report.md]`
takes the `stubbed` lists of `checkLegacyMod -PcheckJson` and asks of every stubbed Minecraft member whether its original code could be copied from the player's own old
jar at translation time instead. It only measures: nothing is copied and the loader does not use it. The judge is `CopyRules` (Gradle task `copySurvey`, loader tools,
package `copysurvey`); it follows everything the old method uses and checks each reference with the real `ShimLinker`. A wrong copy is worse than a stub, so it refuses with
one reason: `STUB` (reaches something the layer lacks or only has empty), `STATIC_STATE` (a copy would have its own disconnected state), `INSTANCE_STATE` (a field the shim
object lacks or never fills), `CLIENT`, `REGISTERS`, `CALLBACK` (only called as `super.x()`: the game has to call it), `OVERRIDDEN` (an old subclass had its own version),
`GAME_OBJECT` (blocks, items, entities, packets ... need a bridge), `CONSTRUCTOR`, `NO_INSTANCE`, `LOCKS`, `TOO_LARGE` (`--limit`, in methods). `STUB_RIGHT` means the
old code does what the stub does, `ANSWERED` that a runtime resolver already answers, `FORGE` that the member is Forge's own. The records and the report hold names
and counts only; never commit a Minecraft, Forge or mod jar, or code taken from one.
`--stubs <shim-liveness.txt>` judges the hand-written shim methods with a stub for a body that mods call (the audit's `call-to-stub` and `call-to-constant-stub`) in place of the
missing members; there `STUB_RIGHT` means that the old body returns the same constant. Results of both: `docs/agent-notes/worker-ncopy-2026-12-21n.md`.

## Translated gap surveys (1.16.5 to 1.20.1 jars)

The in-place Forge pipeline (1.16.5, 1.17.1, 1.18.2, 1.19.2, 1.20.1 jars) is measured offline with `Gap1201` (`./gradlew gap1165|gap1171|gap1182|gap1192|gap1201`, see the
version pages). With `-Pgap.translate=true` the jars go through the real `Forge1201Transformer` first, so the report lists what the layer leaves; `-Pgap.translated.dir=<abs dir>`
keeps the translated jars. Next to the report it writes `<report>.detail.tsv` (jar, kind, symbol). Nothing here starts a game or runs a mod's code.

```
./gradlew gap1165 -Pgap.translate=true -PgapJars=test-mods-1165/atm6 -PtargetJars=@<targets.txt> -PgapReport=<abs>/atm6.txt -Pgap.translated.dir=<abs>/translated-atm6
python -I tools/compat/link_rate_1192.py <abs>/atm6.txt.detail.tsv                 # link rate
python -I tools/compat/link_rate_1192.py --jars <abs>/translated-atm6 --meta test-mods-1165/atm6 <abs>/atm6.txt.detail.tsv   # + checked soft verdict
python -I tools/compat/multiloader_soft.py <abs>/atm6.txt.detail.tsv --jars <abs>/translated-atm6 --meta test-mods-1165/atm6 --md soft.md   # per-jar guards
python -I tools/compat/gap_survey_rank.py ATM6=<abs>/atm6.txt.detail.tsv Modrinth=<abs>/modrinth.txt.detail.tsv > ranking.md
./gradlew mixinCheck -PcheckJars=<abs>/translated-atm6 -PcheckReport=<abs>/atm6-mixins.txt   # mixin targets of the translated jars
python -I tools/compat/mixin_check_summary.py ATM6=<abs>/atm6-mixins.txt
```

`<targets.txt>`: Minecraft 1.21.1 + NeoForge + the game's libraries, one path per line, from `tools/compat/probe.py` `gap1201_targets()`; keep ONE NeoForge version in it
(`build/moddev/artifacts` may hold several).

**Libraries with a native build.** A library jar that has a native NeoForge 1.21.1 build (`libraries.tsv`, e.g. Create) is left out of the set by default, as if the
native build replaced it (`Gap1201.nativeReplaced`): it is neither translated nor a peer of the other jars. For a pack that runs its original jars, add
`-Pgap.keepNativeLibs=true` (every library jar is translated with the set, as in the game); `-Pgap.nativeMods=<jars or folders>` instead names the native mods
actually installed beside the set, and only their libraries are left out.

**Temporary folders.** Without `-Pgap.translated.dir` the gap tools translate into a temporary folder (`gap1201-*`), and the offline check (`checkLegacyMod`, `probe.py`)
into `legacyconnector-check*` folders; a run over a few hundred jars fills gigabytes. The tools (`loader/.../tools/ToolTemp`) delete these folders when they end, after a
failure or `System.exit` too; `-Dlegacyconnector.tmp.keep=true` keeps them. To keep them off the system drive, give every tool, game run and test one temporary root:
`-PlcTmp=<dir>` on the Gradle command line, or the environment variable `LEGACYCONNECTOR_TMP` once for the shell (for example a folder on a drive
with room). It sets `legacyconnector.tmp` (the tools' folders) and `java.io.tmpdir` (everything else the JVM writes to the temp folder) for every
`JavaExec` and `Test` task of both builds. Test: `ToolTempTest` (the folder is gone after a tool ends normally, with an exception and with `System.exit`).
The scripts follow the same variable: `tools/compat/probe.py` makes its scratch folders (`probe-links-*`, `gap1165-*`... with the translated jars) under
`LEGACYCONNECTOR_TMP` and deletes them when it ends (`LEGACYCONNECTOR_TMP_KEEP=1` keeps them); `tools/dev/verify.sh` starts the server from the launch file
Gradle writes, which carries the two properties. Every local build also deletes the older snapshot jars beside a new one (`build/libs`, `build/dist`,
`loader/build/libs`; release builds with `-Pmod_version` keep theirs).

```
$env:LEGACYCONNECTOR_TMP = '<temp-folder>'      # PowerShell, or: export LEGACYCONNECTOR_TMP='<temp-folder>'
./gradlew gap1165 -Pgap.translate=true ... -PlcTmp='<temp-folder>'                    # or per command
```

- **`tools/compat/link_rate_1192.py`**: a jar links when no Minecraft/Forge symbol is unresolved, "fully" when nothing is. Since 2026-12-17 a missing member of the layer's own
  stand-ins and facades (`legacyconnector/...`, `org/kylebeep/...`) blocks linking (it was counted as "other mods"; the line says how many jars that moves), and Fabric
  intermediary references of multi-loader jars (`net/minecraft/class_NNNN`, `method_`/`field_`/`comp_NNNN`, `net/fabricmc/`) are left out and reported on their own line,
  marked **NOT checked**: without the jars nothing proves that code never runs on Forge. `--legacy` reproduces the old counting, `--json` prints the counts.
  Test: `python -I tools/compat/test_link_rate.py`.
  - **Checked soft rule (`--jars <dir> [--meta <dir>]`, since 2026-12-18)**: `--jars` names the folder of the surveyed jars (best the translated ones that
    `-Pgap.translated.dir` keeps), `--meta` the folder of the original jars (their `fabric.mod.json`, and the names a translation replaced without a trace). With them
    `tools/compat/multiloader_soft.py` decides class by class: a symbol is soft only when every class of the jar that holds it is outside Forge's reach. Forge's entry
    points are the `@Mod` classes, `@EventBusSubscriber` classes, `META-INF/services` providers and the mixin classes a Forge-read mixin config lists (MANIFEST
    `MixinConfigs`, `mods.toml` `[[mixins]]`; a mixin only `fabric.mod.json`'s config lists never applies). Reach follows class references (constant-pool classes, super,
    interfaces) and every class a reachable class names in a string constant, so a `Class.forName` behind a loader or version switch counts as taken. Holders are found in
    the translated jar (class references, descriptors, the layer's stand-in text) and else in the same class of the original jar; a symbol no class holds stays hard.
    Intermediary references then count as gaps unless proven unreachable, and a jar whose every remaining Minecraft, layer and intermediary gap is proven unreachable counts
    as linking, on its own "soft" line (not in "fully"). A jar with no mod metadata at all (no `mods.toml`, `neoforge.mods.toml`, `mcmod.info`, `fabric.mod.json`)
    whose only entry is a modlauncher `ITransformationService` / `ILaunchPluginService` (a 1.16 Mixin bootstrap, a launcher security patch) is no mod:
    with `--jars` it is left out of every percentage on an "engine" line (`multiloader_soft.launcher_service`; the original jar decides when `--meta` has it). Legacy manifest keys (`FMLCorePlugin`, `TweakClass`, `Premain-Class`) are no entry points: NeoForge runs none of them.
  - **`tools/compat/multiloader_soft.py`** prints per jar how many of its symbols are soft and the guard of each: the `fabric.mod.json` entrypoint or the Fabric-only mixin
    that reaches the holder class, or "reached from no entry point" (an unused branch of a multi-version library); `--only all` takes every Minecraft/layer gap, not only
    the Fabric-intermediary and pre-1.17 MCP-named ones; `--md <file>` writes the table of excluded jars. Test: `python -I tools/compat/test_multiloader_soft.py` (compiles a
    small multi-loader jar with javac: Fabric entrypoint, Fabric-only mixin, Forge mixin, a class loaded by name, an unused branch).
- **`tools/compat/gap_survey_rank.py`**: ranking of one or more detail files without a corpus index (`gap1201_rank.py` needs the 1.20.1 corpus index of `corpus1201.py`).
  One jar column per sample (`LABEL=path`): summary (distinct symbols, jar x symbol, jars blocked, of which the missing symbols sit in 1 / at most 3 / at most 10 owner classes,
  intermediary left out), areas (rendering and client, world generation, Forge API, level and server, other Minecraft, the layer's stand-ins), top owner classes, top symbols, and
  the owner classes that alone block jars (fixing that one class makes the jar link). `--exclude <file>` leaves jars out (e.g. the Scorge-based ones), `--json` for scripts.
  Test: `python -I tools/compat/test_gap_survey_rank.py`.
- **Mixin target check (`./gradlew mixinCheck`, `Mixin1201Triage`)**: reads the mixin configs of the TRANSLATED jars and checks every injection, accessor, invoker, shadow and
  `@At` target name against the NeoForge merged jar plus the layer's classes (`-PcheckIndex=<jars and class dirs, comma list or @file>` overrides). The transformer has already
  renamed the annotation strings and removed the mixins it proved dead; the check adds its drop counts (`META-INF/legacyconnector/mixin-dropped.txt` of each translated jar) and,
  for every name that does not resolve, whether the jar's refmap maps it to a name that does ("refmap would resolve": 1.16 mods written with MCP names carry those names in the
  annotations). Names only, not descriptors: a resolved name can still miss its overload. An `@At` call or field that exists, but that the hooked 1.21.1 method does not
  use, is listed apart and as a `@NOCALL` line (Mixin finds no point there; calls the layer's own mixins add to that method also show up). The report ends with `@JAR`/`@MISS` lines that `tools/compat/mixin_check_summary.py`
  turns into the table on the estimate pages. Tests: `Mixin1201TriageTest`, `python -I tools/compat/test_mixin_check_summary.py`. For untranslated 1.20.1 jars use
  `mixinSurvey1201` (runs the target proof itself).
- **Which dropped hooks matter (`tools/dev/mixin_census_1201.py`)**: ranks what `mixinSurvey1201` reports over a corpus of untranslated Forge jars, by the number of mods that lose
  a hook in the same method, per lane: [Mixin-Dropped-Hooks](Mixin-Dropped-Hooks.md) and `docs/data/mixin-drops.tsv`. Run it on folders of jars
  (`mixin_census_1201.py 1.19.2=<folder> 1.20.1=<folder>`), or with `--from-report` on reports that exist. Close a target with a row of `forward/1.20.1/mixin-targets.tsv` and a
  loader test, then run it again.
- **Hooks that apply and never run (`tools/dev/mixin_lost_callers_1201.py`)**: 1.21.1 kept some methods and stopped calling them (`LivingEntity.eat(level, stack)`,
  `Enchantment.canEnchant`); the proof calls a hook there exact. This compares which classes call each hooked method in the 1.20.1 and the 1.21.1 jar, in plain Python
  (`docs/data/mixin-lost-callers.tsv`). A row with the flag `uncalled` moves such hooks to the method the game calls.

## Migrating item IDs in scripts and quest books

When a pack replaces a 1.12.2 mod with a native mod, a stack such as `old:material` with metadata 0 can refer to a different item from metadata 1. Build a shared map from the original stack variants and the installed native item registry. The provider policy can include several successors for a single original mod. Every comparison uses one locale, English (`en_us`) by default.

```sh
python tools/compat/localized_item_ids.py --legacy legacy.tsv --modern modern.tsv \
    --providers providers.tsv --output item-map.tsv
```

| TSV | Required column headings | Evidence |
| --- | --- | --- |
| Legacy | `legacy_id`, `metadata`, `translation_key`, `display_name`, `locale`, `source`, `provider` | Record the registry stack, including metadata 0, and its localized name. Add a `stack_kind` column with `variant`, `plain`, `damageable`, `nbt` or `unknown`. Positive metadata requires evidence that it denotes a variant. |
| Modern | `native_id`, `translation_key`, `display_name`, `locale`, `source`, `provider` | Record item registry IDs and their localized default names. Asset or language keys alone cannot establish item registration. |
| Providers | `legacy_provider`, `modern_provider` | Use the provider identifiers from the two evidence tables. Each row authorizes one pair. |
| Optional reviewed overrides (`--overrides`) | `legacy_id`, `metadata`, `modern_id`, `reason` | The target must exist in a listed provider. Record the source of the manual decision. An empty target explicitly holds an unsafe match for review. |

The output keeps one row per input stack, including candidates and source evidence for review. Only rows marked `resolved` contain a modern ID. Duplicate translated names on either side require review. Dynamic names, formatting placeholders, wildcard ingredients and durability or NBT conversion need separate treatment. Name resolution does not prove equivalent behavior or convert a stack's components.

Python consumers can load the table with `localized_item_ids.read_resolved(path)` and call `resolve_stack(mapping, legacy_id, metadata, has_nbt=...)`. Pass zero when the source format defines omitted damage as zero. Pass `None` for unknown metadata. A missing result preserves the original reference for review. Run `python tools/compat/test_localized_item_ids.py` to check these rules.


For a successor that delegates one material to a different mod or vanilla, the provider policy also accepts optional `legacy_id` and `metadata` columns. A row with both columns filled grants provider scope to that single concrete stack.

Pack tools can provide a separate, reviewed stack selector TSV with columns `legacy_id`, `metadata`, `legacy_tag`, `modern_id`, `components`, and `reason`. Store the complete source tag as Better Questing's typed JSON, including suffixes such as `:3` and `:8`. The components column holds a JSON object in the native item stack codec format. Confirm dynamic registry values against the target pack. Load the table with `read_stack_selectors(path)` and use `resolve_tagged_stack(selectors, legacy_id, metadata, typed_tag)`. A match returns the target ID and its components. A known empty source tag is `{}`. Additional keys, different NBT types and missing metadata require another explicit match.

## Mixins next to performance mods

Every mixin of the layer was checked against the mixin targets of Sodium, Iris, FerriteCore, ModernFix, C2ME and the other perf mods of `run-perfmods/`; the table, the rules for new mixins and the open points are in [Mixin-Audit](Mixin-Audit.md).

**Rule for new mixins (learned 2026-11-16):** a mixin into a vanilla class must not name a type or member that a performance mod retypes or replaces: a handler
parameter or `@Shadow` typed `Reference2ObjectArrayMap` crashed every pack with FerriteCore at boot (JVM verification), because FerriteCore changes the field's type.
Prefer injectors that need no such type (inject at `RETURN`/`NEW`, public accessors, MixinExtras `WrapOperation`) and check the table in the audit. The suite
`atm9-1201-stable` carries FerriteCore as a guard, so a regression of this kind fails `tools/dev/verify.sh` without a manual pack test.

**Rule for layer helpers (learned 2026-12-21):** a helper class that the forward tables name must not touch a Minecraft class in its static initialiser. Mods call helpers very early (a config read while mixins are still being prepared); a Minecraft class loaded then cannot take mixins any more and ModernFix aborts the launch (`MixinTargetAlreadyLoaded`). Build such values on first use (a holder class). `HelperStaticInitTest` scans every table-named helper; the ones that broke the rule when it came in are listed in `src/test/resources/legacyconnector/helper-clinit-baseline.txt`, which may only shrink. Not counted: `ResourceLocation`, `ResourceKey` and `Registries` (the loader loads them before any mod), and a helper that extends a Minecraft class (loading it loads that class anyway, where the original class was loaded). Stand-ins whose public constants mirror the original class's own may keep them (`SurfaceBuilder1165.CONFIG_GRASS` loads `Blocks` as 1.16's `SurfaceBuilder` did).

## State across world loads

A single-player session keeps its JVM when the player quits to the title and opens another world, so every static field of the layer and of the
shim lives on into the next world. A static that holds, or was derived from, something of one world is wrong in the next. Issue 113 was one case:
vanilla's component `EncoderCache` kept the failed encode of a holder of the first world's enchantment registry and served it for the equal, valid
holder of the second. Server stops and client logouts are therefore the lifecycle points to reset at.

**Rule.** A static (or a field of a singleton) must be (a) world-independent: registrations mods made while loading, built-in registry entries (items,
blocks, mob effects, potions), names, resource keys, log throttles, scratch `ThreadLocal`s of one call; or (b) keyed weakly or per level/server and
removed when that level unloads or that server stops (`LevelReleases.onLevelUnload`/`onServerStopped`, or a `LevelEvent.Unload` listener); or
(c) reset by one `WorldStateReset` action. Holders of datapack registries (enchantments, biomes, dimension types, damage types, structures, features,
trim materials, banner patterns, jukebox songs, painting variants), `RegistryAccess`/`HolderLookup` objects, ids derived from a running server's
levels and anything caching a result computed from them are world-dependent. Do not scatter `ServerStoppedEvent` listeners:

- `core/WorldStateReset`: `onServerStopped(Runnable)`, `onClientLogout(Runnable)`, `onWorldLeft(Runnable)` (both); register from the owner's static
  initializer; actions run on the thread that fires the event, one failing action does not stop the others.
- A per-thread value that holds world state is a `core/WorldLocal`, whose values are dropped for every thread when the server stops.
  `new WorldLocal<>(initial, true)` also empties every thread's slot on client logout. This option is for values that may retain client
  world state; server-only slots can wait for server stop. A generation counter beside a plain `ThreadLocal` is not enough: it ignores
  the old value, but an idle worker still holds it. For a computation or nested scope that can cross reset, capture `generation()`
  before reading world state and use `setIfCurrent` to publish or restore the value. Plain `set()` cannot distinguish an old task;
  a task queued before reset must carry the generation from the point where it obtained its world state, not capture a fresh one when it resumes.
- A generator or biome source that holds its level is a `core/worldgen/LevelBoundGenerator`: it lets the level go when that is unloaded or the server
  has stopped (not when the levels of a stopping server unload: their chunks may still be finished then).
- Loading-time `MapGenStructure` registrations (1.7.10 and 1.12.2) also outlive a server. At server stop the bridges clear the shim's world, saved
  structure data reference and chunk-start map on each tracked generator, without discarding the registration or changing its key. State kept in a mod's
  own fields is not implicitly cleared. Biome colour listeners are likewise process-wide, but their biome identity index drops both dynamic registries
  and its entries at server stop or client logout. The 1.7.10 lighting provider, 1.12.2 tooltip cache and Beta client portal, frame, inventory and
  player presentation state are released at client logout, even if no subsequent gameplay tick or draw runs.
- Reset on stop/logout, not on server start: the data pack reload of an integrated server runs before `ServerAboutToStartEvent`, so state remembered
  there belongs to the new world and a start-time clear would erase it.

**Removal (RFC 2.3).** Check the readers before adding a reset. For example, the 1.7.10 shim's private `Enchantment.BOOK_LIST`
only accumulated `addToBookList` arguments. It was not the public `enchantmentsBookList` used by villager trades: that array is built
from `enchantmentsList` at class initialization. The shim widener exposes `BOOK_LIST`, so its mutable `List` field must still link. Remove the
automatic retention instead: the method remains a compatibility no-op. `VanillaEnchantmentsTest` checks that repeated calls
leave both the compatibility list and the public snapshot unchanged.

**Thread inventory (RFC 2.5).** Run both checks from the repository root with JDK 21:

```sh
python tools/dev/static_state_audit.py --check --out build/state.tsv --locals-out build/locals.tsv
java -Xmx4g tools/dev/ThreadLocalSites.java src/main/java loader/src/main/java loader/src/coremodApi/java loader/src/coremodApi1122/java loader/src/coremodApi164/java > build/sites.tsv
```

The first report lists runtime and shim fields with same-file operations. The second parses Java syntax independently, including loader
and coremod sources. It reports fields, bindings (including parameters and aliases), and creation sites separately. Do not sum them as
unique slots. Inspect creation sites even without a matching declaration: both network codecs put a fresh local into a channel attribute.
`WorldLocal.local` and `ThreadRegion.place` are the backing slots; their payloads are not just plain atomic references.

Filter `risk` for `candidate` to find possible level, server, entity, registry and resource holders. Keep erased types, closures,
containers and indirect views in scope. `scalar` describes the declared payload only, not what a supplier captures. Check external writers,
container mutations, `finally` helpers and scope callers. For example, the loader's `Datagen1201.VIEW` can hold jar resources, while
`SafeLog` borrows a logging depth counter. Rhino's `OldScope` uses a context-owned key, not a Java `ThreadLocal` declaration.
This is a conservative source inventory, not a proof of reachability or release. It does not inspect generated bytecode, reflective
allocations, third-party implementations or arbitrary mod code.

Coverage check for the RFC 2 follow-up (base `ceaf7e8421`): the two inventories agree on 536 runtime/shim fields. The syntax
scan adds 24 loader/coremod fields. Of 560 declarations, 346 have a potentially reference-bearing payload and 214 have scalar
payloads. There are also six typed bindings and 557 creation expressions. These counts are a snapshot, not thresholds.

To cross-check a build, count `ThreadLocal.withInitial` and constructors of `ThreadLocal`, `WorldLocal` and `ThreadRegion` in the
main and loader class files by source file and line. The 564 calls here include three `this`/`super` delegations in `WorldLocal`
and four instance initializers each emitted twice by the two 1.7.10 `Block` constructors. The other 557 match the source sites
(allow the declaration line for a multiline initializer). Investigate unmatched calls rather than accepting equal totals alone.

| Owner | What may survive the call | Release or reason |
|---|---|---|
| Generation workers | Last region view and stand-in chunks | `ThreadRegion` checks region identity, releases idle slots on stop and rejects construction spanning a stop. `StepRandom` is a nested call stack, not a last-region cache. |
| Generation passes | Sign write-back set, sky chunk, decoration and village lookups | Sign flush empties the set before callbacks. Server stop drops the slots; computations publishing views check their starting generation. |
| Client and integrated callbacks | Beta focus and player override, tooltip handoffs, last boss packet | Logout or stop clears worker slots. A nested Beta close cannot restore a previous generation, even when its saved override was null. |
| Registry and loot bridges | Registry provider, failed decoding diagnostics, pending loot additions | Reset drops worker slots and provider fallbacks. Retry clears diagnostics even on the last failure. Loot additions apply to the matching table only. |
| Resource translation | `GameResourcesFolderPack.TRANSLATED_BLOCKSTATES` | One pack set's paths and content suppliers, not a level lookup. `Assets1122.translateAllLocked` replaces them on client pack translation; each opened pack freezes its own snapshot. |
| Diagnostics and rendering | `PacketFailures.LAST`, `IsbrhQuads.LAST`, block ID history | Weak throwable, captured geometry with texture names, or registered blocks and numeric IDs. Replaced by subsequent work or discarded with the thread. No live level is needed. |
| Per-call adapters | Spawn and skin guards, model bakery, sprite and pack callbacks | Restore the caller or remove in `finally`; retaining the resource or entity between calls is not intended. |

**Scanner.** `python tools/dev/static_state_audit.py [--summary] [--check]` reads the sources (no build needed) and writes
`tools/dev/agent-tasks/static-state-audit.tsv` (class, field, type, category, lifecycle, cleared-where) for every static whose type or name suggests
per-world state (level, server, registry/holder, block entity, entity, player, storage, scoreboard, recipe, scheduler, item stack, dimension map,
cache). `lifecycle` is `weak` (weak keys/values), `cleared` (some code clears or reassigns it: check it is a lifecycle point), `consumed` (a collection
whose entries hold a world, level, entity or block entity and which only loses single entries: what never comes for its entry stays), `thread-keeps` (a plain
`ThreadLocal` that can hold a world, entity, registries, a generator or a closure and is set somewhere without a finally that takes it back: a reset hook only
reaches the thread it runs on; make it a `WorldLocal`, or review it as `thread`), `world-local`, `none` (never cleared) or
`reviewed-<verdict>` from `tools/dev/agent-tasks/static-state-reviewed.tsv` (hand verdicts: ok, keyed, fixed, left, thread, with the reason). After adding a
static of these kinds, rerun it: a new `none`, `consumed` or `thread-keeps` row is a decision to take (make it world-independent, key it, or add a reset) and a line in the reviewed file.
The type of a field includes what the records and nested classes of the same file it names hold (`Map<UUID, Pending>` with `record Pending(World world, ...)`).
Rows marked `singleton-owned` are instance candidates reached by following declared source types from static instance roots and through direct
field construction. Check the actual root before classifying them: the same class can have a process-wide stand-in and session-owned instances.
`--check` also exits nonzero for these rows without a field-specific decision, and for unresolved static rows. Class wildcards do not cover instance
fields. Limits: the scan is not a Java parser or a reachability proof (for example, it does not follow arbitrary factory methods, registrations or
mod-owned object graphs). It matches clears by name and cannot tell a real lifecycle clear from one in an unrelated method.

Audit of 2026-11-24 (267 candidates): 145 world-independent, 23 keyed per level/server with an unload or stop hook, 42 weak, 37 cleared in the owner (reviewed
by hand), 10 fixed, 8 left. Fixed: the remembered registry access of `MigrateContext` (a fallback and the render thread's local both outlived the
world), the dimension ids of the 1.12.2 `DimensionManager` (numbered in order of first sight, so a second world got other ids than after a restart),
`EntityTracker.REMOVED` (returned the first world's entities by id), `VanillaVillageBuildings`/`VanillaOreGate`/`VanillaOreGate1122` caches (answers
from the first world's data packs, an empty answer before any server cached for good), `ArrivalUnstick` and the 1.6.4 `ModLoader` command bookkeeping.
Left: client statics that keep the old `ClientLevel` or player until the next client tick (Beta presentation classes; memory only, they compare by identity
and reset on a change).

Audit of 2026-12-25 (697 candidates): no `none` row left. Fixed: recipe managers, registries and biome registries remembered past their world (also
by script, 1.12.2 recipe and 1.16/1.19 worldgen code), a feature holder of the first world shared with an equal feature of the next, pending
attribute maps and login timeouts, and the last chunk or region generation workers held. The scanner now counts `field::clear` as clearing.
`cleared` rows are still only as good as the moment of their clear. The client scenario `world-a-then-b` looks for carried-over blocks and tables
and counts the levels left after a garbage collection.
Client check after a change here: scenarios `reload-twice-1710` and `reload-twice-1122` (create a world, quit to title, open another, act with enchanted and modded items), plus a
`jmap -histo:live` that shows no old `ServerLevel`/`ClientLevel`.

## A frozen world (`/tick freeze`)

NeoForge posts the level, client and server tick events in a frozen world too; the game itself stops entities, block entities, particles, animated textures and
weather one by one. Whatever the layer runs from a tick event in place of a part of the old world tick therefore asks `core.WorldRuns.now(level)` first, and a
a drawing time that belongs to the world is taken with `getGameTimeDeltaPartialTick(false)`. Entity drawing uses the rendered entity's freeze state instead:
players and entities carrying them still interpolate normally. Players, windows, sounds and the tick events mods listen to go on, so
an effect that a mod runs from its own tick handler still moves. Scenarios: `frozen-world`, `frozen-world-1152`, `frozen-world-rest`.

## Keeping the core mod-agnostic

Fixes are generic first (see `CLAUDE.md`). `tools/dev/check_mod_specific.py` enforces it: it scans the Java sources (comments ignored) for the
names in `tools/dev/mod-names.txt` and fails when one appears outside the designated places, which are any `compat/` package and the shim of
another mod's API (`legacyconnector/v*/codechicken`, `cofh`, `baubles`, `thaumcraft`, ...). Mentions that existed when the check was added are frozen
in `tools/dev/mod-specific-baseline.txt` per file and can only go down: `python3 tools/dev/check_mod_specific.py --update` lowers the numbers after you
remove some. A new mod-specific fix goes under a `compat/` package, labelled and keyed by mod id, so it stays easy to remove. If outside contributors
start sending per-mod fixes, the next step is a plugin interface plus a separate optional jar for them (how Sinytra Connector does it with ConnectorExtras).

**Forward tables.** `tools/dev/check_forward_tables.py` (part of `./gradlew check`) lints `loader/src/main/resources/legacyconnector/forward/`: two rows of
one stage with the same key (the loader keeps the last row of a key, so the earlier one silently loses; a generated `mc-classes` row below a hand row
of the same class is by design), rows repeated word for word in the other tables, and helpers of this repository a row names whose class or method
does not exist (`mc-calls`, `=args`/`=post:` tokens, `mc-fields` post helpers, `mc-bridges` argument helpers, `mc-defaults`, `forge-call-rewrites`), and
a class of the layer in `mc-`, `lib-` or `forge-classes.tsv` without its row in `stand-in-supers.tsv` (`standin`, it prints the row to add; what `Mc1201TablesAuditTest.standInSupersMatchTheSources` fails on).
Problems that existed when the check was added are frozen in `tools/dev/forward-tables-baseline.txt` (empty at the start) and may only shrink:
A `virtual` or `special` row of `call-redirects.tsv` with the owner `*` holds for every class of the game with a method of that name and descriptor. The check refuses one without a line in
`tools/dev/forward-rule-owners.tsv`: name the class (`=net/minecraft/item/ItemStack`, one row per class javac may write as the owner), or run `tools/dev/forward_rule_owners.py`, which lists
the classes of each source version (its docstring says which downloads it needs).
`python3 tools/dev/check_forward_tables.py --update` drops fixed ones, `--list` prints every current problem.
Across the in-place stages (1.16.5 -> 1.17.1 -> 1.18.2 -> 1.19.2 -> 1.20.1) a row applies to its stage's source and every older one, because each
chain holds every later stage: put a row in the newest stage whose source still has the shape. A copy of a later stage's row is redundant
(`Mc1201TablesAuditTest.noForwardStageRepeatsARowOfALaterStage` fails on one; `python3 tools/dev/dedup_forward_tables.py --apply` removes them). A row in a too old stage is a gap for the newer sources:
`python3 tools/compat/renamed_overrides.py` lists the rows that rename a method a mod can override (`mc-calls.tsv` "=" and `mc-members.tsv`) without the
`mc-bridges.tsv` row that keeps an override called; `--jars <dir> --mappings <loader.jar>` shows which of them the jars' classes override.
`check_forward_tables.py` prints the ones not yet in the reviewed list `tools/compat/renamed-overrides.txt` (`--update`), without failing.

`python3 tools/compat/dead_overrides.py <version> <jar or dir> ...` lists methods that the jars' classes override and 1.21.1 no longer has, without a bridge row: they link, load
and are never called. **Run it on a new source version's jars first.** Offline, no Gradle run; it reads the name tables a build left in `loader/build` (`--build <checkout>` points at
one, for a worktree). Forge and Fabric jars may be mixed; Fabric jars need `--intermediary <file>` (the jar of `net/fabricmc/intermediary/<version>` from maven.fabricmc.net, or its
tiny file). Without options only methods under an old id (`func_`, `m_`, `method_`) are listed: those override the game's method for certain. `--named [MODS]` adds public methods
under a plain name that at least MODS mods declare (default 3), which is where Forge's extension methods show (`getShareTag`, `onInventoryTick`); most others there are mod APIs.
Columns: mods, classes, method, old id or `named`, the game classes below, one example.
`--old-game <client.jar>` (the source version's client jar, your own download from Mojang, never committed) leaves out what the old game did not call either and
adds who called it (`tools/compat/old_game_callers.py`); a method without a vanilla id stays, marked `?`. `call row` at the end of a line: a `mc-calls.tsv` `@virtual`
row runs the override for calls from mod code, which says nothing about the game's own callers. Java passes and mixins are not read, so most rows near the top are
handled already.

A listed method may be handled already: by a loader pass (`BlockEntity1165Pass`), a mixin or event that finds it by signature (`ShareTags1201`), or the Forge facade. Read
before adding a row. A super class of another jar is followed (`--deps` names a library that is not in the set), and so are the default methods of mods' interfaces. Tested by `tools/compat/test_dead_overrides.py`.

For 1.12.2 and 1.7.10, which run on the shim, the question is another one: `tools/compat/uncalled_overrides.py <1.12.2|1.7.10> <jar dir> --runtime runtime.jar` lists the vanilla and Forge
methods that mods override on the shim's classes and the layer never calls, by number of jars. Methods called by handle or reflection show up too: grep the name first.
(`dead_overrides.py` is for the in-place versions, 1.13.2 to 1.20.1.)

`python3 tools/compat/abstract_gaps.py --jars <dir with 1.14.4.jar ...> --host <neoforge-...-merged.jar> --mods 1.14.4=<jar dir>` lists the other side: abstract methods of 1.21.1 that a class of an older mod lacks
(an `AbstractMethodError` when the game calls them). Loader passes written in Java (`codec()`, recipe serializers) are not known to it. For both tools a `mc-members.tsv` row does not carry an override; `mc-overrides.tsv` does.

`python3 tools/dev/audit_stage_rows.py` compares the call, field and bridge rows with the member lists of every source version and lists those whose member a later
version still had (`--apply` moves them up; then run the dedup tool). Run it after adding rows to a stage older than 1.20.1.

`audit_row_names.py` (the game's members), `audit_forge_row_names.py` (Forge's) and `audit_old_row_names.py` (1.8.9 to 1.11.2) in the same folder ask the other question: does a row name
a member that some version reading it really had? A row that names none is never met. They read the original jars from a folder outside the repository; a line they
print is a candidate to read, not a verdict.

**Unbounded world scans.** `tools/dev/ScanUnboundedScans.java` lists loops in legacy mod jars that step a coordinate by one, read the
world there (1.7.10 and 1.12.2 block getters) and end only on what the world answers, with no counter bound: they relied on 1.7.10's
bedrock floor and air above the top. Run it on the pack's jar folders (ASM, asm-tree and asm-analysis 9 on the class path):
`java -cp "asm.jar;asm-tree.jar;asm-analysis.jar" tools/dev/ScanUnboundedScans.java mods/1.7.10 mods/1.12.2`. Upward scans end at the top (air,
as in 1.7.10); downward ones end at the floor the shim worlds emulate below the lowest build height (one bedrock layer, air under it; 256 blocks deeper while a chunk generates), so
a new hit is a bug only if it reads the world through a path that does not emulate that floor.

## Bytecode check (VerifyError smoke test without the game)

`checkLegacyMod` also lists the abstract methods a translated jar's concrete classes and lambdas leave open (`OpenAbstracts`, `abstractOpen` in the
`-PcheckJson` record): an interface of the game or a library changed shape, the references all link, and the first call is an `AbstractMethodError`. It does
not change the jar's rating.

`checkLegacyMod` also runs `loader/.../tools/BytecodeCheck` on every translated jar (on by default; `-Pverify=false` skips it): ASM's data-flow analyzer
over each method of every class, client-only classes included, with type relations answered by `Hierarchy` from class files (nothing is loaded or
initialised): the translated jar and the other jars of the set, the shim, the synthesized API, and the classpath the task runs on (JDK, libraries,
Minecraft/NeoForge client classes, the layer's runtime). It finds what the JVM rejects as a `VerifyError` when the class first loads, which the link check
(owner/name/descriptor of references) cannot see: a value of one type passed where another is required (a 1.20.1 `ModelResourceLocation` handed to a
`ResourceLocation` parameter, a mixin handler typed with a field's old type), a wrong slot kind, a stack underflow.

- Findings are grouped by (expected type, found type): `found is not assignable to expected` once, with a site count and up to three example sites
  (`class.method(desc) insn #N (line L) INVOKEVIRTUAL owner.name(desc)`; `N` is the instruction index in the method, not the byte offset; the analyzer
  reports the first failing instruction per method).
- Unresolvable types are not errors (the link check owns missing classes): they count as assignable and are tallied as "unknown types"; a method whose
  control-flow merge needs an unknown class is skipped and tallied as "methods skipped".
- Output per jar: `verify: N classes, M methods, K findings in J groups (...)`, then the groups; a closing `verify: ... (all jars)` line sums the set.
  The JSON record (`-PcheckJson`, read by `tools/compat/probe.py`) gets `verify` (counts and `groups[]` with `problem`, `expected`, `found`, `sites`,
  `examples`) next to the older `verifyFailures` (failing methods) and `verifyErrors` (first 25 messages).
- `-PverifyFail=true` makes the task exit 1 when anything was found (CI). The check of a 100-jar set is bounded by the translation itself; the library
  class index is cached across jars.
- `./gradlew verifyClasses [-PverifyPath=dir,a.jar]` runs the same verifier over class directories or jars (default: the layer's own compiled classes), so
  a defect in the shim or bridges is found the same way. Unit tests: `loader/src/test/.../tools/BytecodeCheckTest` (synthetic ASM classes).

- Class structure (what the JVM raises as `IncompatibleClassChangeError` while linking): a class that `implements` a non-interface, `extends` an
  interface, or `extends` a final class (1.20.1 `BlockSource` is an interface, 1.21.1's a record). `final` is ignored for game classes that an access
  transformer opens (`public-f net.minecraft...` lines of the layer's own `accesstransformer.cfg`, of the set's jars, and of the checked jar), so
  TerraBlender's `OverworldBiomeBuilder` subclass and the layer's `$LegacyItemPredicate` stand-in are clean.
- The closing report groups over the whole set (the same type pair in several jars is one group, with the jars listed), then prints the number of
  distinct unknown types by package: those are the places the verifier is blind. The non-legacy jars of the set (Curios, GeckoLib...) are read into the
  hierarchy, so what remains unknown is mostly optional integrations with mods that are not in the set (JEI/REI/Jade/Waila/TOP APIs).
- Negative control used when the verifier was validated (2026-11-16; the switch and the `ModelLocation1201` pass are gone since legacy model locations are a
  `ResourceLocation` subclass again, see [1.20.1 client events](Legacy-1.20.1-Client-Events.md)): with the id() conversion pass left out,
  `checkLegacyMod` on ChemLib, SuperMartijn642 core lib and Wireless Chargers reports exactly one group `ModelResourceLocation is not assignable to
  ResourceLocation` (3 sites in 3 jars: `ChemLib ClientEventHandler.onModelRegister`, `ClientRegistrationHandler.registerModelOverwrite`,
  `WirelessChargersClient.register`); without the switch it is silent.

Measured (2026-11-16, Windows, `-Xmx3g`): the 108 ATM 9 jars and libraries of `atm9-1201-all` (22,801 classes, 157,263 methods) take about 85 s in
total, of which the verification is roughly 10 to 25 s over the translation alone; 110 1.12.2 jars (37,215 classes, 242,738 methods) about 2 minutes;
the `mixed` suite (1.7.10 and one 1.12.2 jar, 6,338 classes) about a minute. Findings on that data are in `tools/dev/agent-tasks/1.20.1-client-verify-findings.md`.
Shim-hosted versions are quiet (0 findings on 1.7.10 and `mixed`) apart from the synthesized LWJGL GLU classes in 1.12.2.

What it cannot see (so a clean run is not "the game works"):

- **Runtime casts.** A `checkcast` is accepted by the verifier whatever the type; a `ModelResourceLocation` cast to `ResourceLocation` out of a generic
  container (`Map<?, ResourceLocation>.get`), an `instanceof` that is never true after a type change, a `ClassCastException` from an unchecked
  generic, reflection and `MethodHandle` lookups by name: all fail only when the code runs.
- **Registration order, duplicate registrations**, event bus ordering, missing registry entries, mixin target changes and failed injections (the mixin
  check is `-PmixinExport`), `NoSuchMethodError`/`NoSuchFieldError` of members that exist in the link index but not on the real class.
- **Rendering and data**: models, textures, shaders, GUI layout, recipes and loot (see the resource check below).
- Stack-map frames (recomputed by the analyzer, not read), access checks (private/package access across classes), and types the verifier cannot
  resolve (unknown types count as assignable; an unresolved class in a control-flow merge skips that method).
- Methods the analyzer skips because of its limits are counted in `methods skipped`; none were skipped in the sets above.

## Call cycles (`tools/compat/FindCallCycles.java`)

Finds, without a game, calls that come back to themselves through the layer: a mod method calls a helper, and the helper calls the same method on
the same object again (a `StackOverflowError` in game). Compile the one file against ASM (`asm`, `asm-tree`, `asm-analysis`) and run it over
*translated* jars (`checkLegacyMod` with `-Dlegacyconnector.check.keep=<dir>`):
`FindCallCycles [--hooks] --game <merged game jar> --layer <loader and runtime classes> --mods <jar or dir>...`.
A cycle marked `guarded` passes a method that asks `SuperCalls.reentered`. Other guards (a `ThreadLocal` flag, a condition) are not seen, so read each
finding before changing anything. `--hooks` ignores which object is called and follows the layer's mixins instead.

## Link audit (whole pack against the real class path)

`tools/dev/LinkAudit.java` checks a folder of translated jars (the survey's `-Pgap.translated.dir`) against the class path the game runs on, without the game:
abstract methods left unimplemented (A), members that resolve to nothing (B), lambdas passed where their interface does not fit (C), mixin classes named from outside
(D), classes found nowhere (E). Run it from the repository root: `java -cp <asm, asm-tree, asm-analysis> tools/dev/LinkAudit.java <platform list> <jar folder> <out folder>`.

- The platform list has one jar or folder per line, and must include `build/classes/java/widened` (the layer's own classes). Without it, the layer's classes show as
  missing (E) and classes built on them are never checked (A drops).
- `./gradlew linkAuditPlatform` writes that list to `build/link-audit-platform.txt` (widened classes, the NeoForge merged jar, the run class path's
  libraries); `-PauditExtra=a.jar,dir` appends native mods installed beside the set or a kept synthesized API.
- Jars the loader never loads (every mod id is an engine mod of `engine-mods.tsv` for the jar's Minecraft version, as the loader matches them) are left out and
  listed with their reason in `<out>/not-loaded.tsv`. The version is `-Daudit.mc=<version,...>` for the whole set, else the `mcversion` of each jar's
  `mcmod.info`; when neither is known the id alone decides (the 1.7.10 Botania addon `alfheim` is a content mod, the 1.12.2 lighting engine of the same id is
  not). `-Daudit.engineMods=<tsv>` names another list; `-Daudit.engineMods=none` audits every jar.
- Shim-hosted versions (1.7.10, 1.12.2 and the versions hosted on them): translate the set with `./gradlew checkLegacyMod -PlegacyJar=@<list>
  -PkeepDir=<dir>`. Besides the translated jars it writes the synthesized API the game would generate for the set to `<dir>/synth/synth-<version>.jar`;
  put that jar on the platform list (`-PauditExtra`), or every synthesized class and helper shows as missing (E) and every stubbed member as B.
  `checkLegacyMod` translates the jars in parallel as the game does (`TranslationPool`: one thread per 768 MB of heap, the cores but two, at most 10);
  `-PcheckHeap=6g` allows more threads for a large set, `-PtranslationThreads=N` sets them (1 = one at a time); the checks and the report keep the jars' order.
- A package shipped by several mod jars (shaded copies of an API) resolves as the game resolves it: the jar whose copy of the package declares
  the most fields and methods wins (`SplitPackageResolver`), not the first jar read. The run prints how many classes were taken from a richer copy;
  an old API copy inside a library no longer shadows the API's own jar (about 1,600 false B rows in one 280-jar 1.7.10 pack).

## Applying mixins without the game

`tools/dev/mixin_apply.py` applies the mixins of a whole mod set to the classes they target, with the game's own Mixin and MixinExtras and the layer's own step
before the mixins of a class (`LegacyMixinPlugin`), but without the game. A set of 400 jars takes about a minute. `mixinCheck` above only compares names; this
one finds what stops the game when a class loads.

```sh
./gradlew linkAuditPlatform                          # once: the class path, build/link-audit-platform.txt
python tools/dev/mixin_apply.py --native <folder of native 1.21.1 mods> --translated <folder of translated jars>
```

The translated jars are those of a gap survey (`-Pgap.translated.dir`) or a game folder's `.legacyconnector/cache`. The native mods run alone without the layer, the
translated ones alone with it, then all together; with `--native` alone the second run is left out, which shows what the layer changes for native mods.

- `FAIL`: a class fails only in the last run, or fails over one of the layer's own mixins in any run. When Mixin says "cannot inject into ... merged by", record the
  overwrite with `check_layer_priority.py --snapshot <translated jars>` and raise the priority of the layer's mixin.
  In the game `ReplacedTargets` raises the number by itself for such a class, and the log says which hook of the layer met which mod's method.
  A layer mixin below priority 1000 that hooks inside a method needs a line in `tools/dev/low-priority-injectors.tsv` (`check_layer_priority.py` refuses it otherwise).
- `LOST`: a handler that a mod's mixin adds is called less often than before. Often that is the native mod's design (Sodium replaces the section drawing).
- `no result, Mixin applied nothing`: a required config failed in Mixin's prepare step, after which Mixin applies no mixin at all. Leave that mod out. `--native` refuses
  jars of older game versions; a translation cache writes the characters of a jar's name other than letters, digits, `.`, `_` and `-` as `_`.
- Failures the mods have alone are only in the reports (`build/mixin-apply/*.txt`). Config plugins do not run, so mixins for a mod that is not in the set fail there.
- What a handler does is not tested, and neither are the classes of mixins that a plugin adds by itself.

Test: `python tools/dev/test_mixin_apply.py`.

## Older NeoForge builds

The layer is compiled against `neo_version`, and its declared range starts at the first 21.1 build. NeoForge added, moved and changed members within 21.1, so a jar
that starts on the newest build can stop on an older one: a mixin finds no target, a class is not there. Every other test here runs with `neo_version`.

```sh
python tools/dev/check_older_host.py                 # neo_versions_checked of gradle.properties
python tools/dev/check_older_host.py 21.1.228        # another build
```

For each version Gradle makes that build's game classes and class path (`hostPlatform`, in `build/older-host/<version>/gradle`; the build is downloaded once),
with the Mixin, MixinExtras and FML that belong to it. The layer as compiled now is held against them, and what differs from `neo_version` is reported:

- `FAIL`: a class the layer's mixins no longer apply to. The game stops there.
- `LOST`: a handler of the layer that is called less often: an injection that quietly found nothing.
- `LINK`: a member or class the layer's code uses and the older build does not have (link audit, above).
- `UNCALLED`: a method of the layer that overrides one the older build does not have, so nothing calls it there.
- `NAMED`: a member or class the older build does not have, named in a table or in a string.

When the code provides for a difference (it asks `core/HostHas` first, or a second handler hooks the older call), add a line with the reason to
`tools/dev/older-host-known.tsv`. A `LINK` line covers one place, not the member everywhere. `EITHER` names two handlers of which every build calls exactly one.
A `FAIL` cannot be listed. A line that fits no version is printed as a note, so it can go.

The check does not start the game: a member that is there and behaves differently is not found, and neither is what only a running game shows.
It is part of the release pre-flight and runs weekly (`.github/workflows/older-host.yml`). Test: `python tools/dev/test_check_older_host.py`.

## Resource check (rendering smoke test without the game)

`./gradlew checkLegacyMod` (and so `tools/compat/probe.py`) also runs `loader/.../tools/ResourceCheck` on the converted assets of every jar, against the
jars of the same set and the vanilla 1.21.1 client jar (found in the Gradle cache, or `-Dlegacyconnector.check.vanillaJar=...`; switch off with
`-Dlegacyconnector.check.assets=false`). It finds the references that point at nothing, which is how nearly every purple-and-black texture and invisible
block starts: a model's `parent`, a literal texture, an item model override, a blockstate variant's model, and an element face's `#variable` that the parent
chain never defines (checked only for models a blockstate or the item folder uses directly, since templates are completed by their children); plus JSON that
does not parse and PNGs without a readable header.

Every problem gets a verdict so the layer is not blamed for the mods' own defects: **layer** (the original jar ships the file, or it is a vanilla file the
rename tables miss, but it is not there after translation) and **mod** (no original jar ships it, so the game showed it missing in 1.12 too). References into
the namespace of a mod that is not in the set are ignored (optional integrations). The probe record keeps both counts and the first examples (`[layer]` ones
first); the site shows them in the run summary and in each mod's detail, and `tools/compat/missing_report.py` lists the mods that lose the most.

What it cannot see: what a texture looks like, animations, lighting, translucency order, shaders, anything drawn by code, and 1.12 Forge-format blockstates
(translated at runtime, so they are skipped; blockstate models in the vanilla namespace that the runtime generates can show up as possible layer problems).
For those use the headless client tests (`tools/dev/survey.sh`, `quick-shots.sh`).


## Runtime problems (report section and `/legacyconnector problems`)

Besides the offline resource check above, the layer records broken content while the game runs, for every supported legacy version, attributed to the owning mod by registry namespace (never by mod name). One shared, thread-safe collector (`core/problems/LegacyProblems`) keeps at most 40 distinct subjects per mod and kind (later new ones only count as overflow), nothing is logged per record, and the result is one line in `latest.log` ("Legacy Connector problems (...): N in M mod(s)") plus a section at the end of `logs/legacyconnector-report.txt`, rewritten when the world is joined, when a dedicated server has started, and at exit.

| Kind (report token) | Meaning | Recorded by |
|---|---|---|
| `missing_texture` | a baked model's particle or face uses the missing texture (the sprite did not resolve in the atlas) | client, `ModelEvent.BakingCompleted` |
| `missing_model` | a blockstate or item model of the mod baked as the missing model | client, same event |
| `no_item_model`, `no_block_model` | a registered item has no inventory model, or a visible block has a blockstate without a model | client, same event |
| `no_lang_name` | the display name equals the raw translation key (blocks, items, entity types) | client, same event |
| `dropped_recipe` | a generated recipe was left out because an ingredient is a missing item (or its translation threw) | `RecipeBridge`, `RecipeBridge1122` (client and server) |
| `nbt_failure` | a legacy tile entity or entity threw (or produced a tag the chunk writer rejects) while saving its NBT; the chunk saved normally with that object's last good data | `NbtSaveGuard` (hosts of every version; server) |
| `dropped_data` | a data pack registry entry (damage type, biome, feature...) of a translated 1.20.1 mod that Minecraft 1.21.1 cannot decode was left out, with the entries that reference it, so that the registry load (and the world) survives; the reason is in the detail | `RegistryDataLoaderContainmentMixin`, `DataContainment1201` |
| `shader_fallback` | a core shader of a translated 1.20.1 mod was replaced by a no-op program so that the resource reload completes | `ShaderContainmentMixin` |
| `stand_in` | a block, item or mob effect of a translated 1.20.1 mod could not be created on 1.21.1 and is only a plain stand-in under its id (it does nothing in game; the player sees missing content, not an error); the subject is the id, the detail the registry and the reason | `ForgeApi1201.standIn` |
| `runtime_error` | an exception thrown in a translated mod's code that is not a missing API (FailureAttribution1201, LoadGuard1201): the mod is kept, not quarantined; the cause may also be another mod or the layer | `FailureAttribution1201`, `LoadGuard1201` |
| `late_registration` | a hosted mod whose classes native 1.21.1 mods call runs its postInit after every mod's common setup (`LegacyLifecycle`); what it registers there comes after the registries are frozen and is left out; the subject is the id and the registry | `LegacyRegistrar` |
| `workaround` | the layer did something another way than the mod did (it works, but not exactly as before): a registry a 1.19.2 mod made after the registries were frozen was added to the frozen root registry late | `Common1192.register` |
| `old_script` | a line of a KubeJS script for 1.14 to 1.20.1 that could not be carried over to the native KubeJS, or an error in one of its handlers; the subject is the file and line. The rest of the script runs. See [KubeJS scripts](KubeJS-Scripts.md) | `OldScope.say`, `OldScope.failed` |
| `mixin_dropped` | a mixin injection, injection point or mixin class of a translated 1.20.1 mod was dropped at translation because its 1.21.1 target is gone or changed shape (a name-only `@Inject` whose `CallbackInfoReturnable<T>` no longer fits the method's return type counts too); that part of the mod does nothing. The subject is the dropped entry, as listed in the jar's `META-INF/legacyconnector/mixin-dropped.txt`; a hook whose target still exists but whose method no longer makes the call it names is found when the game loads that class (`UnappliedHooks`) and counted too; neutralised members that still answer are not counted, and neither are hooks a `covered` row of `forward/1.20.1/mixin-targets.tsv` names (a gone target whose work 1.21.1 does itself: the row holds the 1.21.1 member and one line of proof, `tools/dev/check_forward_tables.py` fails a row without it; the file lists them as `covered ...` lines and the translation notes say "covered by 1.21.1"; they make no degraded entry and no problem) |

Only plain vanilla-loader models are scanned for textures; models that draw by code (legacy renderers, wrappers) are not asked. Blocks with more than 64 states are sampled.

Section format (one `census` line per mod with registry counts, a `problems` line per mod with problems, indented example lines, a total line):

```
Runtime problems (written 2026-11-16T12:00:00; ...)
  census examplemod: blocks=12 blocks_with_model=11 block_entities=2 block_entities_with_renderer=1 entities=3 entities_with_renderer=3 items=30 items_with_model=29
  problems examplemod: missing_texture=1 missing_model=0 no_item_model=1 no_block_model=1 no_lang_name=0 dropped_recipe=2 nbt_failure=0 dropped_data=0 shader_fallback=0 load_failure=0 runtime_error=0 mixin_dropped=0 stand_in=0 late_registration=0 workaround=0 old_script=0 total=5
    missing_texture examplemod:thing#facing=north: a face uses the missing texture
    dropped_recipe examplemod:gizmo: an ingredient cannot be expressed (missing item or empty ore name)
total: 5 problem(s) in 1 mod(s)
```

`blocks`, `items`, `entities` and `block_entities` come from the registries (also on a dedicated server); the `*_with_*` values only exist in a client session. `/legacyconnector problems` (any player, no cheats needed) prints the same numbers per mod in chat, worst mods first, and names the report file. `tools/compat/from_client.py` reads the `problems` lines: it appends them to a mod's note and rates a mod with problems in 10% or more of its content `partial` instead of `works`.


## Mod survey (per-mod evidence from a real client)

`tools/survey/survey.py` turns mods that are only rated "loads" (they translate offline, nobody looked at them in the game) into evidence-based ratings. Design goal: roughly 5 seconds per mod, so the whole set (about 1,400 jars on 1.7.10 and 1.12.2) fits in two hours.

- **Batches.** One real client (the `runScreenshotTest` control session, perf mods included, `--noperf` opts out) loads 30-60 jars at once into one superflat world; the translation cache is reused between batches. A batch that never reaches the world is bisected down to the offending jar (rated "fails", with the log line). Library jars listed in `tools/survey/libs.txt` are added to every batch. A batch is capped (`--budget`, default 8 minutes of staging, `--load-timeout`); mods not reached are "unknown" and retried by the next run.
- **Bulk scripts.** `enumerate.js` reads the block, item, entity, biome and dimension registries once per batch (attributed by namespace; the namespace-to-jar map comes from `legacyconnector-report.txt`). Per mod, `showcase.js.tpl` runs once on the server thread: it clears the stage, places up to 27 sampled blocks in a grid (exceptions are counted) or spawns up to 12 entity types in a ring, then a control `shot` follows. All commands of a batch are queued at once as control files, so there are no per-item waits.
- **Rating.** From the log scan per namespace (missing texture/model lines, exceptions with the mod's packages in the stack, load failures), placement and spawn exceptions, and a cheap image check against the empty stage (share of changed pixels, share of missing-texture magenta). `works` = content present and no evidence of trouble; `partial` = any problem; `fails` = load failure or the batch crash isolated to this jar; `loads` = no content of its own (nothing to show); `unknown` = not reached. Results are one JSON per jar in `run-survey/results/<mc>/`, JPEG q90 shots in `run-survey/shots/<mc>/` (both gitignored).
- **Commands.** `python tools/survey/survey.py run --mc 1.12.2 --jars "<dir>" [--group 40]` (resumable: jars with a result are skipped; run it again in a loop for unattended use), `stats`, and `merge [--dry]` which adds source "client" rows to `docs/data/mods.json` (never touching maintainer or player entries; "loads" results add nothing). It waits for a free game slot (`--max-games`, default 2 machine-wide) and kills only its own client.
`tools/survey/` turns mods that are only rated "loads" (they translate offline, nobody looked at them in the game) into evidence-based ratings, unattended and without an agent. Goal: about 5 seconds per mod, so all jars (1.12.2, then 1.7.10) fit in a couple of hours.

- **Start**: `python tools/survey/survey.py run --all` starts a fully detached background process (survives closing the terminal and the agent session) and returns at once. It loops over all 1.12.2 jars (`1.12.2 test mods`, `test-mods-1122`, `run-subtest/mods/1.12.2`) and then the 1.7.10 jars (`test-mods*`), skips jars that already have a result, restarts crashed or hung games itself (hard per-batch time limits), kills only its own client (by exact PID; the command line carries `run-survey-main`), waits politely while other agents already run 3 games (`--max-games`), and exits when done (file `DONE`). A single instance only (`lock`).
- **Stop / progress**: `python tools/survey/survey.py stop` writes the `STOP` file the driver polls (delete it before starting again); `status` prints `heartbeat.json` (updated every 10 s: phase, jars done, jars/min, own game PIDs), `progress.log` is the driver's log, `timing.csv` the batch timings.
- **Where things land** (`run-survey-main/` beside the main checkout, gitignored): `results/<mc>/<jar>.json` (raw evidence per jar), `shots/<mc>/` (JPEG q90 per mod), `client-rows.json` (the rated rows), `game/` (the client's run directory and `logs/latest.log`, `last-batch.log` the previous batch's log). The scripts are copied to `run-survey-main/tools` at start, so removing a worktree does not stop a run.
- **Apply**: `python tools/survey/apply.py [--all|--mc 1.12.2] [--dry]` rates the evidence and merges source "client" rows into `docs/data/mods.json` (idempotent; the driver runs it every ~50 jars and at the end; maintainer and player entries are never touched; "loads"/unknown results add nothing). Rating: `works` = content present and nothing wrong; `partial` = a placement or spawn threw, missing texture/model or error log lines for the mod, missing-texture magenta or nothing visible in its shot; `fails` = a load phase failed with nothing to show, or the jar alone crashes the client before the world; `crashes` = the client crashed while showing its sample.
- **Method.** One real client (the `runScreenshotTest` control session, perf mods included, `--noperf` opts out) loads 30-60 jars at once into one superflat world, the translation cache is reused between batches, and a batch that never reaches the world is bisected down to the jar. Library jars listed in `libs.txt` are added to every batch. `enumerate.js` reads the registries once per batch (namespace to jar from `legacyconnector-report.txt`); per mod `showcase.js.tpl` runs once on the server thread (clears the stage, places up to 27 sampled blocks or spawns up to 12 entity types) and one control `shot` follows; all commands of a batch are queued as control files, so there are no per-item waits. The latest.log is scanned per namespace (missing texture/model lines, exceptions with the mod's packages in the stack) and each shot is compared with the empty stage (changed pixels, missing-texture magenta).

## 1.20.1 data census (codec validation without the game)

`./gradlew codecCensus1201 -PcensusJars=<dir of 1.20.1 jars> [-PcensusMode=raw] [-PcensusLimit=n]` converts the data of every jar with `DataConverter1201`, then decodes it with the
1.21.1 codecs: data pack registries through the game's `RegistryDataLoader` (per element), recipes/advancements/loot tables/item modifiers/predicates/tags per file, and
core shader stage references. Mod content is stubbed by id; errors naming mod ids or types are counted as "needs mod". Output: `build/devtools/census1201/summary.md` (per type: ok, failing,
needs mod, top error shapes with file and mod counts) and `results.tsv`. Regression fixtures: `RegistryKillersTest` (loader). Containment of what still fails at run time:
`RegistryDataLoaderContainmentMixin` (registry elements of legacy mods are dropped with their dependents, `dropped_data`) and `ShaderContainmentMixin` (`shader_fallback`).
