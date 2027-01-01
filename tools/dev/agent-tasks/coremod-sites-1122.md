# 1.12.2 coremod hook places, rounds 4 and 5

Status (2026-11-15, round 5 final): gated, run on a server (`run-cm5`: AppleCore, AutoRegLib, Charm, Quark, RandomThings) and in a client (`runClientTest`, same mods in `run-clienttest/mods/1.12.2`): 103 hooks, 53 hook methods at 63 places, 32 places without equivalent, no hook failure, self tests unchanged (item placement 754 of 754, block self test 12 with problems, 16 ERROR lines as on master). `tools/dev/coremod-sites-1122-probe.js` (`-PserverTickScript=`) loads every mixin target and drives the places a server reaches without a player (fake player via FakePlayerFactory for collision/inventory). "applies" = the mixin applies and the game path ran without a hook failure; "works" = the mod's effect was asserted in the probe.
Run with `-PcoremodReport` to list every unmapped place in the log.

| Site (legacy method) | Hook | Place on 1.21.1 | State |
|---|---|---|---|
| EntityPlayer.addMovementStat, 5 x fmul | AppleCore fireExhaustingActionEvent | ServerPlayer.checkMovementStatistics causeFoodExhaustion (PlayerMovementExhaustionHookMixin) | applies; needs a moving player |
| EntityLivingBase.getItemInUseMaxCount | AppleCore getItemInUseMaxCount | LivingEntity.getTicksUsingItem, getUseDuration (LivingEntityUseDurationHookMixin) | applies; needs a player using an item |
| BlockCake.eatCake | AppleCore onBlockFoodEaten | CakeBlock.eat, FoodData.eat wrap (CakeEatHookMixin; needs the cake view to be IEdible, unverified) | applies; needs a player eating cake |
| EntityWither.canDestroyBlock | Charm canWitherDestroyBlock | WitherBoss.canDestroy (WitherBlockHookMixin) | applies, canDestroy ran |
| EntityBoat.attackEntityFrom / EntityMinecart.killMinecart | Quark boatDrops / minecartDrops | VehicleEntity.destroy(Item) tail | applies, boat and minecart destroyed |
| EntityAITarget.isSuitableTarget | Quark hasWitchHat | TargetingConditions.test head | applies, test ran |
| WorldServer.areAllPlayersAsleep | Quark isEveryoneAsleep (0 default, 1 no, 2 yes) | ServerLevel.tick SleepStatus wraps | applies; needs sleeping players |
| BlockDynamicLiquid.isBlocked x3 | Quark isBlockNotBrokenByWater | FlowingFluid.canHoldFluid return | applies; water did not flow in the probe (also on master), not exercised |
| TileEntityFurnace.smeltItem | Charm changeSmeltingResult | AbstractFurnaceBlockEntity.burn assemble wrap | applies, furnace smelted iron |
| RecipeAddPattern.matches | Quark shiftLayerCountDown | LoomMenu.slotsChanged List.size ordinal 1 (ordinal unverified) | applies; ordinal not checked in play |
| FoodStats.addStats(ItemFood,ItemStack) x2, addStats(int,float) | AppleCore onFoodStatsAdded, onPostFoodStatsAdded, fireFoodStatsAdditionEvent | none: the legacy FoodStats of the shim is hand written (`addStats` calls `modern.eat`), so the place exists, but the transformer replaces the value of `getHealAmount`/`getSaturationModifier` by fields of AppleCore's own FoodValues/event objects the hook returns; the engine takes one answer per place and cannot know which field of a mod class the patched code reads next (it would need an AppleCore specific adapter in a `compat/` package) | no equivalent |
| EntityPlayer.onLivingUpdate peaceful regen x2 | AppleCore firePeacefulRegenEvent, firePeacefulHungerRegenEvent | none: the modern peaceful regeneration in Player.aiStep has the same constants (1.0F every 20 ticks, 1 food every 10), but the hooks return AppleCore event objects whose fields replace them, the same obstacle as the food hooks | no equivalent |
| BlockPistonBase x3, TileEntityPiston x3, piston renderer | Quark transformStructureHelper, postPistonPush, setPistonBlock x2, onPistonUpdate, renderPistonBlock | none: Quark hands back a subclass of the legacy BlockPistonStructureHelper whose overridden methods read the legacy world, and the moving block entity keeps legacy tile data; the shim has no legacy resolver bound to the modern PistonStructureResolver (whose lists the modern moveBlocks reads) and no legacy view of MovingPistonBlockEntity or its renderer | no equivalent |
| EnchantmentHelper.getEnchantments (list after getEnchantmentTagList) | Quark getEnchantmentsForStack (ancient tomes) | none: the hook rewrites the legacy "ench" NBT list; modern enchantments are data components (ENCHANTMENTS, STORED_ENCHANTMENTS) of registry holders, read by different consumers (anvil, tooltip, damage), so there is no single list to hand over and take back | no equivalent |
| DamageSource.causePlayerDamage | Quark createPlayerDamage | none: the answer is a legacy DamageSource subclass; the modern DamageSource is a final class built from a registry DamageType plus entities, with no subclass hook, and vanilla melee damage is made by `DamageSources.playerAttack`, which is not a legacy call | no equivalent |
| TileEntityBeacon.addEffectsToPlayers (hook told world, area, effects, duration, amplifier) | Charm addBeaconEffect | BeaconBlockEntity.applyEffects head (BeaconEffectsHookMixin; area/duration/amplifier recomputed as the game does; vanilla effects mapped by registry name) | works: tamed wolf in the area gets regeneration under a regeneration beacon |
| ItemStack.getTextComponent (last thing) | Quark createStackComponent | ItemStack.getDisplayName return (ItemStackComponentHookMixin; component goes through 1.12 JSON, the item's own component is put back so the hover survives) | applies: the component becomes the hook's "" wrapper with the name as sibling; the chat icon is client side, not checked |
| LayerArmorBase.renderArmorLayer (per slot, after the stack was read) | Charm isArmorInvisible | HumanoidArmorLayer.renderArmorPiece (12 argument overload) head cancel (ArmorLayerHiddenHookMixin, client) | applies (merged handler found in the client); the leather-armour effect was not looked at |
| Render.renderEntityOnFire head-cancel | Quark renderFire | EntityRenderDispatcher.renderFlame head cancel (EntityFlameHookMixin, client; EntityFireHook1122 sets up the legacy render context at the camera-relative position) | applies; drawing not looked at (needs a burning entity on screen) |
| LayerEntityOnShoulder.renderEntityOnShoulder (texture after aload 6) | Quark replaceParrotTexture | ParrotRenderer.getVariantTexture return, with the shoulder tag kept by ParrotOnShoulderLayer.render head/return (ShoulderParrotTextureHookMixin + ParrotTextureHookMixin, client) | applies; texture swap not looked at |
| Enchantment.canApply / EnchantmentDamage.canApply x2 (or-ed hook) | Quark canFortuneApply, canSharpnessApply | IItemExtension.supportsEnchantment return (NeoForge: the anvil asks it, the table through isPrimaryItemFor); the holder gives the registry name for the legacy enchantment (ItemSupportsEnchantmentHookMixin) | works: Quark pickarang now supports sharpness, other items unchanged |
| ItemBanner.addInformation const 6 | Quark shiftLayerCountUp | BannerItem.appendHoverTextFromBannerBlockEntityTag constant 6 (BannerTooltipLayersHookMixin) | applies (merged handler found); the modern tooltip does cap at 6 layers |
| Church.addComponentParts x2 | RT WorldGenPeaceCandle | none: the hook edits the legacy Church piece object (its coordinate base, bounding box, `setBlockState` by reflection); modern villages have no church piece, their houses are jigsaw template pieces of the village pools, and the hook is a fill into a vanilla structure after the fact | no equivalent |
| MonumentCoreRoom.addComponentParts | RT WorldGenOceanChest | none: the hook needs the legacy MonumentCoreRoom (the shim has no such class) and places a chest into the vanilla monument after it was built, which is a post-generation fill of a base game structure, not a native extension point | no equivalent |
| StructureStart.generateStructure, replaced call of StructureComponent.addComponentParts | Charm addComponentParts (Pre/Post events) | none: the events carry legacy piece objects and the handlers test legacy piece classes (StructureVillagePieces.Village/Church, SwampHut); modern pieces are jigsaw/template/structure pieces without those classes, and the handlers decorate the finished piece | no equivalent |
| World.getStrongPower / getRedstonePower (first thing; nonzero answer returned) | RT getStrongPower / getRedstonePower | SignalGetter.getDirectSignal / getSignal head (SignalGetterHookMixin) | applies; no exception; RT interface block effect not driven |
| EntitySlime.getCanSpawnHere (slime chunk, 0/1/-1) | RT overrideSlimeChunk | Slime.checkSlimeSpawnRules head (SlimeChunkHookMixin) | works: with a slime cube in the chunk the rule is true 60 of 60, without 0 of 60 |
| EntityLivingBase.travel ground slipperiness (after fmul) | RT slipFix | LivingEntity.travel, wrap of BlockState.getFriction (LivingEntitySlipperinessHookMixin; value passed as friction*0.91, result divided again) | works: zombie on stone keeps 0.273 of 0.5, on super lubricent stone 0.5 |
| InventoryPlayer.dropAllItems (per stack) | RT shouldPlayerDrop | Inventory.dropAll, wrap of ItemStack.isEmpty (InventoryDropAllHookMixin) | works: a stack with spectreAnchor stays, a plain one drops |
| Container.detectAndSendChanges (after a changed slot was remembered) | NTM CE onContainerChange | the shim's own Container.detectAndSendChanges; a server player listens to the view of each modern menu while a hook is listed (ModernContainer1122.mcc$tickListeners) | unit test; not yet seen in a game |
| InventoryPlayer.setInventorySlotContents (first thing) | NTM CE onClientSlotChange | Inventory.setItem head (InventorySetItemHookMixin) | unit test of the binding; not yet seen in a game |
| WorldGenAbstractTree.setDirtAt | RT protectGround | TrunkPlacer.setDirtAt head (TrunkPlacerGroundHookMixin) | works: oak on fertilized dirt keeps it, on grass makes dirt |
| Block.addCollisionBoxToList (first thing, true = handled) | RT addCollisionBoxesToList | BlockStateBase.getCollisionShape(BlockGetter,BlockPos,CollisionContext) head (BlockStateCollisionHookMixin): hook fills a box list (asked box = the block's cell), boxes become the shape, entity from the context | works: water shape empty bare, solid with water walking boots (fake player) |
| RenderItem.renderItem, RenderItem.renderEffect (const -8372020), LayerArmorBase.renderArmorLayer (colour rune target), renderEnchantedGlint (colour, pre/post), armorColorHook: 6 places | Quark setColorRuneTargetStack x2, getRuneColor; RT armorColorHook, preEnchantment, postEnchantment | none: the hooks make the enchantment glint a colour per stack; the modern glint is a scrolled texture render type (RenderType.glint*) whose tint the shaders fix, with no colour input per item or armour piece | no equivalent |
| GuiContainer.drawScreen | Quark drawInvalidSlotOverlays | none: the hook gets a legacy GuiContainer and reads its slots; the screens of vanilla containers are modern AbstractContainerScreen without a legacy GuiContainer counterpart (the shim has views only for legacy mods' own GUIs) | no equivalent |
| ModelBiped.setRotationAngles tail | Quark updateEmotes | none: the hook poses the legacy ModelPlayer of the shim's RenderPlayer, which the modern player renderer does not draw | no equivalent |
| BlockModelRenderer.renderModelFlat (putColorsFlat) | Quark ColoredLights (experimental) | none: it writes vertex colours into the legacy BufferBuilder of the chunk mesher; chunk meshing is Sodium's in the standard pack (and vanilla's ModelBlockRenderer works on other vertex formats) | no equivalent |
| BlockRendererDispatcher.renderBlock | RT renderBlock (light redirector) | none: the hook draws another position's block model into the chunk BufferBuilder; the modern chunk mesher has no per-position model redirect | no equivalent |
| EntityRenderer.renderWorldPass (head) | Quark renderNausea | none: the hook rotates the GL modelview at the start of the world pass; the modern camera rotation is a PoseStack/Matrix built in GameRenderer.renderLevel, not GL state | no equivalent |
| RenderBoat.doRender, RenderManager.renderEntity (after Render.doRender) | Quark renderBannerOnBoat, renderChain | none: both draw with legacy GL at the matrix of a vanilla renderer and receive the legacy Render/RenderManager; vanilla boats and entities are drawn by modern renderers whose matrix is not exposed as a legacy GL state at those points | no equivalent |

## Round 10: Forge-patched keys and the hooks of newer sets (2026-12-12)

Rechecked against the union of every recorded `coremod-hooks-1.12.2.txt` of the local run folders (289 hooks; 42 lists) with the offline coverage tool
(initialises every `CoremodSites*` class and binds each listed hook). Before this round: 224 bound, 11 native, 4 listed but unbound (tool artifacts,
see round 9), 50 without a place. After: 234 bound, 11 native, 4 artifacts, 40 without a place. New rows are at the end of
`coremod-hooks-1122-triage.tsv` (state `OPEN` = no place, with the reason).

Root cause of most new gaps: since b5d5ef45a the game scans Forge-patched classes, while the round 6 and 7 tables were made by `HookList1122` on vanilla
classes. Forge adds locals (the stored chest stack of `EntityPlayerSP.onLivingUpdate` is local 9, not 8; the held stack of `attackTargetEntityWithCurrentItem`
is loaded from 13), compiles the canPlayerEdit test of `ItemSlab.onItemUse` as `ifeq` (vanilla: `ifne`), and coremods hook Forge's own methods
(`Block.getFlammability`, `getFireSpreadSpeed`, the four-argument `getSlipperiness`, `Enchantment.canApplyAtEnchantingTable`). Each new key was compared
with the vanilla key in the Forge-patched bytecode. `HookList1122`/`HookList1710` now take the Forge universal jar (and the patch cache of a game run).

| Site | Hook | Place on 1.21.1 | State |
|---|---|---|---|
| Enchantment.canApply after Forge's canApplyAtEnchantingTable | Quark canFortuneApply (newer build) | `ENCHANT_FITS` (existing) | key added |
| EntityPlayerSP.onLivingUpdate `after:astore 9` | TA checkElytra | `ELYTRA_START_CLIENT` (existing) | key added |
| EntityPlayer.attackTargetEntityWithCurrentItem `after:aload 13` | TA checkSweepingEdge | `SWEEPS` (existing) | key added |
| ItemSlab.onItemUse `after:ifeq` | TA checkWardSlab | `SLAB_USE` (existing) | key added |
| Block.getFlammability tail | TA checkWardFlammability | `FIRE_BURN` (existing; Forge's isFlammable through canCatchFire is not re-asked) | key added |
| Block.getFireSpreadSpeed tail | TA checkWardFireEncouragement | new `FIRE_SPREAD_AT` in `FireCatchHook1122Mixin` (the neighbour's own position, before `FIRE_SPREAD`) | placed |
| EntityLivingBase.travel after Forge's getSlipperiness (x2) | Wizardry slipperyHook (raw value, not times 0.91) | new `SLIPPERINESS_RAW` in `LivingEntitySlipperinessHookMixin` (before `SLIPPERINESS`) | placed |
| World.getSunBrightnessBody `const:0.8`, `const:0.2` | HardcoreDarkness sky1, sky2 | new `SKY_BRIGHTNESS_SCALE`/`_FLOOR`, `ClientLevelSkyDarkenHookMixin` (0.8 and the second 0.2 of `getSkyDarken`, read from the transformer) | placed (client) |

Left, with the reason in the table: Wings (8 hooks: flight checks, camera, body rotation, item slot), BNB Gaming Core / Triumph advancements (8; the
advancement system is a 1.21 codec model, several need a place on `ServerAdvancementManager`/`PlayerAdvancements`), newer Quark/FutureMC hooks (boat update,
snowman shearing, rarity, game type, piston move, recorded motion, bee nests on tree generation), DynamicLights `getLightValue` (light engine), CTM
`canRenderInLayer`, misctweaks `isFireSource`, LibLib `Entity.onUpdate` start, RandomPatches dismount, window icon, language reload, eye height, and
OpenMods render hooks (client, need a client to judge).

Deliberately not placed:
- Quark `shouldPistonMoveTE`: allowing it without moving the block entity data would lose that data.
- NoNausea `const:1@3`/`@4`: `@n` counts hooked occurrences, not instruction occurrences. NoNausea patches 2 or 4 of the constants depending on its
  config, so the existing strafe places (`const:1`, `const:1@2`) bind forward/back in the 4-constant mode. All four hook bodies are the same (−1
  under nausea, else 1), so the strafe answer is still right; forward/back are not replayed.
- EnderCore `renderItemOverlayIntoGUI` after `GlStateManager.enableDepth`: the anchor matches several calls.

None of this was tested on a server or in a game client.

## Galacticraft 1.12.2 (probe 2026-12-12, #336)

Recorded after the scan fixes (structure compare, `unmap` giving obfuscated names): 36 transformed class versions, hooks below, 4 class swaps (see Coremods.md).

| Site | Hook | Place on 1.21.1 | State |
|---|---|---|---|
| EntityItem.onUpdate const 0.04, EntityArrow gravity, EntityLivingBase.travel const 0.08 (`func_191986_a(FFF)V#const:0.08`) | TransformerHooks.getItemGravity / getArrowGravity / getGravityForEntity | Entity.getGravity (EntityGravityMixin, sites `CoremodSites1122.GRAVITY_LIVING/ITEM/ARROW` with 1.12.2 views, scaled by the hook's answer over the constant; the 1.7.10 sites could not bind these hooks, their parameters are 1.7.10 types) | applies (gated; the 1.12.2 key of the living travel was missing before; not run on a server) |
| World.getRainStrength tail | getRainStrength | Level.getRainLevel return (LevelRainHookMixin, `CoremodSites1122.RAIN_STRENGTH`) | applies (gated; not run on a server) |
| EntityRenderer.updateFogColor after the fog colour vector (`func_78466_h#after:astore 9`) | getFogColorHook | NeoForge `ViewportEvent.ComputeFogColor` (`ClientEvents1122.onFogColor`, `CoremodSites1122.FOG_COLOR`) | applies (gated; not seen in a client) |
| EntityRenderer.updateFogColor after the sky colour vector (`#after:astore 5`) | getSkyColorHook | `ClientLevel.getSkyColor` return (`ClientLevelViewHookMixin`, `SKY_COLOR`) | applies (gated; not seen in a client) |
| EntityRenderer.updateLightmap `replace:getSunBrightness` | getWorldBrightness | `LightTexture.updateLightTexture` redirect of `ClientLevel.getSkyDarken` (`LightTextureBrightnessHookMixin`, `WORLD_BRIGHTNESS`) | applies (gated; not seen in a client) |
| EntityRenderer.orientCamera `#after:dstore 10` | getCameraZoom | `Camera.getMaxZoom` argument (`CameraZoomHookMixin`, `CAMERA_ZOOM`) | applies (gated; not seen in a client) |
| EntityRenderer orientCamera tail, updateLightmap colour (`fstore 16`, x3), addRainParticles | orientCamera, getColorRed/Green/Blue, addRainParticles | none | legacy GL matrix (orientCamera rotates the modelview), the modern lightmap shader computes the colour per texel in different variables, rain particles are `LevelRenderer.tickRain`/`WeatherEffectRenderer`; open |
| ParticleManager.renderFootprints, RenderGlobal.getRenderPosY, RenderChunk.isGrating, RegionRenderCacheBuilder.setCurrentBuffer, ItemRenderer.renderLiquidOverlays, ModelBiped.setRotationAngles tail, GuiSleepMP.onSleepCancelled | various | none | legacy renderer state; open |
| EntityLivingBase.attackEntityFrom helmet damage x2 (`#after:aload 0`, `#after:fmul`) | armorDamageHookF (factor from the shield controller, 0 or 1) | Player.hurtHelmet argument (PlayerHelmetDamageHookMixin, `CoremodSites1122.HELMET_DAMAGE`; one call of the hook, a mob has no helmet damage in 1.21.1) | applies (gated; not run on a server) |
| PlayerList / PlayerControllerMP / NetHandlerPlayClient `new` | class swap | handled by the class swap replay | applies |

## Round 9: the last 7 (2026-12-10)

The 7 rows round 8 left documented. Triage now: 452 replayed, 25 native, 103 bridged,
0 not replayable. Compiled separately; the offline checks pass (`check_mod_specific`, `check_mixin_wrap_types`,
`check_mixin_targets`, `gen_block_hosts --check`). The Coverage2 scan reads compiled classes, so it was not rerun for this round.

- Doors (`bridge/CoremodSitesR9D1122`, `DoorBlockHook1122r9DMixin`; 5 SITE, 1 NATIVE): `notifyDoorFluids` after the `setBlock` of
  `DoorBlock.useWithoutItem`/`setOpen`/`neighborChanged`; the two `setBlockToAirNoUpdate` keys at `playerWillDestroy` (head, and the wrapped
  `DoublePlantBlock.preventDropFromBottomPart`); the third (`@2`) is dead code in patched 1.12 too (the transformer replaced its creative check with
  `iconst_0`) and native. These fire when the Fluidlogged jar is loaded (bridge off). With the bridge on, `HeldFluids1122` keeps a fluid beside
  blocks without a waterlogged state (one copy-on-write map per chunk behind a global "anything held" flag; read through
  `LevelChunk.getFluidState`, `RenderChunkRegion`/`SectionCompiler` and Sodium's `ChunkBuilderMeshingTask`/`LevelSlice`; saved with the chunk,
  synced by a payload), and the bridge runs the hook bodies itself. Not covered: buckets filling/draining a door, light through held water, held
  lava (refused).
- Workbench (`bridge/CoremodSitesR9E1122`, `CraftingMenuHook1122r9EMixin`; SITE): the hook runs in the shim `ContainerWorkbench` and at the end of
  1.21 `CraftingMenu`'s constructor (level and position from `ContainerLevelAccess`); its answer goes into the field its transformer adds to the
  container, now real storage (see the wiki Coremods page, "Structural additions": `CoremodAddedFields` + `CoremodFields`, direct and reflective
  access). The same transformer's other edits are not hooks and are not replayed: the crafting table becoming a tile entity provider (1.21's
  `CraftingTableBlock` is no `EntityBlock`, so on a vanilla table the hook answers null) and its body rewrites of the container.
- Coremod-added fields also unblock round 8's chunk-render hook classes that read fields their transformer added to `RenderChunk`/`BufferBuilder`.

## Round 8: the last documented rows (2026-12-10)

The 31 rows round 7 left documented were taken up again ("Fix."): 24 now replay, 7 stay documented. Triage: 446 replayed, 24 native,
103 bridged (Fluidlogged API), 7 not replayable. Offline scan (Coverage2): 443 bind; 3 bind at runtime only (two through older 1.7.10 sites,
one through a mod's own ResourceLocation subclass).

- Client rendering (`client/CoremodSitesR8A1122`, mixins `*Hook1122r8AMixin`): glint colour through our own tinted glint render types and
  shader (`TintedGlint1122`, `assets/legacyconnector/shaders/core/tinted_glint.*`, set up only when a glint colour hook is listed; off under an
  Iris pack), on the shim's `renderEffect` and 1.21's item foil buffers; the shim's `renderBlockDamage` made real and offered at 1.21's crack
  pass; a fluid branch in the shim's `renderBlock`; nausea at `GameRenderer.renderLevel`'s view transform; pick ray at `GameRenderer.pick`;
  camera offset at `Camera.setup`'s pull-back `move`.
- Chunk rendering (`client/CoremodSitesR8B1122`, mixins `*Hook1122r8BMixin`): legacy `RenderChunk`/`CompiledChunk`/`ChunkCompileTaskGenerator`/
  `RegionRenderCacheBuilder` views cached per 1.21 section; pre-render per section and layer at `LevelRenderer.renderSectionLayer` (translations
  join CHUNK_OFFSET), section moved at `RenderSection.setOrigin`, post-render and upload per layer of a compile (quads hooks add are appended
  to the 1.21 mesh), resort before 1.21's resort. Under Sodium these 1.21 methods do not run and the hooks do not fire. Hook classes that
  reflect on fields their own transformer adds to RenderChunk/BufferBuilder bind but fail (the loader does not add coremod-added fields).
- Gameplay (`bridge/` and `client/CoremodSitesR8C1122`, mixins `*Hook1122r8CMixin`): item physics replayed as a whole rewrite (gravity and
  fluid motion answered by the hook, vertical drag and bounce removed, post and lava hooks) only while its hooks are listed; `Entity.move`
  event object (cancel, mover type, x/y/z read generically); `/enchant` through a shim `CommandEnchant` view around 1.21's `EnchantCommand`;
  the spawner DataFixer walker on the layer's legacy data fixer; `Minecraft.dispatchKeypresses` made real at `KeyboardHandler.keyPress`
  (a hook that toggles the narrator suppresses the game's own Ctrl+B for that press); the world-selection getter and its draw call.

Still documented (7): the 6 Fluidlogged door hooks (1.21.1 `DoorBlock` has no WATERLOGGED state and the bridge keeps no fluid storage of its
own; adding the state would change every vanilla door) and `ContainerWorkbench.<init>` (the hook answers a crafting-table tile entity that the
same mod adds through a body rewrite that is not a hook; 1.21's crafting table has no block entity).

## Round 7: the not-replayable rows made replayable (2026-12-10)

Every NOT_REPLAYABLE row of round 6 was taken up again, grouped by the patched 1.12.2 method; each place is keyed by that method, never by a mod. The triage table now reads:

| State | Hooks |
|---|---|
| replayed (a site binds it; 165 before this round, 257 new) | 422 |
| handled by 1.21 itself (`CoremodNative1122`; 12 before, 12 new) | 24 |
| bridged: Fluidlogged API is a dependency bridge now, its jar and its coremod are not loaded | 103 |
| not replayable (reason per row) | 31 |

New site classes, each initialised from `CoremodSitesMore1122.register` so the start report sees their keys: `client/CoremodLightmap1122` (lightmap: sky and colour constants, gamma, End/Nether light, the finished lightmap), `client/CoremodSitesRender1122` and `CoremodSitesRender1122b` (entity, item, player, GUI, GL state, skins, capes, language, splash, text boxes, window), `bridge/CoremodSitesGame1122` and `CoremodSitesGame1122b` (pistons, anvil, enchanting, food, profiler, chests and container sizes, beds, entity size, item use, loot, dungeons, monument, damage sources, villages), `bridge/CoremodSitesModern1122` and `CoremodSitesModern1122b` (network handlers, item entities, camera, renderer, peaceful regeneration, recipe book, sprint, boats, elytra, book tooltips and creative tabs, brewing stack limits, input, boss bars, crosshair, piston heads, options data fix, server particles). The 1.21 mixins are the `*Hook*1122*Mixin`, `*Render1122*Mixin`, `*Game1122*Mixin` and `*Modern1122*Mixin` classes listed in the wiki Mixin-Audit page.

Villages: 1.21 villages are jigsaw villages with neither the 1.12.2 church nor its door helper, so `SinglePoolElementGame1122Mixin` replays the church hook on the village temple templates (`village/<type>/[zombie/]houses/<type>_temple_N`, a legacy Church view facing north whose spot lands beside the temple's brewing stand, else lectern) and the per-biome door hook through a structure processor on `village/...` templates (the answered door keeps facing, half, hinge, open and powered; the template's own door stays when the hook answers 1.12.2's door of that village style).

Fluidlogged API (`compat/fluidlogged`, shim `git/jbredwards/fluidlogged_api/api`): bridged to 1.21 waterlogging. Water only and sources only; a block needs a waterlogged state (legacy blocks get one through the bridge); doors are not waterloggable in 1.21.1, so the 6 door hooks stay documented; legacy world generation does not waterlog.

Still not replayable (31): Fluidlogged door hooks (6); 1.12.2 chunk render objects (RenderChunk, ChunkRenderContainer, ChunkRenderDispatcher: 7, Sodium replaces that pipeline anyway); glint colour (4, the 1.21 glint render type takes no colour); legacy GL camera/projection calls with no 1.21 call (nausea, orientCamera translate, pick-ray rewrite: 3); block fluid render branch and crack sprite (2); halves of method rewrites whose other half is not a hook (item entity movement 3, narrator key 1, workbench tile 1); `Entity.move` event-object hook sharing a key with a void site (1); `CommandEnchant` (Brigadier), the spawner DataFixer walker, the world-selection instance call (3).

Nothing of this round was run in game (the user runs the tests); mixin targets and wrapped-call descriptors were checked by compile, `generateShimIndex` and `check_mixin_wrap_types.py`.

## Round 6: every hook of a 70-jar 1.12.2 set (2026-12-10)

Hook list made offline, without a game: `tools/dev/coremod-hooks/HookList1122.java` runs each coremod jar's transformers over the 1.12.2 client classes (one jar at a time, with its reviewed dependencies) and records the static hook calls they insert, the same records `CoremodHookScan` writes at load time. 70 jars of the local 1.12.2 set insert hooks: 580 hook calls. `tools/dev/coremod-hooks/Coverage2.java` then initialises every site class and checks, per listed hook, that a site asks for its key and that its parameters, result type and constants bind the way `CoremodSites.bind` does (catches key typos and offered-type mistakes without a game).

The whole table, one row per hook with its state and reason: `coremod-hooks-1122-triage.tsv`.

| State | Hooks |
|---|---|
| replayed (a site binds it; 90 before this round, 75 new) | 165 |
| handled by 1.21 itself (`CoremodNative1122`, reported as native, not missing) | 12 |
| not replayable (reason per row, classes as in the wiki Coremods page) | 403 |

New places (`CoremodSitesMore1122`, mixins `*Hook1122Mixin`; nothing tested in game yet, the mixin targets and INVOKE targets were checked against the 1.21.1 classes with javap):

- Gravity constants of item, falling block, TNT, minecart, boat, XP orb, arrow, llama spit, shulker bullet and throwable (0.03 only): `Entity.getGravity` return, scaled by answer / 1.12.2 constant; an item gravity hook that moves the entity itself replaces `ItemEntity.applyGravity`.
- Fire tick delay (`FireBlock.getFireTickDelay` constant 30); block hardness at a position (`BlockStateBase.getDestroySpeed` return); random block ticks (`ServerLevel.tickChunk`); block changed (`Level.setBlock` return); may place (`BlockItem.canPlace`).
- Mobs and tools changing blocks (grass eating, farming villagers, rabbits raiding, endermen taking blocks, shovel paths), creeper swelling and target, tempting items, mobs that picked up items staying despawnable.
- Seasons: freezing, snow and rain in a biome with a state object from a hook in the same method (`Biome.shouldFreeze`/`shouldSnow`, `Level.isRainingAt`); client rain/snow temperature and rain particles (`LevelRenderer.tickRain`, `renderSnowAndRain`).
- Elytra: the flag, the stack worn as an elytra (server, client, update), start-gliding hooks; random teleport allowed (`LivingEntity.randomTeleport`, a refusal counts as a landing in liquid).
- Item entity damage, item frame use, item use finished, running particles, entity inside a block, armour pieces not counted as worn, open container kept, player no-clip, natural regeneration rule, potion effect particles, splash potion effects, anvil enchantment level cap, post-attack effects of both sides.
- Player list: world info sent, operator list changed; entity update start/end (`EntityTickEvent`), player update start/end (`ServerPlayer.doTick`).
- 1.12.2 shim classes: `TileEntity.validate`/`invalidate`, `ContainerFurnace.transferStackInSlot`.

Native (`CoremodNative1122`): per-tick chunk generation limits (2), the scheduled tick hash set, `NBTTagCompound.equals`, ghost-block resend, potion glint, XP orb merging, custom payload size limit (2), reach by game mode (3). Not replayable, by class: fluid inside any block (109), client rendering (136), client GUI (15), client player/input (14), client packet handlers (13), container sizes and stack limit 64 (26), enchantment lists and tables (16), pistons (10), whole call or method replaced (13), mod event objects (11), structure post-generation edits (6), engine internals (13), other legacy objects without counterpart (21).
