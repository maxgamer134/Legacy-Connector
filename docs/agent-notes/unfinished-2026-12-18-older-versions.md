# Older versions: gap survey and fixes (2026-12-18)

Lane: the legacy versions no other lane covers right now: 1.6.4, 1.5.2, 1.4.7, 1.2.5, 1.11.2, 1.7.2, 1.18.2, Beta 1.7.3 (roadmap order).
Branch `claude/older-versions-gaps-9c0e9a`. Nothing in this note was checked in a game client unless it says so.

## Test jars used (gitignored, never committed)

The jar folders the suites name (`test-mods-164`, `-152`, `-147`, `-172`, `-1112`, `-b173`, `test-mods-mcarchive`) were not on this machine.
Fresh sets were fetched for this survey (H:, outside the repository):

- 1.7.2 and 1.11.2: `tools/compat/fetch_probe_mods.py <mc> <dir> --limit 60` (Modrinth, most downloaded Forge projects + their dependencies),
  plus the 1.7.2 suite's own projects by slug. Altimit Mine (in the `mc172` suite) is no longer on Modrinth.
- 1.6.4, 1.5.2, 1.4.7, 1.2.5, b1.7.3: `tools/compat/fetch_mcarchive_mods.py` (MCArchive, all 222 archived mods, one file per mod and version).
- 1.18.2: the ATM 7 set (338 jars) already on H:.

`tools/dev/verify.sh` finds them with `JAR_ROOT=<folder with junctions named like the main checkout's jar folders>`.

## Shared defects found by the survey (fixed on this branch)

- **In-place pipeline hang (1.16.5 to 1.20.1, every lane).** `forward/1.18.2/lib-classes.tsv` renames Architectury's
  `dev/architectury/core/RegistryEntry` onto `java/lang/Object`. The peer scan then recorded a "peer" `java/lang/Object` whose super class is
  itself, and `Mc1201Hierarchy.declaredByModOrPeer` / `inheritsEntityData` looped forever (`gap1182` over ATM 7 hung for 25+ minutes, all
  translate threads in that loop; a game launch with such a jar would hang the same way). The same bogus peer took `java/lang/Object` out of
  `minecraftAncestors`, so every `java/lang/Object` row of the 1.18.2 call tables (`getRegistryName`, `setRegistryName`) stopped matching.
  Fix: `PeerClasses.renamedOntoJdk` (no peer is recorded for a class renamed onto a JDK class; also in `Forge1201Transformer.nestedPeers`), and
  both walks are bounded like the others. Tests: `PeerClassesJdkTest`.
- **1.11.2 mod sets crashed the whole translation.** `LegacyJarTransformer` built the "bridge methods" note from `version.forward()`, which is
  null for 1.12.2 (the host version of a 1.11.2 jar): an NPE for every 1.11.2 jar with a bridge method, which failed the mod set (the
  probe and the game). Fix: `LegacyJarTransformer.bridgeNote` (names the source version). Test: `BridgeNoteTest`.

## Gap lists (ranked by jars affected)

Probe = `tools/compat/probe.py <dir> --mc <v> --dry-run` over the fresh jar sets (offline linking; nothing here is a game test).
"stubbed" = a reference resolved to a stand-in that does nothing; "missing" = unresolved. Note: `--mc 1.7.10` leaves `.zip` mods out; the
1.6.4 to Beta folders must be probed with their own `--mc` (the first round here was not; the counts below are the second round, zips included).

Overall, offline: 1.6.4 30 of 41 legacy files link, 1.5.2 26 of 33, 1.4.7 34 of 41, 1.2.5 31 of 34 (+11 server builds skipped),
Beta 46 of 58 (+8 skipped), 1.7.2 47 of 48, 1.11.2 46 of 57 (before this branch's fixes), 1.18.2 145 of 325. Almost every remaining
"unresolved" of 1.2.5 to 1.6.4 is a mod built against another version of a mod it depends on (the archive pairs them badly), not a layer gap.

### 1.6.4 (45 files: 30 link, 4 unresolved, 4 missing dependency, 3 other version, 4 not legacy)

The unresolved ones are mod-against-mod version mismatches in the archive, not layer gaps: Applied Energistics rv12 (IC2 and MFR APIs of other builds), DartCraft 0.2.07 calls BuildCraft
`Utils.getPipeFloorOf` (not in the BuildCraft present), LogisticsPipes 0.7.4 reads a Thermal Expansion field, the Forge universal jar itself
was in the folder. Thermal Expansion 3.0.0.2 needs another CoFH Core than the archive's 2.0.0.b7 (60 missing members).
Layer gaps by jars (stubs and audit):
1. `Entity.getShadowSize()` overridden, never called (6; also 8 in 1.7.2 and 1.7.10 jars): the shadow size of mod entities is ignored.
2. `Container.retrySlotClick` overridden, never called (5): shift-click retries of mod containers.
3. `Item.getShareTag()` overridden, never called (5): items that keep their NBT off the client.
4. CodeChickenLib 1.6.4 render API: `CCRenderState.useNormals`, `useModelColours`, `CCModel.render(..., IUVTransformation, ...)`,
   `IconTransformation`, `RayTracer.retraceBlock` (2-3 each; Forge Multipart family).
5. `WorldChunkManager.getRainfall` / `findBiomePosition` overridden, never called (3).
6. `EntityLivingBase.getDropItemId` (6) and `Block.getBlockTexture(IBlockAccess,IIII)I` (1.4.7, 6) are audit false positives: bridge methods
   exist (`forward/1.6.4`, `forward/1.4.7`), the audit does not see them. To allowlist.

### 1.5.2 (39 files: 26 link, 2 unresolved, 3 missing dependency, 2 skipped, 6 not legacy) and 1.4.7 (48: 34 link, 4 unresolved, 3 missing dependency, 7 not legacy)

1.5.2 unresolved: Elemental Creepers for 1.5.**1** (recognised as 1.6.4: 1.5.1's obfuscation is not supported, a mis-detection rather than a gap)
and the Forge universal zip. 1.4.7 unresolved: Thermal Expansion 2.2.2.2 (another CoFH build), Tropicraft and CoroAI for 1.4.6, the Forge zip.

No unresolved layer symbols. Single-jar stubs only: `ItemTool.damageVsEntity` (int field), `LivingAttackEvent.ammount`, `BlockRailBase$Rail`
/ `RailLogic` (1.4.7 rail shape), `DamageSource.explosion2`, `ItemBucket.tryPlaceContainedLiquid(World,DDDIII)`, Forestry API members of other
Forestry versions. Audit: `MinecraftForgeClient.preloadTexture` empty (6, harmless: 1.4.7 texture sheets are loaded on use),
`Entity.getTexture()` overridden never called (2, 1.4.7 entity texture path), `Block.getBlockBrightness` (2).

### 1.2.5 (60 files: 31 link, 3 unresolved, 11 skipped server builds, 15 not legacy)

Unresolved: Forestry client 1.4.8.6 (its own `BeeGenome` constructors of another build), IC2 client 1.103 (BuildCraft 2.x
`DefaultProps.TEXTURE_TRIGGERS`, `LiquidData`), LogisticsPipes client 0.4.1 (BuildCraft 2.x internals, 25). All three are built against
mod versions the archive does not pair with them. Audit: `BaseMod.load`/`modsLoaded`/`addRenderer` override-shim-only (34/12/10) are the
ModLoader entry points the layer calls by reflection (allowlist candidates), `getBlockTextureFromSideAndMetadata` (16) bridged.

### 1.7.2 (66 jars: 47 link, 1 missing dependency, 18 not legacy)

Stubs: `ScaledResolution(GameSettings, int, int)` (1.7.2's constructor; added on this branch) and CodeChickenCore 1.7.2's
`codechicken.lib.asm` (needs the CCL of its own build). Audit as 1.7.10 (`getShadowSize` 8).

### 1.11.2 (61 jars: 46 link, 3 unresolved, 4 missing dependency, 4 obsolete, 4 not legacy)

Unresolved: CodeChickenLib 1.11.2 (netty 4.0 `ByteBuf.forEachByte(ByteBufProcessor)`, 4 members; 1.21's netty 4.1 only has `ByteProcessor`),
Draconic Evolution (Brandon's Core against the CoFH `IEnergyHandler` of another build), ReplayMod (mixin into `Minecraft`).
Ranked gaps (jars):
1. Achievements (6 jars, Botania 21 call sites; 5 verify failures "Achievement is not assignable to StatBase"): 1.12 removed them, the
   synthesizer made empty classes. **Fixed on this branch** (see below).
2. `ShapedOreRecipe(ItemStack, Object...)` (14) and `ShapelessOreRecipe` (8): adapted constructors (null group), functional.
3. `ShapedRecipes.recipeItems` as `ItemStack[]` (9): 1.12 holds `NonNullList<Ingredient>`.
4. Old-signature calls: `GuiButton.drawButton(Minecraft,II)` (7), `Item.getSubItems(Item,...)` (7), `Item/ItemBlock/ItemTool/ItemArmor/Block.addInformation(..., EntityPlayer, List, boolean)`
   (7+3+2+2+4), `ItemStack.getTooltip(EntityPlayer, boolean)` (6), `Entity.getBrightness(float)` (3), `moveRelative(FFF)` (3). **Fixed on this branch.**
5. `ShapedOreRecipe.getInput()` as `Object[]` (7), `ShapelessOreRecipe.getInput()` (5), `IRecipe.getRecipeSize()` (3+2).
6. `Items.ENCHANTED_BOOK` typed `ItemEnchantedBook` (7; 1.12 typed it `Item`).
7. `EntityDragonPart` (renamed `MultiPartEntityPart` in 1.12; verify failure "not an Entity"). **Fixed on this branch** (class rename).
8. `ForgeEventFactory.onPlayerBlockPlace(EntityPlayer, BlockSnapshot, EnumFacing)` (3), `ItemTool.getToolMaterial()` (3),
   `EnumDyeColor.getMapColor()` (3), `GameData.getItemRegistry()` (3), `AttachCapabilitiesEvent$Entity` (3).
9. Verify failures, one jar each: CoFH `IEnergyTransport$InterfaceType` not an enum, Quark item frame renderers, Botania `GuiAchievementsHacky`.

### Beta 1.7.3 (62 files: 46 link, 4 unresolved, 8 skipped, 4 not legacy)

Unresolved: Aether (SAPI `reachAdd`), Mo' Creatures 2.12.2 (GuiAPI widgets of another GuiAPI build), "multiversion", Smoking Chimney. The top
"stubbed" entries (`Item.DYE` 15, `Item.IRON_INGOT` 15, `Block.FIRE` 14, ...) are vanilla constants `VanillaB173.resolveStatic` serves at runtime
(probe false positives). Audit: `Block.getTickRate` / `Feature.generate` overridden, never called (6 each), to check one family at a time.
The Beta archive audit (`tools/dev/audit_b173_archive.py`) needs the vanilla b1.7.3 client and server jars under `build/devtools/b1.7.3`
(`tools/fetch_devtools.sh`: Mojang, Betacraft and a third-party Maven), which this run did not download without an OK. The probe above is a link
survey only: the contributor rules establish Beta compatibility one mod or family at a time (`tools/dev/test_b173_one.py`), never from a combined set.

### 1.18.2 (ATM 7, 338 jars, 325 with code, `gap1182` + `tools/compat/link_rate_1192.py`)

Before the peer fix (the run that hung, finished with only the loop guard): 100 link (30.8%), `getRegistryName`/`setRegistryName` unresolved in
up to 96 jars. With the fix: **145 link (44.6%)** (135 fully + 10 except other mods' code); layer gaps 35 symbols in 40 jars.
Ranked by jars (`tools/compat/gap_survey_rank.py`):
1. `Options` fields (41 jars; alone blocks 4: Waystones, Iron Chests, Travel Anchors, MoreOverlays): `graphicsMode` (9), `guiScale` (7), `particles` (7), ...
   1.19 turned them into `OptionInstance`s.
2. `LootTable.getRandomItems(LootContext)` (22; alone blocks Silent Lib, Valhelsia Core).
3. Client model API of Forge 40: `RenderProperties` (19), `BakedQuadBuilder` (16), `PerspectiveMapWrapper` / `IVertexConsumer` (12),
   `BakedModel.handlePerspective` (12), `ModelEvent$BakingCompleted.getModelLoader` (12), `CompositeModelState` (10), `BakedItemModel`, `BlockModelConfiguration` (6).
4. `AbstractTickableSoundInstance(SoundEvent, SoundSource)` (13; 1.19 added the `RandomSource`), `SimpleSoundInstance` (13).
5. `ItemUsedOnBlockTrigger` (11; 1.19.2 renamed it `ItemInteractWithBlockTrigger`), `Level.<init>` (11), `Minecraft.getItemInHandRenderer` (11),
   `IClientItemExtensions.getItemStackRenderer` (11), `GameEvent` (11), `Style.setUnderlined` (8), `LocalPlayer.chat(String)` (8),
   `FriendlyByteBuf.writeCollection/readList` (8/7), `PlayerEvent$BreakSpeed.getPos` (8), `ICondition$IContext.getTag` (8).
Full ranking: `gap_survey_rank.py` over the detail file (H:, not committed).

Cause of many of these: 78 of the unresolved symbols (287 jar x symbol) already have exact rows in stage A1 (`forward/1.16.5/mc-calls.tsv`,
`mc-bridges.tsv`): API that lasted from 1.16 to 1.18 and changed in 1.19 or later, which only 1.16.5 jars pass. Those rows (helpers of
`v1_16_5`, host types only) are now in stage B too, with the `Options` field rows: **165 link (50.8%)**, all 78 resolved. Next: the Forge 40
client model API (item 3), `Level.<init>`, `GameEvent`, `IClientItemExtensions.getItemStackRenderer`, `FriendlyByteBuf.writeCollection/readList`.
`ItemUsedOnBlockTrigger` got a stage B rename (not measured yet). Follow-up for the 1.19.2 lane: rows such as `getRandomItems(LootContext)` are
1.19.2 API too and may be missing from stage C.

## Regression suites run on this branch (2026-12-18, `tools/dev/verify.sh`, one server at a time)

| suite | result | notes |
|---|---|---|
| mc1112 | NEW (no baseline) | 8 mods, 0 failed, 449 blocks, 1544 items, 962/962 placed, 8/8 entities (before the IRecipe registry members: 2 failed) |
| botania1122 | FAIL vs baseline | 713 items / 19 entities / 235 blocks against 751 / 23 / 236 of 2026-11-24; two other worktrees without this branch measured the same 713 / 19 / 235 today: baseline drift, not this branch |
| mc125 | same counts as baseline | content 7 items, 15 entities, 15 alive |
| fam147bc | PASS | |
| fam164ae | FAIL vs baseline, **pre-existing** | Applied Energistics rv12 (`appeng-rv12-a-mc162.zip`, the only rv12 build; CurseForge lists rv13/rv14 only): `load()` runs (init phase 109 ms, no error) yet the statics it sets (`appeng.api.Blocks.blkQuartzGlass`, `AEGenericTick_server`) are null in postInit (NPE in `AERecipes.AddQuartzTools`). Identical numbers at the branch point a1732e260: not this branch. Cause open. |
| fam152bc | FAIL vs baseline, **pre-existing** | BuildCraft 1.5.2 3.7.3 (fetched with `tools/compat/fetch_curseforge.py`): BuildCraft Energy stops in preInit on a numeric id clash (`BuildCraftEnergy.preInit:119`). Identical at a1732e260. |
| mekanism1122 | PASS | Mekanism 9.8.3 (fetched) |
| smoke-small1122 | NEW (no baseline) | 0 failed, 916/916 placed, 18 entities ok |
| mc172 | SKIP | AltimitmineMod: no longer on Modrinth or CurseForge |

No baseline was written (mc1112 has none yet: `tools/dev/verify.sh --update mc1112` on master with the suite's jars).
