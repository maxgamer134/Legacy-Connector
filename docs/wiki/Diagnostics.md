# Diagnostics

What the files a reporter can attach (and the offline probe) say about a mod, without playing. This page has one section per audit; the
runtime audits (stub-hit census, swallowed exceptions, reflection misses, world-generation writes, shader/draw audit, in-game probe key) are
added by their own sections below the offline ones. Switches: [Diagnostic switches](Diagnostic-Switches.md); bug report bundle:
[Troubleshooting](Troubleshooting.md).

## Offline audits (translation time)

Everything here reads bytecode only. It says where a mod and the layer **do not meet**; it never says the mod misbehaves. Treat a line as
a lead: open the member, look at what the mod does there, decide.

### Liveness index of the shim

Generated at build time next to the shim index (`generateShimIndex` writes `legacyconnector/shim-liveness.txt` into the runtime jar;
code: `loader/.../shim/ShimLivenessGenerator.java`, data class `ShimLiveness`). It reads **every class of the runtime** (shim, bridges, adapters,
core, mixins), resolves each call and field access to the shim class that declares the member, and records:

| Entry | Meaning |
|---|---|
| method `L` | a call from layer code reaches it, directly or through the body of a method that is itself reached (fixed point), through a supertype's declaration, or because it overrides a JDK/host method the host calls by itself. A mod's override of it can run |
| method `S` | only the body of a method nothing live calls refers to it: it runs only if a mod calls that method |
| method absent | nothing calls it: **a mod override of it never runs** |
| stub `E` / `C:v` / `T` | the body is empty / returns a constant / only throws, and no shim subclass implements it for real |
| stub `G:f` / `SS:f` | a virtual-field accessor (`mcc$get$x` / `mcc$set$x`) that only reads / writes a field of its own class |
| field write `W` / `I` / `S` / absent | written by live code after construction / only by constructors / only by dead shim code / never written |
| field read `R` / `S` / absent | read by live code / only by dead shim code / never read |

Constructors and static initialisers of the shim are roots (every legacy subclass runs them). Calls of virtual-field accessors are ordinary
calls of those static methods, so a getter whose body is a constant or only reads a local storage field shows as a stub. Not covered:
reflection by the layer (a method looked up by a string), and *which receiver* a live call is made on (a method the layer calls for vanilla
entities only counts as live; this is why `Entity.getBrightnessForRender` in 1.12.2 was never flagged: shim particle code calls it).

### Translation audit

Code: `loader/.../audit/TranslationAudit.java`. It runs over each translated jar (after the rename onto the shim, so the forward layers
`v1_6_4` and older are judged on the 1.7.10 shim plus the `v1_6_4` classes), caches its result next to the translation cache entry
(`<jar>.audit.json`, tied to the digest of the liveness index) and costs well under a second per jar.

| Kind | What it found | Typical cause |
|---|---|---|
| `override-never-called` | the mod overrides a shim method nothing in the layer calls | a hook of the legacy game the layer never fires (`WorldProvider.getLightBrightnessTable`, `Entity.updateFallState`, `EntityLiving.getMaxSpawnedInChunk`) |
| `override-era-uncalled` | the mod overrides a method the layer calls that its own version's game never called (`audit-eras.tsv`) | `Item.getDamageVsEntity` on 1.7.10 |
| `field-read-never-updated` | the mod reads a legacy field nothing writes (not the layer, not the mod) | a field the shim declares but no bridge keeps current (`Entity.chunkCoordX` before it followed the position) |
| `vfield-read-never-updated` / `vfield-read-constant` | the same for fields shown through `mcc$get$` accessors: the getter reads storage nobody sets / returns a constant | |
| `vfield-write-dropped` | the mod writes a virtual field whose setter is empty or fills storage nothing reads | a write that changes nothing in the game |
| `field-write-never-read` | the mod writes a field nothing in the layer reads back | `Entity.fireResistance`, `riddenByEntity` |
| `field-write-self-read` | the same, but the mod reads the field itself (a scratch field of the mod's own code), listed apart and last | `RenderBlocks.aoBrightnessXYZNNN` |
| `call-to-stub` | the mod calls a shim method that does nothing and that the layer itself never calls (a live hook's default is not a stub) | `EntityTameable.playTameEffect` |
| `call-to-constant-stub` | the same for methods that return a constant; often the right default (a colour, `false`), so listed apart and last | |
| `reflection-unresolved` | a constant name given to `ObfuscationReflectionHelper`/`ReflectionHelper` or `Class.getDeclaredField/getMethod` is not a member of the shim class (SRG names are mapped first) | the `field_184764_bw` case |
| `reflection-phantom-field` | the name resolves to a field the shim only declares for reflection; the layer updates it through accessors, so reflection sees a dead copy | |
| `override-shim-only` | the override is reachable only from code the layer never runs | low value; kept for completeness |

Findings that are expected live in `loader/src/main/resources/legacyconnector/audit-allowlist.tsv` (`kind`, member pattern, **reason**; a line
without a reason is rejected) and `audit-eras.tsv`. Constructor-only fields (value classes such as `Vec3d.x`) are not reported at all: that is how
they work.

False positives to expect: constants that are right (`ColorizerFoliage`), methods that are meant to be inert on 1.21.1 (anaglyph, window calls),
hooks of the legacy game the host replaced with something else the layer already honours. Add those to the allowlist with the reason.

### Where it shows

* `logs/legacyconnector-report.txt`, under each jar: one line of counts and the five biggest entries per kind.
* `logs/legacyconnector-audit.json` (in the bug report bundle): every finding of every jar, `{jar, mc, mods, audit:{kinds:{kind:[{member, sites, examples}]}}, unfinished:{counted:[...], notCounted:[...]}}`.
  `unfinished` holds the members the jar refers to that link but do nothing yet (`transform/UnfinishedMembers`): `counted` under the keys the running game counts their calls by, `notCounted` the fields and constructors, which it does not count. For a 1.20.1 jar these are its soft links. Files of older builds do not have it.
* `./gradlew checkLegacyMod -PlegacyJar=a.jar,b.jar -PcheckJson=out.json`: the same per jar in the record (`audit`), printed with the link report.
* `python tools/compat/audit_report.py out.json [--mc 1.12.2] [--tsv w.tsv] [--md w.md]`: the ranked worklist (kind, member, number of mods, sites,
  example mods). `tools/compat/probe.py` writes `docs/data/audit-worklist-<mc>.tsv` after a run (a run with `--source` only with `--audit-worklist`; the probe workflow passes it, and its lists land on the `site-data` branch).
* Switch: `-Dlegacyconnector.audit=false` skips the audit at launch.

### Versions

1.7.10 and 1.12.2 have their own shims. 1.6.4, 1.5.2, 1.4.7 and 1.2.5 jars are renamed onto 1.7.10 names and call the `v1_6_4` forward layer
or the 1.7.10 shim: they are audited like 1.7.10 jars against the same liveness index (one index, all shims: `v1_6_4` and `vb1_7_3` classes are
indexed too). Liveness is the layer's, not per era; the era file is the place for "live for the layer, never called by that era's game".
Beta 1.7.3 mods are audited against `vb1_7_3`. The 1.20.1 lane has no shim; its audit is the next section.

### The 1.20.1 lane

A 1.20.1 jar is translated in place, so there is no shim to compare against. The audit (`transform/Audit1201`, same channels: `<cache>.audit.json`, the
report lines, `legacyconnector-audit.json`, `tools/compat/probe.py --mc 1.20.1` and `docs/data/audit-worklist-1.20.1.tsv`) reads the original jar (Forge
1.20.1 jars name Minecraft's own methods with SRG ids `m_123_`, so a declared `m_` method is an override) and the translated jar. Offline: `gap1201`
writes `<jar>.audit.json` next to every translated jar (`GAP1201_TRANSLATED_DIR`), and the probe puts it in the records.

| Kind | Meaning |
|---|---|
| `override-removed-method` | A mod class overrides a Minecraft method that 1.21.1 no longer has (or with another descriptor: the example says what 1.21.1 has instead) and no row of `mc-overrides.tsv` / `mc-bridges.tsv` forwards it: the game never calls the mod's code. Table row or bridge goes in `forward/1.20.1/`. |
| `soft-link-hot` | A soft link that throws (`SoftLink1201Runtime.fail`) in a tick/render/constructor/interaction method of an Entity, BlockEntity, Screen, renderer, menu or widget subclass. Run every tick, so the error repeats. |
| `soft-link` | Every other soft link, with its treatment: `throws`, `ignored` (fluent), `no-op`, `default`. Grouped by missing symbol. |
| `mixin-dropped` | A mixin class or injection the translation removed (target gone or reshaped), from `META-INF/legacyconnector/mixin-dropped.txt`. |
| `mixin-neutralised` | A mixin member kept but answering a default or going through a migration helper. |
| `event-never-posted` | A `@SubscribeEvent` handler or `addListener(Class)` whose event is a facade class nothing constructs (needs the `B` lines of the liveness file) or a class absent from 1.21.1. |
| `facade-stub` | A call into a `legacyconnector/v1_20_1` facade method whose body is empty, constant or throws (the liveness stub classification). |
| `reflection-unresolved` | An SRG name string (`m_123_` / `f_123_`) with no mapping or whose Mojang name no 1.21.1 class has as a method or field. |
| `data-not-converted` | Data files left in a 1.20.1 layout (plural folders `recipes`, `loot_tables`, `tags/items`...) or with `forge:` types in recipes. |

The log of a session says which of these a mod really reached, each under its own heading of the ledgers below, so the two can be read side by side:

| Link report | Ledger heading (`logs/legacyconnector-degraded.txt`) | Written by |
|---|---|---|
| `soft-link`, `soft-link-hot` | "member missing in 1.21.1 answered by a stand-in" (`no-op`, `default`; a member that throws also logs "Soft-linked symbol executed", one that hands its object back "Soft-linked symbol ignored") | `SoftLink1201Runtime` |
| `facade-stub` | "call reached a stub or default return of the legacy API"; only the stubs whose missing effect a mod can notice say so, a stub that is the right answer in 1.21.1 stays silent | `Stubs1201` |
| `event-never-posted` | "legacy event with subscribers that the layer never posted": handlers of one of the layer's own event classes that nothing in the layer makes. An event the layer does post, whose cause did not happen (nobody was hurt, no player joined), is under "old event with subscribers that did not come in this session", which is no fault. An object registered on both buses is served by either | `EventCensus1201` |

`LinkReportAndLogTest` takes one class with all three faults through both.

The allowlist (`audit-allowlist.tsv`) holds the reviewed benign shapes (for example VertexConsumer overrides, which `VertexConsumerBridge1201` bridges).
The ranked fix packages of the first measurement are in `docs/agent-notes/audit-worklist-1201-2026-12-13.md`.

### Adding an audit

Put translation-time code in the loader (`loader/.../audit/`), add a kind constant to `TranslationAudit.KINDS`, a row to the table above and a
unit test in `TranslationAuditTest` (small synthetic classes). Keep lookups O(1) and the pass single; the audit runs at every translation.

## Runtime audits


What a reporter attaches: the bundle zip from `/legacyconnector report` (see [Troubleshooting](Troubleshooting.md), "Reporting"), and for "X looks or behaves wrong" the probe file and screenshot (below). A developer reads a bundle with

```
python tools/dev/triage_bundle.py legacyconnector-bundle-<time>.zip [--top 12]
```

which prints the legacy mods ranked by a score (swallowed failures, stub hits, dropped writes, empty renders, missing models) with the entries that made it and the first stack of each swallowed failure, then the runtime problems and the probe files.

To see only the runtime stub and default-return hits that were recorded, not the APIs found by a static link check:

```sh
python tools/dev/triage_bundle.py legacyconnector-bundle-<time>.zip --stubs-only
```

This lists the members and hit counts under each recorded owner; `--top` limits owners, ranked by their listed hit counts. In files that count per stage (see "Loading, opening a world, playing" below) the hits while playing rank first, and each line says how many there were in each stage; bundles of older builds are shown with their one count. The same option works with `legacyconnector-degraded.txt` or `legacyconnector-report.txt`. The report summary can omit rows, even the full ledger has limits, and per-mod attribution is sampled. No listed hits does not prove that no stub was called.

### The ledgers

A ledger is a table keyed by (category, mod, key) with a count, the first occurrence's message and short stack, and the legacy mod it is attributed to. They are the one class `core/degraded/Degraded` (the older "Degraded behaviour" summary uses the same table): bounded (200 keys per mod and category, 1024 mods), thread safe, never throwing into game code, and cheap on the hot path: a repeated key costs two map lookups and an atomic add; the message and the stack are built on the first occurrence only. They are written to

- `logs/legacyconnector-degraded.txt` (full, with the stacks), rewritten when a server has started, at the title screen, on joining a world, on `/legacyconnector report` and at exit (a crash exits through the same hook);
- the "Runtime diagnostics ledgers" section of `logs/legacyconnector-report.txt` (the top 8 keys per heading, before the "Runtime problems" section), so the file reporters already attach carries them;
- "Unfinished API called while playing", the first of the sections the running game adds to `logs/legacyconnector-report.txt`, and a shorter form of it in the bundle's `summary.txt` (`UnfinishedCalls`): per mod the members of unfinished API it called while a world was played, the most called first, with a line for what the limits leave out (20 mods with 10 members each; in the summary 8 with 5). It is written for players and says that a call does not prove a visible fault;
- a mark behind each member under "Synthesized legacy APIs" in the jars' part of the report (`UnfinishedMarks`, from `unfinished` in the audit file): `[called while playing]`, `[called, not while playing]` or `[no call seen]`, with "by another mod" when only another mod's calls were seen (the calling mod is sampled). The section above has the sums per jar. "No call seen" does not mean that the mod never needs the member: a call the layer has an answer for does not reach the stub. Members of 1.20.1 jars are only in the sums, as the report lists their soft links by the audit's five biggest;
- the bundle zip (both files).

`latest.log` gets at most 3 lines per ledger heading ("[stub_hit] mod: ... [further stub_hit entries only in legacyconnector-degraded.txt]"); the swallowed-failure ledger adds no log line (the site that swallowed the failure logs its own throttled one).

Packets of translated mods have a heading of their own, "mod packet that could not be written, read or handled" (`packet_failed`, `core/network/PacketFailures`): one entry per mod, packet class, step (write, read, handle) and cause, for both directions and every lane with a legacy channel (Forge 1.16.5 to 1.20.1, Fabric, 1.12.2, 1.7.10, 1.6.4, Beta 1.7.3). The first occurrence is one line in `latest.log` with mod, packet class, channel and cause, and a `runtime_error` of the mod in the report; the repeats are only counted.

Switches (config keys in `config/legacyconnector.properties`, default on): `diag.ledgers` (all), `diag.swallowed`, `diag.census`, `diag.worldgen`, `diag.render`; see [Diagnostic switches](Diagnostic-Switches.md).

### 1. Swallowed failures (`diag.swallowed`)

Heading "exception swallowed by the layer". `Ledgers.swallowed(site, legacyObjectOrClass, throwable)` is called where the layer catches, throttles and goes on: legacy tile entity ticks (1.7.10, 1.12.2, Beta 1.7.3), hosted entity ticks and Beta mob ticks, legacy event handlers (the reflective event bus, 1.12.2 event posts, client events, 1.7.10 HUD handlers), item renderers, 1.12.2 render errors (about 100 call sites through `RenderErrors1122`), world generators (1.7.10 catch-all, 1.12.2 `runOne`, the generator feature and its shifted pass), structure recording, recipe conversion (1.7.10, 1.12.2 including furnace), legacy network message handlers, shader draw failures. Key: site, legacy class, exception class and first frame; the entry keeps the exception text and the first 8 frames. To add a site: one call in the existing catch block.

### 2. Runtime stub and miss census (`diag.census`)

Headings "call reached a stub or default return of the legacy API" (every synthesized method calls `Synth.stub`), "reflection lookup by name that found nothing" (`ReflectionHelper`/`ObfuscationReflectionHelper` of 1.7.10 and 1.12.2: fields, methods), "legacy class lookup by name of an absent class" (`ReflectionHelper.getClass`, `LaunchClassLoader.findClass`), "lookup of an absent block, item, entity, sound, fluid or ore name" (`GameRegistry.findBlock/findItem`, `Block.getBlockFromName`, `EntityList.createEntityByName`, `OreDictionary.getOres` that is empty), "legacy network packet dropped" (unknown channel, no handler for a discriminator), and "legacy event with subscribers that the layer never posted" (derived at write time: handlers whose event class, or a subclass, was never posted on any legacy bus in the session; the count is the number of handlers).

These call sites can be hot, so the calling mod is not read from the stack on every call: every call is counted exactly per key, and at the 1st, 2nd, 4th, 8th ... and every 65536th call the stack is read and the calls since the last sample are charged to the calling mod. A key hit by several mods is therefore attributed approximately; the total is exact. At most 3000 keys per heading are tracked (names looked up and absent can be thousands); more are counted under one overflow key. A mod with more than 200 keys under a heading keeps the first 200. Direct `Class.forName` calls of a mod are not seen (the loader's offline audits cover constant lookups).

**Loading, opening a world, playing.** The two headings of unfinished API, "call reached a stub or default return of the legacy API" and "member missing in 1.21.1 answered by a stand-in", also count per stage of the session (`LedgerStage`), and every entry says so: `x13: [playing 9, opening a world 0, loading 4]`.

| Stage | From | To |
|---|---|---|
| loading | the start of the game | every mod has handled load complete |
| opening a world | load complete, or leaving a world | the client has joined; on a dedicated server, the server has started |
| playing | the client joins a world or server; on a dedicated server, the server has started | the client leaves; the server stops or crashes |

The title screen and the closing of a world count as "opening a world". A pause does not end playing, and a dedicated server plays with nobody on it, because its levels tick. The stage is one for the whole game: a call on any thread counts for the stage of its moment, and a second world goes on with the same counts.

Each stage has a counter of its own per member, sampled from its own first call. So the first call while playing always has its mod and its stack, however often the member was called before; the file shows that stack under "first call while playing" when it is not the first one of all. The limits hold per stage: 3000 members, and a mod whose 200 places were used up while loading has 200 more for members called while playing ("of the others, called while playing"). What a call costs more than before is the read of one field, the stage, which picks the counter; the count itself is still one atomic add.

### 3. World generation and spawn audit (`diag.worldgen`)

`core/worldgen/GenAudit`: each run of a legacy generator for a chunk (the generator feature, its shifted deep pass, the 1.7.10 catch-all, 1.12.2 `runOne`) counts, per generator class, dimension and outcome, in a per-thread array (one increment per write) that is added to the ledger once per run:

- "block writes applied, deferred or dropped": applied, air applied, deferred until the chunk loads (written past the region), dropped outside the region, outside the deep pass band, ore split between the normal and the deep pass, into a modern structure, write refused or block already there;
- "tile entities attached or lost": attached, deferred (stand-in past the region), lost;
- "entities spawned or rejected" during generation;
- "generators and structures registered and run": per generator "ran" per dimension, and "registered but NEVER RAN this session" for those registered in the generated pack that no chunk ran.

A generator that ran with no applied writes, or with its writes dropped, is the defect. The entity spawn audit per legacy entity type (attempts and rejections by rule) has its heading ("entity spawn attempts and rejections by rule") but no call site yet: see "What is left".

### 4. Render audit (client; `diag.render`)

`core/degraded/RenderAudit`: each legacy renderer class (entity, tile entity, item; 1.7.10 and the 1.12.2 tile entity renderer) is sampled on its first 5 calls: the quads and lines it emitted (`RenderContext.quadCount` before and after) and the texture bound. Entries: "<kind> renderer <class> sampled calls", "... drew nothing" (a call that emitted no quad: the renderer drew nothing), "... drew with texture missingno or none". Also "baked model with no quads or a missing texture" (ISBRH block handlers that bake no quads), and "legacy shader program problem" (compile and link failures, a draw failure, and uniforms the mod sets that do not exist after translation, location -1). Legacy GL calls the GL shim ignores are the older "GL call not emulated" heading (`GlNotes`). Cost after the samples: a `ClassValue` read and an atomic read per renderer call.

### The probe

`/legacyconnector probe` (same permission as the report command: the single-player owner, or an operator), or the key binding **F7** on the client (Options, Controls, Misc; it runs the command and saves a screenshot to `screenshots/legacyconnector-probe-<time>.png`). It writes `logs/legacyconnector-probe-<n>.txt` about what the player looks at (up to 16 blocks) and holds:

- block: registry id, state, modern class chain, the legacy block class chain with its mod and API version (through the adapter's `legacy()`), 1.7.10 metadata, light, hardness; tile entity: type, class chain, legacy tile class, NBT (3000 characters); on the client side (integrated server) the baked model class, the quad count per side, render types and the particle sprite, with a "THE MODEL HAS NO QUADS" line;
- entity: type, class chain, the legacy entity view (1.7.10 or 1.12.2) with its mod, position, health, attributes, AI goals and target goals with priorities and running state, navigation, NBT, non-default synched data, the entity renderer class;
- held item: registry id, class chain, legacy item class and mod, damage, components, the advanced tooltip lines;
- the ledger entries that grew in the last minute or so (a daemon thread takes a count snapshot every 30 s and the probe compares against the oldest of the last three).

The bundle command includes the newest probe text files (the screenshot is a PNG and not part of the zip: attach it to the issue by hand). Paths in the files are redacted by the bundle as for the logs; the probe itself writes no user names, absolute paths or server addresses.

### A real report (OreSpawn 1.7.10, headless server self test)

```
  OreSpawn
    exception swallowed by the layer (count, first stack): 1 distinct, 100 time(s)
      1.7.10 entity tick on the server of danger.orespawn.UltimateFishHook: java.lang.NullPointerException at danger.orespawn.UltimateFishHook.onUpdate(UltimateFishHook.java:227) x100
          java.lang.NullPointerException: Cannot invoke "...EntityPlayer.getCurrentEquippedItem()" because "this.angler" is null
            at danger.orespawn.UltimateFishHook.onUpdate(UltimateFishHook.java:227)
            at org.kylebeep.legacyconnector.v1_7_10.entity.LegacyEntityHost.tick(LegacyEntityHost.java:105)
    world generation: block writes applied, deferred or dropped: 16 distinct, 188214 time(s)
      danger.orespawn.OreSpawnWorld [minecraft:overworld] block dropped: ore split between normal and deep pass x110118
      danger.orespawn.OreSpawnWorld [orespawn:ore_spawn] block applied x19255
      danger.orespawn.OreSpawnWorld [orespawn:ore_spawn] block deferred until its chunk loads (past the region) x462
      danger.orespawn.OreSpawnWorld [minecraft:overworld] block dropped: into a modern structure x150
    world generation: generators and structures registered and run: 8 distinct, 1319 time(s)
      danger.orespawn.OreSpawnWorld [minecraft:overworld] ran x1024
```

`python tools/dev/triage_bundle.py` on that bundle ranks OreSpawn first and lists the swallowed NullPointerException with its stack and the dropped generation writes (ore split and into-a-structure drops are counted but not scored: they are by design).

### Cost

Measured on a headless server run with OreSpawn (4 runs each with the ledgers on and off, the machine shared with other workers, so noisy): server start "Done" 8.0 s and 10.3 s with `diag.ledgers = false` against 8.1 s and 9.5 s on; mean server tick over the self test 16.1 and 14.4 ms off against 15.6 and 12.1 ms on. No difference beyond the noise. The cost is a map lookup and an atomic add per recorded event; generation counts are an array increment per block write (flushed once per generator run); renderers are sampled five times each.

### What is left

- Spawn audit call sites (attempts and rejections per legacy entity type and rule): the heading and the API (`Ledgers.count(Category.SPAWN_AUDIT, ...)`) exist; the spawn rules live in several bridges and were not instrumented.
- Render audit: vertices emitted per model part, light value, alpha and colour all zero, render type, 1.12.2 entity and item renderers, baked 1.12.2 models with 0 quads (Betweenlands-style walls), shader samplers never bound and draws with an active program that emitted nothing. The client side of this work was not run (see the notes file of the worker).
- `/legacyconnector trace <seconds>` (callback trace) is not built.

## The OpenGL log

`logs/legacyconnector-opengl.txt` (`client/gl/GlLog`) starts with the card, the driver's version, whether the window has a debug context, and the limits that matter for old mods' drawing; these lines are written at every start. With `log.opengl = true` or `/legacyconnector opengl on` it also holds the graphics driver's own messages (KHR_debug, all severities), each once with a count; messages that differ only in a number are one. Each has the mod and the Java calls that led to it, because the driver is asked to speak inside the call that caused the message. An error that nobody asked for with `glGetError` is listed too; whoever asks next still gets it.

- The log only listens: no drawing state is changed, and the game's own debug callback still gets what it got before. OpenGL has one listener per context; when the game or a mod sets its own while the log is on (Iris has the game do that at its start), the log stays the one the driver calls and hands on what that listener asked for (`GlListener`). Switched off, the OpenGL functions are the driver's own again.
- While it is on, `client/gl/GlTable` stands between LWJGL and the driver for the calls that draw, bind or change memory, for every caller (the game, mods, Sodium, Iris). The last 512 calls are kept in a file mapped into memory (`GlTrail`), so they survive a driver that ends the game; the next start writes them into `logs/legacyconnector-opengl-crash.txt` with the driver's file and the Java calls out of `hs_err_pid<n>.log` (`GlCrash` reads nothing else from that file, which also holds the session token).
- An empty list means that the driver had nothing to say, not that the drawing is right: what a driver reports is up to the driver.
- For tests: `-Dlegacyconnector.openglCheck=true` asks OpenGL before every draw what is set and lists, as `CHECK`, what the specification leaves undefined and another card may draw otherwise (`GlRules`): no program or vertex array, an input without an array or buffer, whole numbers against fractions, reading past a buffer's end, a mapped buffer, two sampler types on one unit, a missing or incomplete texture, a texture that is read while it is drawn into, an incomplete framebuffer, a draw buffer the shader has no output for, and what the game believes is set when OpenGL has something else. `COMPILER` lines are what the driver wrote about a shader. It finds these on any card, makes the game slow and changes nothing that is drawn. Not looked at: pictures whose memory was never written, draws whose numbers are in memory (indirect and multi draws: only their state), which vertices an index buffer names.
