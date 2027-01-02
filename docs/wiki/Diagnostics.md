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

## Gameplay gaps (code the game should have reached)

The recorder only watches: every way into it from the game (`Gaps.trigger`, its event listeners, the samplers) catches whatever it throws, and
it reads a class from its bytes, never by reflection.

In the in-place lanes (1.13.2 to 1.20.6, Forge and Fabric) the loader marks the places of a mod the game should reach (`transform/GapHooks1201`):
overrides of game methods, methods of old versions that override nothing now and that nothing of the mod calls ("stale"), `@SubscribeEvent` and
`addListener` listeners, injectors of mixins into game classes, and callbacks (lambdas of game or Fabric interfaces). Each mark is one `invokedynamic`
that notes the first run (`core/degraded/Reach`) and then links itself to nothing; the list is `META-INF/legacyconnector/gap-hooks.tsv` of the
translated jar. The cost was judged from that shape, not measured: after its first run a method has no field read and no branch, what listens are the
events of a player's doing, and one look round (carried items, entities, block entities near the players) runs every five seconds.

The game notes what was done to which content (block used, item used, entity hurt, block entity loaded, menu and screen opened, ...) and
`core/degraded/Gaps` compares: only the most derived method of the content's class counts, only when its occasion came. In
`logs/legacyconnector-gameplay.txt`, per mod:

* `GAP` (sure): the occasion came, the game calls that method every time, it never ran; or a stale method of that name.
* `suspect`: the game calls it in most cases (`useOn`, `setPlacedBy`, `hurtEnemy`, ...), a listener whose event was posted, a block entity ticker.
* `not tried`: the occasion never came (never a gap). Stale methods are named there.

The same file is rewritten whenever the ledgers are written; a server stop logs the first lines, `/legacyconnector gaps [mod]` shows it in game,
the report bundle holds it, and the ledgers count `gap_sure` and `gap_suspect` in the LEDGER SUMMARY. Off: `diag.gaps = false` (the marks then link
to nothing).

On the shim lanes (1.2.5 to 1.12.2 and Beta) the marked places are fewer (`transform/GapMarksShim`): a mod's overrides of the shim methods that some
occasion above judges (`onBlockActivated`, `breakBlock`, `onUpdate`, `attackEntityFrom`, `canInteractWith`, `drawScreen`, ...; Beta's names too) and
its `@SubscribeEvent` / `@ForgeSubscribe` listeners and its lifecycle and IMC handlers (`@Mod.EventHandler` and the older
annotations; only those of a `@Mod` class and of both sides; the events FML gives every mod count as posted, so a handler of theirs that never ran is a suspect). Packet handlers
(`onMessage`, `onPacketData`) are judged when a message for them arrived, commands when one is typed; a packet nobody sent is `not tried`. The tick handlers of 1.2.5 to
1.6.4 are judged while a server runs; key handlers are only counted as tried or not. Beta's `HandlePacket`,
`HandleCommand` and server `OnTickInGame` are judged the same way. The class files are too old for the linked call, so the mark is `Reach.h(flag)`: one array
read per call once set. Measured once (2027-01-02): a warm mark costs nothing measurable, 50,000 different
marks called in random order 2.3 ns each; adding the marks to a 4449-class jar took 5 ms, 1.5 % of a bare read and write of its classes. The modern host a mod's object stands in (`core/degraded/GapSubject`) gives the class judged. `diag.gaps = false` stops the
report, not the flags. What no run can tell, because nothing of a mod happens to try it, is read offline:
`tools/compat/uncalled_overrides.py` lists the shim methods mods override that nothing of the layer calls.

Not covered yet: code that ran and changed nothing, content checks after load; recipe serializers and renderers have no occasion yet, and nothing
notes a key press.
The driver below makes the occasions by itself.

### The driver

`-Dlegacyconnector.drive=true` (test runs only, never set in a game; it refuses to start when a player is on the server) uses everything the hosted
mods register, as a player does, so that the recorder has something to compare. It goes through the game's own paths (`ServerPlayerGameMode`, the
packet handler for entity clicks, `Player.attack`, menu slot clicks, capabilities, NeoForge events) and calls no method of a mod by name: a hook the
layer does not call stays not run. Code: `core/drive` (`DrivePlan` order and shares, `DriveEngine` scripts side by side, `DriveScripts` what is done,
`DriveReport`; the first three kinds of logic have unit tests and no game types).

| Registered | What is done with it |
|---|---|
| block | placed by the player; used with empty hand, sneaking, with buckets, tools and up to six items of the mod; something falls and walks on it; neighbour change, redstone, redstone dust on its four sides, built against and planted on, random and scheduled tick, comparator, piston, explosion nearby; copied through a structure template turned and mirrored; pick block and an outline ray at it; broken with a tool, drops picked up |
| block entity | items (inputs of the mod's recipe types first), fluids and energy in from every side, 200 ticks, saved and loaded, used, taken out |
| menu (any that opens) | every slot shift clicked and clicked, a drag, buttons 0 to 7, closed some ticks later |
| item | used on a block, in the air (held and released), on an entity; attack, mine, craft (at a crafting table), worn or carried, dropped and picked up, worn out |
| entity | spawned, used with empty hand, food and the mod's items, mounted, saved and loaded, attacked, killed, drops picked up |
| configured feature (world generation) | generated on grass, in water and inside stone, on a patch below the floors that is emptied at once |
| each mod with blocks or items, once | death with its armor and items on, respawn (the events of a respawn), whatever the death left standing used and broken, the Nether and back, the times of a day, rain |
| a bed | slept in at night, woken |
| a ridden entity | steered with the client's input packets (and moved, if its rider's client moves it) |
| any entity | to the Nether and back |
| effect, enchantment, advancement, command | on the player and a pig; on a fitting item; awarded; run without or with simple arguments (none that generates, reloads, stops, deletes, crashes, kills, hangs or profiles) |

Dimensions and structure generation are not part of it. What only a client runs (renderers, tooltips, client setup listeners, button handlers) stays
not tried on a server: that is the client part's, or nothing's. The log lists every name not tried, per mod (`untried <mod>: ...`). Screens are the client part (below).

The area is a floor at 30000, 200, 30000 in the overworld. The player is a server player with no client, takes no harm and is put back before every
step. Mob spawning is off while it runs. What throws in a tick does not end the run (`mixin/Drive*GuardMixin`, only while a drive runs): an entity or
block entity that throws is reported and taken out, anything else of a tick or a queued task is reported as `- server`, a throwing level or server tick listener too (from the start of the run, before the
drive itself). Delayed code that writes to a block that is gone is listed as `DRIVE set aside`, not as a failure. An endless loop still ends it.
While a drive runs an exception is written to the log in full once and then counted (`DRIVE log:`). A drive suite without `DRIVE DONE` fails and says how many subjects were left.
A hosted entity whose tick the layer itself catches is removed at its first failure, so one broken entity does not fill the counts.
Not counted: exceptions that say they are meant, and a stack without data failing on its missing data (listed as `DRIVE set aside`). It starts after the server self tests, and the automatic stop of a test server waits for it.

* Order: mods take turns by what they have had, and so do the kinds inside a mod; one subject of every class comes first, most untried marked methods first. Up to 36 subjects are driven side by side, each on its own floor. The order and
  the random seed of the driver are fixed (the world's own randomness is not). A further block or item of a class already driven gets a short script
  (place, use, neighbour, break; use, craft, carry), and a window of a kind is gone through once for each subject.
* Budget: by default all there is (40 ticks a subject allowed, 6000 at least) and no new subject after 10 minutes of wall time;
Every 200 ticks it takes away what earlier subjects left: entities away from the places, drops older than half a minute, forced chunks.

**Ran without effect.** Some steps must change something; where nothing changed the subject is listed as `DRIVE NOEFFECT`, a suspect and never a
failure. The kinds: `food` (eating or drinking changes nothing of the player), `spawn_egg` (no entity appears), `tool` (a pickaxe, axe, shovel or
hoe digs no faster than a hand), `drops` (a block with an item drops nothing, with a fitting tool and with silk touch), `machine` (took items and
energy, unchanged after 10 s) and `window` (none of two or more empty slots takes anything offered). A kind that flags most of what it looked at is
left out (`DRIVE CHECK` has the counts), in one run and over all runs in `drive_report.py`. The census log lines name the chunk tickets by type.
  `legacyconnector.driveTicks` sets the ticks instead (then 60 ms a tick is the wall limit). A test server sprints through them. A run cut off by the
  clock can differ from a fast one. What was not reached is listed.
* `legacyconnector.driveMod=a,b` limits it to those mods.

The log has `DRIVE START`, one `DRIVE <kind> <id>` per subject (the last one before a crash names the culprit), `DRIVE FAILED <mod> <object>
<step>: <exception>, at <frame>, mod <frame>, layer <frame>` (the same one once; the end lists each with its count), `DRIVE DONE`, per mod how many
marked methods are tried now and were before, the most frequent override names not tried (the next triggers to add), and the gap report
(`DRIVE GAPS`). The same is in `logs/legacyconnector-drive.txt`.

Server suites: `drive-<version>` (`# property: legacyconnector.drive=true`, `# expect-log: DRIVE DONE`) for 1.7.10, 1.12.2, 1.13.2, 1.14.4, 1.15.2,
1.16.5, 1.18.2, 1.19.2, 1.20 (`drive-mc120`), 1.20.1, 1.20.4, 1.20.6 and Fabric 1.16.5, 1.18.2, 1.19.2 and 1.20.1.

The shim lanes (1.7.10, 1.12.2 and what runs on them, Beta) are driven like the others: their blocks, items and entities are registry entries, metadata
subtypes are items of their own or, in Beta and for data variants, stacks the creative tabs list (each used or placed too, eight per item at most), and
their commands are attributed through `core/CommandOwners`.

`python tools/dev/drive_report.py <log or suite artifact folder> ...` reads the `DRIVE` lines of several runs and prints one ranked list: runs that did
not finish, failures (the same cause in one entry, most mods first), then sure gaps and suspects (the same method and occasion in one entry), each with
mod, version and method.

The workflow **Weekly driver** (`.github/workflows/drive.yml`, Saturdays and by hand) runs every `drive-*` suite on GitHub through `suites.yml` and
puts `drive_report.py`'s list in the run's summary and its `drive-report` artifact, the failures the last report did not have first. Nothing is committed.

### The driver in a client

The control command `drive <modid> [minutes] [screens]` (with `screens` the server part is left out, for a mod a `drive-*` suite covers) (a step of a client scenario; no property needed, and only test clients read commands) runs the server
part for that mod while the player watches the area from above in spectator, so that its entities and blocks are drawn. Then, for the real player
(`core/drive/ClientDrive`):

* every item of the mod is put in the inventory, 36 at a time, and hovered in the inventory screen (tooltips);
* every block (those with a block entity first), item that is not a block item, and entity is right clicked; each screen class that opens is drawn,
  its slots hovered, its widgets and a few points of a container window clicked and a key typed, all through the client's mouse and keyboard
  handlers. Buttons that look like links, quit or report are left alone.

Half of the minutes goes to each part (all of them to the screens with `screens`). The log has `DRIVE screen <id> <class>` before a screen (a crash while drawing ends the game: the last one names
it), `DRIVE FAILED <mod> <id> screen: <step>` for what threw on a click or key, and `DRIVE CLIENT DONE` with the tried shares and the gap report.
Scene: `drive1201-farmersdelight`.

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
