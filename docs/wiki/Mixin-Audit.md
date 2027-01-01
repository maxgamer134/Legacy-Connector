# Mixin audit (performance mod compatibility)

Part of [Development](Development.md). Written 2026-11-16 after a boot crash in every pack with FerriteCore: the layer's
`StateHolderPropertyEqualsMixin` used a `@Redirect` on `Reference2ObjectArrayMap.get(...)` inside `StateHolder` with a handler parameter typed
`Reference2ObjectArrayMap`; FerriteCore retypes the `values` field to `Reference2ObjectMap`, so the handler failed JVM verification at bootstrap.

## Current inventory of exclusive injectors (2026-12-25)

Reviewed on `master` at `1c47ae311f` plus the UniDict correction below. **Offline evidence only**: `check_exclusive_injectors.py` (8 found, all
listed with a reason; its unit tests pass), the sources, and `javap` of the target jars where one was at hand. None of this shows that an injector
applied or ran in a game.

All sources are under `src/main/java/org/kylebeep/legacyconnector/mixin/`. `GameEventIdentityMixin` is listed in `legacyconnector.mixins.json`
(required); the others are in `compat/` and `legacyconnector.compat.mixins.json` (`require = 0`, `@Pseudo`).

| Mixin and handler | Kind | Target class and method | Why it stays exclusive | Target checked against |
|---|---|---|---|---|
| `GameEventIdentityMixin.equals` | `@Overwrite` | `GameEvent.equals(Object)` (vanilla) | identity instead of the record's radius; nothing of the generated body is kept | NeoForge 21.1.268 jar |
| `GameEventIdentityMixin.hashCode` | `@Overwrite` | `GameEvent.hashCode()` | must change with `equals` | NeoForge 21.1.268 jar |
| `KubeJSConsoleExecutorShutdownRaceMixin` | `@Redirect` | `ConsoleJS.resetFile()`, `flush(boolean)`: `Executor.execute` | KubeJS' own class; no other mod's hook known | KubeJS 2101.7.2-build.381, one call in each |
| `SodiumMeshingLegacyBlockEntityMixin` | `@Redirect` | `ChunkBuilderMeshingTask.execute(..)`: `BuiltSectionInfo$Builder.addBlockEntity` | Sodium's own class, receiver type not on the compile class path | Sodium 0.8.15 (inner jar) |
| `ThermalDuctSubtypeMixin` | `@Redirect` | `DuctItem.getDenseItemStack`, `getVacuumItemStack`: `ItemStack.copy` | a hosted 1.12.2 mod's class | Thermal Dynamics 2.5.6.1 |
| `UniDictIeIntegrationGuardMixin` | `@Redirect` | `IntegrationModule.init()`: `AbstractModule$Manager.add` | a hosted 1.12.2 mod's class | UniDict 3.0.10 |
| `UniDictVillagerTradeGuardMixin` | `@Redirect` | `VillagerIntegration.prepareReflectionFromMods()`: `Loader.isModLoaded` | a hosted 1.12.2 mod's class | UniDict 3.0.3, 3.0.8, 3.0.10 |
| `ZenNativeWrapperCasterMixin` | `@Redirect` | `CraftTweakerBridge.refresh()`: every `String.startsWith` (three in 1.28.7; other prefixes answer as before) | a hosted 1.12.2 mod's class | ZenUtils 1.28.7 |

Found in this review: the `isModLoaded` redirect named `prepareReflectionFromMods` in `IntegrationModule`, which has no such method, so
`require = 0` skipped it silently. It now sits on `VillagerIntegration`. The checker compares annotations with the list only; it does not look
for the targets (`check_mixin_targets.py` skips the classes of `@Pseudo` mixins too).

## Historical audit of 2026-11-16

The sections "Method" to "Classes" and the "Full table" describe the 150 mixin classes of that day and are not kept up to date.

### Method (offline, nothing was run in a game)

1. Every mixin of the layer (`org/kylebeep/legacyconnector/mixin/**`, 150 classes, two configs: `legacyconnector.mixins.json` with
   `defaultRequire: 1`, `legacyconnector.compat.mixins.json` with `defaultRequire: 0`) was read for its `@Mixin` target, every injector
   (186 in total) and every `@Shadow`/`@Accessor`/`@Invoker`.
2. The jars in `run-perfmods/` (Sodium, Sodium Extra, Iris, Iris Veil, Colorwheel, EuphoriaPatcher, FerriteCore, ModernFix, C2ME with all its
   bundled sub jars, ImmediatelyFast, EntityCulling, MoreCulling, BadOptimizations, Clumps, Bad Horse Fix) were opened, their mixin configs read, and the class files parsed
   for `@Mixin` targets and every injector's `method`/`at` (3,400 lines of annotations). Lithium has no jar in the set: it is covered by reasoning
   (its javadoc references in `LevelChunkStaticTickerMixin`) and listed as not verified.
3. Each of our (class, method) pairs was joined against that table; every hit and every shared class was then read by hand.

The mixin library is MixinExtras (`WrapOperation`, `WrapMethod`, `ModifyExpressionValue`, `@Local` are already used in 31 places (24 `WrapOperation`, 5 `ModifyExpressionValue`, 2 `WrapMethod`)), so the
type-agnostic style is available everywhere.

### Classes

* (a) handler or `@Shadow` names a type or member a perf mod retypes, replaces or removes: **0 left**. `StateHolderPropertyEqualsMixin` was the only one and
  is already rewritten (inject at the not-found paths, public accessors only). All remaining `@Shadow`s are on plain vanilla fields of unchanged
  type (`Camera.eyeHeight`, `ClientLanguage.storage` (typed `Map`; ModernFix swaps in a lazy `Map`, ModernFix's own accessor reads the same field as `Map`),
  `Inventory.player`, `Player.foodData`, `ServerChunkCache.level`, `ChunkStep.Builder.status/blockStateWriteRadius`, `SynchedEntityData.Builder.itemsById`,
  `JigsawStructure.startPool`, `RecipeManager.registries`, `GameRenderer.minecraft`, ...). No perf mod in the set targets the classes
  `ChunkStep.Builder`, `SynchedEntityData(.Builder)`, `ChunkMap$TrackedEntity`, `Inventory`, `NearestAttackableTargetGoal`, `JigsawStructure`.
* (b) `@Redirect`/`@Overwrite`/`@ModifyArg`/`@ModifyConstant` on a call a perf mod also changes: **4 `@Redirect`s found** (the only exclusive injectors we have;
  `@Overwrite` is not used at all). None collided with a perf mod in the set, but they were the one pattern that can lose against another mod,
  so all four were converted to `@WrapOperation` with identical behaviour: `BlockLootSupplierMixin`, `ItemStackOversizedResultMixin`,
  `compat/ArchitecturyEventImplMixin` (a `NEW`), `compat/HbmTagStackDisplayMixin`. The 13 `@ModifyArg`, 1 `@ModifyArgs`, 12 `@ModifyConstant`,
  3 `@ModifyVariable` sat on vanilla call sites nobody in the set touches (checked against the table). `@ModifyArg` and `@ModifyVariable` stack with other
  mods' hooks; `@ModifyConstant` does not (it is a redirect of the constant), see the next section.
* (c) `require` 0 hiding a silently unapplied injection: **97 mixin classes**, listed in the table. 65 of them are the coremod hooks (`*HookMixin`,
  `*CoremodSites*`): `require = 0` is deliberate there (a hook for a coremod's patch site; if a NeoForge or Minecraft update moves the target the
  coremod effect silently disappears, vanilla behaviour stays). 32 are feature mixins whose absence changes behaviour without an error
  (`StateHolderPropertyEquals`, `Varint21*` (payload size), `RecipeManagerContext`, `TreeGrowerLegacy`, the registry mixins, ...). Done: since 2026-11-16 a startup self check reports it (see "Startup self check" below); the 65/32 split of this table is superseded by the
  `@CoremodHook` list below.
* (d) fine: **49** (strict `require = 1` injectors on vanilla/Beta/Fisk-style targets and member-only mixins). 26 injectors keep the main
  config's default `require = 1`: they fail loudly if a target moves, which is wanted for core features; none of their targets is touched by a perf mod
  in the set at the injection point (see the overlap column).

Counts: (a) 0, (b) 4 (converted), (c) 97 (listed), (d) 49 = 150 mixin classes, 186 injectors (122 `@Inject`, 28 `@WrapOperation` after the change, 13 `@ModifyArg`,
12 `@ModifyConstant`, 5 `@ModifyExpressionValue`, 3 `@ModifyVariable`, 2 `@WrapMethod`, 1 `@ModifyArgs`).

## Exclusive injectors: why they were converted (2026-12-23, #720)

One `@Redirect` or `@ModifyConstant` holds per instruction. The second is skipped ("conflict. Skipping ..."), or stops the game when it is required, and an
`@Overwrite` replaces the whole method. The layer's anvil hooks met a modern mod's this way. Every such injector on the game's and NeoForge's own classes is now one
that chains, with the same handler, target and `require`:

* `@ModifyConstant` -> `@ModifyExpressionValue(at = @At(value = "CONSTANT", args = "intValue=40"))`: all of them.
* `@Redirect` -> `@WrapOperation` (the handler calls `original`, so another mod's hook on the call still runs), `@ModifyExpressionValue` where only the result
  matters (`WalkNodeEvaluator`, `OreFeature`, `PanoramaRenderer`, `WeatherCommand`) and `@WrapWithCondition` for the decorations of a creative tab's icon.

What changes when another mod hooks the same code: the packet limits keep the larger of both values, and an ore feature whose target list another mod replaced
keeps that list instead of the emulated one. Two replacements still leave another mod's hook out, by their purpose: loot tables go through the legacy step
one by one instead of the game's `forEach`, and a mod class's own 1.20.1 override (boat, splash, melee effects, effect modifiers) answers instead of the game.

The ones that stay are in `tools/dev/exclusive-injectors.tsv` with their reasons: `GameEventIdentityMixin` (the answer is replaced as a whole) and six
handlers in five mixins on single mods' own classes (since 2026-12-25 in six mixins; current list above). `tools/dev/check_exclusive_injectors.py` (part of `./gradlew check` and `quick_check.py`) refuses a new one without a line there.

## Overlaps worth knowing (all coexist; verified by reading both injectors)

| Perf mod | Where it meets us | Why it is fine |
|---|---|---|
| FerriteCore | `StateHolder` (`values`, `neighbours` retyped; Redirect on `Table.get` in `setValue`/`trySetValue`; Overwrite `populateNeighbours`) | our injects sit at `NEW IllegalArgumentException`/`RETURN` and use `getProperties()`/`getValue`/`setValue` only |
| FerriteCore, ModernFix | `BlockBehaviour.BlockStateBase` (cache classes, `initCache`) | ours adds one `@Unique` int field |
| ModernFix | `ClientLanguage` (lazy map via `ModifyArg` on the constructor) | our `storage` shadow is a `Map`; only `containsKey` is called |
| ModernFix | `MappedRegistry` (`replaceStorage` at constructor RETURN) | no shadows in our two mixins |
| Iris | `EntityRenderDispatcher.render/renderShadow/renderFlame`, `LightTexture.updateLightTexture`, `ClientLanguage.getOrDefault/has`, `ClientLevelData.getHorizonHeight`, `HumanoidArmorLayer.renderArmorPiece` | HEAD/RETURN injects or different call sites; MixinExtras wraps stack |
| Sodium / Sodium Extra | `OptionsScreen` button lambda, `ClientLevel.getSkyColor` (redirect inside), `LivingEntityRenderer`, `Camera` | disjoint injection points |
| C2ME | `ServerChunkCache.tickChunks` (wrap/redirect/inject at `getAllEntities`, `getTickingChunk`, `tickChunk`), `ChunkMap`, `LevelChunk` ctor/`isTicking`/`postProcessGeneration` | ours wrap `tickChunks` as a whole and the `spawnForChunk` call |
| BadOptimizations, ImmediatelyFast, EntityCulling, MoreCulling | `ClientLevel.getSkyColor`, `GameRenderer`, `BlockModel$Deserializer.deserialize` | Inject next to our Inject/WrapMethod |

Not verifiable here: Lithium (entity/collision/block entity ticking lists, POI) has no jar in `run-perfmods/`. Our hooks on `Entity.move/collide`,
`CollisionGetter.getBlockCollisions`, `LevelChunk.updateBlockEntityTicker` and `BlockStateBase.getCollisionShape` are HEAD/RETURN injects or `WrapOperation`s,
the style Lithium coexists with; re-run `tools/dev/agent-tasks` probes when a Lithium jar is added to the set.

## Rules for new mixins

* Never name a concrete collection or internal member type in a handler signature or `@Shadow` when the field is one a perf mod retypes
  (`StateHolder.values/neighbours`, `BlockStateBase` caches, `ClientLanguage.storage` contents, registry maps, chunk render classes): read through public accessors.
* No `@Redirect`, `@ModifyConstant` or `@Overwrite` (`check_exclusive_injectors.py` refuses them): use `@WrapOperation` (`@WrapWithCondition`, `@ModifyExpressionValue`). Prefer `INVOKE` targets with an `ordinal` only when needed.
* Give an injector that carries an optional feature `require = 0` and a line in the Javadoc saying what silently stops working; keep core features at the default.
* The self check takes an optional injector whose call is missing from the target for a guard with nothing to hook and does not warn. When the target is always
  there in an unmodified game, add `@ReportUnapplied` to the mixin class: then it warns.
* Offline check: `tools/dev/gate.sh` compiles, and `tools/dev/agent-tasks` probes load every target. To compare against a new perf mod, extract its mixin config
  and diff the `method`/`at` pairs against the table below (the scan used for this page parsed the class files of every `*.mixins.json`).

## Startup self check (which injectors were applied)

`mixinplugin/MixinSelfCheck` (recorded from `LegacyMixinPlugin`'s Mixin extension, both configs): after all mixins were applied to a target class, the
class is scanned once for the merged handler methods (`prefix$ABC123$[source$]name`) and the call sites that reference each; an injector that found no
injection point leaves its handler in the class with no caller. After the game has loaded the targets (client title screen and server start;
`MixinSelfCheckHook`) the layer logs one line per trigger,

    Legacy Connector mixins: 151 injectors applied, 0 not applied (plus 2 optional coremod hook injectors not applied, by design), 12 not checked yet (target class not loaded)

and one WARN per unapplied FEATURE injector (mixin, handler, injector kind, target methods). Mixins marked `@CoremodHook` (below) are the deliberately optional
coremod hook replays: only counted. "Not checked yet" are injectors whose target class had not been transformed at that moment. Limit: two mixins on one
target with the same handler name are matched together (the check cannot tell them apart; it only flags when both are dead). The headless server self test
prints the line; `tools/dev/verify.sh` records `mixins_applied` and `mixins_not_applied` (a non-zero not-applied count in a suite whose baseline is 0
is a regression, so a perf mod removing an injection point fails the suite).

### Deliberate coremod hooks (`@CoremodHook`)

<!-- coremod-hooks:begin (generated from @CoremodHook; run the test with MIXIN_DOCS_UPDATE=1 to rewrite) -->

AbstractClientPlayerFovHookMixin, AbstractClientPlayerRender1122Mixin, ActiveProfilerGame1122Mixin, AdvancementDoneHook1122Mixin, AdvancementHook1122Mixin, AdvancementReloadHook1122Mixin, AdvancementVisibilityHook1122Mixin, AnvilMenuCostHookMixin, AnvilMenuGame1122Mixin, AnvilMenuHook1122Mixin, AnvilResultHook1710Mixin, AnvilScreenCostHookMixin, ArmorKillLavaHookMixin, ArmorLayerHiddenHookMixin, ArrowCollisionHookMixin, AttackArrowCheckHookMixin, BannerTooltipLayersHookMixin, BaseSpawnerActiveHook1122Mixin, BaseSpawnerHookMixin, BaseSpawnerSpawnedHookMixin, BeaconEffectsHookMixin, BedBlockGame1122Mixin, BiomeRainHook1122Mixin, BiomeTemperatureHook1122Mixin, BiomeTemperatureHook1710Mixin, BiomeWeatherHook1122Mixin, BlockAndTintGetterSkyLightHookMixin, BlockEntityRenderDispatcherRender1122Mixin, BlockExplodedHookMixin, BlockExplosionResistanceHook1122Mixin, BlockFaceCoremodHookMixin, BlockGetterClipHookMixin, BlockHarvestExhaustionHookMixin, BlockHarvestHookMixin, BlockItemPlaceHook1122Mixin, BlockItemPlaceHookMixin, BlockItemSlabHookGame1122bMixin, BlockRenderDispatcherBodies1122Mixin, BlockStateCollisionHookMixin, BlockStateHardnessHook1122Mixin, BoatHookModern1122bMixin, BoatItemHookGame1122bMixin, BoatRendererHookRender1122bMixin, BossHealthOverlayHookModern1122bMixin, BrewingFuelSlotHookModern1122bMixin, BrewingIngredientsSlotHookModern1122bMixin, BrewingStandBlockEntityHookModern1122bMixin, BucketItemHookGame1122bMixin, BucketPlaceHookMixin, BurningTimeHookMixin, ButtonPressHookMixin, CactusStayHookMixin, CakeEatHookMixin, CameraHook1122r8AMixin, CameraHookModern1122Mixin, CameraSneakCoremodHookMixin, CameraZoomHookMixin, CapeLayerHookRender1122bMixin, ChatPacketHook1122Mixin, ChestMenuHookGame1122bMixin, ChestStackLimitGame1122Mixin, ChorusFruitHookMixin, ClientBlockChangeHookMixin, ClientBlockRenderWaterColorHookMixin, ClientBreakToolHookMixin, ClientChatHookMixin, ClientClickKeysHookMixin, ClientContainerSlotHookMixin, ClientGuiCloudsHookMixin, ClientGuiCreativeHookMixin, ClientGuiCursorStackHookMixin, ClientGuiInactiveProfilerHookMixin, ClientGuiMusicHookMixin, ClientGuiProfilerHookMixin, ClientGuiSectionGameRendererHookMixin, ClientGuiSectionHudHookMixin, ClientGuiSectionOverlayHookMixin, ClientGuiTeeProfilerHookMixin, ClientHandCoremodHookMixin, ClientLanguageHookRender1122bMixin, ClientLevelHookRender1122bMixin, ClientLevelSkyDarkenHookMixin, ClientLevelViewHookMixin, ClientLightUpdatesHookMixin, ClientLivingRenderHookMixin, ClientMinecraftHookMixin, ClientOptionsHookMixin, ClientPacketListenerHook1710Mixin, ClientPacketListenerHookModern1122Mixin, ClientParticleCoremodHookMixin, ClientPickBlockHookMixin, ClientRenderEntityHookMixin, ClientRenderSectionsHookMixin, ClientRenderTileHookMixin, ClientShaderPassHookMixin, ClientShaderWorldHookMixin, ClientSoundEngineHookMixin, ClientSpriteAtlasHookMixin, ClientSpriteContentsHookMixin, ClientSpriteTickerHookMixin, ClientWorldListsHookMixin, CollisionGetterHookMixin, CraftingGridHookMixin, CraftingLookupHook1710Mixin, CraftingMenuHook1122r9EMixin, CreativeModeTabsBooksHookModern1122bMixin, CreativeScrollHookMixin, CreativeSearchHook1122Mixin, CreeperCreatedHookMixin, CreeperPrimedHookMixin, CriterionListenerHook1122Mixin, CrossCollisionHookMixin, DamageSourcesHookGame1122bMixin, DeltaTrackerTimerHook1122Mixin, DoorBlockHook1122r9DMixin, DropHeldCoremodHookMixin, EatBlockGoalHook1122Mixin, EditBoxHookRender1122bMixin, ElytraItemHookModern1122bMixin, ElytraLayerRender1122Mixin, EnchantCommandHook1122r8CMixin, EnchantLevelHookMixin, EnchantRandomlyHookGame1122bMixin, EnchantingLevelsHook1710Mixin, EnchantmentGame1122Mixin, EnchantmentHelperGame1122Mixin, EnchantmentHelperHook1122Mixin, EnchantmentHelperHookMixin, EnchantmentHelperLegacyHookMixin, EndPortalFaceHookGame1122bMixin, EnderManDodgeHookMixin, EnderManMaskHookMixin, EnderManTakeBlockHook1122Mixin, EntityEyeHeightHook1122Mixin, EntityFlameHookMixin, EntityHook1122Mixin, EntityLightProbeHookMixin, EntityMoveEventHook1122r8CMixin, EntityMoveHookMixin, EntityMovementHookMixin, EntityPushOutHookMixin, EntityRenderDispatcherHookRender1122bMixin, EntityRenderDispatcherRender1122Mixin, EntitySizeGame1122Mixin, EntityTextureHook1122Mixin, EntityTrackedHook1710Mixin, ExplosionKnockbackHookMixin, ExplosionStartHook1710Mixin, FallingBlockFreeHookMixin, FenceConnectHookMixin, FireAddedHookMixin, FireCatchHook1122Mixin, FirePatchHookMixin, FireTickHook1122Mixin, FireworkRocketLiftHookMixin, FlintSoundHookMixin, FlowingFluidBlockedHookMixin, FlyingMobTravelHookMixin, FoodDataEatHook1710Mixin, FoodDataEndsHookMixin, FoodDataExhaustionHookMixin, FoodDataGame1122Mixin, FoodDataHookMixin1122, FoodDataRegenHook1122Mixin, FoodDataTickHook1710Mixin, FortuneLootHookMixin, FunctionManagerTickHook1122Mixin, FunctionReloadHook1122Mixin, FurnaceFuelHookMixin, FurnaceInputHookMixin, FurnaceMenuFuelHookMixin, FurnaceResultHookMixin, FurnaceTakenOverHookMixin, GameRendererHook1122r8AMixin, GameRendererHookModern1122Mixin, GameRendererPickHookMixin, GameRendererViewHookMixin, GeneratedFireHookMixin, GlStateManagerHookRender1122bMixin, GrassSpreadHookMixin, GuiCrosshairHookModern1122bMixin, GuiGraphicsRender1122Mixin, HarvestFarmlandHook1122Mixin, HttpTextureHookRender1122bMixin, HttpUtilHookGame1122bMixin, HumanoidModelPose1122Mixin, HungerEffectExhaustionHookMixin, InBedChatScreenHookMixin, InLavaHookMixin, InactiveProfilerGame1122Mixin, IntegratedServerTickHook1122Mixin, InventoryDropAllHookMixin, InventoryScreenEntityHookMixin, InventorySetItemHookMixin, InvisibleToHookMixin, ItemEntityHook1122Mixin, ItemEntityHook1122r8CMixin, ItemEntityHookGame1122bMixin, ItemEntityHookModern1122Mixin, ItemEntityRendererRender1122Mixin, ItemFrameHook1122Mixin, ItemInHandRendererHookRender1122bMixin, ItemRayTraceHookGame1122bMixin, ItemRendererGlintHook1122r8AMixin, ItemRendererRender1122Mixin, ItemStackBookTooltipHookModern1122bMixin, ItemStackComponentHookMixin, ItemStackHookMixin, ItemStackSameComponentsHook1122Mixin, ItemSupportsEnchantmentHookMixin, KeyMappingDownHook1122Mixin, KeyboardHandlerHook1122r8CMixin, KeyboardInputHookModern1122bMixin, LavaFluidFireHookMixin, LeavesTickHook1710Mixin, LevelChunkSetBlockHookMixin, LevelHook1122Mixin, LevelRainHookMixin, LevelRainingAtHookMixin, LevelRendererHook1122r8AMixin, LevelRendererHookModern1122Mixin, LevelRendererPartyHookModern1122bMixin, LevelRendererSectionHook1122r8BMixin, LevelRendererWeatherHook1122Mixin, LevelRendererWeatherPlaces1122Mixin, LevelSetBlockHookMixin, LightTextureBrightnessHookMixin, LightTextureHook1122Mixin, LightTextureNightVisionHookMixin, LightningCreatedHookMixin, LightningFireHookMixin, LiquidBlockAddedHookMixin, LiquidCollisionHookMixin, LiquidMixHook1710Mixin, LivingEntityApplyEffectHookMixin, LivingEntityCoremodSitesMixin, LivingEntityEffectParticlesHookMixin, LivingEntityHealHookMixin, LivingEntityHook1122Mixin, LivingEntityHookGame1122bMixin, LivingEntityJumpHook1122Mixin, LivingEntityRendererNameHookMixin, LivingEntityRendererRender1122Mixin, LivingEntityResultsHook1122Mixin, LivingEntitySlipperinessHookMixin, LivingEntitySprintHookModern1122bMixin, LivingEntityUseDurationHookMixin, LivingRenderPoseHookMixin1710, LivingUseLengthHookMixin, LocalPlayerElytraHook1122Mixin, LocalPlayerHookModern1122bMixin, LocalPlayerRespawnHook1710Mixin, LocalPlayerStepHook1710Mixin, LoomLayersHookMixin, LoomScreenLayersHookMixin, MenuClickCoremodHookMixin, MinecartChestHookGame1122bMixin, MinecartTrackFlagsHookMixin, MobAiHookMixin, MobAttackHookMixin, MobEffectInstanceHook1122Mixin, MobPickupHook1122Mixin, MobSpawnedHookMixin, MonsterAggroHookMixin, MonsterLightHookMixin, MonsterRoomHookGame1122bMixin, MonumentCoreRoomHookGame1122bMixin, MouseTurnHookMixin, MultiPlayerGameModeHookRender1122bMixin, MushroomGrowthHookMixin, NaturalSpawnCheckHookMixin, NaturalSpawnerHeightHookMixin, NearestTargetPlayerHookMixin, OptionsDataFixHookModern1122bMixin, PaneConnectHookMixin, ParrotTextureHookMixin, ParticleAddedHookMixin, PickaxeSpeedHookMixin, PigmenJoinHookMixin, PistonBaseGame1122Mixin, PistonHeadRendererHookModern1122bMixin, PistonMovingGame1122Mixin, PistonPushHookMixin, PlantGrowthHookMixin, PlantLightHookMixin, PlayerAttackHookMixin, PlayerBlockReachHookMixin, PlayerCanEatHookMixin, PlayerChunksHookMixin, PlayerDataHook1710Mixin, PlayerEnderChestHookGame1122bMixin, PlayerEntityReachHookMixin, PlayerExhaustionHookMixin, PlayerFoodHook1710Mixin, PlayerGame1122Mixin, PlayerHelmetDamageHookMixin, PlayerHook1122Mixin, PlayerHurtSoundHookMixin, PlayerKeepInventoryHookMixin, PlayerListHook1122Mixin, PlayerListWorldInfoHook1710Mixin, PlayerMovementExhaustionHookMixin, PlayerRegenHookModern1122bMixin, PlayerRendererHookMixin, PlayerRendererRender1122Mixin, PlayerSwapAbstractClientMixin, PlayerSwapClientLevelMixin, PlayerSwapEntityMixin, PlayerSwapLivingMixin, PlayerSwapLocalMixin, PlayerSwapMobHurtMixin, PlayerSwapMobRideMixin, PlayerSwapPlayerMixin, PlayerSwapRemoteMixin, PlayerSwapRendererMixin, PlayerSwapServerLevelMixin, PlayerSwapServerMixin, PressurePlateEntitiesHookMixin, ProjectileTraceHookMixin, RabbitRaidGardenHook1122Mixin, RebuildTaskHook1122r8BMixin, RenderSectionHook1122r8BMixin, RenderSystemHookRender1122bMixin, ResortTaskHook1122r8BMixin, RiderControlHookMixin, SaplingGrowthHookMixin, ScreenEffectOverlayHookMixin, ScreenRender1122Mixin, SectionCompilerHook1122r8BMixin, SelectWorldScreenHook1122r8CMixin, ServerAddressHook1122Mixin, ServerGamePacketActivityHookMixin, ServerGamePacketListenerHookModern1122Mixin, ServerLevelBlockTickHookMixin, ServerLevelNeighborHookMixin, ServerLevelRandomTickHook1122Mixin, ServerLevelSleepHookMixin, ServerLevelWakeHookMixin, ServerLevelWeatherHookMixin, ServerPlaceRecipeHookModern1122bMixin, ServerPlaceRecipeLimitHookModern1122bMixin, ServerPlayerKeepInventoryHookMixin, ServerPlayerTickHook1122Mixin, ServerRunHookMixin, ServerSprintHookMixin, ServerTickHookMixin, ShoulderParrotTextureHookMixin, ShovelItemHook1122Mixin, ShulkerBoxEntityInsertHookMixin, ShulkerBoxInsertHookMixin, SignalGetterHookMixin, SilkToolHookMixin, SinglePoolElementGame1122Mixin, SkeletonSpawnedHookMixin, SlabBoundsHook1710Mixin, SlimeChunkHookMixin, SnowAndFreezeGenHookMixin, SnowStaysHookMixin, SpiderLightHookMixin, SpiderSpawnedHookMixin, SplashDamageHookMixin, SplashManagerHookRender1122bMixin, SwellGoalHook1122Mixin, TargetChosenHookMixin, TargetingCandidatesHookMixin, TargetingHiddenHookMixin, TemptGoalHook1122Mixin, ThrownPotionHook1122Mixin, TrackedEntityRangeHookMixin, TrapDoorNeighborHook1710Mixin, TrunkPlacerGroundHookMixin, UnloadedChunkSlowFallHookMixin, VehicleDestroyedHookMixin, VexModelPose1122Mixin, VillagerBookTradeHookGame1122bMixin, VillagerSoundHookMixin, WallConnectHookMixin, WindowHookRender1122bMixin, WitherBlockHookMixin, ZombieSpawnedHookMixin

<!-- coremod-hooks:end -->

## Full table

Columns: mixin class (package `org.kylebeep.legacyconnector.mixin`, `perf/` and `compat/` subpackages as named), target, injections (`kind method@at(target) require`), class (a to d), overlap found in the perf jars, what was done.

| Mixin | Target | Injections | Class | Perf mod overlap | Done |
|---|---|---|---|---|---|
| AbstractClientPlayerFovHookMixin | AbstractClientPlayer | WrapOperation getFieldOfViewModifier@INVOKE(Abilities) req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| Am2MouseMixin | MouseHandler | ModifyArgs turnPlayer@INVOKE(LocalPlayer) req1(default) | d | none found | unchanged |
| Am2PlayerModelMixin | PlayerRenderer | Inject setupRotations@TAIL req1(default) | d | none found | unchanged |
| AnvilMenuCostHookMixin | AnvilMenu | ModifyExpressionValue createResult@CONSTANT req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| AnvilResultHook1710Mixin | AnvilMenu | Inject createResult@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| AnvilScreenCostHookMixin | AnvilScreen | ModifyExpressionValue renderLabels@CONSTANT req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| ArmorLayerHiddenHookMixin | HumanoidArmorLayer | Inject renderArmorPiece req1(default) | d | Iris entity_render_context.MixinHumanoidArmorLayer injects renderArmorPiece (TAIL): two injects coexist | unchanged |
| AttackArrowCheckHookMixin | ServerGamePacketListenerImpl$1 | ModifyExpressionValue onAttack@CONSTANT req0 / shadows: entity | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| BannerTooltipLayersHookMixin | BannerItem | ModifyExpressionValue (was ModifyConstant) appendHoverTextFromBannerBlockEntityTag@CONSTANT req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| BeaconEffectsHookMixin | BeaconBlockEntity | Inject applyEffects@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| BetaAnimalAiStepMixin | Mob | Inject serverAiStep@HEAD req1(default) | d | none found | unchanged |
| BetaChunkPopulationMixin | NaturalSpawner | WrapOperation spawnMobsForChunkGeneration@INVOKE(MobSpawnSettings) req1(default) | d | none found | unchanged |
| BetaEntityShadowMixin | EntityRenderDispatcher | WrapOperation render@INVOKE req1(default); ModifyExpressionValue renderShadow@INVOKE(Mth) req1(default) | d | Iris MixinEntityRenderDispatcher injects renderShadow HEAD/RETURN, render (pushPose ModifyVariable, popPose inject): none touches renderShadow's Mth.lerp or the renderShadow call we wrap | unchanged |
| BetaGenerationDependenciesMixin | Builder | Inject build@HEAD req1(default) / shadows: status, blockStateWriteRadius, addRequirement | d | no perf mod targets ChunkStep(.Builder); C2ME rewrites ChunkMap/ServerChunkCache scheduling, not the step builder | unchanged |
| BetaSpawnMobAccess | Mob | (adds members / accessors only: A:spawnType) | d | none found | unchanged |
| BetaSpawnSchedulingMixin | ServerChunkCache | WrapMethod tickChunks req1(default); WrapOperation tickChunks@INVOKE req1(default) / shadows: level | d | C2ME notickvd/opts-scheduling MixinServerChunkManager: WrapOperation getAllEntities, Redirect getTickingChunk, Inject tickChunk in tickChunks; ours wraps tickChunks as a whole and the NaturalSpawner.spawnForChunk call: disjoint call sites, WrapMethod/WrapOperation stack | unchanged |
| BetaSpawnStateAccess | SpawnState | (adds members / accessors only: I:canSpawn, I:afterSpawn) | d | none found | unchanged |
| BiomeTemperatureHook1710Mixin | Biome | ModifyReturnValue getTemperature@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| BlockEntityNullStateMixin | BlockEntity | Inject validateBlockState@HEAD req0 | c | none found | listed: require=0 |
| BlockExplodedHookMixin | Block | Inject wasExploded@TAIL req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| BlockGetterClipHookMixin | BlockGetter | Inject clip@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| BlockItemPlaceHookMixin | BlockItem | WrapOperation place placeBlock req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| CakeEatHookMixin | CakeBlock | WrapOperation eat FoodData.eat(IF) req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| CraftingLookupHook1710Mixin | CraftingMenu | Inject slotChangedCraftingGrid@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| EnchantingLevelsHook1710Mixin | EnchantmentMenu | Inject slotsChanged@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| EntityTrackedHook1710Mixin | ChunkMap | Inject addEntity@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| ExplosionStartHook1710Mixin | Explosion | Inject explode@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| FoodDataEndsHookMixin | FoodData | Inject eat(IF)@HEAD+TAIL, eat(FoodProperties)@HEAD+TAIL req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| LeavesTickHook1710Mixin | LeavesBlock | ModifyReturnValue isRandomlyTicking@RETURN req0; Inject randomTick@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| LiquidMixHook1710Mixin | LiquidBlock | WrapOperation onPlace,neighborChanged@INVOKE(canInteract) req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| LivingEntityHealHookMixin | LivingEntity | ModifyVariable heal@HEAD (amount) req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| CactusStayHookMixin | CactusBlock | Inject canSurvive@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| FurnaceFuelHookMixin | AbstractFurnaceBlockEntity | Inject canPlaceItem@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| FurnaceMenuFuelHookMixin | AbstractFurnaceMenu | Inject isFuel@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| FoodDataEatHook1710Mixin | FoodData | Inject eat(IF)@HEAD, eat(FoodProperties)@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| FoodDataTickHook1710Mixin | FoodData | Inject tick@HEAD (cancels while a hunger coremod's tick hook is listed) req0 / shadows: foodLevel, saturationLevel, exhaustionLevel, tickTimer, lastFoodLevel, addExhaustion | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| LivingUseLengthHookMixin | LivingEntity | Inject startUsingItem@TAIL, WrapOperation getTicksUsingItem getUseDuration req0 / shadows: isUsingItem, getUseItemRemainingTicks | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| LocalPlayerStepHook1710Mixin | LocalPlayer | Inject aiStep@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| ParticleAddedHookMixin | ParticleEngine | Inject add@HEAD (cancellable) req0; with ParticleFieldsAccess (Particle) and ParticleSizeAccess (SingleQuadParticle), accessors only | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| MushroomGrowthHookMixin | MushroomBlock | Inject randomTick@HEAD/after setBlock/RETURN req0, WrapOperation randomTick nextInt#0 req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| PlantGrowthHookMixin | CropBlock, StemBlock, CocoaBlock, NetherWartBlock, SugarCaneBlock, CactusBlock | Inject randomTick@HEAD/RETURN req0, WrapOperation randomTick canCropGrow req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| PlantLightHookMixin | CropBlock, StemBlock | WrapOperation randomTick getRawBrightness req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| PlayerDataHook1710Mixin | Player | Inject addAdditionalSaveData@HEAD req0; Inject readAdditionalSaveData@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| PlayerFoodHook1710Mixin | Player | WrapOperation eat FoodData.eat(FoodProperties), aiStep heal#0 req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| SaplingGrowthHookMixin | SaplingBlock | Inject randomTick@HEAD/after advanceTree/RETURN req0, WrapOperation randomTick getMaxLocalRawBrightness, nextInt#0 req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| BlockExpressionModelMixin | BlockModel$Deserializer | WrapMethod deserialize req1(default) | d | MoreCulling models.cullshape.Deserializer_cullShapeMixin injects BlockModel$Deserializer.deserialize: Inject + WrapMethod coexist | unchanged |
| BlockHarvestExhaustionHookMixin | Block | WrapOperation playerDestroy@INVOKE(Player) req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| BlockLootSupplierMixin | BlockBehaviour | WrapOperation (was Redirect) getLootTable@INVOKE(Supplier) req0 | b | no perf mod targets BlockBehaviour.getLootTable | converted to @WrapOperation (same behaviour) |
| BlockStateCollisionHookMixin | BlockStateBase | Inject getCollisionShape@HEAD req1(default) | d | none (vanilla method inject; hook for a coremod, require=0 by design) | unchanged |
| BowItemLegacyLooseMixin | BowItem | Inject releaseUsing@HEAD req1(default) | d | none found | unchanged |
| CakeEatHookMixin | CakeBlock | WrapOperation eat@INVOKE(FoodData) req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| ChorusFruitHookMixin | ChorusFruitItem | Inject finishUsingItem@INVOKE(LivingEntity) req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| ClientCoremodSitesMixin1710 | ItemInHandRenderer | Inject renderHandsWithItems@TAIL req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| ClientLanguageLegacyKeysMixin | ClientLanguage | Inject getOrDefault@RETURN req1(default); Inject has@RETURN req1(default) / shadows: storage | d | ModernFix perf.dynamic_languages replaces the storage map (ModifyArg on the constructor); Iris MixinClientLanguage injects getOrDefault/has HEAD. The shadow is typed Map and ModernFix's own accessor reads the same field as Map, so a lazy map stays valid; we only call containsKey | unchanged |
| ClientLevelHorizonB173Mixin | ClientLevel$ClientLevelData | Inject getHorizonHeight@HEAD req1(default) | d | Iris sky.MixinClientLevelData_DisableVoidPlane injects getHorizonHeight HEAD (two cancellable HEAD injects: first to cancel wins, only in Beta worlds for ours) | unchanged |
| ClientLevelSkyColorMixin | ClientLevel | Inject getSkyColor@RETURN req1(default); Inject getStarBrightness@RETURN req1(default) | d | BadOptimizations tick.MixinClientWorld injects getSkyColor HEAD/RETURN; Sodium ClientLevelMixin redirects the CubicSampler call inside it: our RETURN inject runs after both | unchanged |
| ClientPickBlockHookMixin | Minecraft | Inject pickBlock@TAIL req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| CollisionGetterHookMixin | CollisionGetter | Inject getBlockCollisions@HEAD, getBlockCollisions@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| CompressionDecoderLimitMixin | CompressionDecoder | ModifyExpressionValue (was ModifyConstant) decode@CONSTANT req0 | c | none found | listed: require=0 |
| CompressionEncoderLimitMixin | CompressionEncoder | ModifyExpressionValue (was ModifyConstant) encode@CONSTANT req0 | c | none found | listed: require=0 |
| ConfigValueUnloadedMixin | ModConfigSpec$ConfigValue | Inject get@HEAD req0 / shadows: spec, defaultSupplier | c | none found | listed: require=0 |
| CreativeTabDuplicateMixin | BuildCreativeModeTabContentsEvent | Inject assertNewEntryDoesNotAlreadyExists@HEAD req0 | c | none found | listed: require=0 |
| CrossCollisionHookMixin | CrossCollisionBlock | Inject getCollisionShape@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| CustomHeadLayerLegacyArmorMixin | CustomHeadLayer | Inject render@HEAD req1(default) | d | none found | unchanged |
| EnchantmentHelperHookMixin | EnchantmentHelper | ModifyExpressionValue getEnchantmentCost@INVOKE(ItemStack) req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| EntityFlameHookMixin | EntityRenderDispatcher | Inject renderFlame@HEAD req0 | c | Iris MixinEntityRenderDispatcher injects renderFlame HEAD/RETURN: coexist | listed: require=0 |
| EntityGravityMixin | Entity | Inject getGravity@RETURN req0; Inject nextStep@RETURN req0; Inject canSpawnSprintParticle@RETURN req0 | c | none found | listed: require=0 |
| EntityLightProbeHookMixin | Entity | Inject getLightProbePosition@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| EntityMoveHookMixin | Entity | Inject move@HEAD req0; Inject move@INVOKE(Entity) req0; Inject collide@HEAD req0; Inject collide@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| EntityMovementHookMixin | Entity | Inject collide@RETURN req0; Inject move@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| ExplosionKnockbackHookMixin | Explosion | WrapOperation explode@INVOKE(LivingEntity) req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| FallingBlockFreeHookMixin | FallingBlock | Inject isFree@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| FireworkRocketLiftHookMixin | FireworkRocketEntity | ModifyExpressionValue (was ModifyConstant) tick@CONSTANT req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| FlowingFluidBlockedHookMixin | FlowingFluid | Inject canHoldFluid@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| FlyingMobTravelHookMixin | FlyingMob | Inject travel@TAIL req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| FoodDataHealRateMixin | FoodData | Inject tick@HEAD req0; ModifyExpressionValue (was ModifyConstant) tick@CONSTANT req0; ModifyExpressionValue (was ModifyConstant) tick@CONSTANT req0; ModifyExpressionValue (was ModifyConstant) tick@CONSTANT req0 | c | none found | listed: require=0 |
| FoodDataHookMixin1122 | FoodData | Inject tick@HEAD req0; Inject needsFood@RETURN req0; ModifyExpressionValue (was ModifyConstant) add@CONSTANT req0; ModifyVariable addExhaustion@HEAD req0; ModifyExpressionValue (was ModifyConstant) addExhaustion@CONSTANT req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| FurnaceFuelHookMixin | AbstractFurnaceBlockEntity | Inject canPlaceItem@HEAD req0; Inject isFuel@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| FurnaceMenuFuelHookMixin | AbstractFurnaceMenu | Inject isFuel@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| FurnaceInputHookMixin | AbstractFurnaceBlockEntity | Inject canPlaceItem@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| FurnaceResultHookMixin | AbstractFurnaceBlockEntity | WrapOperation burn@INVOKE(AbstractCookingRecipe) req1(default) | d | none (vanilla method inject; hook for a coremod, require=0 by design) | unchanged |
| FurnaceTakenOverHookMixin | AbstractFurnaceBlockEntity | Inject serverTick@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| GameRendererPickHookMixin | GameRenderer | Inject pick@HEAD req0 / shadows: minecraft | c | several mods inject into GameRenderer (BadOptimizations tick, ImmediatelyFast, Iris); none targets pick(F) nor the private minecraft field type | listed: require=0 |
| HungerEffectExhaustionHookMixin | HungerMobEffect | WrapOperation applyEffectTick@INVOKE(Player) req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| InBedChatScreenHookMixin | InBedChatScreen | Inject sendWakeUp@TAIL req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| InventoryDropAllHookMixin | Inventory | WrapOperation dropAll@INVOKE(ItemStack) req0 / shadows: player | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| InventorySetItemHookMixin | Inventory | Inject setItem@HEAD req0 / shadows: player | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| InventoryScreenLegacyLayoutMixin | InventoryScreen | Inject renderBg@HEAD req1(default); Inject renderLabels@HEAD req1(default); Inject hasClickedOutside@HEAD req1(default) | d | none found | unchanged |
| ItemStackComponentHookMixin | ItemStack | Inject getDisplayName@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| ItemStackHookMixin | ItemStack | Inject inventoryTick@TAIL req0; Inject useOn@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| ItemStackLegacyNbtMixin | ItemStack |  | d | none found | unchanged |
| ItemStackOversizedResultMixin | ItemStack | WrapOperation (was Redirect) validateStrict@INVOKE(ItemStack) req0 | b | ModernFix perf.smart_ingredient_sync only touches Ingredient codecs | converted to @WrapOperation (same behaviour) |
| ItemSupportsEnchantmentHookMixin | IItemExtension | Inject supportsEnchantment@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| JigsawStructureLegacyVillageMixin | JigsawStructure | Inject findGenerationPoint@RETURN req0 / shadows: startPool | c | none found | listed: require=0 |
| LevelBlockInterceptionB173Mixin | Level | Inject setBlock@HEAD req1(default) | d | none found | unchanged |
| LevelChunkBeforeBlockGoesMixin | LevelChunk | WrapOperation setBlockState@INVOKE(LevelChunkSection.setBlockState) req1(default) | d | 1.7.10 mods' `onBlockPreDestroy` runs before the write; C2ME and ModernFix do not touch this call | new |
| LevelChunkBlockFamilyMixin | LevelChunk | WrapOperation setBlockState@INVOKE(BlockState) req1(default) | d | C2ME MixinWorldChunk (LevelChunk <init>, isTicking, postProcessGeneration), ModernFix: none touch setBlockState's BlockState.is call | unchanged |
| LevelRainHookMixin | Level | Inject getRainLevel@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| LevelRainingAtHookMixin | Level | Inject isRainingAt@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| LevelSetBlockHookMixin | Level | Inject setBlock@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| LevelTimeAccessB173Mixin | LevelTimeAccess | Inject getTimeOfDay@RETURN req1(default) | d | none found | unchanged |
| LightTextureNightVisionHookMixin | LightTexture | WrapOperation updateLightTexture@INVOKE(LocalPlayer) req0; WrapOperation updateLightTexture@INVOKE(GameRenderer) req0 | c | Iris MixinLightTexture injects updateLightTexture at a getSkyDarken call; our WrapOperations wrap hasEffect and getNightVisionScale: different calls | listed: require=0 |
| FireAddedHookMixin | FireBlock | Inject onPlace@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| FirePatchHookMixin | RandomPatchFeature | WrapMethod place req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| GeneratedFireHookMixin | WorldGenRegion | WrapMethod setBlock req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| LiquidBlockAddedHookMixin | LiquidBlock | Inject onPlace@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| LivingEntityCoremodSitesMixin | LivingEntity | ModifyArg tickEffects@INVOKE(Level) req0; Inject getArmorCoverPercentage@RETURN req0; ModifyVariable calculateEntityAnimation@STORE req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| LivingEntityEffectParticlesHookMixin | LivingEntity | Inject tickEffects@INVOKE(Level) req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| LivingEntityRendererNameHookMixin | LivingEntityRenderer | Inject shouldShowName@RETURN req0 | c | Sodium Extra render.entity.MixinLivingEntityRenderer injects shouldShowName HEAD: coexist | listed: require=0 |
| LivingEntitySlipperinessHookMixin | LivingEntity | WrapOperation travel@INVOKE(BlockState) req1(default) | d | none (vanilla method inject; hook for a coremod, require=0 by design) | unchanged |
| LivingEntityTravelMixin | LivingEntity | Inject travel@HEAD req1(default); Inject setSprinting@HEAD req0; Inject getCurrentSwingDuration@RETURN req0 | c | none found | listed: require=0 |
| LivingEntityUseDurationHookMixin | LivingEntity | WrapOperation getTicksUsingItem@INVOKE(ItemStack) req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| LivingRenderPoseHookMixin1710 | LivingEntityRenderer | WrapOperation render@INVOKE req0; Inject setupRotations@TAIL req0 | c | ModernFix bugfix.entity_pose_stack redirects the IEventBus.post call in render; Sodium Extra injects render: our WrapOperation wraps setupAnim, a different call | listed: require=0 |
| LoomLayersHookMixin | LoomMenu | WrapOperation slotsChanged@INVOKE(List) req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| LoomScreenLayersHookMixin | LoomScreen | ModifyExpressionValue containerChanged@INVOKE(List.size) req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| MappedRegistryIntrusiveHolderMixin | MappedRegistry | WrapOperation createIntrusiveHolder@INVOKE(MappedRegistry) req0 | c | ModernFix perf.compact_mojang_registries.MappedRegistryMixin injects the constructor RETURN and replaces storage maps; ours wraps the validateWrite call in createIntrusiveHolder and names no field | listed: require=0 |
| MappedRegistryLazyViewMixin | MappedRegistry | Inject getKey@HEAD req0 | c | same ModernFix MappedRegistry mixin: no common injection point; ours injects getKey(Object) HEAD | listed: require=0 |
| MinecraftAttackMixin | Minecraft | Inject startAttack@HEAD req0; Inject continueAttack@HEAD req0; ModifyExpressionValue (was ModifyConstant) startUseItem@CONSTANT req0 | c | none found | listed: require=0 |
| MobAiHookMixin | Mob | Inject serverAiStep@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| MouseTurnHookMixin | MouseHandler | Inject turnPlayer@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| MultiNoiseBiomeSourceAccessor | MultiNoiseBiomeSource | (adds members / accessors only: I:parameters) | d | C2ME access.IMultiNoiseBiomeSource: a second invoker accessor on the same class (no conflict) | unchanged |
| MultiNoiseBiomeSourceLegacyBiomeMixin | MultiNoiseBiomeSource | Inject getNoiseBiome@HEAD req1(default) | d | none found | unchanged |
| MultiPlayerGameModeMixin | MultiPlayerGameMode | Inject destroyBlock@HEAD req0 | c | none found | listed: require=0 |
| NearestTargetPlayerHookMixin | NearestAttackableTargetGoal | Inject findTarget@TAIL req0 / shadows: targetType, target | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| NonNullListClearMixin | NonNullList | Inject clear@HEAD req0 / shadows: list, defaultValue | c | none found | listed: require=0 |
| OptionsScreenLegacySettingsMixin | OptionsScreen | Inject init@INVOKE(HeaderAndFooterLayout) req1(default) | d | Sodium features.gui.hooks.settings.OptionsScreenMixin injects the video-settings button lambda (HEAD); ours injects init at the visitWidgets call and captures the RowHelper local | unchanged |
| OversizedCraftingMenuMixin | AbstractContainerMenu | Inject moveItemStackTo@RETURN req1(default); Inject doClick@HEAD req1(default) / shadows: moveItemStackTo, resetQuickCraft | d | none found | unchanged |
| ParrotTextureHookMixin | ParrotRenderer | Inject getVariantTexture@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| PlacedFeatureOreGateMixin | PlacedFeature | Inject placeWithBiomeCheck@HEAD req1(default) | d | none | unchanged |
| PlayerAttackHookMixin | Player | WrapOperation attack@INVOKE(Entity) req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| PlayerBlockReachHookMixin | Player | Inject blockInteractionRange@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| PlayerClassTravelB173Mixin | LivingEntity | Inject travel@HEAD req1(default) | d | none found | unchanged |
| PlayerDistancePredicateB173Mixin | Entity | Inject distanceToSqr@RETURN req1(default) | d | none found | unchanged |
| PlayerEntityReachHookMixin | Player | Inject entityInteractionRange@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| PlayerExhaustionHookMixin | Player | ModifyArg jumpFromGround@INVOKE req0; ModifyArg jumpFromGround@INVOKE req0; ModifyArg attack@INVOKE req0; ModifyArg actuallyHurt@INVOKE req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| PlayerFoodOwnerMixin | Player | Inject <init>@TAIL req0 / shadows: foodData | c | none found | listed: require=0 |
| PlayerHurtSoundHookMixin | Player | Inject getHurtSound@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| PlayerHelmetDamageHookMixin | Player | ModifyVariable hurtHelmet@HEAD argsOnly req0 | c | none (vanilla method modify; hook for a coremod, require=0 by design) | listed: require=0 |
| GuiSleepTimerSwapMixin | Gui | WrapOperation renderSleepOverlay LocalPlayer.getSleepTimer ordinal 0 req0 | c | none (class swap of a coremod: no-op unless a swap is listed; require=0 by design) | listed: require=0 |
| PlayerSwapAbstractClientMixin | AbstractClientPlayer | Inject isSpectator@HEAD req0; Inject getSkin@RETURN req0 | c | none (class swap of a coremod: no-op unless a swap is listed; require=0 by design) | listed: require=0 |
| PlayerSwapClientLevelMixin | ClientLevel | WrapOperation tickNonPassenger Entity.tick req0 | c | none (class swap of a coremod for non-player entities: no-op unless a swap is listed; require=0 by design) | listed: require=0 |
| PlayerSwapEntityMixin | Entity | Inject move@HEAD req0; Inject isShiftKeyDown@HEAD req0; Inject isEffectiveAi, getEyeHeight()F, setAsInsidePortal @HEAD req0 | c | none (class swap of a coremod: no-op unless a swap is listed; require=0 by design) | listed: require=0 |
| PlayerSwapLivingMixin | LivingEntity | Inject stopRiding@HEAD req0; Inject knockback@HEAD req0; Inject isInWall@HEAD req0; Inject getBedOrientation@HEAD req0; Inject travel, serverAiStep, jumpFromGround, onClimbable, tickEffects @HEAD req0; WrapOperation tick LivingEntity.aiStep req0 | c | none (class swap of a coremod: no-op unless a swap is listed; require=0 by design) | listed: require=0 |
| PlayerSwapLocalMixin | LocalPlayer | Inject tick, aiStep, rideTick, move, hurt, isShiftKeyDown, isEffectiveAi @HEAD req0 | c | none (class swap of a coremod: no-op unless a swap is listed; require=0 by design) | listed: require=0 |
| PlayerSwapMobHurtMixin | LivingEntity, AbstractHorse, Bat, Zombie, EnderMan, Ghast, Squid, IronGolem, Silverfish, WitherBoss, Wolf, Parrot, Guardian, Shulker | Inject hurt@HEAD req0 | c | none (class swap of a coremod for non-player entities: no-op unless a swap names a class other than a player's; require=0 by design) | listed: require=0 |
| PlayerSwapMobRideMixin | Entity, LivingEntity, AbstractSkeleton | Inject rideTick@HEAD req0 | c | none (class swap of a coremod for non-player entities; require=0 by design) | listed: require=0 |
| PlayerSwapPlayerMixin | Player | Inject tick, aiStep, serverAiStep, travel, jumpFromGround, rideTick, getMovementEmission, hurt, causeFoodExhaustion, getSleepTimer, stopSleepInBed @HEAD req0 | c | none (class swap of a coremod: no-op unless a swap is listed; require=0 by design) | listed: require=0 |
| PlayerSwapRemoteMixin | RemotePlayer | Inject tick, aiStep, hurt @HEAD req0 | c | none (class swap of a coremod: no-op unless a swap is listed; require=0 by design) | listed: require=0 |
| PlayerSwapRendererMixin | EntityRenderer | Inject getPackedLightCoords@HEAD req0 | c | none (class swap of a coremod: no-op unless a swap is listed; require=0 by design) | listed: require=0 |
| PlayerSwapServerLevelMixin | ServerLevel | WrapOperation tickNonPassenger Entity.tick req0 | c | none (class swap of a coremod for non-player entities: no-op unless a swap is listed; require=0 by design) | listed: require=0 |
| PlayerSwapServerMixin | ServerPlayer | Inject tick, travel, rideTick, stopRiding, hurt, stopSleepInBed, isSpectator, restoreFrom @HEAD req0 | c | none (class swap of a coremod: no-op unless a swap is listed; require=0 by design) | listed: require=0 |
| PlayerMovementExhaustionHookMixin | ServerPlayer | ModifyArg checkMovementStatistics@INVOKE req0; ModifyArg checkMovementStatistics@INVOKE req0; ModifyArg checkMovementStatistics@INVOKE req0; ModifyArg checkMovementStatistics@INVOKE req0; ModifyArg checkMovementStatistics@INVOKE req0; ModifyArg checkMovementStatistics@INVOKE req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| PlayerLivingUpdateMixin | Player | WrapOperation tick LivingEntity.tick (the super call) | c | none found (a player's 1.7.10/1.12.2 LivingUpdateEvent, posted after the player's own start of tick as they did; no-op without legacy handlers) | listed |
| PlayerStepSoundMixin | Player | Inject playStepSound@HEAD req0 | c | none found | listed: require=0 |
| PlayerWaterPredicateB173Mixin | Entity | Inject isInWater@RETURN req1(default) | d | none found | unchanged |
| PlayerWaterTravelB173Mixin | LivingEntity | ModifyExpressionValue travel@INVOKE(LivingEntity) req2 | d | none found | unchanged |
| PressurePlateEntitiesHookMixin | BasePressurePlateBlock | Inject getEntityCount@HEAD req0; Inject tick@TAIL req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| RecipeManagerContextMixin | RecipeManager | Inject apply@HEAD req0 / shadows: registries | c | ModernFix perf.datapack_reload_exceptions redirects a call inside RecipeManager.apply; ours injects HEAD of apply | listed: require=0 |
| RegistryLegacyNamesMixin | Registry | Inject byNameCodec@HEAD req0; Inject holderByNameCodec@HEAD req0 | c | none found | listed: require=0 |
| ScreenEffectOverlayHookMixin | ScreenEffectRenderer | Inject renderScreenEffect@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| ServerLevelBlockFamilyMixin | ServerLevel | WrapOperation tickBlock@INVOKE(BlockState) req1(default); WrapOperation doBlockEvent@INVOKE(BlockState) req1(default) | d | C2ME opts-scheduling MixinServerWorld injects tickBlock/tickFluid RETURN; ours wraps the BlockState.is call: disjoint | unchanged |
| ServerLevelNeighborHookMixin | ServerLevel | Inject updateNeighborsAt@HEAD req0; Inject updateNeighborsAt@TAIL req0; Inject neighborChanged@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| ServerLevelSleepHookMixin | ServerLevel | WrapOperation tick@INVOKE(SleepStatus) req0; WrapOperation tick@INVOKE(SleepStatus) req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| ServerLevelWakeHookMixin | ServerLevel | Inject wakeUpAllPlayers@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| ServerLevelWeatherHookMixin | ServerLevel | Inject advanceWeatherCycle@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| ServerSprintHookMixin | ServerGamePacketListenerImpl | Inject handlePlayerCommand@INVOKE(ServerPlayer) req0 / shadows: player | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| ShoulderParrotTextureHookMixin | ParrotOnShoulderLayer | Inject render@HEAD req0; Inject render@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| ShulkerBoxEntityInsertHookMixin | ShulkerBoxBlockEntity | Inject canPlaceItemThroughFace@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| ShulkerBoxInsertHookMixin | ShulkerBoxSlot | Inject mayPlace@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| SignalGetterHookMixin | SignalGetter | Inject hasNeighborSignal@RETURN req0; Inject getSignal@HEAD req0; Inject getDirectSignal@HEAD req0; Inject getSignal@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| SlabBoundsHook1710Mixin | SlabBlock | ModifyReturnValue getShape@RETURN req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| SlimeChunkHookMixin | Slime | Inject checkSlimeSpawnRules@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| StateHolderPropertyEqualsMixin | StateHolder | Inject getValue@NEW(IllegalArgumentException) req0; Inject setValue@NEW(IllegalArgumentException) req0; Inject getOptionalValue@RETURN req0; Inject trySetValue@RETURN req0; Inject hasProperty@RETURN req0 | c | FerriteCore FastMapStateHolderMixin: Redirect Table.get in setValue/trySetValue, Overwrite populateNeighbours, Shadow values/neighbours (retyped). Ours inject at NEW IllegalArgumentException / RETURN and use only getProperties()/getValue(k)/setValue(k,v): no shadow, no handler type tied to the retyped fields. ModernFix perf.mojang_registry_size injects populateNeighbours RETURN (irrelevant) | already rewritten (FerriteCore boot crash); verified no remaining retyped member |
| SynchedEntityDataBuilderMixin | Builder | Inject build@HEAD req0 / shadows: entity, itemsById | c | no perf mod targets SynchedEntityData(.Builder) (name clash with ModernFix AttributeSupplier.Builder / FerriteCore Multipart builders in a name-only match) | listed: require=0 |
| SynchedEntityDataDefineIdMixin | SynchedEntityData | Inject defineId@RETURN req0 | c | none found | listed: require=0 |
| TargetingCandidatesHookMixin | TargetingConditions | Inject test@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| TargetingConditionsMixin | TargetingConditions | Inject test@HEAD req0 | c | none found | listed: require=0 |
| TargetingHiddenHookMixin | TargetingConditions | Inject test@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| TrackedEntityRangeHookMixin | ChunkMap$TrackedEntity | ModifyArg getEffectiveRange@INVOKE(ChunkMap$TrackedEntity) req0; ModifyArg updatePlayer@INVOKE(Math) req0 / shadows: entity | c | no perf mod targets ChunkMap$TrackedEntity (C2ME touches ChunkMap, its distance manager and ServerChunkCache only) | listed: require=0 |
| TranslatableArgumentsMixin | TranslatableContents | ModifyVariable <init>@HEAD req0 | c | none found | listed: require=0 |
| TrapDoorNeighborHook1710Mixin | TrapDoorBlock | Inject neighborChanged@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| TreeGrowerLegacyMixin | TreeGrower | Inject getConfiguredFeature@HEAD req0 | c | none found | listed: require=0 |
| TrunkPlacerGroundHookMixin | TrunkPlacer | Inject setDirtAt@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| UnloadedChunkSlowFallHookMixin | LivingEntity | ModifyExpressionValue travel@INVOKE(Level) req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| Varint21FrameDecoderMixin | Varint21FrameDecoder | ModifyExpressionValue (was ModifyConstant) copyVarint@CONSTANT req0; ModifyExpressionValue (was ModifyConstant) <init>@CONSTANT req0 | c | none found | listed: require=0 |
| Varint21LengthFieldPrependerMixin | Varint21LengthFieldPrepender | ModifyExpressionValue (was ModifyConstant) encode@CONSTANT req0 | c | none found | listed: require=0 |
| VehicleDestroyedHookMixin | VehicleEntity | Inject destroy@TAIL req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| WitherBlockHookMixin | WitherBoss | Inject canDestroy@HEAD req0 | c | none (vanilla method inject; hook for a coremod, require=0 by design) | listed: require=0 |
| compat/ArchitecturyEventImplMixin | EventFactory$EventImpl | WrapOperation (was Redirect) <init>@NEW(ArrayList) req0 | b | not in the perf set | converted to @WrapOperation (same behaviour) |
| compat/MoreCullingDynamicShapeMixin | MoreCulling CullingUtils | Inject shouldDrawFace@HEAD cancellable req0 | d | only blocks whose shape depends on their place | new: such a block is asked at its position, as the game does |
| compat/AurorasIrisStateMixin | AHelpers | Inject areShadersEnabled@HEAD req0 | d | none found | unchanged |
| compat/BetweenlandsShadowFrameMixin | The Betweenlands RenderUtils | Inject getFrameCounter@RETURN cancellable req0 | d | only with an Iris shader pack | new: its once-per-frame mobs are drawn beside the shadow map too |
| compat/HbmTagStackDisplayMixin | RecipesCommon$TagStack | WrapOperation (was Redirect) getDisplayStacks@INVOKE(DefaultedRegistry) req0 | b | not in the perf set | converted to @WrapOperation (same behaviour) |
| compat/KubeJSBlockBuilderLegacyAliasesMixin | BlockBuilder |  | d | none found | unchanged |
| compat/KubeJSBlockEntityLegacyInventoryMixin | BlockEntityInfo |  | d | none found | unchanged |
| compat/KubeJSBlockEntityTickLegacyViewMixin | BlockEntityTickKubeEvent |  | d | none found | unchanged |
| compat/KubeJSItemBuilderLegacyGlowMixin | ItemBuilder |  | d | none found | unchanged |
| compat/KubeJSItemModificationLegacyBuilderMixin | ItemModificationKubeEvent$ItemModifications |  | d | none found | unchanged |
| compat/KubeJSKeybindLegacyMappingMixin | KeybindRegistryKubeEvent | Inject build@RETURN req1(default) | d | none found | unchanged |
| compat/RocketnauticsStarPlasmaMixin | SkyHandler | Inject ensureStarPlasmaTexture@HEAD req0 / shadows: STAR_PLASMA_TEXTURE_ID | d | none found | unchanged |
| perf/BlockSlotMixin | Block |  | d | none found | unchanged |
| perf/BlockStateSlotMixin | BlockStateBase |  | d | FerriteCore BlockStateBaseMixin/BlockStateCacheMixin and ModernFix reduce_blockstate_cache_rebuilds touch BlockStateBase: our mixin only adds a @Unique int field | unchanged |
| perf/EntitySlotMixin | Entity |  | d | none found | unchanged |
| perf/ItemSlotMixin | Item |  | d | none found | unchanged |
| perf/LevelChunkStaticTickerMixin | LevelChunk | WrapOperation updateBlockEntityTicker@INVOKE req0 | d | wraps BlockState.getTicker inside LevelChunk.updateBlockEntityTicker; no perf mod in run-perfmods touches it (Lithium, not available here, is the known one; its javadoc says why it is a WrapOperation) | unchanged |
| perf/LevelSlotMixin | Level |  | d | none found | unchanged |
