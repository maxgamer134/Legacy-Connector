# Coremods

Legacy coremods come in two kinds. Coremods that patch *other mods* run as they did (their transformers see the legacy mod classes before translation; see
[Architecture](Architecture.md)). This page is about the second kind, coremods that patch *Minecraft's own classes* (Fisk's Superheroes, Legends,
AppleCore, Quark, RandomThings, Betweenlands, ...). Those classes do not exist at run time (the shim replaces them), so the patch itself cannot run. The layer
replays what the patch did instead. State: experimental; it is keyed by Minecraft method, never by mod.

## How it works

1. **Record (loader, on a cache-miss translation).** Each coremod's ASM transformer is run against its own Minecraft's original classes (the official client
   jar, see `coremods.vanillaJar` and `coremods.downloadVanilla` in [Configuration](Configuration.md); without that jar nothing is recorded), **as Forge
   patched them**: coremods were written against Forge's classes, and a patch whose target is Forge-added code (a Forge method, a call Forge inserted)
   throws on a plain vanilla class. DragonAPI and ChromatiCraft then drop every patch of that class (on 1.7.10's `EntityRenderer` that lost the world
   draw, night vision and far clip hooks). `ForgeJar` takes the Forge universal jar of the legacy version (1.7.10: 10.13.4.1614, 1.12.2: 14.23.5.2860)
   from a launcher's libraries or downloads it once from Forge's Maven (same `coremods.downloadVanilla` switch, only the exact file by SHA-1), and
   `ForgeBinPatches` applies its `binpatches.pack.lzma` (LZMA, Pack200 through the game's Commons Compress, GDiff per class) to the client classes
   before the scan; the result is cached in `.legacyconnector/vanilla/forge-<version>-binpatches.jar`. Without that jar the classes are scanned
   unpatched, as before. The loader diffs
   every method before and after and records each static hook call the transformer inserted, with a **site key**
   (`<class>.<method><desc>#head-cancel | tail | const:<v> | replace:<call> | after:<insn> | cancel-after:<insn>`), in
   `.legacyconnector/cache/coremod-hooks-<mc>.txt`. Classes, fields and methods a transformer *adds* are recorded in `coremod-structure-<mc>.txt`.
2. **Replay (runtime).** A **place** is a generic mixin or event at the equivalent spot of 1.21.1 that is a no-op unless a hook is listed for its site key.
   When one is, the hook method of the translated mod is bound (parameters by type, to the values the place offers) and applied as cancel, notify, modify or
   replace. A helper of the mod's own at the site (`(ZZ)Z`, `(FF)F`...) combines the hook's answer with the vanilla value.
   - 1.7.10 places: `CoremodSites` (with `CoremodHooks` for the DragonAPI crafting and smelting hooks, which live under `compat/`); `CoremodSitesWorld`, `CoremodSitesMobs` (mob attributes and spawn setup, villager and item sounds, legacy path requests, pane connections), `CoremodSitesClient` (sounds, music, chat, options, slot drawing of hosted legacy GUIs) and `CoremodSitesGen` (the shim's biome layers and generators, sky and precipitation checks, grass spread). Over the local 1.7.10 sets every hook is now replayed, native, or documented with its reason (`tools/dev/agent-tasks/coremod-sites-1710.md`, round 8: 154 of 245 hook methods replayed, 7 places documented; round 8 added `CoremodSitesServer`, `CoremodSitesClientGui`, `CoremodSitesRender` and `CoremodSitesBlockRender`). A key for one occurrence of a repeated place is written `=key@n`; a bare `key@n` never matches.
   - 1.12.2 places: `CoremodSites1122` and `CoremodSitesMore1122` (declared with 1.12.2 types on the same lists and binding); 1.12.2 places that 1.21
     handles itself (performance replacements, fixes of 1.12.2 bugs) are in `CoremodNative1122`, the 1.12.2 half of the `NATIVE` map.
     Client places for Galacticraft's fog colour (`ViewportEvent.ComputeFogColor`, `ClientEvents1122`), sky colour (`ClientLevel.getSkyColor`), lightmap sun brightness (`LightTexture` redirect of `getSkyDarken`) and third-person distance (`Camera.getMaxZoom` argument); gated only, not seen in a client.
   - 1.6.4, 1.5.2, 1.4.7: the lists are rewritten to 1.7.10 names by `PreSeventeenKeys` (flat `net.minecraft.src` names and the forward class renames;
     methods MCP renumbered for 1.7, most of `Block` and `Item`, are joined to their 1.7.10 SRG id by class, MCP name and descriptor in
     `PreSeventeenMethods`) and replayed by the `CoremodSites` places: OpenBlocks' in-bed check, Xcraft's harvest bracket
     (`tools/dev/agent-tasks/coremod-sites-pre17.md`).
   - 1.2.5 and Beta 1.7.3 have no coremods (FML's loading plugins came with 1.3.2); their jar mods' edited game classes are whole-class replacements,
     dropped and reported (see [Limits](#limits)).
3. **Structural additions.** An interface that a transformer adds to a Minecraft class and that is a class of a mod jar, with the instance methods the
   transformer added, becomes a generated mixin on the shim class (`CoremodAdditionMixins` writes it into the jar before translation). Added instance
   fields live in `CoremodFields`, per game object (shim chunk and world views are made per lookup, so a field on the view would be lost): the loader
   (`CoremodAddedFields`) turns every direct read and write of such a field in the mod set into a `CoremodFields` call, a constructor initialiser of the
   field (`new X()` or a constant, column 6 of `coremod-structure-<mc>.txt`) is applied on first read, and reflection (`getDeclaredField`/`getField`
   through `ReflectionCompat`, the 1.12.2 `ReflectionHelper`) returns a stand-in `Field` over the same storage. The hook list's column 6 names the
   added field a hook's result is stored into. Methods a jar's own transformer adds without an interface (Inventory Tweaks' `invtweaks$*` container
   methods) go into the same kind of mixin, unless the shim class already declares that name. The linker treats every public instance method of the
   jar's generated mixins as present on the target class and its subclasses (`Hierarchy.addMixinMethod`), so the mod's own calls reach the added method
   instead of a missing-member stub. Not applied: static members, constructors, and methods another jar's transformer adds without an interface
   (`tools/dev/agent-tasks/coremod-structural-additions.md` has the table).
4. **Guard.** `CoremodHookGuard` reads a hook's own leading checks (`if (entity == null) return false`, `if (!(entity instanceof X)) return false`) and skips
   the call, and the work of building legacy views for it, when the hook would return at once. It exists for hot places such as collision boxes.
   A hook on `World.getCollidingBoundingBoxes` answers only the collision queries of an entity's movement (`Entity.collide`, marked by
   `EntityMoveHookMixin`): 1.7.10 asked that method almost only from `moveEntity`, while the modern game asks for block collisions every tick from an
   item's free-space check, from each node a mob's pathfinder tries, and from spawn and teleport checks, where 1.7.10 read blocks directly. A hook
   that took the method over (block loops plus an entity search per call) ran several times per entity and tick there, and a few hundred items
   stalled the server for seconds; those queries keep the game's answer.
5. **Check.** The hook mixins inject with `require = 0` (a pack without the mods must not fail), so a mixin whose target no longer matches is silent.
   `CoremodMixinCheck1710` and `CoremodMixinCheck1122` look for each merged handler in the target class and report the ones that are missing (client smoke
   test and the server probes below).

## Reading the log

One line at start-up (all versions together):

```
Legacy coremods put N hook(s) into their Minecraft's classes; M hook method(s) are replayed at K place(s) of the modern game, J place(s) have no equivalent yet, H place(s) are performance or bug-fix patches the modern game handles itself
```

- N: static hook calls the transformers inserted (a hook counts once per version list).
- M and K: distinct hook methods bound, and the places that are active. A hook that is replayed does what it did; "applies" in the state files means the
  mixin applies and the hook is called, not that every effect was watched in play.
- J: site keys with no place. Features of those mods that depend on them do nothing; the rest of the mod loads. Set
  `-Dlegacyconnector.coremodHooks.report=full` (Gradle: `-PcoremodReport`) to list every `no place yet` site with its hook methods; without it the list is
  at debug level. "A coremod hook failed" is a warning with the stack trace (at most three per place): a hook threw and the call was skipped.

Measured on the local 1.12.2 set (AppleCore, AutoRegLib, Charm, Quark, RandomThings, server and client): 103 hooks, 53 hook methods at 63 places, 32 places
without equivalent, no hook failure (`tools/dev/agent-tasks/coremod-sites-1122.md`). Fisk's Heroes on a server: 44 hooks visible, 34 hook methods replayed,
one place without equivalent. Every hook of a 70-jar 1.12.2 set, checked offline (`tools/dev/coremod-hooks/`): 580 hooks, 452 replayed, 25 native,
103 bridged (Fluidlogged API, see `Bridges`), none left documented, one row each in `tools/dev/agent-tasks/coremod-hooks-1122-triage.tsv`. 1.6.4 re-scan (OpenBlocks, OpenModsLib, NEI, Tinkers' Construct;
2026-12-10): 1 hook key, replayed (OpenBlocks' in-bed check); 1.5.2 and 1.4.7 are counted from earlier records (no official jars to re-scan), 1.2.5 and
Beta 1.7.3 have none. Counts of the other sets are in `coremod-sites-1710.md` and `coremod-sites-pre17.md`.

## What cannot be replayed

Each class below is a reason for "no equivalent"; examples are real sites.

- **Hook hands back or reads a legacy object that the modern game has no counterpart of.** A `DamageSource` subclass (Quark `createPlayerDamage`; the
  modern one is a final class from a registry type), AppleCore's event objects whose fields replace constants, a `BlockPistonStructureHelper` subclass, a
  player object built at login (Betweenlands), the legacy `NBTTagList` of enchantments (modern enchantments are data components).
- **Legacy GL state and vertex buffers.** Hooks that rotate the modelview matrix (Quark `renderNausea`), pose the legacy player model, draw at the matrix of
  a vanilla renderer, or write vertex colours into the chunk mesher's buffer (coloured lights, RandomThings `renderBlock`). The modern renderers use a
  `PoseStack` and other vertex formats, and chunk meshing is usually Sodium's.
- **Post-generation edits of base game structures.** Hooks that edit a legacy village church or the ocean monument after it was built (RandomThings, Charm
  `addComponentParts` events). Modern pieces are jigsaw template pieces; the project's rule is native extension points, not fills.
- **The transformer replaces or empties a whole method**, or rewrites code inline without a static hook call. There is nothing to call (Betweenlands'
  click handlers, the NEI and Xcraft transformers of 1.6.4/1.4.7).
- **Per-packet interception.** SpaceCore's `Packet.processPacket` heads (93 sites): legacy packets travel in the layer's own payload, vanilla ones are
  modern types.
- **Engine fixes the modern game does natively.** CoFH Core's stacking, collision-box and texture-tick patches; the 1.7.10 engine problem no longer exists.
  The 1.7.10 places whose hooks were only performance replacements or fixes of 1.7.10's bugs and limits are listed in `CoremodSitesWorld.NATIVE`
  with what handles them (1.21 itself, or the shim where it stands in for the 1.7.10 class); the start-up line counts them as handled, not missing,
  and the full report lists each one.
- **Pre-1.7 only methods** with no single 1.7.10 counterpart (`World.getBlockId`, a 1.6.4 method whose 1.7.10 version takes other arguments). The numeric-id
  clash reporter in `Block.<init>(int, Material)` is in `NATIVE`: the id facade has no clashes to report.
- **Data model differences** where the hook edits legacy data (the enchantment list above, the peaceful regeneration constants as event objects).

The per-site reasons are in the state files, so a site found there is not worth re-investigating without new information.

## Class swaps (a coremod makes the game construct its subclass)

Some coremods do not patch a method but change which class the game constructs: Galacticraft's transformer makes `PlayerList` build `GCEntityPlayerMP` in place
of `EntityPlayerMP`, `PlayerControllerMP` build `GCEntityClientPlayerMP`, `NetHandlerPlayClient` build `GCEntityOtherPlayerMP`. The
subclass overrides game methods (`move`, `updateRidden`, `dismountRidingEntity`, `attackEntityFrom`, `onUpdate`...) and the mod's own logic lives there.

- **Recording.** The scan (`CoremodClassSwaps`) compares each class before and after the transformers: a `NEW` of a Minecraft class that became a `NEW` of a
  non-Minecraft class with the same constructor descriptor is a swap (kind `new`). A changed superclass of a Minecraft class (kind `super`) is recorded and
  reported only. The list is the state file `coremod-swaps-<mc>.txt` beside `coremod-hooks-<mc>.txt` in `.legacyconnector/cache` (lines
  `kind TAB vanilla TAB mod TAB site TAB ctorDesc`, SRG names), one INFO line at start-up and a section of the full report.
- **Replay** (`core/swap`, 1.7.10 and 1.12.2; `AbstractPlayerSwaps` plus `PlayerSwaps1710` / `PlayerSwaps1122`). The legacy view of a real player is built as an
  instance of the mod subclass with the mod's own constructor, under a view binding that makes the shim's base constructors adopt the modern player (no stand-in
  fake player). Mixins at the head of the modern methods (`PlayerSwap*Mixin`, listed in `Mixin-Audit.md`) ask `PlayerSwapRuntime` whether the view's class
  overrides the slot; if so the override runs, and its `super` call reaches the shim, which marks the forward to the modern method with `SwapGuard`
  (a nested modern call inside the same slot runs natively, so there is no recursion). Tick-like slots have no shim behaviour of their own for a view: while
  `SwapGuard.inside` is set the shim's `onUpdate`/`onLivingUpdate` call the modern `tick`/`aiStep`.
- **Slots** (`SwapSlot`): tick, living update, ride (`updateRidden`), dismount, mount (`startRiding`; 1.7.10 `mountEntity(vehicle)` both ways), move, wake up, hurt,
  knockback, spectator (1.12.2 only), sneaking, inside wall, server world (`isServerWorld` at `isEffectiveAi`, 1.12.2), eye height (inside the final
  `Entity.getEyeHeight()`), bed orientation (`getBedOrientationInDegrees` at `getBedOrientation`, degrees mapped back to the nearest direction), cape
  (`getLocationCape` replaces the cape texture of the `getSkin` result, client), brightness (`getBrightnessForRender` at `EntityRenderer.getPackedLightCoords`),
  clone (1.7.10 `clonePlayer` at `ServerPlayer.restoreFrom`, called on the new player) and portal (1.7.10 `setInPortal` at `setAsInsidePortal`; the shim's
  `super` call replays the game's call with the arguments of the dispatch, `PlayerSwapRuntime.pending`). The start-up report names the overrides of the swapped
  class that are forwarded and the ones with "no place yet". 1.7.10 `isClientWorld` is the server-world slot (the shim now answers like the legacy method: true on the logical server); 1.12.2 `copyFrom` (clone) and `setPortal` are slots like the 1.7.10 ones. New slots are a mixin handler, a
  `SwapGuard.forward` in the shim where its `super` reaches the modern method, and a case in the adapters.
- **Other entities (1.12.2 and 1.7.10).** The slot machinery is not tied to players: `AbstractPlayerSwaps` builds the mod subclass for any entity whose legacy vanilla
  class has a recorded `new` swap, on join (`EntityJoinLevelEvent`) and in `EntityBridge(1122).create`. 1.12.2 picks the class with `VanillaEntities1122`; 1.7.10 with
  `VanillaMobViews.legacyClass` (the typed mob views' chain: zombie, creeper, wolf, ...; the shim `Entity(World)` constructor adopts the modern entity under the view
  binding, as the player constructors do). It is dormant unless a swap names a class other than a player's (`ClassSwaps.NON_PLAYER`), so a pack with only a player
  swap pays nothing. Tick (`ServerLevel`/`ClientLevel.tickNonPassenger`) and living update (`LivingEntity.tick`'s call of `aiStep`) are wrapped at the one call site every
  class passes through; move, sneaking, mount, dismount, knockback, in wall, eye height, server world, bed orientation and portal are the heads on `Entity` and
  `LivingEntity` already there. Hurt and ride are dispatched at the head of every vanilla class that overrides `hurt` / `rideTick` (`PlayerSwapMobHurtMixin`,
  `PlayerSwapMobRideMixin`: the outermost call, so the forwarded call does not run a subclass remainder such as the zombie's reinforcements twice). No local jar has such
  a swap: tested only with a synthetic class (`EntitySwapsTest`, 1.12.2) and compiled; the 1.7.10 mob swap is gated only.
- **Limits.** Only classes constructed through a recorded `new` are swapped. The override's `super` calls are the shim, so a coremod that also edits a base
  method sees its own change twice only if both are replayed. The client slots have not been exercised in a game client.

## Transformers that cannot run offline

The scan shows each Minecraft class to the transformers of that version's jars only. A transformer that fails while Minecraft is scanned is recorded
(`LegacyCoreModTransformers.scanFailures()`); one that gives up by asking the game to exit (it found nothing to patch, or the wrong build of its target:
Logistics Pipes' Thermal Dynamics handler) is warned about once and ignored, the game is not asked to exit. Transformers of 1.4.7 to 1.6.4 that name
obfuscated vanilla classes (`uk`, `c`) get them as bare classes (`notchStub`, the notch tables). The `codechicken.lib.asm` package that CodeChickenCore's and
NEI's transformers use is the real CodeChickenLib one: it runs when the CodeChickenLib jar is in the pack (NEI always needs it); without that jar these
transformers fail at creation.

## Reading the scan when a transformer rewrites every class

A transformer that routes every class through ASM (Galacticraft's reference rewrite) changes bytes everywhere; the scan therefore compares structure (members,
instructions), not bytes (`CoremodHookDiscovery.sameStructure`). Transformers are shown the obfuscated names (`NotchNames`), and the stand-in
`FMLDeobfuscatingRemapper.unmap` maps SRG to the obfuscated names as FML did, since coremods build their tables with it. Before this, runtime recording of such a
coremod found nothing.

## Adding a place

1. Find the site: `./gradlew probeCoremodHooks -PlegacyJar=a.jar,b.jar [-Psites=true] [-PvanillaJar=client-<mc>.jar] [-PforgeJar=forge-<ver>-universal.jar]` lists what each
   transformer changes (added static members are marked). The `-PcoremodReport` server log lists what the running game could not place.
2. Find the equivalent spot of 1.21.1 and write a mixin there (`src/main/java/org/kylepitcock/legacyconnector/mixin`, injected with `require = 0`; its
   handler is named `legacyconnector$coremod...`). The handler asks the site (`SITE.listed()`) before doing any work, so a pack without the hook pays one
   boolean read, then calls the site's apply method with the values it has.
3. Declare the site in `CoremodSites` (1.7.10 key) or `CoremodSites1122` (1.12.2 key): `CoremodSites.site(label, Class<?>[] offered, keys...)` names the
   values the hook parameters are bound to and the keys it is listed under. `Site.returns(type)`, `Site.plain()` (keeps a `(II)I` hook from being taken for a value
   joiner) and `Site.named(constant)` (a hook parameter of the mod's own enum type gets the constant the place names) cover the usual shapes; a key ending in
   `=n` addresses the nth occurrence of a repeated instruction.
4. Add the handler to the list of `CoremodMixinCheck1710` or `CoremodMixinCheck1122` so a target that stops matching is reported.
5. Check offline (`py -3 tools/dev/check_mixin_wrap_types.py`: wrap handler types; `py -3 tools/dev/check_mixin_targets.py`: every
   `method =`, `@At` target and ordinal exists in the 1.21.1 bytecode, since `require = 0` skips a miss silently; with `--any`, which `./gradlew check` passes, every mixin, feature mixins without `@CoremodHook` too), then on a server (see [Development](Development.md#coremod-probes)): every mixin applies, no "A coremod hook failed", and the effect where a
   server can drive it. Write the result into the matching state file.
6. A change of the list format or of a key needs no version bump: cached lists are keyed by the loader build's content hash and are rewritten after any loader change.

Rules: the place implements a Minecraft behaviour for any hook listed there, never a mod's behaviour; a hook that needs a mod's own classes is called, not
copied. Plugins are constructed at the first mod construct, before any vanilla `Items` exist, as FML did before Bootstrap.

## Limits

Forge's binary patches are applied before the transformers run only when the Forge universal jar was found (see step 1); without it a transformer
that looks for a Forge-added instruction finds nothing, and the keys are those of the vanilla classes. A place lists the keys of both: Forge adds
locals and turns some tests around, so the same edit has another key on Forge's class (`after:astore 8` becomes `after:astore 9`). Whole-class
replacements are not handled. A cached list is only as good as the jar it was recorded from: after changing the vanilla jar or the transformer, delete
`.legacyconnector/cache`.
