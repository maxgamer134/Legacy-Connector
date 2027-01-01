# Troubleshooting

## Clients disconnect on join with "length wider than 21-bit"

The client log shows `io.netty.handler.codec.CorruptedFrameException: length wider than 21-bit` (Minecraft's
`Varint21FrameDecoder`). Two causes, in order of likelihood:

1. **A corrupted or misaligned packet stream.** If the error appears right after login, at the start of the configuration phase, no
   large packet has been sent yet, so it is not a size problem. Mods that replace Minecraft's network pipeline are the first suspect,
   for example KryptonFNP (libdeflate compression, OpenSSL encryption, replaced frame decoder/prepender) or other
   packet-compression / Netty optimisers, particularly when the server and client run different NeoForge versions. Remove them
   from the server (and client) to confirm.
2. **One side without Legacy Connector (or an old version).** Legacy content makes the join-time packets large, so the layer lifts
   vanilla's two packet limits on both sides: a frame's length prefix may take 5 bytes instead of 3 (vanilla stops at 2,097,151 bytes
   after compression, which is where "length wider than 21-bit" comes from), and a packet may be 64 MiB before compression instead of
   8 MiB ("Badly compressed packet" / "Attempted to send packet over maximum protocol size"). A client or server without the layer, or with
   a version before these limits were lifted, still enforces the vanilla ones. Run the same Legacy Connector version on both sides.

At server start Legacy Connector measures the recipe and tag sync packets and logs an error naming the packet if one is over the 64 MiB
limit (a warning above 75 %), e.g. `the recipe sync packet is N KiB before compression (M KiB compressed), over the 65536 KiB packet limit`.
If you see it, disabling `blocks.flattenSubtypes` in the Legacy Connector config reduces item, block, tag and recipe counts (it changes
which legacy content exists, so it is not a drop-in).

## "N translated mod(s) may not work fully" at startup

After translating, the layer shows ONE consolidated loading warning for the risky mods:

- **unresolved**: the link report found references that do not link (the mod throws when it uses that API);
- **stubs**: 10 or more synthesized members (legacy API that links but does nothing; same limit as `STUB_LIMIT` in `tools/compat/probe.py`).

Each line gives the mod, the count and the first two symbols; the 12 worst are listed, then "and N more". The full list is in
`logs/legacyconnector-report.txt`. Mods with only a few stubs are never listed, and nothing is shown when no mod is risky.

- **Client**: NeoForge's loading screen lists the warning with a Continue button (unless `showLoadWarnings` is off in NeoForge's client config, then it is only logged).
  **Dedicated server**: logged as a warning ("Mods loaded with 1 issues"); startup is never blocked.
- **Shown once**: a hash of the sorted (mod id, version, kind) set is stored in `.legacyconnector/acknowledged-risks.txt` when the warning
  is shown. The same set is silent on later starts (the log says "already acknowledged"); adding, removing or updating a risky mod, or a mod
  becoming risky, shows it again. Delete that file to see it again.
- **Switch**: `warnings.riskyMods = false` in `config/legacyconnector.properties` turns it off (default true).
- The per-jar numbers are stored next to the translation cache entry (`*.risk.txt`), so cache hits keep working.

## "A mod does not work with the version of a library that is installed"

An old mod runs on the NeoForge 1.21.1 build of a library when that build is installed. Some libraries changed so much that the old mod misses many
classes there, and its features fail one after the other. The same goes for an add-on of a content mod: Aether: Lost Content 1.20.1 needs The Aether for
1.20.1, whose 1.21.1 build has other moa types, accessories and boss messages.
The message names the mod, the library, the installed version and the version to install.

- Take the 1.21.1 build of the library out of the mods folder and put the version for the mod's own Minecraft version in, on the server and on every client.
- With both versions in the folder the 1.21.1 build is used. Only a library without content, network channels or mixins of its own runs in both versions.
- A NeoForge mod that needs the 1.21.1 build cannot run together with the old mod then; the message lists such mods.
- It appears only when at least 3 classes or 12 methods of the library's core are missing (screens, models and plugins for other mods do not count), once
  per change of the mods concerned: in the console or log, and in chat for the first operator, or the owner of a single-player world, who joins.
  `warnings.nativeLibraries = false` turns it off. `logs/legacyconnector-report.txt` always has the text.

## Measuring what a join sends

Start the server with `-Dlegacyconnector.joinSizeTest=true` (also enabled by `-Dlegacyconnector.entitySelfTest=true`). Once the server is up
it logs `JOIN SIZE TEST`: raw and zlib-compressed size of the recipe packet (also per namespace and recipe serializer), the tag packet
(per registry), every synced datapack registry, NeoForge's registry id sync, the command tree and the advancements, largest first.

Reference measurement (GTNH-style corpus of 1.7.10 mods, 23,081 recipes): recipes 467 KB compressed (3.98 MB raw), registry id sync of
`minecraft:item` 103 KB, tags 54 KB, everything else under 50 KB each; total about 760 KB, well under the limit.

## The game stops with "... package org.spongepowered..."

Both `Module ... contains package org.spongepowered...` and `java.lang.module.ResolutionException: Modules org.spongepowered.mixin and SRParasites export package org.spongepowered.asm.mixin.injection ...` (a crash before the game window opens) mean that a jar bundles its own Mixin (common in 1.12.2: Scape and Run: Parasites 1.10, Spartan Weaponry, MixinBooter mods, SuperMartijn642's Core Lib). NeoForge loads such a jar from `mods/` as a launcher plugin before any mod code, including Legacy Connector, can run, so this cannot be fixed from inside the mod. Move the jar into its version folder (`mods/1.12.2/`, `mods/1.7.10/`, ...) before the first launch; Legacy Connector reads those folders and removes the bundled Mixin when it translates the jar. Cubic Chunks (OpenCubicChunks, issue #304) hits this error too, but it is not supported anyway: it replaces vanilla chunk storage, world generation and lighting, so Legacy Connector skips it with a message when it is in a version folder.

## NeoForge rejects a jar by its file name

NeoForge checks file names before any mod runs, so Legacy Connector cannot sort or translate such a jar from `mods/`. Known case: a version part that starts with a dot (for example `HBM-NTM-.1.0.27_X5863.jar`). Rename the jar, or put it into its version folder by hand.

## "Warnings while loading mods": a missing dependency

When a legacy mod needs a library or mod that is not installed, NeoForge's "Warnings while loading mods" screen names the mod, the missing dependency and the folder to put its jar into (`mods/<version>/`). The mod is still loaded and may fail or miss features without it; a mod for 1.13.2 to 1.20.1 is left out instead. Mods left out for a reason that screen does not name (a required mod was left out itself, a clash of Scala versions, a library that only works as its 1.21.1 build, an unknown Minecraft version) are named once in chat, for the first operator or the owner of a single-player world who joins. The same lines are in `logs/legacyconnector-report.txt`, which also lists per jar what was detected, what could not be linked and what was synthesized. Its last section, "Runtime problems", lists per mod the missing textures and models, items and blocks without a model or a name, and recipes dropped because of a missing item, seen while the game ran; `/legacyconnector problems` shows the same counts in chat (see [Development](Development.md)).

A mod that fails with "needs GeckoLib 3 for Minecraft 1.12.2; the 1.21.1 build does not replace it" wants the old build of that library beside the one you have: put the
library's jar for the mod's own Minecraft version next to the mod. Known libraries are listed in `src/main/resources/legacyconnector/library-packages.tsv`.

## A required legacy library is missing but a modern mod with the same name is installed

Legacy mods list required libraries (`required-after:codechickenlib`). A modern mod with the same id (CodeChickenLib 1.21.1) satisfies the id, but its API is another
generation: classes the legacy mod needs (`codechicken.lib.block.property.unlisted.UnlistedGenericTile`) are not in it. Legacy Connector checks every reference into the
package root of such a modern mod class by class and member by member; what is missing counts as unresolved. The report shows `Required library 'codechickenlib': only a modern
mod with that id is installed and it lacks N class(es) ...` with the classes, the loading warning and the chat notice name the library, and the mod's own failure message
repeats it. The fix is the library's jar for the legacy Minecraft version in `mods/<version>/` (for example `mods/1.12.2/CodeChickenLib-1.12.2-3.2.3.358-universal.jar`); it
loads as `codechickenlib_legacy` next to the modern one.

For Thermal Dynamics 2.5.6 and Thermal Expansion 5.5.7, a `VerifyError: Bad return type` in `getBakery` or
`collisionRayTrace` points to the 1.12.2 model and ray-tracing APIs. Keep the native CodeChickenLib in `mods/` for
1.21.1 consumers and place the 1.12.2 library in `mods/1.12.2/` for the translated consumers. The startup log lists
both `codechickenlib` and `codechickenlib_legacy` and reports which packages it relocated. JEI can stay enabled.

## Minecraft 1.2.5 jars are reported but not loaded

Minecraft 1.2.5 support is alpha and on by default. A 1.2.5 jar (detected by its names, or any jar in `mods/1.2.5/`) lands in `logs/legacyconnector-report.txt` under "Mods of a Minecraft version that is not supported yet" and is not loaded in two cases:

1. `versions.minecraft125=false` (or the older `experimental.minecraft125=false`) is set in `config/legacyconnector.properties`: remove the line or set it to `true` and restart.
2. The build has no 1.2.5 name table (the line says "not supported in this build"): the jars are renamed to Minecraft 1.4.7's names through a table that the release and nightly jars carry (generated at build time from Ornithe's Calamus and Feather mappings, downloaded from maven.ornithemc.net when the mod is built, and never committed). Use a release or nightly jar, or build with network access.

Put the jars (the server build of a mod on a server) into `mods/1.2.5/`. Expect mods that load and then do little: small mods register their content and draw it in a real client, six small mods (Obsidian Hilt, BucketCraft, Craftable Mob Spawners, Magic Wands, Elemental Creepers, Backpack) were played in survival and keep their items and blocks across a save and restart, and the big Forge-era mods are only link-probed. Details: [Legacy 1.2.5](Legacy-1.2.5.md), the toggle: [Configuration](Configuration.md).

## Reading the "Degraded behaviour" summary

When the layer cannot do something fully it says so in one place instead of failing silently. Every such event is counted, logged once (a `[LegacyConnector/Degraded]` line at WARN, or INFO for approximations that are usually harmless) and summarised per mod:

- in `logs/latest.log` as "Legacy Connector degraded behaviour ..." lines at the title screen, when a server has started and when you join a world;
- in full, one block per mod, in `logs/legacyconnector-degraded.txt` (rewritten at each of those points and at exit).

```
Degraded behaviour (written 2026-11-22T14:03:11): 3 distinct event(s) in 1 place(s)
  somemod
    block render type without a handler: 1 distinct, 1 time(s)
      render type 26 some.mod.BlockPortalFrame x1: vanilla render type 26 has no handler and no mod renderer: drawn as a cube
    GL call not emulated: 2 distinct, 4800 time(s)
      glGetInteger(0xba2) x4210: glGetInteger reads the real GL context for 0xba2, ...
```

The heading under each mod says what kind of thing degraded; the numbers are how many different events and how often each happened:

| Heading | Meaning | What to do |
|---|---|---|
| asset generation cap hit | Only in logs of older versions: a 1.12.2 block had more states or variants than were given models of their own and kept the models of its metadata, so connected or rotated variants looked wrong. Such a block's looks are now built when they are first drawn (log line `1.12.2 state models: ... each is built when it is first drawn`) | Update |
| asset fell back to a default | A blockstate or metadata value could not be translated and draws a plain cube or default model | Report it with the block id and the reason shown |
| block render type without a handler | A 1.7.10 block uses a vanilla render type (for example 26, the end portal frame, or 10, stairs) that the layer neither models nor draws with a handler, and the mod has no renderer of its own: it shows as a cube | Report it; the type number says which renderer to port next |
| GL call not emulated | The mod asked the old fixed-function GL for state the layer does not track. "reads the real GL context" means the answer is the modern renderer's, not what the mod set; "answers ... with zero" means a fixed-function value with no equivalent; "has no effect" means the call does nothing | Usually harmless; it matters when a mod's effect (glow, overlay, fog, lighting) looks wrong, then include the line |
| mixin not applied | A Legacy Connector feature injector did not apply, so that feature silently does nothing (often another mod rewrites the same class) | Report it with the other mods that touch the class |
| legacy call failed (fallback used) | A mod's own method threw (or referenced a missing class) in a block callback and the layer used a default value instead of crashing | Report it with the mod and the exception shown |

Each key appears once per mod however often it happens; `(layer)` or `(layer mixins)` means the call came from the layer itself. The list is capped per mod (200 keys per heading, the rest is counted as "+N more"). Content problems (missing textures and models, items without names) are a separate list: `/legacyconnector problems` and the "Runtime problems" section of `logs/legacyconnector-report.txt`.

**"Unfinished API called while playing"** in the report lists, per mod, the parts of old Minecraft and Forge that Legacy Connector has not finished and that the mod called while a world was open to play, the most called first. Calls while the game loads are left out, except as "and 4 x at other times" on a line that is there anyway. A call does not prove a visible fault: often the mod gets by without what it asked for. It is a place to look when something of that mod looks or works wrong; then attach the report to the issue.

## Older NeoForge 21.1 builds

Legacy Connector is built and tested on 21.1.268. NeoForge added the looting hook (`EnchantedEntityLootEvent`) in 21.1.263; on an older build the layer
asks 1.20.1 mods' `LootingLevelEvent` listeners through its own hooks and the log says so once. Other mods can need a newer build themselves.

## "Compat pass ... skipped" in the translation notes

A few popular mods get a compatibility pass written against one version of the mod. When the installed version has another shape, the pass is
skipped instead of failing the whole jar: the class is translated without it, the translation note and the log name the pass and the class, and what
the pass adapted may be missing. Report it with the mod's version.

## Reporting

Crash reports stay small: when a crash's stack trace repeats (a stack overflow prints its call loop up to about 1000 frames, twice per
report, and every frame line lists its class's mixins), the loop is shown twice and the rest folded into one line
(`... N more frames repeating the M above`; `core/report/StackTrim`, applied by `CrashReportTrimMixin` to every crash report). The frames
before and after the loop stay.

One loop of that kind no longer crashes the game: two mods' hooks that read the same stack's components through each other (a hook on
`ItemStack.getComponents` that calls code another mod hooks to read the stack again) ran until the stack overflowed. A nested
`getComponents` call on the same stack now answers with the stack's own components (`ItemStackComponentsReentryMixin`); the outer call
still runs every mod's hook.

Run `/legacyconnector report` in the game (0.5.3 and later; single player, or as an operator on a server; right after the problem, before you restart). It writes `logs/legacyconnector-bundle-<yyyyMMdd-HHmmss>.zip` and prints the path in chat with an "open folder" link. The zip holds `latest.log` and `debug.log` (a file over 8 MB keeps its first and last 4 MB), `legacyconnector-report.txt` (with the translation-time audit per jar), `legacyconnector-audit.json` (the full audit), `legacyconnector-degraded.txt`, the newest crash report written since the game started, and a `summary.txt` (Legacy Connector, Minecraft, NeoForge and Java versions, OS, memory, the `versions.*`/`experimental.*` settings, the modern mods and the legacy mods with their Minecraft version, and which old API that Legacy Connector has not finished was called while you played). Your home folder and user name are replaced by `<home>` / `<user>` and access tokens and session ids are removed in every file. Attach that zip to the GitHub issue, with the mod and its Minecraft version and, for a nightly build, the full version from the jar name.

**For "X looks or behaves wrong"** (a block, item or mob that is invisible, black, the wrong shape, or does nothing): look at it or hold it and press **F7** (or run `/legacyconnector probe`) before the report command. It writes `logs/legacyconnector-probe-<n>.txt` and saves a screenshot in `screenshots/`; the report bundle includes the probe text files (attach the screenshot by hand). What the probe and the report's "Runtime diagnostics ledgers" section contain is described in [Diagnostics](Diagnostics.md); a developer reads a bundle with `python tools/dev/triage_bundle.py <bundle.zip>`.

**For drawing faults that others do not see** (wrong, empty or flickering textures on your graphics card): type `/legacyconnector opengl 60`, look at what is drawn wrong for that minute, then run the report command. `logs/legacyconnector-opengl.txt` then holds the graphics driver's own messages, each once with a count, the mod and the Java calls that led to it, below your card, driver version and OpenGL limits (these lines are written at every start). Some faults happen only while the game starts, and some drivers say more when they are asked from the beginning: set `log.opengl = true` in `config/legacyconnector.properties`, and `earlyWindowControl = false` in `config/fml.toml` for that start (the early loading window has no debug context). The game runs slower while the log is on.

**When the game closes without a crash report** and the game folder has an `hs_err_pid<number>.log` naming a file like `atio6axx.dll` or `nvoglv64.dll`, the graphics driver ended it. At the next start Legacy Connector writes `logs/legacyconnector-opengl-crash.txt`: the driver's file, the Java calls of that moment and, if the OpenGL log was on, the last OpenGL calls. Attach the bundle, not the `hs_err` file: that one holds your session token and folders.

Without the command: open a GitHub issue and attach `logs/latest.log` and `logs/legacyconnector-report.txt` as files, with the Legacy Connector version (for a nightly build, the full version from the jar name), the mod and its Minecraft version.

## Web services that have shut down

Requests of legacy mods to a service that no longer exists fail as a download does, and the mod uses its built-in values. Where another service has the
same data, `RetiredServices` answers in the old format: eddb.io's Elite Dangerous commodity list comes from the Ardent API (current market averages).

How to read the audit lines of the report and what the other diagnostic files hold: [Diagnostics](Diagnostics.md).
