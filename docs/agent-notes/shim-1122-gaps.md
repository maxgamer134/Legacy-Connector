# 1.12.2 shim gaps (2026-12-17)

Where the hand-written 1.12.2 shim (`src/main/java/legacyconnector/v1_12_2`) differs from real Forge 1.12.2 (14.23.5.2860) and vanilla 1.12.2
(MCP stable_39), which of those differences mods actually reach, and what this branch filled. Nothing here was tested in a game client.

## Method

1. **Full API diff.** Forge's universal jar (classes, methods, fields; descriptors mapped from notch to MCP through
   `legacy/1.12.2/notch.txt`) and the vanilla listings (`legacy/1.12.2/methods.txt`, `fields.txt`) were compared with the shim index
   (`build/generated/shimIndex`). Virtual fields count as present when the shim has `mcc$get$<name>`. Result: 3529 public/protected members
   absent from the shim (280 Forge classes, 1205 Forge methods, 35 Forge fields, 1359 vanilla methods, 650 vanilla fields). Most are never
   referenced by a mod: the synthesizer supplies those on demand. So the list is only the starting set, not the priority.
2. **What mods reach.** 188 1.12.2 jars (the local test folders plus 1.12.2 jars copied out of a Prism instance) went through
   `./gradlew checkLegacyMod -PlegacyJar=@list -PcheckJson=...` as one mod set. Result: 166 link, 9 obsolete (engine mods), 4 unresolved,
   3 missing a dependency, 1 not legacy. The unresolved four are mod-vs-mod version mismatches (a library and its addon from different
   releases), not shim gaps. The run's audit (`call-to-stub`, `call-to-constant-stub`, `override-shim-only`, `reflection-unresolved`, ...)
   and its synthesized-stub list are the gap list below, ranked by the number of jars that hit each member.
3. **Priority.** High = many mods call the member and the shim's answer is wrong in play (empty body or wrong constant where Forge
   does work). Medium = a few mods, or the wrong answer only shows in rare paths. Low = one mod, client cosmetics, or the current
   fallback already degrades harmlessly (`ReflectionHelper.findField` hands a shared dummy field for missing shim fields; synthesized
   stubs return defaults).

The audit was taken on the branch base, before the fixes below; rows this branch fixes are marked.

## Implemented here (with real behaviour)

| Member | Mods (jars) | What it does now |
|---|---:|---|
| `EnumHelper`: `addMovingObjectType`, `addSkyBlock`, `addStatus`, `testEnum`, private `addEnum(boolean,...)`, `setup`, `getConstructorAccessor`, `makeEnum`, `blankField`, `cleanEnumCache`, fields `reflectionFactory`, `newConstructorAccessor`, `newInstance`, `newFieldAccessor`, `fieldAccessorSet`, `isSetup`, `commonTypes` | reflection by enum-extension libraries | Forge's full member set. The private chain (`newInstance.invoke(getConstructorAccessor(...), args)`) works through `LegacyEnums`' stand-ins as in the 1.7.10 shim. `testEnum` checks the constructor and throws Forge's `EnhancedRuntimeException` listing the constructors it found. |
| `EnumHelperClient`: `addGameType`, `addOptions` (both), `addOS2` | client enum extension | New constants of `GameType`, `GameSettings.Options`, `Util.EnumOS`. |
| `EnumSkyBlock` constants added by mods; `World.getLightFor`, `getLightFromNeighborsFor`, `Chunk.getLightFor` | follows `addSkyBlock` | As vanilla 1.12: a light kind that is neither SKY nor BLOCK reads its `defaultLightValue` (the modern level stores only those two). |
| `EntityRenderer.setupFogColor(boolean)` | 13 (71 sites) | `true` switches fog to black, `false` restores the previous fog colour. **Approximation**: the modern renderer recomputes fog each frame, so the black fog only lasts for the mod's own draw calls between the two calls (which is how mods use it: around their own rendering). |
| `Block.onPlantGrow` | 9 | Forge's default: grass and farmland under a growing plant become dirt (flag 2). |
| `Entity.setDropItemsWhenDead` (on `EntityMinecartContainer`) | 6 | Stores the flag; a container minecart killed with the flag off has its contents cleared before the modern removal, so nothing drops (vanilla behaviour, no duplication). |
| `EntityPlayer.getPortalCooldown`, `getMaxInPortalTime` | 6 / 3 | Vanilla player values: cooldown 10, portal time 1 in creative (no damage), else 80. |
| `ItemStack.areCapsCompatible` | 5 | Forge's comparison of both stacks' capability dispatchers instead of constant `true`. |
| `ForgeEventFactory.onHoeUse` | 4 | Posts `UseHoeEvent` on the legacy bus: cancelled -1, `ALLOW` damages the hoe by 1 and returns 1, else 0 (Forge's code). |
| `Entity.replaceItemInInventory` | 3 | Writes the stack into the modern entity's slot of the same number (the modern `getSlot` numbering follows 1.12's). False without a modern entity. |

Not added: `EnumHelper.addDoor`. The stronghold `Door` enum lives in `StructureStrongholdPieces.Stronghold`, which the 1.12.2 shim does not
have (its stronghold is built from modern pieces); no jar of the corpus calls `addDoor`, and a real `Stronghold` base would mean
hand-writing the stronghold piece machinery. A mod calling it gets the synthesized stub.

Unit tests: `src/test/java/legacyconnector/v1_12_2/net/minecraftforge/common/util/EnumHelper1122Test.java` (reflection on the private members,
`makeEnum`, the add methods, `testEnum`, the client helpers, `mcc$stored`) and `.../net/minecraftforge/event/HoeUseEvent1122Test.java`
(-1 / 0 / 1 results of `onHoeUse`).

### Second round

| Member | Mods (jars) | What it does now |
|---|---:|---|
| `World.updateEntityWithOptionalForce`, `updateEntity` | 11 (22 sites) | Vanilla's tick (old position and rotation kept, tick counted, `updateRidden` or `onUpdate`) for entities the level does not tick itself (previews, display entities, entities never spawned). An entity of the level is skipped, since the level ticks it already; nothing runs from a generator thread; without `force`, only with the chunks around loaded. |
| `World.setSkylightSubtracted` | 7 | Writes the modern level's sky darkness. As in 1.12.2 the level works it out again each tick, so the value lasts until then. |
| `WorldServer.resetUpdateEntityTick` | 5 | The modern `resetEmptyTime`: an empty dimension keeps ticking its entities. |
| `EntityLivingBase.updateEntityActionState`, `EntityLiving.updateEntityActionState` | 2 | The modern `serverAiStep` (a mob's goals, navigation, the legacy task lists, controls; a player's arm swing and head turn, as `EntityPlayer` did), where the entity's AI is effective (1.12's `isServerWorld`). |
| `EntityLivingBase.collideWithNearbyEntities`, `updateArmSwingProgress` | 2 / 2 | The modern `pushEntities` / `updateSwingTime`. |
| `IRecipe.canFit` (legacy recipes the layer hosts as custom recipes) | 25 override it | The modern `canCraftInDimensions` asks the recipe (the recipe book uses it for the 2x2 grid); it answered `true` before. |
| Reflective writes to mimicked fields | all mods | `Field.setInt` / `setBoolean` / `setLong` / `setFloat` / `setDouble` reach the shim's `mcc$set$` accessor, as `Field.set` already did, and 1.12.2's `ReflectionHelper.setPrivateValue` goes the same way. Before, these writes landed in the shim's dummy field and changed nothing. |
| `NetHandlerPlayServer.floating`, `vehicleFloating`, `vehicleFloatingTickCount`, `chatSpamThresholdCount` | flight and chat mods | Virtual fields over the modern handler's `clientIsFloating`, `clientVehicleIsFloating`, `aboveGroundVehicleTickCount`, `chatSpamTickCount` (`floatingTickCount` already was one), so resetting them stops the flying and spam kicks. |
| `EntityLivingBase.prevBlockpos` | 2 | Virtual field over the modern `lastPos`. |
| `GameSettings.soundLevels` | 2 | Virtual field: a map built from the modern volumes; writing a map sets them. **Approximation**: a map changed in place is not seen. |
| `LanguageManager.currentLanguage` | 2 | Virtual field: the selected language's code; writing a known code selects that language. |
| `Minecraft.toastGui` | 1 | Virtual field over `getToastGui()`. |
| `KeyBinding.unpressKey` (private) | 1 | Releases the modern key mapping and drops its pending clicks. |
| `PlayerControllerMP.currentPlayerItem`, `syncCurrentPlayItem` (private) | 1 | Virtual field over the modern `carriedIndex`; the sync is the modern `ensureHasSentCarriedItem`. |
| `EntityZombie.getSkullDrop` | 1 | The zombie head (skull meta 2). |

Unit tests: `VirtualFieldWritesTest` (every primitive setter and `setPrivateValue` reach the accessor), `PlacementSettingsBox1122Test`,
`ModernMemberNames1122Test` (the modern private members reached by name still exist, so a host update that renames one fails the build
instead of doing nothing in game). The entity, world and client members need a running game and were not exercised by a test or a client.

### Third round

| Member | Mods (jars) | What it does now |
|---|---:|---|
| `World.checkLight`, `checkLightFor` | 9 / 3 | Ask the modern light engine to work the position out again (it relights block and sky light together); only on the live level's own thread, never from a generator or a shifted pass. |
| `PlayerList.preparePlayer` | 4 | Loads the chunks around the player in the world it is in and adds the modern post-teleport ticket; the modern level already tracks the player. A player that is not in that world yet is left alone. |
| `Entity.isImmuneToExplosions` | 4 | The modern entity's own `ignoreExplosion` (false when it cannot answer without an explosion). |
| `EntityLivingBase.canBeHitWithPotion` | 6 | The modern `isAffectedByPotions` (armour stands are not). |
| `GuiScreen.clickedLinkURI` + `confirmClicked` | 2 | The field exists; 1.12's answer to its own link confirmation (id 31102009) opens the link when confirmed and shows the screen again. |
| `PotionEffect.isSplashPotion` | 1 | A plain field, as 1.12 kept it (vanilla never read it). |
| `EntityAreaEffectCloud.potion` | 1 | Virtual field over the cloud's potion (`setPotion`). |
| `WorldClient.entityList` | 1 | Virtual field: a copy of the loaded entities. **Approximation**: changes to the set do not reach the level. |
| `DragonFightManager.bossInfo` | 1 | Virtual field: a legacy `BossInfoServer` over the modern fight's bar (same id, name, colour, overlay; changes go to the modern bar). |

Checked and correct as they are (the audit's liveness model counted them): `BlockPos.PooledMutableBlockPos.release` (the shim's pooled
positions are not pooled), `EntityLivingBase.isPlayer` (`EntityPlayer` overrides it), `InventoryPlayer.getHotbarSize` (9),
`EntityPlayer.getDefaultEyeHeight` (1.62), `Item.getShareTag` (true), `FMLClientHandler.hasOptifine` (false).

Unit test: `ReflectionTargets1122Test` (the fields exist with their accessors; the dragon bar view shares the modern bar).

### Fourth round (re-scan of all 188 jars, 2026-12-17)

Scan: `checkLegacyMod` over the 188-jar 1.12.2 test set (rebuilt in the gitignored test-mod folder from the same sources as the first
scan). 166 link; 9 are obsolete engine mods; 4 do not link because the set holds a different version of their library (an add-on built
against another Electroblob's Wizardry or Mystical Lib, CreativeCore's own quad class), not shim gaps; 3 miss a dependency the set does
not have (EnderCore for Ender IO, Farmer's Delight and MixinBooter for an add-on).

| Member | Mods (jars) | What it does now |
|---|---:|---|
| `Block.addLandingEffects`, `addRunningEffects` | 7 / 1 | Forwarded from the host block (the modern `IBlockExtension` hooks): a mod's own landing and running particles replace the vanilla dust. |
| `Block.onNeighborChange`, `getWeakChanges` | 4 | Forwarded: a neighbour's block entity changed (comparator output, inventories next to the block), also through a solid block when the mod asks. |
| `Block.getBeaconColorMultiplier` | 3 | Forwarded: 1.12's RGB floats become the opaque ARGB colour the modern beam mixes. |
| `World.captureBlockSnapshots`, `restoringBlockSnapshots` | 3 / 6 | Virtual fields over the live level's Forge snapshot flags (a world without a live level keeps its own value). |
| `Entity.preventEntitySpawning` | 6 | Virtual field over the modern `blocksBuilding` (blocks cannot be placed into the entity's box). |
| `Entity.canBeAttackedWithItem`, `isImmuneToExplosions` | 3 / 2 | The hosts (plain, projectile, mob) ask the mod's override for the modern `isAttackable` / `ignoreExplosion`. |
| `EntityLivingBase.canDropLoot`, `canBeHitWithPotion`, `collideWithNearbyEntities` | 2 / 2 / 4 | The mob host asks the mod's override for `shouldDropLoot`, `isAffectedByPotions`, `pushEntities`. A mod method that calls its super method gets the modern answer once (re-entry guard), not a loop. |

Audit findings that are not gaps: the JEI transfer, registry-plugin and ghost-ingredient calls (`Jei1122Transfer`, `Jei1122Bridge` implement
them; the audit reads the interface's default bodies); `Item.getFontRenderer` null (1.12's default: the standard font); the constant
answers fixed in the first round (portal cooldowns) still show as constants because that is what they are.

No modern per-block hook: `Block.isBeaconBase` (5; beacon bases are a block tag in 1.21) and `Block.canCreatureSpawn` (6; would need a spawn
placement check per block) stay unforwarded.

Unit tests: `HostHookForwards1122Test` (with `testmod1122.HookEntity`, a mod entity outside the layer's packages), a beacon colour case in
`ReflectionTargets1122Test`. The batch tool `tools/dev/make_batch_1201.py` gained a pre-1.13 mode (see the script) for the boot checks.

Server boots (dedicated server self test, not a game client):
- Small bundle for the fixes (`make_batch_1201.py` seeds Electroblob's Wizardry 4.3.19, Dimensional Doors, KleeSlabs, CTM; no further
  required dependencies): 73 legacy entities spawned, 96 blocks placed, 82 of 82 item blocks placed, no error from the forwarded hooks.
- Whole set (188 jars): Done in 22 s; 4294 blocks, 7567 items, 7699 recipes registered; 703 legacy entities spawned, 10308 blocks placed,
  7870 of 7918 item blocks placed; no error from the forwarded hooks. 12 mods disabled, all for dependencies the set lacks (Ender IO and
  its parts without EnderCore, an add-on without Farmer's Delight). The remaining errors are the placement self test's fake-player uses
  (a chiseled block item without its data, a staff without NBT) and an add-on's network removal message.

### Rescan after the merge into integration/all-lanes (3116a5a2b, 2026-12-17)

Same scan over 189 jars (the 188 plus EnderCore 1.12.2-0.5.78 from Modrinth; Farmer's Delight Legacy is not on Modrinth and was not added):

| | Fourth round (188 jars) | After the merge (189 jars) |
|---|---:|---:|
| link | 166 | 169 (Ender IO's two jars and EnderCore itself) |
| obsolete engine mods | 9 | 9 |
| unresolved (other library version in the set) | 4 | 4 |
| missing dependency | 3 | 1 (the Farmer's Delight add-on) |
| call-to-stub members | 47 | 47 |
| call-to-constant-stub | 40 | 39 |
| field-read-never-updated | 28 | 27 |
| field-write-never-read | 43 | 40 |
| override-never-called | 159 | 162 (EnderCore's and Ender IO's overrides join) |
| override-shim-only | 95 | 95 |

Every member fixed on this branch is gone from the gap kinds; the three reflection targets made virtual fields now show as
`reflection-phantom-field` (routed to their accessors). The merged audit has two new kinds: `vfield-write-dropped` (20 members whose setter
does nothing; most used: `Entity.collided` 5 jars, `GameSettings.guiScale` 4, `Minecraft.inGameHasFocus` 4,
`EntityXPOrb.delayBeforeCanPickup` 3, `EntityPlayerMP.invulnerableDimensionChange` 2) and `vfield-read-constant` (`maxHurtResistantTime`
answers 20 for 7 jars, `delayBeforeCanPickup` 0). These are the next candidates.

Upstream's versions kept at the merge, against this branch's:
- `World.updateEntity` / `updateEntityWithOptionalForce` (core `EntityUpdates`): an entity of the level gets a second tick through the
  level's own `tickNonPassenger` (1.12 did tick it again; this branch skipped it). A passenger gets `rideTick` (1.12's `updateRidden`) and each
  passenger still riding the entity is updated after it, as 1.12 did; a legacy entity without a modern entity is not ticked (this branch ran
  its `onUpdate`), and without `force` only the entity's own chunk must be loaded (this branch asked for 32 blocks around, as 1.12). Client
  levels are ticked on the render thread too.
- `World.checkLight` / `checkLightFor`: also run on a generation region's light engine and also tell clients to recheck the position two
  ticks later (`LightRecheck`), so a lamp whose emission changed without a state change updates on the client; this branch only checked
  the live level, server-side. Upstream is the better version.
- `setSkylightSubtracted` (core `SkyDarken`, a VarHandle), `resetUpdateEntityTick` and the flying-kick fields: same behaviour as this
  branch.

Client check (Windows dev client, `SCENARIO=control tools/dev/quick-shots.sh`, muted, no performance mods; bundle from `make_batch_1201.py`:
KleeSlabs, Guide-API, Electroblob's Wizardry 4.2.11, Earthworks, CTM): the mods load (307 Earthworks blocks, 18 Wizardry blocks, 62 Wizardry
entities); twelve Earthworks blocks placed with `/setblock` render with their textures, a summoned Wizardry ice giant renders and answers
`isAttackable` true, `ignoreExplosion` false, `isAffectedByPotions` true through the new forwards; a survival fall onto an Earthworks block and a
sprint across them log no error. The plain `full` screenshot scenario only walks 1.7.10 content (`ItemBridge.modItems`), so it takes no 1.12.2
block shots; use the control scenario for 1.12.2. Not exercised in the client: the link confirmation screen, toasts and the other client fields
read by reflection, beacon colours, landing particles of a mod that overrides `addLandingEffects`. The only error in the run is Earthworks'
own malformed `block_mud.json` model.

### Fifth round: setters that did nothing, a section-read cast (2026-12-17)

| Member | Before | Now |
|---|---|---|
| `Entity.collided` (5 jars) | write dropped | false clears both modern collision flags, true sets the horizontal one; lasts until the next move, as in 1.12 |
| `GameSettings.guiScale`, `mouseSensitivity`, `invertMouse`, `ambientOcclusion`, `renderDistanceChunks` | writes dropped | write the client options (guiScale applies at the next resize, as the 1.12 field did) |
| `Minecraft.inGameHasFocus` (4) | write dropped | grabs or releases the mouse (grab only with no screen open) |
| `EntityLivingBase.maxHurtResistantTime` (7 read, 1 write) | read 20, write dropped | kept per entity; after a hit (`LivingDamageEvent.Post`) the entity's invulnerability window is set to it. The modern check for a second hit inside the window stays at 10 ticks |
| `EntityPlayer.sleepTimer` | write dropped | writes the modern `sleepCounter` |

Left: `EntityXPOrb.delayBeforeCanPickup` (the modern orb has no pickup delay; the player's `takeXpDelay` governs), `invulnerableDimensionChange`
(the teleport owns the modern flag), `cachedUniqueIdString`, `foodStats`, `inventoryContainer`, `toastGui`, `itemStackMainHand`, `caughtEntity`,
`chunkCoordX/Y/Z` (one jar each).

Loader fix found by the bundle boot: `ChunkSectionIndexRewriter` looked up the element type of every rewritten `getBlockStorageArray()[i]`
read by the read's index in the already changed method, so from the second read of a method on the index pointed at the wrong frame and
the cast back to `ExtendedBlockStorage` was dropped (VerifyError "Object is not assignable to ExtendedBlockStorage"). It hit Twilight
Forest's chunk generator, so its dimension had no terrain. Now the types are taken from the unchanged method; the dimension generates
(219216 blocks in the self test, 16162 of them the mod's). Applies to 1.7.10 jars as well.

`World.updateEntityWithOptionalForce` callers in the 189 jars: 17 jars, nearly all teleport helpers that pass `force=false` (the chunk
bookkeeping 1.12 did; the modern level moves entities between sections itself). A ticking caller is Twilight Forest's Naga (its body
segments); its self-test spawn logged no error. No preview or ridden-entity caller was found in the set, so no client check was possible.

Bundle boot (Thaumcraft, Blood Magic, Animus, Wizardry 4.2.11, Earthworks, KleeSlabs, Aether + Dynamic Trees add-on, Twilight Forest, and
their required dependencies, 12 jars): 727 blocks, 1372 items; 230 legacy entities, 1716 blocks placed, 1005 of 1012 item blocks placed. A
dedicated-server message "Attempted to load class net/minecraft/client/Options" also appears with this round's client setters reverted,
so it does not come from them.

Errors of the 189-jar boot, rechecked in a bundle (Chisels & Bits, LittleTiles, Arcane Essentials, Astral Sorcery, Wizardry 4.3.19,
CreativeCore, Baubles): a chiseled block item used by a fake player on the server sends a packet to the server and then places the
block itself; `LegacyClientPayloads.send` threw on a dedicated server, which skipped the placement. Serverbound sends are now dropped on a
dedicated server, as on an unconnected client (core, so 1.7.10 mods too). The others are not gaps: Arcane Essentials was built
against another Wizardry (`WizardryUtilities` missing in 4.3.19), LittleTiles' `getPickBlock` loads client classes (only the server
self test calls it on a server) and its animation entity spawned bare has no origin, Astral Sorcery's altar is removed by the self test
before its first tick adds the network node, chiseled block items without their voxel data refuse to place.

### Sixth round: overrides wired, client checks, toasts (2026-12-17)

Rescan of the 189 jars (after the merge into integration): 169 link, 9 obsolete, 4 unresolved (library version mismatches), 1 missing
dependency. `override-never-called`: 162 members in 267 jar/member pairs; `vfield-write-dropped`: 12 members (17 pairs);
`vfield-read-constant`: 2 (`EntityXPOrb.delayBeforeCanPickup`, no modern per-orb delay; `useVbo`, constant true).

| Member (jars) | Now |
|---|---|
| `Entity.getCollisionBox(Entity)` (5) | answers `canCollideWith` on the entity, mob and projectile hosts |
| `Entity.getPushReaction` (3) | answers `getPistonPushReaction` (mapped by name) |
| `Entity.getIsInvulnerable` (2) | answers `isInvulnerable` |
| `Block.getSelectedBoundingBox` (1 block override in the set: chiseled blocks; the others are state wrappers) | drawn as the block's selection outline; picking keeps the shape, as in 1.12 |
| `GuiToast.add` of a vanilla `SystemToast` / `AdvancementToast` | shown as a modern toast (see below) |

The most used entries left alone, and why: the probe mod's `getID` (10) and `getArmorModel` (8) are other mods' APIs; `getFontRenderer` (6) null
is the right answer; `canCreatureSpawn` and `isBeaconBase` (6 each) have no per-block hook in NeoForge 1.21.1; `ItemArrow.createArrow` (4) mods'
arrows are not hosted as `ArrowItem`, so a vanilla bow would not use them (follow-up); `setSwingingArms` (4) is called by legacy AI directly
(false positive); `canBeLeashedTo` (2) needs the player, which the modern hook does not give.

Toasts: every legacy toast shows as the modern advancement toast (maintainer's choice). A vanilla 1.12 toast whose `draw` the mod did not
replace is handed to the modern toast manager as a modern toast: `AdvancementToast` as the modern advancement toast; `SystemToast` as a
modern toast in the advancement frame (yellow title, white subtitle, five seconds after its last update). `setDisplayedText`,
`addOrUpdate` and `getToast` work on it, a lookup returns the mod's object, and 1.12's private fields (`title`, `subtitle`, `firstDrawTime`,
`newDisplay`) follow it. The system row of the rebuilt 1.12 `toasts.png` is the advancement frame too, so mods' own toasts that draw
that row look the same; mods' own toasts keep drawing themselves.

Checked in a client (control scenario, NOPERF; bundle: BetterBuildersWands, Cathedral, Chisel, Patchouli, Platforms, ShetiphianCore,
later Chisels & Bits):
- beacon colours: `getBeaconColorMultiplier` of red stained glass from the mod gives ffb02e26; the beam is red through it and mixes over
  the next glass, as in vanilla;
- landing particles: `addLandingEffects` of the mod's blocks runs (returns true); falls in survival onto them give the same damage as onto
  stone, no errors;
- link confirmation: a legacy `GuiConfirmOpenLink` shows the modern-looking screen with the URL; "No" calls back the parent's
  `confirmClicked(false, id)` and clears its link (the link was never opened);
- toasts: a legacy `SystemToast` (text updated after adding) and `AdvancementToast` ("Stone Age") show as modern toasts;
- selection box: a chiseled block carved to a quarter through the mod's API has the mod's box (`[4,141,16] -> [4.5,141.5,17]`) where the
  shape matches; the outline drawing itself was not caught in a screenshot.
Not checked in a client: the entity overrides (unit test only), `runningEffects` (no block in the bundle overrides it).

### Seventh round: arrows, beacon bases, spawn checks, potions (2026-12-17)

| Member (jars) | Now |
|---|---|
| `ItemArrow.createArrow` (4; 11 jars of the corpus have an arrow item) | mods' arrow items join `#minecraft:arrows`; the vanilla bow and crossbow fire the arrow the mod's `createArrow` makes, with 1.12's bow rules (critical at full draw, Power, Punch, Flame, creative-only pickup); `isInfinite` is honoured. Dispensers: unchanged, as in 1.12 (only when the mod registers a dispense behaviour) |
| `Block.isBeaconBase` (6; 17 jars override it) | the block joins `#minecraft:beacon_base_blocks` when every one of its states says yes. Loss: a block that answers per state or by its surroundings stays out, since a tag names the whole block |
| `Block.canCreatureSpawn` (6) | already native: `BlockBridge1122` gives an overriding block an `isValidSpawn` predicate that asks it (natural spawning asks that predicate). The audit flags it because the call is reflective |
| `Potion.applyAttributesModifiersToEntity` / `removeAttributesModifiersFromEntity` (2 each) | the modern effect's attribute hooks run them when the potion overrides either (the entity comes from the `MobEffectEvent` posted just before); before, an overriding potion changed no attributes |
| `CreativeTabs.getIcon` (3) | the tab icon is asked through `getIcon` |
| `Particle.shouldDisableDepth` (5) | drawn without writing depth, as 1.12 drew that queue |

Left, with reasons: the probe mod's `getID` (10), `getArmorModel` (8) and JEI `handleClick` / `IDrawable.draw(mc)` are other mods' APIs or convenience overloads; `getFontRenderer` (6), null is right;
`getShareTag` / `getNBTShareTag` / `readNBTShareTag` (4, 3, 3), the modern game syncs every item component and has no share-tag hook (a
mod that sends less or other data than it stores does not); `GuiContainer.drawSlot` (4) was private in 1.12 (only an access transformer
made it overridable); `TileEntity.getDisplayName` (4) is asked where the layer opens vanilla-style containers already;
`getValidRotations` (4) has no caller in vanilla 1.12; `setSwingingArms`, `setTranslationKey`, `getGuiLeft/Top` are called by mods,
not the game; `Block.getLocalizedName` (3) is not asked by the modern game (Jade asks `getName`); `ModelBox.render` (3, none of them
render mods) would draw through the legacy tessellator in the middle of a modern model.

Checked in a client (control scenario, NOPERF; bundle: Quark + AutoRegLib, Aether, Twilight Forest): a vanilla bow fires Quark's torch
arrow (Quark's own entity at full-draw speed, owner set; it placed its torch on the wall it hit); a beacon on 3x3 zanite is active
(level 1), one on stone is not; Twilight Forest's storage block answers yes in all five states and is in the tag. Not checked in a
game: potion attribute changes (unit test), tab icons, particle depth.

### Eighth round: the seventh round's losses, done faithfully (2026-12-17)

| Member (jars) | Now |
|---|---|
| `Block.isBeaconBase` per state or position (17 jars override it) | the beacon's base scan (`updateBase`) asks a hosted block that overrides it with its real position and the beacon's; vanilla and modern blocks keep the tag. The tag rows from the seventh round stay, for anything else that reads the tag |
| `Item.getNBTShareTag` / `getShareTag` / `readNBTShareTag` (12+ jars) | the stack's network form (`ItemStack.OPTIONAL_STREAM_CODEC`) writes the NBT-derived components from the share tag and rebuilds them through `readNBTShareTag` on receipt; other components and other stacks cross unchanged. In-memory (single-player) connections encode nothing, as in 1.12 |
| `Block.getValidRotations` (4) | a modern wrench (rotate at the block's real place) runs the block's `rotateBlock`; one whose `getValidRotations` names no facing is not turned. The shim's default `rotateBlock` is now Forge's (turn the `facing`/`rotation` property), which hosted blocks never got before |
| `Block.withRotation` / `withMirror` | now the modern `rotate`/`mirror` (structures, schematics) of hosted blocks; before, they never turned |
| `Block.getLocalizedName` (3) | the block's modern `getName` |
| `GuiContainer.drawSlot` (4: Chisel, Mantle, McJtyLib, Arcane Archives) | Forge made it overridable and `drawScreen` drew every slot through it; the hosting screen does the same, and the base draws the modern slot where the GUI has put it for that draw |
| `ModelBox.render` (3: Wings, LLibrary, Thaumic Periphery) | a box class that overrides it draws itself through the legacy buffer, as `compileDisplayList` did |

Checked in a client (control scenario, NOPERF; Chisel + CTM, Wings + LLibrary, Builder's Bag, Cathedral, Tombstone): a beacon on Chisel iron
is active through the hook (stone is not); a Builder's Bag stack goes out with its own share tag (capability data included) and comes back
with the original tag, a vanilla stack unchanged; Tombstone's graves turn (facing north to east) through the modern wrench path; Cathedral's
tall door reports its own name; Chisel's GUI draws its input item at double size, centred, through its `drawSlot`; Wings' angel wings show
their feathers (switching self-drawing boxes off leaves only the bones). Not checked: a block that answers `isBeaconBase` per position (none
of the loaded mods does), a real dedicated-server connection (the codec was exercised directly), Mantle's and McJtyLib's GUIs.
No losses left from the seventh round. Seen in passing: MetalChests 6.1.0 fails at construction (not looked at).

### Ninth round: Metal Chests, a real-level site, death messages, chest titles (2026-12-17)

- Metal Chests 6.1.0 "failed at construction" only because its required library TBone was not in the test set (the report says so). With
  TBone it loads; checked in a client: a gold chest places, opens its 80-slot GUI, keeps the diamonds put in it, and exposes them as an
  item capability. No layer change.
- Regression suite thaumcraft1122 reported `real_level_sites 1` (baseline 0): `MobSpawnerBaseLogic.setEntityId` (Thaumcraft's mounds set
  their spawner's mob during generation) asked the world for its real level only to discard it off the server thread. It now recognises a
  generation region by the world's block access. Suite rerun: 0 sites. Also seen in that suite, before and after this fix:
  `content_items` 378 (baseline 413, November master) and `content_entities` 43 (baseline 47); not looked into, needs a bisect.
- The audit, rerun on this branch: new top rows `DamageSource.getDeathMessage` (6 jars) and `TileEntity.getDisplayName` (5).
  `getDeathMessage` of a mod's source is now the modern death message (unit test); `displayGUIChest` titles the menu with
  `getDisplayName` as 1.12 did (not checked in a game; GUIs opened through `openGui` draw their own titles). Rows the audit still lists
  that are already wired by reflective or forwarded calls: `canCreatureSpawn`, the entity collision/push/invulnerability forwards.

### Tenth round: leads, riding, cart items, hotbar names, effect text, still items (2026-12-18)

- `EntityLiving.canBeLeashedTo(player)` (3 jars): asked where a player uses a lead (mixin `EntityLeashHook1122Mixin` on `Entity.interact`,
  the only place the modern game checks; its `canBeLeashed()` takes no player). Checked in a client with the Aether (1.12.2 v1.5.2): the
  Slider boss (a non-hostile host, so the modern check alone allowed a lead) refuses it; Moa, Aerbunny and other mobs, and a pig, take it.
- `Entity.canBeRidden(vehicle)` (2 jars): the rider's answer when it mounts (the modern `canRide`), on top of the modern checks. Unit test.
- `EntityMinecart.getCartItem` (2 jars): a mod's cart is picked (middle click) as its cart item, as in Forge 1.12. Not checked in a game.
- `Item.getHighlightTip` / `getCreatorModId` (2 jars each): the modern hooks of the same names. Checked in a client: a Chisels & Bits chisel
  shows "Iron Chisel - Single Bit" above the hotbar, and its creator is the mod.
- `Potion.shouldRenderInvText` (2 jars): false leaves the name and duration out of the inventory panel. Not checked in a game.
- `RenderEntityItem.shouldBob` / `shouldSpreadItems` (2 jars): NeoForge 1.21 dropped both switches; a subclass that turns one off is drawn
  the 1.12 way. Not checked in a game.
- Nothing to do: `Slot.setBackgroundLocation/Name` (the getters are read already; only mods call the setters), `IBauble.willAutoSync`
  (Curios sends changed curio stacks itself), `IWorldNameable.getName` (read through `getDisplayName`).

### Eleventh round: client checks of the tenth round, bow arms, steering, entity parts (2026-12-18)

- Client checks of the tenth round's unchecked rows, all passing: Nature's Aura's mover cart is picked (middle click) as its own item;
  Divine Favor's toggle effects (`shouldRenderInvText` false) leave out the modern name and timer, and the mod draws its own text
  ("Permanent") as in 1.12 (its effect names have no lang entry in the mod itself, so they show raw there too); Incorporeal's Cygnus
  crystal cube draws its card still inside the cube through the new still-item path. Roots' Animal Sense answers true, so its text stays.
- `IRangedAttackMob.setSwingingArms` (4 jars): `EntityAIAttackRangedBow` sets it on start and clears it on reset, as 1.12's task did. Not
  checked in a game.
- `Entity.canPassengerSteer` / `isEntityEqual` (2 jars each): the modern `isControlledByLocalInstance` / `is`. Unit test.
- Audit rows that are faithful already: `EntityLivingBase.isPlayer` (the player's override answers), `Entity.canExplosionDestroyBlock`
  (true is 1.12's default), the constant stubs `getDefaultEyeHeight` 1.62, `getHotbarSize` 9, `getPortalCooldown` 300/10.
- Left: `Item.getFontRenderer` (6 jars): a mod's own legacy font for tooltips would need a modern `Font` that draws through the legacy
  renderer; not done.

### Twelfth round: legacy fonts, placement side, selector commands, explosions, seeds, stubs (2026-12-18)

- `Item.getFontRenderer` (6 jars): a stack whose item answers a legacy `FontRenderer` gets a modern `Font` (`client/LegacyFont1122`,
  through `IClientItemExtensions.getFont`) that draws tooltip lines and the stack count through that renderer. The shim's `FontRenderer`
  now runs 1.12's per-character path (`renderString` / `renderStringAtPos` / `renderChar` / `setColor` / `doDraw`) when a subclass
  overrides one of them, so a mod renderer that reads its own colour markers works. Checked in a client with Tinkers' Construct: a
  Steeleaf Pickaxe tooltip shows its trait lines in the trait colours from Tinkers' markers, no box glyphs, no font warnings; Electroblob's
  Wizardry items answer null and keep the game font. Unit test `LegacyFont1122Test`.
- Audit rows that were the liveness model, not gaps: `IRenderFactory.createRenderFor` (the shim's `RenderingRegistry` calls it),
  `Item.getArmorTexture` / `getArmorModel` (called through `ForgeHooksClient` from the armour layer), `IBlockAccess.getBiome`
  (`BiomeColorHelper` asks the access it is given), the JEI transfer registry (implemented in `Jei1122Transfer`).
- `Block.getSelectedBoundingBox` (done in 20fa7e947): checked in a client against picking with Chisels & Bits 14.33. A stone block
  chiseled through C&B's own bit API (top half carved) draws the half-height outline `[0,0,0]-[1,0.5,1]` that C&B's override answers,
  and the client's pick hits the carved top face at y 0.49999, so outline and picking agree.
- `ItemBlock.canPlaceBlockOnSide` (13 jars): asked before a legacy block item places (`Legacy1122BlockItem.useOn`; false fails the use,
  as 1.12's `onItemUse` did). Checked in a client with Tinkers' Construct (Mantle's slab item): a slab placed on stone, a second one on
  top merged into the double block.
- `ICommand.isUsernameIndex` (8 jars): the command bridge follows 1.12's `CommandHandler`: a selector at the username index matching
  several entities runs the command once per entity (with that entity's UUID in place), no match is "selector not found", and the count
  of runs is the result. Checked in a client: Cosmetic Armor Reworked's `/clearcosarmor @a` cleared the player's cosmetic slots. Unit
  test `CommandUsernameIndex1122Test`.
- JEI `IRecipeWrapper.handleClick`: a mouse click in a legacy recipe reaches the wrapper (`IRecipeCategory.handleInput`). Unit test; not
  clicked in a game.
- 1.12's interpolation targets (`interpTargetX/Y/Z/Yaw/Pitch`, `newPosRotationIncrements`) follow the server position the client lerps
  to, for mobs that read them in their own update. Unit test; not checked in a game.
- `canExplosionDestroyBlock` / `getExplosionResistance` of an exploding legacy entity: the hosts forward the modern `shouldBlockExplode`
  and `getBlockExplosionResistance`, passing the legacy view of the real modern explosion. `isImmuneToExplosions` and
  `canBeHitWithPotion` were already forwarded (`ignoreExplosion`, `isAffectedByPotions`); the notes' Medium row was stale. Not checked in
  a game.
- `EntityPlayer.flyToggleTimer`: a virtual field on the modern player's `jumpTriggerTime` (accessor mixin `PlayerJumpTriggerAccess`;
  the field is on the common player, so a dedicated server has it too). Not checked in a game.
- `ForgeHooks.seedList` starts with wheat seeds at weight 10 as in Forge 1.12 (mods that list grass drops read it by reflection), and
  `getGrassSeed` picks from the weighted list again. Checked in a client: the list holds `minecraft:wheat_seeds` at weight 10.
- Synthesized stubs referenced by 2+ mods: `RealmsBridge` (3 jars: a menu's Realms button opens the modern Realms screen; the
  notification screen answers null), `MovementInputFromOptions` (2: reads the movement keys like 1.12's), `GameSettings.chatLinks` (2:
  the modern option). Not checked in a game. Left: `RenderGlobal.lastViewEntityYaw` / `viewFrustum` (render internals with no modern
  counterpart), the Baubles network internals (Curios syncs itself), `FMLConfigGuiFactory` (FML's own config screen factory; not
  looked into).
- Corrections from an independent audit of these notes' loss claims (coordinator, 2026-12-18), all fixed here:
  - `RenderGlobal.preRenderDamagedBlocks` / `postRenderDamagedBlocks` are vanilla 1.12 (private, reached by reflection or access
    transformers for mods' own breaking cracks), not OptiFine-only: both exist now with 1.12's GL state. Not checked in a game.
  - `EntityXPOrb.delayBeforeCanPickup` (5 jars): a per-orb delay on the modern orb (mixin `ExperienceOrbPickupDelay1122Mixin`),
    counted down each tick; a player does not take the orb while it is above 0. Checked in a client: an orb with 40 left was not taken.
  - `EntityPlayerMP.invulnerableDimensionChange` (6 jars): the setter sets the modern changing-dimension flag, which the movement checks
    and fall damage read with 1.12's meaning. Checked in a client (set and cleared).
  - `maxHurtResistantTime` (about 12 jars): the modern hurt compared the window with half of 20 and the old fix reset the window on the
    partial-damage branch too. Now the second-hit test is past half of the entity's own value (mixin `LivingEntityHurtWindow1122Mixin`)
    and the window is set only by a full hit (NeoForge's post-attack invulnerability ticks). Checked in a client with a zombie whose
    window is 10: a hit at 8 ticks dealt only its excess, as in 1.12 (the modern rule would have dealt it in full).
  - `Item.getFontRenderer`, finished: a renderer built on a font sheet of its own now draws that sheet's glyphs (1.12's quad, through
    the modern text render type) and measures them as 1.12's `readFontTexture` did, and `Minecraft.standardGalacticFontRenderer` is
    such a renderer on the game's own Standard Galactic sheet (it was the game font). Checked in a client: an undiscovered Electroblob's
    Wizardry spell book shows its spell name in Standard Galactic glyphs in the spell colour.
  - `EntityLiving.registerFixesMob` registers 1.12's walker (`ItemStackDataLists` over `ArmorItems` / `HandItems`) on the shim data
    fixer. `registerFixesThrowable` stays empty, as in 1.12.
  - `canExplosionDestroyBlock` / `getExplosionResistance` in the other direction: the shim's TNT cart (no resistance and no breaking
    on or under a rail while lit) and wither skull (a dangerous skull caps breakable blocks at 0.8) have 1.12's overrides, and a game
    entity's default asks its modern `shouldBlockExplode` / `getBlockExplosionResistance`. Not checked in a game.
  - Note corrections: `EntityItem.skipPhysicRenderer` is ItemPhysic's field, not OptiFine's; `IBauble.willAutoSync` is unverified
    (whether in-place NBT edits reach the modern stack before Curios compares was not checked).

### Thirteenth round: coremod places from the 1.12.2 loss audit, pass 2 (2026-12-18)

Hook places a 1.12.2 coremod patches into Minecraft, replayed at the 1.21 code that does the same job (`CoremodSites` keys, listing in
`.legacyconnector/cache/coremod-hooks-1.12.2.txt`). Each is generic: the place fires every mod's hook there.

- Mods' own `foodStats`, `inventoryContainer` and `caughtEntity` (51546a466): a mod that sets them on its player or hook gets them used
  (unit test `LegacyFoodData1122Test`); lever and tripwire hook placement follow the legacy block's side check.
- Slot overlay after the durability bar (`GuiGraphics.renderItemDecorations`, 063a34d42). Checked in a client with EnderCore: the
  overlay icon is drawn in the hotbar slot, gone with the place's hooks emptied, back when restored.
- `EntityRenderer.orientCamera` tail (camera's last turn, before nausea) and `GuiSleepMP` leave-bed (063a34d42). Not seen in a client.
- `EntityPlayer.eyeHeight` reads the stored height, not `getEyeHeight()` (a player subclass that overrides `getEyeHeight` from the field
  recursed). `EnumHelper.addEnum` behind a client guard keeps its checkcast for the linker (`ExtensibleEnumLinkTest`).
  `VillageCollection.tickCounter` exists, saved as "Tick" (05116bd49).
- Flying pose (`isElytraFlying` checks), flown distance, `Entity.turn`, body turn, camera eye height, the empty hand in first person
  (df2d5d8a7). Checked in a client with Wings + LLibrary: all hooks placed; both arms drawn with empty hands; the flight state switches the
  pose to FALL_FLYING (eye 0.4, height 0.6) and back. Real flight, the camera height in flight and the body turn were not looked at.
  The armor-slot check of `replaceItemInInventory` is native (NeoForge `getEquipmentSlot`).
- Advancements (9cd61a578): criterion about to be granted (`CriterionTrigger.Listener.run`, a hook may refuse it), criterion granted
  (`PlayerAdvancements.award`), visibility (`AdvancementVisibilityEvaluator`, per node, for the player whose tree is updated), the built
  list (`ServerAdvancementManager.apply`), function reload (`ServerFunctionManager.replaceLibrary`); `Advancement.getChildren` from the
  server's tree. Checked in a client with Triumph + BNBGamingCore/Lib: all five places active, grant/revoke commands ran with no hook
  failure, the visibility hook answers per advancement on its own. Not placed: adding `Advancement.Builder`s before the list is built,
  rewriting advancement JSON before parsing, reading extended display info from the network (no bridge from the legacy builder to a
  modern advancement). The advancement screen itself was not looked at.
- `NBTTagCompound.equals` (c952ee9af) was wrongly listed as native: 1.12 stacked items by tag, and a hook there let two player heads of one
  owner stack whatever their texture property. Now the shim `equals` asks the hooks, and `ItemStack.isSameItemSameComponents` asks them for
  two stacks of one item that differ only in their profile component (as 1.12 tags with SkullOwner). Not shown working: the corpus mod that
  hooks it is on `engine-mods.tsv`, so it is never constructed and its hook never binds.
- Galacticraft-shaped rows (this round's last commit): rain particles test (`after:fcmpl`, `LevelRenderer.tickRain`; a hook answering 0
  skips the tick's rain particles and sounds), lit particles (`ParticleManager.renderLitParticles` head, before 1.21's particles, in the
  same world frame as the entities-drawn place), screen overlays (`ItemRenderer.renderOverlays`, `ScreenEffectRenderer`), the lightmap's
  per-channel factors (`after:fstore 14`, `@2`, `@3`: each finished texel times the hooks' factors), and the mods' world generators of a
  chunk (`Chunk.populate` in place of `GameRegistry.generateWorld`, replayed in mod dimensions, where the layer runs every generator of a
  chunk at once; in the game's own dimensions each generator runs from its own placed feature, with no single call to stand in for).
  `RenderGlobal.setupTerrain`'s camera height (a camera above the build limit) is native: 1.21's occlusion graph starts from the edge
  sections. Checked in a client with Galacticraft: every new place listed and active, overworld rain unchanged, no hook failure. The
  planets were not in the test world, so the planet tint, planet rain, footprints and the liquid overlay were not seen.
  Left without a place: `RegionRenderCacheBuilder.getWorldRendererByLayerId` and `RenderChunk.rebuildChunk` (1.21 meshes sections in
  its own compiler; a mod's block drawn into the chunk buffer needs a section-compiler hook).
- Quirk fixed, not a loss: rail `CLOCKWISE_180` rotation (6cf577042). 1.12's `Template` rotation fell through for that case; the layer
  rotates rails correctly. Maintainer's rule: a 1.12 bug the layer fixes is a win.

Follow-ups found on the way: EnderCore's own class patcher (its "SimpleMixin" `InternalPoweredItemMixin`) is not replayed, so Ender IO's
powered items have no energy capability or bar; two stray `.orig` files are tracked under `v1_12_2/adapter` (from 4ae253964).
## Fourteenth round: registry overrides (blocks and items)

Forge 1.12.2's `ForgeRegistry.add` (read from the 14.23.5.2860 universal jar): a different object under a taken name on a registry that
allows overrides replaces the entry. It takes the first entry's numeric id; `names`/`ids` answer it; the first entry's delegate is
pointed at it (`changeReference`); and the add callbacks run with the old entry. `GameData.BlockCallbacks.onAdd` moves the old block's
item to the new block (`blockToItem.forcePut(newBlock, oldItem)`). `ItemCallbacks.onAdd` takes the old ItemBlock's block off the map
and puts the new ItemBlock's block on it. `RegistryBuilder` allows overrides by default; `GameData.init` disables them only on the
villager-profession registry. The same object again is a warning and a no-op. Before this round the layer kept the first object and
warned "registered twice".

Now (`Registries1122.Reg.register`, blocks and items):
- The later object takes the name and the first one's numeric id. `getValue(name)`, `getValue(id)`, `getKey` and
  `GameRegistry.findRegistry` answer it, and object holders follow, because they read the registry by name at each injection. The first
  object's delegate answers the replacement (`IForgeRegistryEntry.Impl.mcc$replacedBy`).
- Blocks (`BlockBridge1122.adoptOverride`):
  - No second modern block is registered. The modern block made for the first object (its id, states and saved chunks) runs the
    replacement.
  - The hosts' core is published again: `Legacy1122BlockCore.rebindAll` builds a new core from the replacement, so the override flags
    are read again from its class. `BY_LEGACY` holds the hosts per legacy block, including subtype siblings.
  - `refreshSwapped` writes the replacement's sound, hardness, resistance, slipperiness and light into the block and its states, and
    rebuilds the state caches once the registry is frozen.
  - The first block's item moves to the replacement.
  - `hostLimits` warns when the host's kind cannot follow: tile entities, rail, liquid, material properties.
  - One info line is logged per override.
  - The hosts are generated: `tools/dev/gen_block_hosts.py` gives the 1.12.2 hosts a volatile core with `mcc$setCore`. The 1.7.10
    output is unchanged.
- Items (`ItemBridge1122.adoptOverride`):
  - The modern items of every subtype run the replacement (`Legacy1122Item`/`Legacy1122BlockItem.mcc$rebind`, which drops the cached
    callbacks).
  - The block-to-item maps follow Forge's ItemCallbacks.
  - `itemLimits` warns when a block item and a plain item swap kinds, or when the item places another block.
- Stacks and states of the first object (a static field filled before the override) still convert to the same modern block and item,
  which now run the replacement.
- Not changed:
  - A mod's block under a vanilla name keeps the alias rule; the game's own blocks are never replaced.
  - Other registries still keep the first object and warn, although Forge allowed overrides there too. A real case from the client log:
    Galacticraft registers its full oxygen-tank recipes twice under one name.
- Lock order: the item bridge lock is never taken inside `BlockBridge1122.MODERN`.
- 1.11.2 inherits all of this: its jars are hosted on the 1.12.2 shim.

Tests: `RegistryOverride1122Test` (6 tests: the block override with name, id, delegate, findRegistry, one modern block, hardness and
light; the same object again; the block's item moving over; the item override; the ItemBlock replacement; host limits).

Corpus (189 jars, offline constant-pool scan for classes that call `setRegistryName` and name another jar's mod id): 3 jars name
`othermod:path` strings and 18 use the two-argument form. Every hit read so far is a recipe, a compat lookup or an `isModLoaded` check,
not a registration under another mod's name, so no corpus mod is known to override. Server check: Twilight Forest, Embers, Soot, Mystical Mechanics, Mystical Gears, Chest Transporter, Quark, Chisel, CTM and
ArchitectureCraft (the scan's candidates) start and run the block self test (2126 placed, 2104 still there, 6 with problems), with no
override among them. Quark's slime under `minecraft:slime` still falls under the vanilla-name rule. The only failure was Twilight Delight,
whose dependency (Farmer's Delight) was left out of the group. Not tested in a game client.
## Fifteenth round: overrides on the other registries

Forge 1.12.2's GameData built only the villager-profession registry with `disableOverrides()`. Every other registry, mods' own included,
let a later registration under a taken name replace the entry. Round fourteen did blocks and items; now the rule is generic in
`Registries1122.Reg`:
- Both objects must be of the registry's type. A `minecraft:` name keeps the vanilla rule. The professions refuse an override as before,
  with the "registered twice" warning. So does a mod's registry built with `RegistryBuilder.disableOverrides()`, which the shim lacked.
- **Recipes**, biomes, enchantments, sounds, data serializers, potion types and mods' own registries: the replacement is registered as
  usual, and the first object is no longer in the registry. Recipe generation already skips recipes the registry no longer holds, so only
  the replacement becomes a data pack recipe. One info line per override.
- **Potions** (`Effects1122.adoptOverride`): the modern effect made for the first potion runs the replacement (`LegacyEffect.rebind`,
  which also re-reads whether it handles its own attributes). No second effect is registered. Category, colour and attribute modifiers
  stay the first potion's, with a warning when they differ.
- **Entities** (`Hosts1122.adoptOverride`): the modern entity type made for the first entry now creates the replacement's class, when both
  have the same host kind (entity, mob, monster, projectile). Otherwise the type keeps creating the first class and a warning says so;
  the registry and legacy lookups still answer the replacement.

Tests: `RegistryOverride1122Test` now has 10 tests (recipe, potion, entity with matching and mismatched kinds, a mod's own registry with
and without `disableOverrides`).

Server check: Galacticraft, Embers, Soot, Mystical Mechanics and Mystical Gears. The four duplicate recipe names that used to keep the
first recipe now take the later one, as in 1.12: Galacticraft's three full oxygen tanks and Mystical Gears' aluminium gear. The block
self test ran (718 placed, 701 still there, 20 with problems). The run had no block, item, potion or entity overrides. Not tested in a
game client.
## Sixteenth round: mods' objects under vanilla names (vanilla swap)

In Forge 1.12.2 a mod could register its block, item or potion under a vanilla name (`minecraft:slime`, `minecraft:portal`,
`minecraft:saturation`). That replaced the entry, so the block or effect the world held under the name ran the mod's code everywhere:
world generation, saved worlds and other mods. The layer kept the vanilla object and gave the mod's block an alias in its own namespace.
Now `VanillaSwap1122` does what Forge did, on the modern side:
- **Blocks.** The vanilla modern block stays registered, with its states, loot, tags and recipes. A mixin field on `Block` holds the swap:
  the mod's block and the hooks its own classes declare. The game's call sites forward those hooks to the mod's block:
  - `BlockStateBase`: `entityInside`, `tick`, `randomTick`, `handleNeighborChanged`, `onPlace` and `onRemove`.
  - `Entity`: `stepOn`, `updateEntityAfterFallOn` (onLanded) and `fallOn`.
  - `ClientLevel.doAnimateTick`: `randomDisplayTick` particles.
  - Hooks the mod does not declare stay vanilla's. A block's override that calls `super` into the shim base class runs the vanilla call
    once (`superToVanilla`), so the mod's extra code and vanilla's behaviour both run.
  - The legacy name, its numeric id, the delegate and the `Blocks` constant answer the mod's block. The world's block reads back as it
    (`StatesBridge1122.toLegacy`/`legacyBlock`: the mod's state of the same metadata). The mod's states place the vanilla block.
  - No second entry is made. Every other block pays one field read per hook call.
- **Fallback.** The alias in the mod's namespace is kept only where the vanilla block cannot hold the mod's: its metadata has no state of the
  vanilla block, or it has tile entities and the vanilla block has none. That case is logged as a loss.
- **Potions.** The vanilla modern effect runs the mod's potion: `performEffect` and `isReady`, through a `LegacyEffect` that is never
  registered, wrapped in `MobEffectInstance.tick`. The name and `MobEffects` constant answer the mod's potion.
- **Items.** Legacy lookups and `Items` constants answer the mod's item, and its stacks are the vanilla item's. The vanilla modern item keeps
  its own behaviour, logged as a loss.
- A registration under a `minecraft:` name now loads the vanilla constants first (`Blocks`, `Items`, `MobEffects`). Before, a mod that
  registered before anything read them took a name nothing ran: a potion under `minecraft:saturation` had no effect at all.
- The 1.7.10 `BlockBridge.adoptVanilla` is legacy-side only: it repoints lookups and does not run the mod's code in the modern vanilla block.
  1.12.2 now goes further.

Tests: `VanillaSwap1122Test`, 5 tests:
- a slime block under `minecraft:slime` (name, id, delegate, constant, state reads, forwarded hooks);
- a `super` call runs the vanilla call once, and an override without one leaves it out;
- a tile-entity block is not swapped into a vanilla block without one;
- a potion under `minecraft:saturation` (constant, tick schedule);
- an item under `minecraft:stick`.

The ten override tests still pass. Mixins do not run in unit tests, so the swap falls back to a map there; in game every block and effect
has the mixin field.

Server check (Quark + AutoRegLib, PotionCore, RandomPortals; flat world, block self test):
- `Registry override: minecraft:slime (minecraft:slime_block) now runs vazkii.quark.tweaks.block.BlockSpringySlime`. Quark had set
  `Blocks.SLIME_BLOCK` to its block itself.
- `Registry override: minecraft:saturation now runs com.tmtravlr.potioncore.PotionCoreEffects$1`, with `MobEffects.SATURATION` repointed.
- Quark's flower pot has tile entities, so it falls back to `autoreglib:flower_pot` and is logged as a loss.
- RandomPortals fails in preInit: it needs RandomPatches, which is on the engine-mods skip list. Its portal and end portal could not be
  tested.
- Content: 350 blocks, 382 items, 722 recipes. BLOCK SELF TEST: 888 placed, 886 still there, 0 with problems. No mixin errors.

**Not tested in a game client:** bouncing on Quark's slime, Quark's collision code, particles, and PotionCore's saturation ticking on a
player. The server check proves the swap is installed and the mixins apply, not the in-game behaviour.
## Seventeenth round: GameData.getWrapper and the registry views

`GameData.getWrapper(Class)` was missing from the shim, so a synthesized stub answered null. Just Enough Resources reads the villager
professions through it (`VillagersHelper.initRegistry`), threw a NullPointerException, and added no JEI categories.
- **`getWrapper` / `getWrapperDefaulted`** (`Registries1122.wrapper`): the registry of the type as a legacy numbered registry, Forge's
  NamespacedWrapper.
  - Vanilla registries answer the view their class already holds: `Block.REGISTRY`, `Item.REGISTRY`, `Potion.REGISTRY`,
    `Enchantment.REGISTRY`, `SoundEvent.REGISTRY`, `Biome.REGISTRY`, `CraftingManager.REGISTRY` and `PotionType.REGISTRY`.
  - Every other registry gets one live view: professions, entities, data serializers, mods' own registries.
  - The profession wrapper registers the vanilla professions first, so a walk sees them.
- **Defaults.** Every view used to fall back to a default entry for an unknown name. That is right for Forge's defaulted registries only:
  blocks and items (`air`) and potion types (`empty`). Potions, enchantments, sounds, biomes and recipes now answer null, as Forge's
  wrapper did. The layer's own callers already expected null: an unknown sound used to come back as the item pickup sound, and an unknown
  enchantment in an advancement predicate as Protection.
- **Also missing from `GameData`, now there:**
  - `getEntityClassMap` and `getSerializerMap`, built from the entity and data serializer registries;
  - Forge's lifecycle calls (`init`, `vanillaSnapshot`, `freezeData`, `revertToFrozen`, `fire*RegistryEvents`), as no-ops: the platform
    runs that lifecycle itself.
- **Still stubbed:** `revert`, `injectSnapshot` and `registerEntity` (Forge's internal save and network sync, which mods do not call).

Tests: `GameDataWrapper1122Test`, 4 tests:
- the vanilla views are the ones their classes hold;
- only blocks, items and potion types have a default;
- the profession wrapper walks vanilla and mod professions, with names and ids;
- the serializer map follows its registry.

All 268 1.12.2 unit tests pass.

Client check (`tools/dev/verify-client.sh jer1122`, new scenario; JER 0.9.2.60 and JEI 1.12.2 4.16.1.301 through the bridge, with
JEI 19.76.1.484 and MezzConfig 0.7.5 for NeoForge 1.21.1; no performance mods): PASS.
- The bridge logs `1.12.2 JEI categories: [jeresources.plant (5), jeresources.worldgen (9), jeresources.mob (61), jeresources.enchantment
  (71), jeresources.dungeon (12), jeresources.villager (13)]`.
- The world generation tab draws its height graphs (emerald, coal; 5 pages).
- The villager tab shows the Farmer with an empty trade list. The shim's vanilla careers carry no 1.12 trades, because vanilla villagers
  trade natively, so JER finds nothing to list. Follow-up: give the vanilla careers 1.12's trade lists as `ITradeList`s.
- Not checked: the world generation graph under shaders, which the shaders lane is to look at.

## Template and PlacementSettings

Compared line by line with vanilla 1.12.2 (`Template`, `PlacementSettings` decompiled from the client jar). Position maths matches vanilla
exactly: `transformedBlockPos`, `getZeroPositionWithTransform`, `transformedSize`, `calculateConnectedPos`, `transformedVec3d`, the
integrity random seed, `getBoundingBox`, `getDataBlocks`. So a structure whose spawn points come from data blocks (`getDataBlocks`) gets
the same positions as in 1.12.2: **Template's coordinates do not put mobs outside a tower.**

Differences from vanilla in `addBlocksToWorld` and its helpers, all fixed on this branch (1-3 first, 4-5 in the second round):

1. **Fixed.** `ignoreStructureBlock` tested only the block's modern state. A template processor that returns a new `BlockInfo` has none,
   so a structure block coming out of a processor was placed. Now the legacy block decides too.
2. **Fixed.** Vanilla's second pass was missing. Now, after placing, every template block inside the box notifies its neighbours and its
   tile entity is marked changed. This runs only on a live level on its own thread: in a generation region (or from a generator thread)
   it is skipped, as modern structure placement does no neighbour updates there either. A block whose neighbours are in unloaded chunks
   is skipped, so no chunk is loaded for an update.
3. **Fixed.** Vanilla empties an existing inventory tile entity and writes a barrier (flag 4) before a block with tile data replaces it.
   The shim did not, so an old inventory could drop and the old tile entity could survive. Now it does both, and the barrier goes through
   the same `mcc$setModernState` path as the template's own blocks (generation region included). Game block entities seen through a
   view are emptied through their modern container.
4. **Fixed (second round).** `takeBlocksFromWorld` now keeps vanilla's order (full blocks, then blocks with tile entities, then the rest:
   torches and plants are placed after what holds them). The painting anchor (`getHangingPosition`) is as before.
5. **Fixed (second round).** `setBoundingBoxFromChunk` without a chunk clears the box, as vanilla does (the whole template is placed).

Unit test: `TemplateSecondPass1122Test` (the second pass never touches an accessor that is not a live level). The placement paths
themselves need a world and were not exercised by a test or a game client.

**Cause of the wizards outside the tower** (found by the main session, not Template): the 1.12.2 world's shifted deep passes re-run
legacy generators and keep only ore writes, but `World.spawnEntity` did not check for them, so each tower got its wizard plus copies 32
and 64 blocks higher. That is fixed on `integration/all-lanes`, not here. Other possible contributors noted while reading (unverified): the mob has no home restriction and wanders through doors it can
open; doors pass through a block processor that returns new `BlockInfo`s, so their legacy state (half, hinge, open) is rebuilt from meta
and a wrong rebuild leaves doorways open or broken; and flag 16 means "don't update shape" in the modern game, which is not what 1.12
mods mean by it.

## Remaining gaps, ranked
- Client checks, afterwards: a 1.12 damage source that overrides `getDeathMessage` (a grave mod's) killed the player, and the death screen
  showed the mod's own message; a metal chest opened through `displayGUIChest` showed its `getDisplayName` ("Iron Chest") as the title.
- `IRenderBauble.onPlayerBaubleRender` (3 jars): such items get a Curios renderer (`compat/curios/BaubleRender1122`) that runs the
  1.12 bauble layer's body and head passes; checked in a client with Curios 9.5.1 (a worn pendant shows on the chest).

### High (many mods, wrong answer in play)

- None left from the audit's override rows: `createRenderFor`, `getArmorTexture`, `getBiome` were the audit's liveness model;
  `getSelectedBoundingBox`, `canPlaceBlockOnSide` and `isUsernameIndex` are wired (twelfth round).

### Medium

- Reflection that still lands on the dummy field: `BufferBuilder.quadSprites` (OptiFine's), `EntityItem.skipPhysicRenderer`
  (ItemPhysic's), `BlockStateBase.getBlockId` and `GuiButton.selected` (not 1.12.2 vanilla members); one mod each.
  `RenderGlobal.pre/postRenderDamagedBlocks` (vanilla), `flyToggleTimer` and the seed list are done (twelfth round).
- `IBauble.willAutoSync`: unverified whether in-place NBT edits reach the modern stack before Curios compares.

### Low

- 318 synthesized stubs referenced by the corpus (list below); 308 of them by one mod each (render-chunk internals, advancement
  predicates, Realms, FML config GUI factory, network handler internals). Of the ten used by 2+ mods, `RealmsBridge`,
  `MovementInputFromOptions` and `GameSettings.chatLinks` are hand-written now (twelfth round).
- Notch-named references in one coremod-style client mod are not shim gaps.

## Audit tables (corpus run, before this branch)

#### Calls into empty shim bodies (`call-to-stub`, 50 symbols)

| Member | Jars | Sites | Example mods |
|---|---:|---:|---|
| **fixed here:** `client/renderer/EntityRenderer.setupFogColor(Z)V` | 13 | 71 | Bookshelf, NaturalPledge-r, TConstruct, WailaHarvestability-mc (+9) |
| `world/World.updateEntityWithOptionalForce(Lentity/Entity;Z)V` | 11 | 22 | BiomeTweaker, BloodMagic, CustomMainMenu-MC, FTBBackups (+7) |
| **fixed here:** `block/Block.onPlantGrow(...)V` | 9 | 12 | AkashicTome, BetterBuildersWands, CreativeCore, LunatriusCore (+5) |
| `util/math/BlockPos$PooledMutableBlockPos.release()V` | 8 | 65 | MetalChests, QualityTools, ThaumicJEI, architecturecraft (+4) |
| `world/World.setSkylightSubtracted(I)V` | 7 | 22 | Earthworks, ElectroblobsWizardry, QualityTools, TamModized (+3) |
| **fixed here:** `entity/Entity.setDropItemsWhenDead(Z)V` | 6 | 17 | JustEnoughResources, ThaumicJEI, mysticallib, platforms (+2) |
| `mezz/jei/api/recipe/transfer/IRecipeTransferRegistry.addRecipeTransferHandler(...)V` | 6 | 6 | ElectroblobsWizardry, ResourceReloader, TBone, aether (+2) |
| `world/WorldServer.resetUpdateEntityTick()V` | 5 | 12 | BiomeTweaker, CustomMainMenu-MC, PortalGun, magicalsculpture (+1) |
| `mezz/jei/api/recipe/transfer/IRecipeTransferRegistry.addRecipeTransferHandler(...)V` | 4 | 15 | EnchantmentDescriptions, QualityTools, architecturecraft, twilightforest |
| `server/management/PlayerList.preparePlayer(...)V` | 4 | 4 | BloodMagic, PortalGun, TFSpellPack, itemzoom |
| `entity/EntityLiving.registerFixesMob(...)V` | 3 | 22 | JustEnoughResources, blockcraftery, platforms |
| `entity/EntityLivingBase.updateArmSwingProgress()V` | 2 | 9 | MetalChests, TamModized |
| `client/renderer/vertex/VertexFormatElement$EnumUsage.postDraw(...)V` | 2 | 4 | Botania r, diethopper |
| `client/renderer/vertex/VertexFormatElement$EnumUsage.preDraw(...)V` | 2 | 4 | Botania r, diethopper |
| `client/renderer/EntityRenderer.setupOverlayRendering()V` | 2 | 2 | Animus, KleeSlabs |
| `block/Block.onNeighborChange(...)V` | 2 | 2 | BiomeTweaker, LunatriusCore |
| `world/chunk/Chunk.populate(...)V` | 2 | 2 | CraftingTweaks, Inspirations |
| `entity/projectile/EntityThrowable.registerFixesThrowable(...)V` | 2 | 2 | CreativeCore, JustEnoughResources |
| `entity/EntityLiving.updateEntityActionState()V` | 2 | 2 | Earthworks, ElectroblobsWizardry |
| `entity/EntityLivingBase.collideWithNearbyEntities()V` | 2 | 2 | Earthworks, Thaumcraft |

#### Calls into shim methods that return a constant (`call-to-constant-stub`, 46 symbols)

| Member | Jars | Sites | Example mods |
|---|---:|---:|---|
| `item/Item.getFontRenderer(Litem/ItemStack;)Lclient/gui/FontRenderer;  [const null]` | 13 | 25 | EquipmentTooltips, FTBBackups, Kathairis, MTLib (+9) |
| `world/World.checkLight(Lutil/math/BlockPos;)Z  [const 1]` | 9 | 23 | BiomeTweaker, Bookshelf, ElectroblobsWizardry, KleeSlabs (+5) |
| `net/minecraftforge/fml/client/FMLClientHandler.hasOptifine()Z  [const 0]` | 7 | 30 | BuildingGadgets, CraftingTweaks, Earthworks, KleeSlabs (+3) |
| `client/renderer/OpenGlHelper.useVbo()Z  [const 1]` | 6 | 17 | Bookshelf, MetalChests, ThaumicJEI, architecturecraft (+2) |
| **fixed here:** `entity/Entity.getPortalCooldown()I  [const 300]` | 6 | 14 | JustEnoughResources, Thaumcraft, WailaHarvestability-mc, arcanearchives (+2) |
| `entity/player/EntityPlayer.getDefaultEyeHeight()F  [const 1.62]` | 6 | 8 | Animus, Arcane Essentials, Bookshelf, Earthworks (+2) |
| `entity/EntityLivingBase.canBeHitWithPotion()Z  [const 1]` | 6 | 7 | BiomeTweaker, CreativeCore, SimilsaxTranstructors, TamModized (+2) |
| `entity/player/InventoryPlayer.getHotbarSize()I  [const 9]` | 5 | 10 | BNBGamingCore, EnchantmentDescriptions, QualityTools, TBone (+1) |
| **fixed here:** `item/ItemStack.areCapsCompatible(Litem/ItemStack;)Z  [const 1]` | 5 | 9 | CraftingTweaks, arcaneworld, architecturecraft, mystgears (+1) |
| `item/Item.getShareTag()Z  [const 1]` | 4 | 8 | FTBBackups, SoundFilters, Thaumcraft, aether |
| `entity/Entity.isImmuneToExplosions()Z  [const 0]` | 4 | 5 | BloodMagic, TBone, TFSpellPack, randomportals |
| **fixed here:** `net/minecraftforge/event/ForgeEventFactory.onHoeUse(...)I  [const 0]` | 4 | 4 | JustEnoughResources, blockcraftery, mystgears, mysticallib |
| **fixed here:** `entity/Entity.replaceItemInInventory(ILitem/ItemStack;)Z  [const 0]` | 3 | 9 | Earthworks, ElectroblobsWizardry, togetherforever |
| `world/World.checkLightFor(Lworld/EnumSkyBlock;Lutil/math/BlockPos;)Z  [const 1]` | 3 | 8 | EnchantmentDescriptions, TamModized, rusticwitcraft |
| `entity/Entity.canExplosionDestroyBlock(...)Z  [const 1]` | 3 | 5 | BloodMagic, TBone, randomportals |
| `entity/EntityLivingBase.isPlayer()Z  [const 0]` | 3 | 5 | TamModized, ThaumicJEI, tombstone |
| **fixed here:** `entity/Entity.getMaxInPortalTime()I  [const 1]` | 3 | 4 | arcanearchives, blockcraftery, randompatches |
| `entity/EntityLiving.getRenderSizeModifier()F  [const 1]` | 2 | 4 | Animus, CustomMainMenu-MC |
| `world/chunk/Chunk.isEmpty()Z  [const 0]` | 2 | 4 | MetalChests, NaturalPledge-r |
| `net/minecraftforge/common/ForgeVersion.getVersion()Ljava/lang/String;  [const 14.23.5.2860]` | 2 | 2 | Cuisine, itemzoom |

#### Overrides the shim never calls from the modern game (`override-shim-only`, 91 symbols)

| Member | Jars | Sites | Example mods |
|---|---:|---:|---|
| `item/crafting/IRecipe.canFit(II)Z` | 25 | 111 | AuraControl, Bookshelf, CraftingTweaks, CreativeCore (+21) |
| `net/minecraftforge/fml/client/registry/IRenderFactory.createRenderFor(Lclient/renderer/entity/RenderManager;)Lclient/renderer/entity/Render;` | 18 | 83 | ArtemisLib, BiomeTweaker, Botania r, EnchantmentDescriptions (+14) |
| `item/Item.getArmorTexture(...)Ljava/lang/String;` | 14 | 38 | BiomeTweaker, Earthworks, ElectroblobsWizardry, EquipmentTooltips (+8) |
| `item/ItemBlock.canPlaceBlockOnSide(...)Z` | 13 | 16 | CTM-MC, DynamicTreesTC, LunatriusCore, MTLib (+9) |
| `block/Block.getSelectedBoundingBox(...)Lutil/math/AxisAlignedBB;` | 11 | 22 | Botania r, ElectroblobsWizardry, Neat, OpenComputers-MC (+7) |
| `world/IBlockAccess.getBiome(Lutil/math/BlockPos;)Lworld/biome/Biome;` | 9 | 16 | Bookshelf, Botania r, ChestTransporter, CraftingTweaks (+5) |
| `command/ICommand.isUsernameIndex([Ljava/lang/String;I)Z` | 8 | 20 | BNBGamingCore, BetterBuildersWands, LittleTiles, Thaumcraft (+4) |
| `command/CommandBase.isUsernameIndex([Ljava/lang/String;I)Z` | 8 | 18 | Animus, Controlling, FTBBackups, FTBLib (+4) |
| `client/particle/IParticleFactory.createParticle(ILworld/World;DDDDDD[I)Lclient/particle/Particle;` | 6 | 13 | EquipmentTooltips, JustEnoughResources, KleeSlabs, MetalChests (+2) |
| `util/datafix/IFixableData.fixTagCompound(Lnbt/NBTTagCompound;)Lnbt/NBTTagCompound;` | 5 | 7 | Mantle, arcaneworld, togetherforever, tombstone (+1) |
| `world/WorldProvider.getDimensionType()Lworld/DimensionType;` | 4 | 8 | BetterBuildersWands, CustomMainMenu-MC, Inspirations, wings |
| `block/Block.hasCustomBreakingProgress(Lblock/state/IBlockState;)Z` | 4 | 5 | LunatriusCore, Mantle, base, colytra |
| `world/Teleporter.placeInPortal(Lentity/Entity;F)V` | 4 | 5 | PortalGun, arcanearchives, dynamictreesTheAether, vaultopic |
| `client/renderer/entity/Render.doRenderShadowAndFire(Lentity/Entity;DDDFF)V` | 4 | 4 | ElectroblobsWizardry, QualityTools, mystgears, mysticallib |
| `command/ICommandSender.getName()Ljava/lang/String;` | 4 | 4 | QualityTools, Rustic Thaumaturgy, autonetworklib, iChunUtil |
| `net/minecraftforge/fml/common/eventhandler/Event.isCancelable()Z` | 3 | 9 | AutoRegLib, ResourceReloader, aether |
| `world/IWorldEventListener.broadcastSound(ILutil/math/BlockPos;I)V` | 3 | 4 | ChestTransporter, DimensionalDoors, Guidebook |
| `world/IWorldEventListener.notifyBlockUpdate(...)V` | 3 | 4 | ChestTransporter, DimensionalDoors, Guidebook |
| `inventory/Slot.isHere(Linventory/IInventory;I)Z` | 3 | 3 | MTLib, aether, arcaneworld |
| `net/minecraftforge/common/capabilities/Capability$IStorage.readNBT(...)V` | 3 | 3 | NaturalPledge-r, incontrol, voidislandcontrol |
| `command/ICommandSender.getDisplayName()Lutil/text/ITextComponent;` | 3 | 3 | Rustic Thaumaturgy, arcanearchives, iChunUtil |
| `command/ICommandSender.getServer()Lserver/MinecraftServer;` | 3 | 3 | Rustic Thaumaturgy, autonetworklib, iChunUtil |
| `entity/Entity.getRenderBoundingBox()Lutil/math/AxisAlignedBB;` | 2 | 13 | ThaumicJEI, moreoverlays |
| `net/minecraftforge/fml/client/GuiScrollingList.drawBackground()V` | 2 | 4 | librikka, spawntabletweaker |
| `net/minecraftforge/fml/client/GuiScrollingList.drawSlot(IIIILclient/renderer/Tessellator;)V` | 2 | 4 | librikka, spawntabletweaker |

#### Reflection on members the layer does not have (`reflection-unresolved`, 28 symbols)

| Member | Jars | Sites | Example mods |
|---|---:|---:|---|
| `client/settings/GameSettings.soundLevels [field]` | 2 | 2 | Earthworks, ElectroblobsWizardry |
| `entity/EntityLivingBase.prevBlockpos [field]` | 2 | 2 | Earthworks, ElectroblobsWizardry |
| `client/gui/GuiScreen.clickedLinkURI [field]` | 2 | 2 | Guide-API, aether |
| `client/resources/LanguageManager.currentLanguage [field]` | 2 | 2 | Guide-API, aether |
| `client/multiplayer/PlayerControllerMP.currentPlayerItem|currentPlayerItem [field]` | 1 | 2 | PortalGun |
| `network/NetHandlerPlayServer.chatSpamThresholdCount [field]` | 1 | 2 | QualityTools |
| `client/renderer/BlockModelRenderer.vertexColorMultiplier|vertexColorMultiplier [field]` | 1 | 1 | CraftingTweaks |
| `client/renderer/BufferBuilder.quadSpritesPrev|quadSpritesPrev [field]` | 1 | 1 | CraftingTweaks |
| `client/renderer/BufferBuilder.quadSprites|quadSprites [field]` | 1 | 1 | CraftingTweaks |
| `client/renderer/RenderGlobal.postRenderDamagedBlocks|postRenderDamagedBlocks [method]` | 1 | 1 | DimensionalDoors |
| `client/renderer/RenderGlobal.preRenderDamagedBlocks|preRenderDamagedBlocks [method]` | 1 | 1 | DimensionalDoors |
| `entity/monster/EntityZombie.getSkullDrop|getSkullDrop [method]` | 1 | 1 | EnchantmentDescriptions |
| `entity/player/EntityPlayer.flyToggleTimer|flyToggleTimer [field]` | 1 | 1 | EnchantmentDescriptions |
| `net/minecraftforge/common/ForgeHooks.seed [field]` | 1 | 1 | Inspirations |
| `block/state/BlockStateBase.getBlockId|getBlockId [method]` | 1 | 1 | KleeSlabs |
| `client/multiplayer/PlayerControllerMP.syncCurrentPlayItem|syncCurrentPlayItem [method]` | 1 | 1 | KleeSlabs |
| `client/renderer/BufferBuilder.blockLayerManager [field]` | 1 | 1 | KleeSlabs |
| `entity/EntityAreaEffectCloud.potion|potion [field]` | 1 | 1 | NaturalPledge-r |
| `client/multiplayer/WorldClient.entityList|entityList|J [field]` | 1 | 1 | NaturesAura |
| `client/gui/GuiButton.selected [field]` | 1 | 1 | QualityTools |
| `network/NetHandlerPlayServer.floating|floating|B [field]` | 1 | 1 | ThaumicJEI |
| `network/NetHandlerPlayServer.vehicleFloatingTickCount|vehicleFloatingTickCount|E [field]` | 1 | 1 | ThaumicJEI |
| `network/NetHandlerPlayServer.vehicleFloating|vehicleFloating|D [field]` | 1 | 1 | ThaumicJEI |
| `client/Minecraft.toastGui|toastGui [field]` | 1 | 1 | WailaHarvestability-mc |
| `entity/item/EntityItem.skipPhysicRenderer [field]` | 1 | 1 | architecturecraft |
| `client/settings/KeyBinding.unpressKey|unpressKey [method]` | 1 | 1 | botaniatweaks |
| `world/end/DragonFightManager.bossInfo|bossInfo [field]` | 1 | 1 | dynamictreesTheAether |
| `potion/PotionEffect.isSplashPotion [field]` | 1 | 1 | taiga |

#### Reflection on virtual fields (`reflection-phantom-field`, 30 symbols)

| Member | Jars | Sites | Example mods |
|---|---:|---:|---|
| `entity/item/EntityFallingBlock.fallTile [field]` | 2 | 2 | Earthworks, ElectroblobsWizardry |
| `util/FoodStats.foodTimer [field]` | 2 | 2 | Earthworks, ElectroblobsWizardry |
| `client/multiplayer/ClientAdvancementManager.advancementToProgress [field]` | 2 | 2 | Guide-API, aether |
| `entity/EntityLivingBase.isJumping|isJumping [field]` | 2 | 2 | base, blockcraftery |
| `entity/player/EntityPlayerMP.invulnerableDimensionChange|invulnerableDimensionChange [field]` | 1 | 3 | JustEnoughResources |
| `entity/EntityLivingBase.ticksSinceLastSwing [field]` | 1 | 3 | QualityTools |
| `entity/Entity.lastPortalPos|lastPortalPos [field]` | 1 | 2 | PortalGun |
| `entity/Entity.isImmuneToFire [field]` | 1 | 1 | Animus |
| `util/FoodStats.foodExhaustionLevel|foodExhaustionLevel|c [field]` | 1 | 1 | AoV |
| `client/Minecraft.modelManager|modelManager [field]` | 1 | 1 | CraftingTweaks |
| `entity/item/EntityFireworkRocket.lifetime|lifetime [field]` | 1 | 1 | EnchantmentDescriptions |
| `client/Minecraft.leftClickCounter|leftClickCounter [field]` | 1 | 1 | KleeSlabs |
| `client/multiplayer/PlayerControllerMP.blockHitDelay|blockHitDelay [field]` | 1 | 1 | KleeSlabs |
| `entity/player/EntityPlayer.sleepTimer|sleepTimer [field]` | 1 | 1 | KleeSlabs |
| `entity/item/EntityItem.age|age [field]` | 1 | 1 | NaturalPledge-r |

### Synthesized stubs (link, do nothing), referenced by 2+ mods

| Symbol | Mods | Example mods |
|---|---:|---|
| `realms.RealmsBridge.<init>()V` | 3 | Custom Main Menu, The Aether, The Betweenlands |
| `realms.RealmsBridge.switchToRealms(Lclient.gui.GuiScreen;)V` | 3 | Custom Main Menu, The Aether, The Betweenlands |
| `client.renderer.RenderGlobal.lastViewEntityYaw:D` | 2 | PortalGun, iChunUtil |
| `client.renderer.RenderGlobal.viewFrustum:Lclient.renderer.ViewFrustum;` | 2 | Inspirations, iChunUtil |
| `client.settings.GameSettings.chatLinks:Z` | 2 | Arcane Archives, Guidebook |
| `baubles.common.network.PacketHandler.INSTANCE:Lnet.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;` | 2 | Arcane Archives, Botania |
| `baubles.common.network.PacketSync.<init>(...)V` | 2 | Arcane Archives, Botania |
| `realms.RealmsBridge.getNotificationScreen(Lclient.gui.GuiScreen;)Lclient.gui.GuiScreenRealmsProxy;` | 2 | The Aether, The Betweenlands |
| `util.MovementInputFromOptions.<init>(Lclient.settings.GameSettings;)V` | 2 | Chisel, Wizardry |
| `net.minecraftforge.fml.client.FMLConfigGuiFactory.<init>()V` | 2 | Chisels & Bits, Login Shield |

308 more symbols are used by one mod each.
