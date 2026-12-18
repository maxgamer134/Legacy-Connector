# Estimate: legacy 1.16.5 Forge mods on NeoForge 1.21.1

Research note, 2026-11-24; **gap list re-measured 2026-12-17** (next section). Stage A1 (1.16.5 to 1.17.1) is under way. What is built is on [Legacy-1.16.5](Legacy-1.16.5.md).
The plan ([1.16 to 1.19 plan](Legacy-1.16-1.19-Plan.md)) calls it stage A (1.16.5 to 1.18.2), "largest; three eras in one". Back to [Home](Home.md).

The first section lists the gaps that remain on 2026-12-17, measured offline with the current layer. Section 1 onwards keeps the scoping measurement of 2026-11-24 (no translation,
442 jars, every symbol walked along 1.16.5 to 1.18.2 to 1.19.2 to 1.20.1), which the plan and the effort figures were based on.
Data of the scoping run: `tools/dev/agent-tasks/1.16.5-symbols.md` (top 300 symbols), `1.16.5-gap-jars.tsv` (per jar), `1.16.5-gap-summary.txt` (all counts).

## Gaps left on 2026-12-17

Offline only. No game client was started, no server was started for this survey, and no downloaded jar was executed. "Link" means the same as on the other estimate pages: after the real
translation (`./gradlew gap1165 -Pgap.translate=true`, i.e. `Forge1201Transformer` with stages A1, A2, B, C and D), no Minecraft/Forge symbol a jar references is missing from
Minecraft 1.21.1 + NeoForge 21.1.268 + the layer. Linking says nothing about behaviour.

### How 1.16.5 plugs in (as built)

A 1.16.5 jar is a SOURCE version on the in-place Forge pipeline, like 1.18.2 and 1.19.2: `Mc1165Jars` recognises it (asked before `Mc1171Jars`), `LegacyJar.version` stays `V1_20_1`
and `sourceVersion` is `V1_16_5`. The pipeline differs from 1.18.2 in three ways:

1. **A name step first.** Forge 36 jars carry MCP class names and SRG member ids (`func_`/`field_`). The default build table `:loader:genSrgMojang1165` (MCPConfig's `joined.tsrg` joined
   with Mojang's official 1.16.5 names, never committed) turns them into Mojang 1.16.5 names before any forward stage. 1.18.2 jars already ship Mojang-named classes and `m_` ids.
2. **Two forward stages more.** The chain is A1 (1.16.5 to 1.17.1, `forward/1.16.5/`), then A2 (1.17.1 to 1.18.2, `forward/1.17.1/`), then the stages 1.18.2 jars use: B
   (`forward/1.18.2/`), C (`forward/1.19.2/`), D (1.20.1 to NeoForge 1.21.1). A 1.18.2 jar starts at B.
3. **Object-model passes only A1 has.** `BlockEntity1165Pass` (position and state for 1.17's block entity constructor, `EntityBlock` factories, tickers),
   `RendererContext1165Pass` (renderer constructors take 1.17's context), `CapabilityInjectPass` (`@CapabilityInject`, A1 and A2) and `StageInterfaces` (`BlockEntityRenderer` became an interface).

What 1.16.5 needs that 1.18.2 does not: Forge 36's `fml.*` package layout (rows map straight to the Forge 38 to 40 names), 1.16 world generation (decorators, surface builders, the
biome layer system), fixed-function rendering and code-built model parts, the Forge 36 model and vertex API, and the 1.16 language providers (Scorge, Kotori's Scala).

### Link numbers now

Update (same day, after the world generation work of steps 4 and 6, see [Legacy-1.16.5](Legacy-1.16.5.md)): ATM 6 **117 of 342 (34.2%)**, Modrinth top 400 **179 of 438 (40.9%)**. The 1.16 biome layer system stays unsupported (soft links, one report line per symbol).

Update (all five fix branches of 2026-12-17 merged: wide rows, Forge client, world generation, rendering, survey tooling; strict counting of
`link_rate_1192.py`, `-Pgap.heap=6g`): ATM 6 **128 of 342 (37.4%)**, Modrinth top 400 **201 of 439 (45.8%)**; with the counting of the table below
133 and 208. `gap_survey_rank.py`: 1,265 / 2,267 distinct Minecraft, Forge and layer symbols left, blocking 214 / 238 jars (235 / 266 before);
68 / 65 of those jars miss symbols of one owner class only. Largest areas left (jars, ATM 6 / Modrinth): other Minecraft 125 / 146, rendering and client
106 / 132, level/chunk/server 105 / 126, Forge API 71 / 58, layer stand-ins 61 / 81, world generation 42 / 68. Top owner classes: `BlockState`
(26 / 22 jars), `MissingMappings1182` (10 / 21), `Block` (12 / 18), `Item` (13 / 14), `ItemStack` (8 / 15). Still offline only: no client run.

Update (round 2 of the fix branches merged on top of `integration/all-lanes`; same counting): ATM 6 **134 of 343 (39.1%)**, Modrinth top 400 **214 of 441 (48.5%)**, no jar lost. The client with Botania, Patchouli and Curios reaches a world and crashes on Botania's end-portal render-type accessor mixin (removed list in 1.17). Mixin names left unresolved: 19 / 87 (37 / 137 before the descriptor fix). Details and the per-branch rows are on [Legacy-1.16.5](Legacy-1.16.5.md).

Update (descriptor class names and `MissingMappings1182`, see "Mixin targets" below; same jars and counting): ATM 6 **129 of 342** before and after (the re-run of
f857ae44f gave 129 here, not 128), Modrinth **201 to 205 of 439 (46.7%)**. No jar stops linking. The `MissingMappings1182` gaps are gone (10 ATM 6 and 21 Modrinth
jar x symbol); the 10 ATM 6 jars that used it are still blocked by other symbols, 4 Modrinth jars link now.

| Sample | Jars with code | Link fully | Link but for other mods/libraries | **Total** | Earlier figure |
|---|---|---|---|---|---|
| ATM 6 (`All the Mods 6`, 1.16.5, 350 jars, copied from a local pack) | 342 | 84 | 27 | **111 (32.5%)** | 101 of 349 (batch 11, [Legacy-1.16.5](Legacy-1.16.5.md)) |
| Modrinth top 400 content mods + required dependencies (`fetch_probe_mods.py 1.16.5 --limit 400 --content`, downloaded 2026-12-17, 443 jars) | 439 | 152 | 21 | **173 (39.4%)** | 24 of 439 raw on 2026-11-24; projected ceiling after stages A to C "about 110 (25%)" |

The jars of 2026-12-17 are a fresh download of the same query, so a few versions differ from the 2026-11-24 sample. The two rates are not comparable with the 2026-11-24 raw number
(that one had no translation); they are comparable with each other and with the ATM 6 rows on the status page.

Distinct unresolved Minecraft/Forge symbols after translation (jar x symbol counts in brackets):

| | ATM 6 | Modrinth top 400 |
|---|---|---|
| All | 1,578 (3,234) | 2,510 (4,967), Fabric intermediary symbols of 5 multi-loader jars left out |
| Without the jars no stage can take (Scorge and MCP-name leftovers, see "Language providers") | 1,265 | |
| Jars blocked by Minecraft/Forge symbols | 231 | 265 |
| ... of which the missing symbols sit in **one** owner class | 50 | 55 |
| ... in at most 3 owner classes | 114 | 115 |
| ... in at most 10 owner classes | 166 | 181 |
| Unresolved symbols inside mixin classes (bodies; injection targets: see "Mixin targets" below) | 18 | 177 |

Most of what is left is a long tail. About half the blocked jars miss symbols in no more than three classes.

The table counts like the survey did on 2026-12-17: a missing member of the layer's own stand-ins and facades (`legacyconnector/...`, `org/kylepitcock/...`) as "other mods", Fabric
intermediary references as missing Minecraft symbols (`link_rate_1192.py --legacy` reproduces it from the same detail files). Since then `link_rate_1192.py` counts layer gaps as
blocking and leaves intermediary references out (multi-loader jars run their Forge code only). Re-run of the same jars and code on 2026-12-17:

| Sample | Old counting (`--legacy`) | Layer gaps block | ... and intermediary left out (**current**) | Intermediary left out |
|---|---|---|---|---|
| ATM 6 | 111 (32.5%) | 107 (31.3%), 4 jars blocked only by a stand-in member | **107 (31.3%)** | 54 symbols in 2 jars, no jar changes |
| Modrinth top 400 | 173 (39.6%) | 168 (38.4%), 5 jars | **171 (39.1%)** | 538 symbols in 6 jars; 3 jars link once they are left out |

The Modrinth total is 437 jars with code in this re-run (439 above: two jars of the same download did not translate this time; the rates are within 0.3 points).

### Mixin targets (2026-12-17)

Offline, on the jars the translated survey kept (`-Pgap.translated.dir`): `./gradlew mixinCheck` reads every mixin config left after the transformer and checks each injection,
accessor, invoker, shadow and `@At` target name against NeoForge 21.1.268 (merged jar) plus the layer's classes; it adds the transformer's own drops (`mixin-dropped.txt`: what the
target proof of `Mixin1201` removed because the 1.21.1 target is gone or changed shape). Names only, no descriptors; nothing was run in a game.

| | ATM 6 | Modrinth top 400 |
|---|---|---|
| Jars with mixin configs | 82 | 157 |
| Mixin classes left after the transformer | 507 | 1,441 |
| Names checked | 591 | 1,858 |
| **Unresolved in 1.21.1** | **39** | **142** |
| ... MCP class names the translation left in `@At` targets, which the 1.16.5 name step would resolve | 19 | 59 |
| ... MCP class names left that stay unresolved after the name step | 4 | 22 |
| ... the jar's refmap would resolve | 0 | 1 |
| Jars with every remaining name resolved | 63 | 113 |
| Jars with an unresolved name | 19 | 44 |
| ... only MCP class names the name step would resolve | 10 | 15 |
| Dropped by the transformer: injections / injection points / whole mixin classes | 173 / 46 / 45 | 413 / 136 / 168 |
| Jars with drops | 66 | 117 |

Findings:

- **1.16 refmaps were not applied** (corrected in the third round, below). The name step renames the refmaps' SRG ids, but the annotations still carry the MCP names
  (`@Inject(method = "livingTick")`) and the later stages drop the refmap from the config, as they do for 1.17+ mods whose annotations already carry Mojang names. The
  target proof then dropped those injections as targets that do not exist, so the check above never saw them; "the refmap would resolve" counted only what was left.
- **`@At` targets kept MCP class names** (fixed the same day, below). `@At(target = "Lnet/minecraft/entity/LivingEntity;stopRiding()V")` (Cold Sweat) left the translation with the
  member renamed but the class still MCP's: `Mcp1165Names` found class tokens only when no letter preceded them, and a descriptor's `L` is a letter. 23 of the 39 ATM 6 and 81 of
  the 142 Modrinth unresolved names were this; for 10 and 15 jars it was the only gap. The same applied to descriptors inside refmaps, access transformers and other strings.
- The rest are real 1.17 to 1.21 changes the target proof did not catch (KubeJS, Quark, Ars Nouveau, Abnormals Core, Supplementaries, Origins), and accessors of the layer's own
  stand-ins (`RenderingRegistry1165.INSTANCE`, 2 Modrinth jars).
- The transformer already drops far more than is left: 173 injections and 45 whole mixin classes in 66 of 82 ATM 6 jars. Those parts of the mods do nothing; whether that matters
  is a run-time question (the degraded-behaviour summary lists them per mod).

#### After the descriptor fix (2026-12-17, second round)

`Mcp1165Names.CLASS_TOKEN` also accepts a class name after a descriptor's `L` when only array brackets and primitive letters stand between that `L` and a non-name
character (`Lnet/...;`, `(ILnet/...;[Lnet/...;)V`); a name glued to a word (`shadowLnet/...`) stays as it is (`Mcp1165DescriptorNamesTest`). Re-measured on the integration
branch (f857ae44f) with the same jars, before and after the fix:

| | ATM 6 before | ATM 6 after | Modrinth before | Modrinth after |
|---|---|---|---|---|
| Names checked | 576 | 620 | 1,812 | 1,946 |
| **Unresolved in 1.21.1** | **37** | **19** | **137** | **87** |
| ... MCP class names left | 23 | 0 | 77 | 3 |
| ... the jar's refmap would resolve | 0 | 1 | 1 | 8 |
| Jars with every name resolved | 63 | 72 | 113 | 127 |
| Jars with an unresolved name | 19 | 10 | 45 | 31 |
| Dropped by the transformer: injections / injection points / classes | 189 / 46 / 44 | 212 / 11 / 44 | 466 / 127 / 181 | 506 / 36 / 181 |

More names are checked because injection points that used to be dropped for an unknown class now reach the check. Some of them now fail the target proof for a real reason
(the method's 1.21.1 signature changed), so dropped injections go up while dropped injection points go down. The link survey sees the kept handlers' code: 4 new symbols in
3 Modrinth jars that were blocked before as well (`LecternBlock.tryPlaceBook`, `ServerChunkCache`/`ClientChunkCache.isEntityTickingChunk`, the Forge `Animation` class).
Access transformer lines with descriptors now keep their member (`EndDragonFight.findExitPortal` was dropped before). The 3 MCP names left are mixin target classes of
one jar (Armourer's Workshop) (not looked into yet).

#### Third round: refmaps, feature targets, exposed members (2026-12-17)

- **Refmaps applied.** `Mcp1165Names.applyRefmaps` (run by `renameJar` after the refmaps are renamed) puts each refmap value into the mixin's annotation string, as Mixin did
  when it loaded the mod in Forge 1.16.5: a `method` selector takes the value without its owner, an `@Accessor`/`@Invoker` value only the member name, an `@At` target the
  whole value (`Mcp1165RefmapTest`). Of the dropped injections of the baseline, 172 of 187 (ATM 6) and 405 of 459 (Modrinth) named a member the jar's refmap maps.
- **Feature targets.** 1.16 `Feature.place(ISeedReader, ChunkGenerator, Random, BlockPos, config)` is `place(FeaturePlaceContext)` since 1.17; `M` rows of
  `forward/1.20.1/mixin-targets.tsv` (group "1.16.5 mixin round 3") give the `@Inject` handlers of lakes, deltas, springs, trees, chorus plants and huge mushrooms a wrapper
  that reads the old arguments from the context (`MixinTargets1165`; a lake's single fluid comes from 1.18's fluid provider at the origin). 1.16 `renderSky(MatrixStack, float)`
  gets the view matrix as its stack. Botania's and MythicBotany's `@ModifyConstant`s in `renderSky` stay dropped (the wrapper serves `@Inject` handlers only).
- **Members the kept handlers use:** `LecternBlock.tryPlaceBook` without the entity, `isEntityTickingChunk` (asked of the level since 1.17), `Entity.setPosAndOldPos`, the
  spawn packet's packed `getyRot`/`getxRot`, Forge 36's `Animation` clock (`Animation1165`), Forge 36 `ScreenEvent.Render.Pre/Post(Screen, PoseStack, ...)` constructors
  (stage C rows, the graphics of the pose). A mixin accessor of a hand-listed stand-in field whose 1.21.1 type is the accessor's own (Forge 36's `List` of a loot pool's
  entries; 1.20.1 had an array) keeps the native field.

Measured on the integration branch (f644241ce) with the same jars (ATM 6: 343 with code; Modrinth `--limit 400 --content`, re-fetched: 441 with code), `-Pgap.heap=6g`:

| | ATM 6 before | ATM 6 after | Modrinth before | Modrinth after |
|---|---|---|---|---|
| Link, strict (fully + but for other mods) | 135 (114 + 21) | 135 (114 + 21) | 215 (188 + 27) | **217 (190 + 27)** |
| Names checked | 634 | 704 | 1,985 | 2,187 |
| Unresolved in 1.21.1 | 19 | 13 | 87 | 69 |
| Jars with every name resolved | 72 | 74 | 129 | 133 |
| Dropped by the transformer: injections / injection points / classes | 199 / 12 / 42 | **139 / 9 / 42** | 486 / 37 / 178 | **341 / 34 / 177** |
| Jars with drops | 64 | 54 | 115 | 110 |

No jar stops linking (Modrinth gains Netherite Horse Armor and WATUT). One symbol is new in both samples: Immersive Engineering's accessor of the hero gift map
(`HeroGiftsTask.GIFTS`, profession to a loot table id in 1.16, to a loot table key in 1.21.1) is dropped now that its target resolves, and its call site is left; the jar was
blocked before as well. The drops left are real signature changes spread thin (the top one, `renderLevel`, 5 jars, is hooked by `@Redirect`/`@ModifyVariable`, which the
wrapper does not serve; `ServerLevel.<init>` selected by name only, 4 jars; `ClientRecipeBook.getCategory`, 4 jars). Nothing was run in a game.

### Gap list by area

Areas are grouped by the owner class of the missing symbol. The two jar counts are ATM 6 / Modrinth. "Stage" names where the API changed. It comes from Minecraft's and Forge's version
history and is **inferred** unless the row cites a table or page. Example mods are jars from the samples that reference the symbol.

**Rendering and client (134 / 154 jars, 344 / 619 distinct symbols; the largest area).**

| Gap | Jars | Example mods | Notes |
|---|---|---|---|
| `Options` fields read directly: `renderDistance`, `guiScale`, `fov`, `particles`, `graphicsMode`, `mainHand`, `showSubtitles`; classes `Option`, `ProgressOption` | 36 / 48 (owner class) | Botania, Immersive Engineering, Mekanism, Xaero's Minimap, Pixelmon | 1.19 turned the fields into `OptionInstance` (stage B, inferred). Field reads need getter rewrites |
| `RenderSystem` fixed-function calls still unadapted: `popAttributes`, `assertThread(Supplier)`, `fogStart`/`fogEnd`, `setupNvFogDistance`, `ortho`, `blendColor`, `setupEndPortalTexGen` | 23 / 29 | Immersive Engineering, Psi, Mythic Botany, Eidolon | The colour, texture, matrix and lighting calls are adapted (A1); fog and attribute stack are not |
| `ModelBlockRenderer.renderModel/tesselateBlock` and `BlockRenderDispatcher.renderModel` with 1.16 arguments | 19 / 16, 11 / 7 | Immersive Engineering, AE2, Cooking for Blockheads, Framed Blocks, Mystical Agriculture | Forge's model data and render type arguments changed in 1.19 to 1.20 (inferred) |
| Vertex buffers and formats: `VertexFormat.setupBufferState(long)`, `VertexFormat(ImmutableList)`, `VertexBuffer.draw(Matrix4f, int)`, `MemoryTracker` | 11 / 13 (`VertexFormat`) | Botania, CodeChicken Lib, Draconic Evolution, Astral Sorcery | Mods that draw their own buffers. Needs a client to verify |
| Renderer and layer constructors that took the dispatcher or parent only: `MinecartRenderer` (7 in ATM 6), `TippableArrowRenderer` (4), `CustomHeadLayer(parent)` (4 / 11), `EntityRenderDispatcher.register` (4 / 8) | 4 to 7 / 8 to 11 | Botania, Goety, Vampirism, Alex's Mobs, Aquaculture | `RendererContext1165Pass` covers `super(manager)` in mod renderers, not these direct constructions |
| `ModelPart(Model)`, `ModelPart(int,int,int,int)` still unresolved | 6 / 16 (owner class) | AoA3, Draconic Evolution, Enigmatic Legacy, Custom Player Models | `Parts1165` adapts parts built in code. These references are left, probably from mod classes that *extend* `ModelRenderer` (a listed limit of `Parts1165`; **inferred**) |
| `RenderStateShard.TextureStateShard()` (1.16's "no texture") | 6 / 7 | Blood Magic, Botania, Immersive Engineering | Listed as not adapted on the status page |
| `Font(Function)`, `ItemRenderer(...)` constructors, `BlockModel(...)` constructor, `BakedModel.isLayered/isAmbientOcclusion(state)` | 5 each | Brandon's Core, Cucumber, Storage Drawers, Mekanism | Forge-patch members and constructors |
| `NarratorChatListener` | 4 / 13 | Pixelmon, Roughly Enough Items, Armor Poser | Replaced by `GameNarrator` in 1.19 (inferred) |
| `ClientLevel`, `Screen`, `EntityRenderDispatcher` members | 10 / 10, 7 / 11, 6 / 11 | | Long tail of small reshapes |

Update (later on 2026-12-17): the rows above, from `RenderSystem` to the `ClientLevel`/`Screen`/`EntityRenderDispatcher` members, now have stage A1 rows and helpers (`NarratorChatListener` and `Options` do not); see "Rendering leftovers" on [Legacy-1.16.5](Legacy-1.16.5.md). Distinct rendering symbols left in ATM 6 went from 528 to 279 (the rest are mostly Forge client model classes, the GUI utilities, and a few fixed-function calls left in ProjectRed and one 1.16.2 jar); ATM 6 links 113 of 342 (33.0%).

**Forge client model and GUI API (60 / 51 jars).** Forge 36 classes NeoForge no longer has, with no row or stand-in yet:
`PerspectiveMapWrapper` (12 / 12), `SimpleModelTransform` (11 / 11), `ModelTransformComposition` (7 / 9), `ItemLayerModel.getQuadsForSprite` (7), `BakedItemModel` (5),
`ItemMultiLayerBakedModel` (4), `OBJModel`/`OBJLoader` (3), `BlockModelConfiguration` (3), `ItemTextureQuadConverter` (3), `ISkyRenderHandler` (3: Astral Sorcery, RFTools Dimensions,
Twilight Forest), the GUI `Slider`/`Slider.ISlider` (9 / 11), `ScreenUtils.drawTexturedModalRect`/`drawHoveringText` (13 / 8), `ClientHooks.drawItemLayered` (3).
Mods: CodeChicken Lib, Immersive Engineering, Mantle, Tinkers' Construct, Botania, Mekanism, Thermal (cofh_core), Create, JEI 1.16, Refined Storage.

*Update (batch 13, [Legacy 1.16.5](Legacy-1.16.5.md)):* the model, GUI and event classes and members named here and in the event table below have stand-ins
or rows now, except `OBJModel`/`OBJLoader` (Immersive Engineering subclasses Forge 36's OBJ model internals: a port of the whole loader),
`BlockModelConfiguration`, `ItemLayerModel`'s constructor and `bake`, `QuadGatheringTransformer` and `NetworkRegistry.validateServerChannels`.
ATM 6 115 of 342 (strict 110), Modrinth 180 of 434 (strict 174); offline only.

**Forge events (78 / 87 jars).**

| Gap | Jars | Example mods |
|---|---|---|
| `ComputeFovModifierEvent.getEntity()` (Forge 36 `FOVUpdateEvent.getEntity`) | 6 / 14 | Brandon's Core, Cucumber, Tinkers' Construct, Goety |
| `ViewportEvent.FogDensity` used as a class (Forge 36 `EntityViewRenderEvent.FogDensity`) | 6 / 12 | Blood Magic, Create, Enigmatic Legacy |
| `PlaySoundEvent.setResultSound` | 7 / 10 | Immersive Engineering, Mekanism, Cyclic |
| `ModelEvent.BakingCompleted.getModelLoader()` typed as the `ForgeModelBakery` facade | 10 / 8 | Botania, CTM, Cooking for Blockheads |
| `GuiContainerEvent.DrawForeground/DrawBackground`, `InputUpdateEvent`, `RenderTooltipEvent.Pre/Color` constructors and getters | 5 to 7 each | Brandon's Core, JEI, Iceberg, Polymorph, Quark, Artifacts |
| `EventHooks` spawn and growth hooks with 1.16 arguments: `doSpecialSpawn`, `canEntitySpawn(Spawner)`, `saplingGrowTree`, `getItemBurnTime` | 20 / 15 (owner class) | Apotheosis, Botania, Cyclops Core, Biomes O' Plenty |
| `ProjectileImpactEvent.Arrow/Throwable`, `PlaySoundAtEntityEvent`, `EntityEvent.EnteringChunk`, `AnvilRepairEvent.getItemResult` | 3 to 6 each | Apotheosis, Cyclic, Caves and Cliffs, SecurityCraft |
| `ServerBossEvent.setPercent` | 6 / 12 | Botania, AoA3, DivineRPG, Ice and Fire |

**World generation (64 / 92 jars, 225 / 301 distinct symbols; the most occurrences per jar).**

| Gap | Jars | Example mods | Notes |
|---|---|---|---|
| `ChunkGenerator` height queries without a height accessor: `getBaseHeight`, `getFirstFreeHeight`, `getFirstOccupiedHeight`, `getBaseColumn`, `getSpawnHeight` | 20 / 39 (owner class) | AoA3, DivineRPG, When Dungeons Arise, YUNG's mods, Goety, AE2 | 1.17 added `LevelHeightAccessor`, 1.19 `RandomState` (inferred). Structure mods hit this most |
| Jigsaw and template structures: `JigsawPlacement.addPieces` (A2 stand-in signature), `TemplateStructurePiece(type, int)` and `(type, tag)`, `StructurePiece(type, int)`, `StructureTemplate.placeInWorld/placeInWorldChunk`, `StructurePlaceSettings` | 4 / 20, 7 / 11, 6 / 13 | When Dungeons Arise, DivineRPG, Tinkers' Construct, Astral Sorcery, Better Dungeons/Mineshafts/Strongholds | 1.18 pieces take a context. Structure spacing as 1.21 structure sets is an open item of the 1.16.5 lane |
| `FlatLevelGeneratorSettings.STRUCTURE_FEATURES` | 9 / 18 | YUNG's Better Dungeons/Mineshafts/Strongholds, Dungeon Crawl | Removed with structure sets in 1.18.2 (inferred) |
| `StructureManager.getStructureAt(pos, bool, StructureFeature1171)` | 7 / 12 | Bookshelf, YUNG's API, Cold Sweat, Goety | The A2 stand-in has no 1.21.1 call to map to |
| Biome API: `BiomeSource.getNoiseBiome(III)` returning a `Biome`, `Biome.getDepth/getScale`, removed `Biomes` keys (`MOUNTAINS`, `DESERT_HILLS`, `DEEP_WARM_OCEAN`, ...), `BiomeDefaultFeatures.addDefaultCarvers`, `MobSpawnSettings.getMobs`, `Level.getBiomeName` | 12 / 21, 7 / 12, 11 / 22 | Biomes O' Plenty, BYG, Terraforged, Quark, Nature's Compass, Pixelmon | 1.18 removed depth and scale and merged many biomes (inferred) |
| 1.16 biome layer system: `newbiome.area.*`, `newbiome.layer.*`, `newbiome.context.*` | 5 (ATM 6) | Biomes O' Plenty, BYG, Mythic Botany, Abnormals Core | Gone since 1.18, with no counterpart. Biome placement must go through the pack's biome API (project rule) |
| `NoiseBasedChunkGenerator(source, seed, Supplier)`, `NoiseColumn(BlockState[])`, `SurfaceNoise`, `WorldGenSettings(long, bool, bool, MappedRegistry)`, `LevelStem(Supplier, generator)` | 4 to 7 each | Biomes O' Plenty, Terraforged, Quark, Lost Cities, AE2 | Custom generators and dimensions |
| Builtin data registries: `BuiltinRegistries`, `data.worldgen.Pools`, `ProcessorLists`, `StructureFeatures`, `data.worldgen.biome.Biomes`, `RegistryAccess.builtin()` | 9 / 14, 4 / 10, 5 / 16, 9 / 5 | Apotheosis, Biomes O' Plenty, AoA3, Pixelmon | 1.19.3 moved these into data-driven bootstraps (inferred) |
| `Feature.place(level, generator, random, pos, config)` as a call (the override is bridged) | 4 | Biomes O' Plenty, Immersive Engineering, Nature's Aura | |
| `DecoratedFeatureConfiguration`, `TreeConfiguration` builder pieces | 4 / 8, 7 | Ars Nouveau and others | Part of the decorator work of batch 11 still open |

The status page lists further world generation losses that link but do not behave: surface builders do not change the biome, a 1.16 dimension's `noise_settings` cannot be
converted, and Twilight Forest's carver (`TFCavesCarver`) overrides 1.16 carver hooks that 1.21 never calls.

**Level, chunk and server (108 / 132 jars).**

| Gap | Jars | Example mods |
|---|---|---|
| `ServerTickList` (1.16 and 1.17 scheduled ticks; 1.18 `LevelTicks`) | 15 / 24 (and the only gap of 3 Modrinth jars) | Mystical Agriculture, Quark, Storage Drawers, AoA3, Blood Magic |
| `Level`: the 1.16 constructor (mods' fake levels), `getLogicalHeight`, `getLoadedEntitiesOfClass`, `blockEntityList`, `getBlockCollisions(entity, box)`, `getNearestLoadedEntity` | 38 / 50 (owner class) | Immersive Engineering, Mantle, Tinkers' Construct, BYG, Collective, Ars Nouveau |
| `ServerLevel`: `addFromAnotherDimension`, `despawn`, `findNearestBiome`, `tickableBlockEntities` | 21 / 23 | Brandon's Core, Nature's Aura, Mana and Artifice |
| `ServerPlayer`: `broadcastCarriedItem`, `ignoreSlotUpdateHack`, `refreshContainer` | 18 / 17 | AutoRegLib, Industrial Foregoing, JEI, Mekanism, AE2 |
| `SimpleReloadableResourceManager` | 9 / 12 | CTM, Just Enough Resources, Dynamic Trees |
| `DimensionType` constants and members (`OVERWORLD_LOCATION`, ...) | 14 / 24 (owner class) | Just Enough Resources, Quark, Terraforged |
| `PackRepository.addPackFinder` (A2/B stand-in source type) | 7 / 8 | Biomes O' Plenty, Pack Menu, Quark |
| `BaseSpawner` members, `LayerLightEngine`, `WorldGenRegion.getCenterX/Z`, `IntRange.randomValue(Random)`, `CopyNbtFunction.DataSource` | 7 to 12 each | Botania, Flux Networks, Cold Sweat, Goety |

**Blocks, block entities, items, entities (78 / 88, 68 / 68, 59 / 92 jars).** Forge-patch members of Minecraft classes that NeoForge dropped or renamed, plus 1.17 reshapes:
`BlockState.getExpDrop` (8), `canBeReplacedByLeaves` (5 / 10), `createTileEntity(getter)` (5), `getPickBlock` with 1.16 arguments (5), `canConnectRedstone`, `catchFire`;
`SkullBlockEntity.updateGameprofile` (6 / 9), `BlockEntity.getTileData/rotate/mirror`; `Item.isShield` (6), `getItemEnchantability`, `ItemStack.getBurnTime`;
`BucketItem.checkExtraContent` (8 / 10), `FishBucketItem` (6 / 7), `BannerPatternItem(BannerPattern, props)` (5 / 10), `Ingredient.TagValue(Tag1171)` (9 / 7), `TagsProvider.TagAppender.add(Object...)` (8);
`TargetingConditions.allowUnseeable/allowInvulnerable/allowSameTeam/allowNonAttackable` (6 / 12; 1.17's `forCombat().ignoreLineOfSight()`, inferred), `RandomPos.getPos/getPosAvoid/getLandPos`
(7 / 19; split into `DefaultRandomPos`/`LandRandomPos` in 1.17, inferred), `TemptGoal(mob, speed, bool, Ingredient)`, `DefaultAttributes.put`, `LivingEntity.canSee`, `ItemEntity.getOwner`,
`MemoryModuleType.VISIBLE_LIVING_ENTITIES`, `EntitySelector.ATTACK_ALLOWED`, `WeightedList`. `BasicTrade` (Forge 36 villager trades; 7 / 10 jars) is the Forge class most often missing.

**The layer's own stand-ins are incomplete (90 / 107 jars, 144 / 183 distinct members).** Members that rows send to a stand-in that lacks them:
`StructureFeature1171` (40 / 77 references), `StructureStart1171` (27 / 45), `ConfiguredStructureFeature1171` (8), `MissingMappings1182` (10 / 21), the `ForgeRegistries` facade (8 / 19),
`ForgeModelBakery` facade (17 / 13), `CompatBufferBuilder` (15 / 11), `ForgeIngameGui1182` (16 in the Modrinth sample), `TagCollection1171` (11 / 9). The structure stand-ins are the biggest:
1.16 structure mods call much more of `StructureFeature`/`StructureStart` than the A2 stand-ins answer.

**Menus, networking, registries, text (35 / 30, 43 / 53, 31 / 26 jars).** `AbstractContainerMenu.setItem(int, stack)` (7) and `getQuickCraftSlotCount` (5), `CraftingContainer` fields;
`Style.setUnderlined/setStrikethrough/setObfuscated` (7 / 13, the most common text gap); vanilla packets mods build by hand (`ClientboundLevelChunkPacket`, `ClientboundSetTitlesPacket`,
`ClientboundChatPacket`, `ClientboundSoundPacket(...)`, `ClientboundBossEventPacket(...)`, `ClientboundPlayerPositionPacket.RelativeArgument`); `RegistryAccess.builtin()` and
`RegistryEntry` (9 / 5), `MappedRegistry.register(key, value, Lifecycle)` (6), `fmllegacy` `GameRegistry` (4). Forge's networking API mostly links. What is left is the login handshake
(`NetworkEvent.GatherLoginPayloadsEvent.add`, `getLoginIndex`, `NetworkRegistry.validateServerChannels`, `PacketDistributor.NMLIST`: CodeChicken Lib, Flux Networks, Pixelmon, U Team Core)
and two jars whose Forge 36 `fml.network` references come out under NeoForge's package name untranslated (Armourer's Workshop, The Impossible Library; why, and whether they are
recognised as 1.16.5 jars at all, was not checked).

### Gaps outside linking

- **Language providers.** 7 ATM 6 jars use Scorge (`modLoader="scorge"`: Project Red x5, CB Multipart, and Scorge itself). They are not hosted (status page), and their MCP names stay
  untranslated in the survey. Kotori's Scala provider (`kotori_scala`: Additional Enchanted Miner / QuarryPlus, Scalable Cat's Force) and Kotlin for Forge 1.16 (`kotlinforforge`:
  the KFF jar itself, Adorn) are accepted by `LegacyJarInspector`. Whether a 1.16 build of those providers runs on NeoForge 1.21.1 is **not tested**. One ATM 6 jar
  (`tgcropesmod`, file name 1.16.2) declares `minecraft [1.15.2]` and is refused by design.
- **Mixins.** Modrinth sample: 205 jars with mixin configs, 1,663 mixin classes, 121 jars whose refmap holds SRG ids. ATM 6: 90 jars, 608 classes, 65 SRG refmaps. The offline survey only
  checks the symbols mixin bodies reference (18 / 177 unresolved; Armourer's Workshop alone 33). Whether the injections find their 1.21.1 targets is not measured. Known from the
  server runs: AE2 8's accessor of 1.16's `Features` stops its feature registration, and the Resourceful Bees accessor `jumpInLiquid(Tag1171)` fails (not fatal).
- **Access transformers and coremods.** 158 / 156 jars carry ATs with SRG ids, 10 / 6 carry `coremods.json`. One jar's JS coremod reported "CHECKCAST not found" in the server runs.
  None of this is measured offline.
- **Behaviour found in the server runs (ATM 6, 133 jars).** See "Known limits" on the status page: music disc length, surface builders, 1.16 `noise_settings`, villager professions by
  subclassing, `forge:` tags looked up by string at run time, command argument types registered after the freeze, `ForgeWorldType` not offered, mods' own `ModelRenderer` subclasses. The last run
  starts the server, generates and saves the overworld. Integrated Dynamics and Ars Nouveau were left out by the quarantine (`WeightedStateProvider`, the 1.16 `TreeConfiguration` builder),
  and Cyclops Core's info book misses sections.
- **Client.** Nothing has been played in a game client. Rendering (the largest link gap) and the HUD, tooltip and model events are unverified.
- **Library bridges.** The libraries these jars call that are not in the samples: HWYLA (`mcp/mobius/waila`, 23 / 18 jars), CraftTweaker (18 / 13), The One Probe (14), FTB (9), Game Stages (5).
  `grep` finds no HWYLA 1.16 to Jade bridge in the 1.20.1 pipeline's runtime or forward tables. The 1.7.10 bridge does not cover the 1.16 API (package `mcp.mobius.waila.api`, 1.16 shape).
- **Data.** The 2026-11-24 data survey (section 2) still holds: pre-1.18 world generation JSON in 23 jars (2,167 `template_pool` files), surface builders, 1.16 biome JSON. The 1.16 world generation data converter
  added on 2026-12-15 reports what it cannot carry. Nothing here counts how much is lost.

### Tooling gaps

Closed on 2026-12-17 (tools in [Development](Development.md#translated-gap-surveys-1165-to-1201-jars)):

- **Mixin target check for 1.16 jars**: `./gradlew mixinCheck` over the translated jars, summary `tools/compat/mixin_check_summary.py`; numbers in "Mixin targets" above. It
  showed that `Mixin1201Triage` (the 1.20.1 triage it extends) found almost nothing before: every class chain ends at `java/lang/Object`, which the index lacks, and the
  triage took any name as present there. Fixed in the same change; 1.20.1 triage figures measured before 2026-12-17 are too low.
- **Fabric intermediary in multi-loader jars**: `link_rate_1192.py` and `gap_survey_rank.py` leave `net/minecraft/class_NNNN`, `method_`/`field_`/`comp_NNNN` and
  `net/fabricmc/` references out and report them on their own line (54 symbols in 2 ATM 6 jars, 538 in 6 Modrinth jars).
- **Layer gaps counted as other mods**: `link_rate_1192.py` counts them as blocking (`--legacy` keeps the old counting).
- **Ranking of the translated survey**: `tools/compat/gap_survey_rank.py` (owner class, symbol, area, jars blocked by one owner class; several samples side by side; no corpus index).
- **Regression suite**: `tools/dev/verify.sh mc1165` (eight small ATM 6 jars that link fully and need no other mod), baseline in `tools/dev/verify/baseline.json`. No client scenario
  yet: a 1.16.5 client has never been started, so there is no known-good state for one to check.

Still open:

- **No site rows.** `docs/data/mods.json` has no 1.16.5 rows; `tools/compat/probe.py --mc 1.16.5` (maps to `gap1165`) has not been run into the site data.
- **No stage attribution for remaining symbols.** The 2026-11-24 classification (`gap_stage_analyze.py`) works on the raw run. Nothing tells, for the translated run, which stage
  should own a leftover symbol. The stage column above is inferred.
- **Behaviour is only visible in a server or client run.** The run checklist of the status page (server runs 1 to 43) is the only behaviour evidence.

### Effort and suggested order

**Inferred**, from the pace of stage A1 (between 2026-12-14 and 2026-12-17 ATM 6 went from 72 of 349 linking jars, batch 4, to 111 of 342 today, with 43 server runs along the way) and from the counts above:

| Step | What | Jars it touches (ATM 6 / Modrinth) | Rough size |
|---|---|---|---|
| 1 | Cheap, wide rows: `Options` fields, `Style` setters, `TargetingConditions`, `RandomPos`, `ServerBossEvent.setPercent`, `ServerPlayer.broadcastCarriedItem`, `Level.getLogicalHeight`/`getLoadedEntitiesOfClass`, `NarratorChatListener`, `BasicTrade`, the Forge event getters (FOV, fog, sound, tooltip) | 100+ / 130+ (union **inferred**) | 3 to 5 agent-days |
| 2 | `ServerTickList` and the other level stand-ins (`blockEntityList`, `addFromAnotherDimension`, resource manager) | 40 / 50 | 2 to 3 |
| 3 | Forge 36 client model and GUI classes as stand-ins (`PerspectiveMapWrapper`, `SimpleModelTransform`, `ItemLayerModel`, `Slider`, `ScreenUtils`) | 60 / 51 | 4 to 6 |
| 4 | Structures and generator height queries (`ChunkGenerator`, jigsaw, template pieces, `StructureManager`, flat settings, structure sets) | 40 / 70 | 6 to 9 |
| 5 | Rendering leftovers (fog/attribute `RenderSystem` calls, block model rendering, vertex buffers, renderer constructors, `ModelRenderer` subclasses) | 130 / 150 | 8 to 12, needs a client |
| 6 | Biome API and the 1.16 biome layer system, custom generators and dimensions | 30 / 40 | 6 to 10 (the layer system may stay unsupported) |
| 7 | Long tail (blocks, items, entities, packets, registries) | | 5 to 8 |
| 8 | Tooling: mixin target check, intermediary filter, a `verify.sh` suite and a first client scenario | | 3 to 4; **done 2026-12-17** except the client scenario and site rows (see "Tooling gaps") |
| 9 | Run time: server suites with the Modrinth sample, client sessions, mixin triage | | open; 10 to 14 to an Alpha |

That is roughly 37 to 57 agent-days of link and tooling work, plus the run-time step. It sits in the 2026-11-24 range for stage A (35 to 50, plus 10 to 14 to an Alpha). A
good part of that range is spent already, but stages B to D carry 1.16 jars too, so the remaining work is wider than stage A. The link rate rises fastest with steps 1 and 2. Steps 4 and 5
decide whether the big content mods (Immersive Engineering, Botania, Mekanism, Create, structure mods) work.

### Reproducing (2026-12-17)

```
cp "<ATM 6 instance>/minecraft/mods/"*.jar test-mods-1165/atm6/          # a read-only copy; test-mods-* is gitignored
python -I tools/compat/fetch_probe_mods.py 1.16.5 test-mods-1165/modrinth --limit 400 --content
./gradlew compileJava generateShimIndex :loader:genSrgMojang1165
./gradlew gap1165 -Pgap.translate=true -PgapJars=test-mods-1165/atm6 -PtargetJars=@<targets.txt> -PgapReport=<out>/atm6.txt -Pgap.translated.dir=<out>/translated-atm6   # targets: probe.py gap1201_targets(), one NeoForge version
python -I tools/compat/link_rate_1192.py <out>/atm6.txt.detail.tsv            # --legacy: the counting of the tables above
python -I tools/compat/gap_survey_rank.py ATM6=<out>/atm6.txt.detail.tsv Modrinth=<out>/modrinth.txt.detail.tsv
./gradlew mixinCheck -PcheckJars=<out>/translated-atm6 -PcheckReport=<out>/atm6-mixins.txt
python -I tools/compat/mixin_check_summary.py ATM6=<out>/atm6-mixins.txt Modrinth=<out>/modrinth-mixins.txt
```

The ranking tables above were made with a throwaway script on 2026-12-17; `gap_survey_rank.py` replaces it (same counting of owner classes; its summary counts layer gaps as
blocking, so its "jars blocked" is 235 / 266 where the table above, without them, says 231 / 265).

## Verdict (2026-11-24)

- **Names are the easy part.** The jars carry MCP class names (`net.minecraft.block.Block`, `PlayerEntity`, `TileEntity`, `MatrixStack`) and `func_`/`field_` ids; both map to the Mojang names of 1.16.5 completely: the
  opt-in table joins MCPConfig's `joined.tsrg` with Mojang's official 1.16.5 mappings and matches **35,370 of 35,370 methods and 19,841 of 19,841 fields** (43,023 id rows, 12,188 ids shared by overriding methods)
  plus **5,003 class rows** (MCP to Mojang; only 444 of 5,447 classes keep their name). Nothing here needs hand-written rules.
- **What is left is a large API delta.** Without any translation (own-version names and the 1.20.1 to 1.21.1 renames only; the 1.20.1 transformer does not know 1.16.5, so there is no "layer as it is" run) **24 of 439 jars link** (5.5%). Of 7,223 distinct unresolved Minecraft/Forge symbols:
  **a rename, move or table row: 167 at stage A** (72 Minecraft, 95 Forge), **1,212 changed or removed at stage A** (1,017 Minecraft, 195 Forge), 1,287 members that Forge's own binary patches added to Minecraft
  classes (`getRegistryName`, `harvestTool`/`ToolType`, `isAir(pos)`, `hasTileEntity`, `setISTER`: not diffable offline, most of them 1.16 to 1.17 Forge API breaks), then what the later stages add: **709 at stage B** (358 + 351 Forge) and
  **637 at stage C** (610 + 27 Forge); 2,330 symbols are unchanged up to 1.20.1 but unresolved in this raw run because the 1.20.1 to 1.21.1 delta is not translated (on the 1.18.2 sample the translation removed
  about 70% of that class).
- Share of jars that link against the **next stage's names** (1.18.2) once pure renames are applied: **12.8%** (56 of 439) counting Minecraft and Forge API, **32.3%** counting Minecraft alone (297 jars carry a changed or removed Minecraft symbol).
- Link ceiling once stages A, B and C are done (everything classified as a or b fixed, the rest unchanged): **56 of 439 (12.8%) as a lower bound** from the raw run; on 1.18.2 the same counting gave 47 raw and 100 after the real
  translation, so with the 1.20.1 layer behind it the figure would be about 110 (25%): an extrapolation, not a measurement.
- **Relative size.** Distinct symbols that need real work: stage A 1,212 (plus 1,287 Forge-patch members, plus the data and mixin work), stage B 709, stage C 637. Stage A is about **1.7 times stage B and about 1.9 times stage C
  by symbol count**; stage D (1.20.1 to 1.21.1, 25 to 30 agent-days) is the unit. **Honest estimate for stage A alone, with B, C and D in place: 35 to 50 agent-days (10 to 14 days wall-clock with about five agents) to the link
  ceiling, plus 10 to 14 for an Alpha**; plus or minus 40%. A 1.16.5 mod needs all four stages: 71 to 96 agent-days to the ceiling from nothing (A 35 to 50, B 14 to 18, C 22 to 28), i.e. 2.5 to 3.5 times stage D.
  The plan's guess "at least as large as stage D" holds and is probably low.

## 1. Method

Offline only: no game, server or client was started, and no downloaded jar is executed (only read by our tools). Everything new is opt-in and fetches nothing by default.

1. **Sample.** `python tools/compat/fetch_probe_mods.py 1.16.5 <dir> --limit 400 --content` into `test-mods-probe/1.16.5-modrinth-set/` (gitignored): 396 most downloaded content mods with a 1.16.5 Forge file plus 46 required dependencies (one dependency 404).
2. **Mapping.** `./gradlew :loader:genSrgMojang1165 -Pexperimental.mc1165=true`: MCPConfig `1.16.5-20210115.111550`, Mojang's official `client.txt` of 1.16.5 (SHA-1 `374c6b789574afbdc901371207155661e0509e17`, verified).
   `SrgMojangTable` learned the 1.16.5 formats: the tsrg1 joined file (no `tsrg2` header, one line per field and per method), `func_123_a_`/`field_123_a_` ids, and an optional fifth argument that writes the MCP to Mojang **class** rows
   (`mc-classes.tsv`, the format of the forward tables). Build-local, never added to the loader jar; 1.20.1 behaviour is unchanged (the gate passes).
3. **Gap run.** `./gradlew gap1165 -Pexperimental.mc1165=true -Pgap.extraRenames=<mc-classes.tsv>`: `Gap1201` with the 1.16.5 id table and the class rows first, then the 1.20.1 to 1.21.1 rows. **Raw: no translation.**
   (`-Pgap.translate=true` runs `Forge1201Transformer`, which expects Mojang class names and Java 17 code; running it on 1.16.5 jars was not attempted and would measure the wrong thing.)
4. **Mechanical diff by name.** `tools/dev/mc_name_diff.py` joins Mojang's official class and member lists of neighbouring versions by name. 1.16.5 ids were renumbered in 1.17 (as the plan says), so the id join of the 1.19.2 scoping is
   not available for this pair; Mojang's names of 1.16.5 already use the 1.17+ package layout (`net.minecraft.world.level.block.Block`), so names compare directly.
5. **Forge API.** `tools/compat/forge_api_index.py` indexes Forge 36.2.42 (universal and launcher jars, eventbus 4.0.0; MCP class names in descriptors mapped to Mojang names), 40.3.12, 43.5.2 and 47.4.29; Forge symbols are diffed like Minecraft ones.
6. **Classification.** `tools/compat/gap_stage_analyze.py --chain 1.16.5,1.18.2,1.19.2,1.20.1` (stages A, B, C), as on the 1.18.2 page. `tools/compat/survey_modern_jars.py` surveys the structure of the jars.

## 2. Sample

| | |
|---|---|
| Jars | **442** (396 content mods plus 46 dependencies; 400 projects) |
| With `META-INF/mods.toml` | 435; 20 also carry a Fabric or Quilt marker, 8 a `neoforge.mods.toml` (multi-version jars) |
| With code | 439 analysed (3 are data or resource packs) |
| Class file version | **426 jars are Java 8 (major 52)**, 3 Java 11, 6 Java 17, a few multi-release; `loaderVersion` `[36,)` in 216, `[34,)` in 42, `[32,)` in 40 |
| Mixins | 209 jars, 1,635 mixin classes in 251 configs; `compatibilityLevel` JAVA_8 in 200; 198 jars have a refmap, **149 with SRG ids inside** (`func_123_a_`) |
| Access transformers | 175 jars, **161 with SRG ids** (MCP class names plus `func_`/`field_`); `coremods.json` in 6 jars (6 JavaScript files); **no jar-in-jar** (0 jars; it arrived with Forge 40) |
| Data | plural folder names in 269 jars (112,505 files); `pack_format` 6 (326), 4 (31), 5 (29), 8 (15), 9 (11); Forge loot modifiers in 26 jars |
| World generation data | `template_pool` 2,167 files in 23 jars, `processor_list` 270 in 10, `configured_feature` 172 in 8, `configured_structure_feature` 120 in 3, biomes 44 in 6, `configured_surface_builder` 34 in 4, dimensions 47 in 9 |
| Libraries they link against (jars with unresolved references into them) | Curios (37), Waila/HWYLA (17), Architectury (14), The One Probe (13), CraftTweaker (13), Patchouli (11), FTB (9), Bookshelf (8), SuperMartijn642's Core Lib (7) |

Same caveats as the other pages: most downloaded content mods, many of which have newer versions; the numbers measure the layer, not the demand. 1,133 Fabric intermediary symbols of multi-loader jars are dropped.

## 3. Link numbers

| Run | What it shows | Jars with code | Link fully | Link but for other mods/libraries | Unresolved |
|---|---|---|---|---|---|
| A: 1.16.5 table, renames only | the tables alone | 439 | 22 | 2 | 415 |
| (1.18.2, the same raw run) | for comparison | 442 | 26 | 4 | 412 |
| (1.19.2 raw run A, from its page) | for comparison | 431 | 26 | 10 | 395 |

Link rate by stage (raw run; "full" = nothing else left either):

| Done so far | No stage symbol left | All a/b symbols are rename rows | Full link after the work |
|---|---|---|---|
| nothing | 24 of 439 (5.5%) | | |
| stage A | 50 (11.4%) | 56 (12.8%) | 36 (8.2%) |
| stages A and B | 32 (7.3%) | 35 (8.0%) | 55 (12.5%) |
| stages A, B and C | 31 (7.1%) | 34 (7.7%) | 56 (12.8%) |

Stage-local link rate (only the symbols that break in one transition; renames applied): **stage A 56 of 439 (12.8%)**, 142 (32.3%) counting Minecraft alone; stage B 63 (14.4%); stage C 116 (26.4%).
Unlike 1.18.2, the fully-linking count rises only slowly with each stage: 1,287 Forge-patch members and the untranslated 1.20.1 to 1.21.1 delta sit in the "everything else" column, so the real ceiling needs the layer behind it (see the verdict).

## 4. Classification of the unresolved Minecraft/Forge symbols (7,223 distinct, 50,531 jar x symbol)

| Class | Meaning | Distinct symbols | Occurrences |
|---|---|---|---|
| a, stage A | a rename or move between 1.16.5 and 1.18.2 (Minecraft 72, Forge 95: `fml.network` to `network`, `RegistryObject`, `ClientRegistry`) | 167 | 2,745 |
| **b, stage A** | changed or removed at 1.17 and 1.18 (Minecraft 1,017, Forge 195) | **1,212** | **10,308** |
| a / b, stage B | carried to 1.19 (a 72, b 709) | 781 | 7,678 |
| a / b, stage C | carried to 1.20 (a 51, b 637) | 688 | 6,646 |
| D | unchanged up to 1.20.1, unresolved in the raw run (the 1.20.1 to 1.21.1 delta and layer gaps) | 2,330 (+329 Forge) | 17,907 (+1,420) |
| u | members of Minecraft classes added by Forge's binary patches (or by the layer): not in any list | 1,287 | 3,058 |
| n | not a Minecraft or Forge 1.16.5 member (libraries, mod APIs) | 429 | 769 |

### 4.1 What changed between 1.16.5 and 1.18.2 (mechanical, by name)

`mc_name_diff.py` over Mojang's official names (1.16.5 to 1.18.2 spans two Minecraft releases, 1.17 and 1.18, which Forge never shipped as a stable base for 1.17):

| | Same | Moved | Signature changed | Removed | Added |
|---|---|---|---|---|---|
| Classes | 5,187 | 265 | | 295 | 1,212 |
| Methods | 37,916 | 795 | 2,968 | 5,512 | 15,931 |
| Fields | 19,401 | | | 2,204 | 9,460 |

For comparison the next transitions (same tool): 1.18.2 to 1.19.2 removes 2,024 methods and 140 classes, 1.19.2 to 1.20.1 removes 3,756 methods and 189 classes. Stage A removes **5,512 methods and 295 classes**, about 2.7 times the 1.19 delta,
which matches the measured symbol ratio.

### 4.2 Class a and b of stage A, by shape (distinct symbols / occurrences / jars)

| Shape | Symbols (Minecraft b + a; Forge) | Occurrences | Jars | Approach | Size |
|---|---|---|---|---|---|
| Forge API: `fml.network.*` to `network.*` (95 renames), `RegistryObject` to `registries`, `DeferredRegister.register` signature, `ModLoadingContext.registerConfig` with `ForgeConfigSpec`, `ExtensionPoint`, `ClientRegistry`/`RenderingRegistry`/`IRenderFactory` (to `EntityRenderersEvent`), `ToolType`, `Capability.IStorage` and `CapabilityManager.register` (to `RegisterCapabilitiesEvent`), `FMLServerStartingEvent` and the other lifecycle events, `GatherDataEvent` | 290 | about 4,500 | 300 to 360 | Generated rename table for the moves (the cheap half); helpers for the removed ones (capability registration, renderer registration, extension points) | 5 to 6 days |
| Rendering: fixed-function `RenderSystem` calls (`color4f`, `pushMatrix`, `popMatrix`, `enableAlphaTest`: removed in 1.17), `BufferBuilder.begin(int, VertexFormat)` to `Mode`, `TextureManager.bind`, `ModelPart` constructors and `addBox`/`texOffs` (baked layer definitions in 1.17), `EntityRenderer`/`BlockEntityRenderer`/`MobRenderer` constructors taking a `Context` | 206 + 20 | 2,490 | 213 | Reuse: the GL state emulation of the 1.7.10 and 1.12.2 layers turns such calls into modern render state; layer definitions rebuilt from `ModelPart` calls; renderer constructors bridged | 8 to 10 days (client) |
| World generation: `ConfiguredDecorator` and `ConfiguredFeature.decorated` (to `PlacedFeature`, 1.18), surface builders (gone), `StructureFeature`, `Biome` builders, `Features`, noise settings, `BiomeLoadingEvent` code paths | 313 + 20 | 2,265 | 124 | Biome additions become biome modifiers, code-registered features become placed features through the generator the 1.12.2 layer uses; surface builders have no counterpart and are dropped with a report line | 8 to 10 days |
| Block entities and blocks: `TileEntity` constructor `(BlockEntityType)` to `(BlockEntityType, BlockPos, BlockState)`, `TickableBlockEntity`/`ITickableTileEntity` (to block-supplied tickers), `BlockEntity.load(BlockState, CompoundTag)` to `load(CompoundTag)`, `ClientboundBlockEntityDataPacket`, `BlockState.is(Tag)` to `TagKey`, `Block.is`, `Item.is`, `harvestTool` | 72 + 15 | 805 | 99 to 180 | Generated constructor and a holder for position and state set before the legacy constructor runs; the layer supplies a ticker for types whose class implemented the tick interface; tags through `TagKey` helpers | 5 to 6 days |
| Entities, attributes, AI | 146 + 13 + 32 | 920 | 169 | Rows plus bridges | 3 to 4 days |
| Level and world: `TickList` and `getLiquidTicks` (to scheduled ticks), height limits and section layout (1.18), `LevelAccessor` | 101 + 7 + 6 | 960 | 162 | Rows; height handled as for 1.12.2 chunks | 3 days |
| Tags: `Tag`, `TagCollection`, `Tag.Named`, `Tags.IOptionalNamedTag` (to `TagKey` and holder sets) | 16 + 1 | 100 | 55 to 108 | Helper over `TagKey` | 1.5 days |
| Other Minecraft/server | 57 + 6 | 592 | 163 | Rows | 2 days |
| Network (`ClientboundBlockEntityDataPacket`, packets), client other, data generators, loot, commands, sounds, recipes, explosions | about 100 | about 900 | | Rows and helpers | 4 to 5 days |
| Forge-patch members of Minecraft classes (class u: `getRegistryName`, `isAir(pos)`, `hasTileEntity`, `harvestLevel`, `canRenderInLayer`, `setISTER`, `IModelData` quads...) | 1,287 | 3,058 | 205+ | A facade/helper family: which of these still exist in Forge 40 is not diffable offline; most are removed or moved by 1.17 and 1.18 | 4 to 6 days |
| Plumbing: the version, a cache key, the tables as a build-time overlay, AT and refmap rewriting with the `func_` table, coremod JS (6 jars) | | | | | 4 to 5 days |
| Data: pre-1.18 world generation JSON (`configured_surface_builder`, `structure_feature`, `dimension`, biome JSON with carvers and categories), plural tags | | | | | 3 to 4 days |

Sum about 50 to 60 agent-days of bottom-up work before overlap; shared rows, the generated tables and the 1.12.2/1.7.10 reuse bring it to **35 to 50 agent-days**.

### 4.3 Forge API delta (Forge 36 to 40, measured from the jars)

`forge_api_index.py`: Forge 36.2.42 has 1,326 indexed classes, Forge 40.3.12 1,340; **438 classes are removed (109 moved by simple name, 329 gone) and 452 added**; of the methods of surviving classes 114 changed signature, 559 were removed and 73 fields were removed.
The gone ones by package: `client.event` 48 (the `GuiScreenEvent` family, `DrawHighlightEvent`, `FOVUpdateEvent`, `RenderWorldLastEvent`, `GuiOpenEvent`), `common.model.animation` and `client.model.animation` (50, the animation framework), `fml.network` 24
(moved, not gone, mostly), `common.extensions` 16, `server.command` 14, `fml.relauncher.libraries` 10, `server.permission.context` 10. The moves: `fml.network.*` to `network.*`, `fml.client.registry.*` to `client.*`,
`fml.RegistryObject` to `registries.RegistryObject`, `EntityTeleportEvent` out of `event.entity.living`, `ClientModLoader`, `ConfigGuiHandler`, `GuiUtils` into `client`, `ForgeI18n`, `LogicalSidedProvider` into `common`.
Forge 40 to 43 and 43 to 47 are on the [1.18.2 page](Legacy-1.18.2-Estimate.md) (341 and 41 classes removed).

What 1.16.5 mods use that has no 1.18.2 counterpart as written: `@CapabilityInject` and `CapabilityManager.INSTANCE.register(Class, IStorage, Callable)` (66 jars reference `Capability.IStorage`), `ToolType`/`harvestTool`/`harvestLevel` (99 jars:
mining level became block tags), `ExtensionPoint.CONFIGGUIFACTORY` (54), `RenderingRegistry.registerEntityRenderingHandler` (98) and `ClientRegistry.bindTileEntityRenderer`, `Item.Properties.setISTER` (36),
`FMLServerStartingEvent` and the other FML lifecycle events (68), `ObfuscationReflectionHelper` (75 jars, its string arguments are SRG names), `IModelData`-based baked models.
Networking (`SimpleChannel`, `NetworkEvent.Context`, `PacketDistributor`, 100 to 156 jars) is a **pure package move**; config (`ForgeConfigSpec`) and `mods.toml` need no change beyond the `ModLoadingContext.registerConfig` signature.

### 4.4 Java 8, old mixin, coremod JavaScript

- **Java 8 bytecode (426 of 439 jars).** The layer already rewrites Java 8 constructs for 1.7.10 to 1.12.2 jars (`JavaCompatRedirects`, `compat/jdk`); 1.16.5 mods add the Forge 36 module-less layout (no `module-info`, shaded libraries relocated by hand).
  The class version itself is no problem for a Java 21 runtime; reflection into JDK internals and `sun.misc.Unsafe` use are the known risks and were not scanned.
- **Mixin (209 jars, 1,635 classes, 200 configs at JAVA_8).** The refmaps of 149 jars contain `func_`/`field_` ids that must be translated to the Mojang names of 1.21.1 with the 1.16.5 table and then repaired against the 1.21.1 target (the 1.20.1 repair does this for `m_` ids and
  does not know `func_`). Mixin targets of the 1.16.5 era (`ItemRenderer`, `WorldRenderer`, `ServerWorld`, `TileEntity`) are class names that changed in 1.17: the mixin config's `targets` string must pass through the class table too.
  JAVA_8 compatibility is accepted by Mixin 0.8 and later.
- **Coremods.** 6 jars carry `coremods.json` with JavaScript (the Nashorn-era format: modern JVMs do not include Nashorn, and the old `ASMAPI` helper names are SRG based); the layer's own coremod handling (`LegacyCoreModTransformers`, `CoremodPatches`) is where these go;
  6 of 439 is a small number, a per-mod decision as for 1.12.2.
- **Access transformers (161 jars with SRG ids):** class and member names in the AT must go through the same two tables; the 1.20.1 AT handling reads Mojang class names and `m_` ids.
- **No jar-in-jar:** libraries are shaded; no nested-jar handling is needed (and none can help).

### 4.5 Data and resources

From `survey_modern_jars.py`: plural folders everywhere (`recipes`, `loot_tables`, `tags/blocks`; 269 jars, handled by the 1.20.1 data converter), `pack_format` 6 (326 jars; 1.21.1 uses 34), recipes and loot tables in the 1.16 formats that 1.20.1 reads
(`forge:` ids and conditions as in 1.20.1), 26 jars with Forge loot modifiers. World generation is the data cost: 1.16.5 `worldgen/configured_surface_builder` (4 jars) and `structure_feature`/`configured_structure_feature` (3 jars)
have no 1.21.1 counterpart in this form, pre-1.17 `dimension_type` (9 jars) lacks the height fields, and the biome JSON of 1.16.5 (6 jars) differs from 1.18 (carvers moved, `category` kept, `depth` and `scale` gone).
`template_pool` (2,167 files) and `processor_list` keep their format. Size: 3 to 4 days.

## 5. Risks

1. **Fixed-function rendering is the largest single risk** (rendering: 206 changed symbols in 213 jars). The reuse of the 1.7.10 and 1.12.2 GL emulation is untested for 1.16.5-era calls (`RenderSystem.pushMatrix`, `color4f`, `enableAlphaTest`),
   and custom `RenderType`s and shaders are rebuilt from legacy state. Parity is visual and needs real screenshots.
2. **Block-entity ticking and construction** change the object model (1.17), not a name: the holder and the ticker bridge have no precedent in the layer.
3. **Forge's binary patches** (1,287 symbols) are a long tail of small helpers; the offline measurement cannot say which still exist in 1.20.1 and Forge 47.
4. **World generation** (surface builders, decorators, `BiomeLoadingEvent`) must go through native hooks (biome modifiers, placed features): the 1.12.2 generator is the base, and world-gen mods are the hardest to verify without a client.
5. **Mixins and ATs in SRG names** need the 1.16.5 table at run time and a repair against 1.21.1 classes that differ by two game versions; a dropped injection silently removes a feature.
6. **Three stages in sequence.** A 1.16.5 mod runs A, B, C and D: every defect in a later stage appears here, and the plan's own risk (the first place where the shim-version tools and the remap pipeline meet) holds.
7. **Library bridges** (Curios 37, Waila 17, Architectury, TheOneProbe, CraftTweaker, Patchouli) are the 1.16.5 builds of libraries whose APIs changed in 1.17; the existing bridges target the 1.20.1 API.

## 6. Staged plan (after stages B, C and D exist)

| Stage | Content | Days |
|---|---|---|
| 0. Plumbing and tables | the 1.16.5 id and class tables as build-time overlay, AT and refmap rewriting with the 1.16.5 names, the generated rename table of stage A (167 symbols, 95 of them Forge), cache key, mixin target index | 4 to 5 |
| 1. Forge API | network and registry moves, capability registration helper, extension points, renderer registration, tool types to tags, lifecycle events | 5 to 6 |
| 2. Object model | block-entity constructor holder and tickers, tags, level ticks and height | 8 to 10 |
| 3. Rendering (client) | GL emulation for `RenderSystem` fixed-function, `ModelPart` layer definitions, renderer constructors | 8 to 10 |
| 4. World generation and data | decorators, surface builders, biome modifiers, structure and dimension JSON | 11 to 14 |
| 5. Forge-patch helpers and the rest | the 1,287 u symbols, entities, server rows, network, client, loot | 8 to 10 |
| 6. Run time | server suites to "Done", `verify.sh` suite, mixin triage, first client scenarios | open; 10 to 14 for an Alpha |

Sum 44 to 55 agent-days including some overlap, 35 to 50 to the link ceiling. Order by jars unlocked: the greedy list in `1.16.5-gap-summary.txt` starts with the Forge config/FML shape (14 jars), then the stage B event renames.

## 7. What this measurement cannot show

- **No translated run.** The 1.20.1 transformer was not run on 1.16.5 jars (it expects Mojang class names and 1.17+ code), so class D (2,330 distinct, 17,907 occurrences) is the untranslated 1.20.1 to 1.21.1 delta plus layer gaps; the ceiling
  (56 of 439) is a lower bound and its extrapolation (about 25%) is an assumption from the 1.18.2 sample.
- **Forge's binary patches** (1,287 symbols of class u) have no index: their fate in 1.18 to 1.20 is unknown offline. The same holds for classes the layer synthesises.
- **Behaviour.** Linking says nothing about rendering, tick order, world generation or networking; the 1.16.5 object model changes (block entity ticking, chunk height, GL state) are only visible at run time.
- **Libraries and other mods** (Curios, Waila, Architectury...) are not on the probe's class path, and their 1.16.5 APIs against 1.21.1 are not measured.
- **Sample bias:** most downloaded content mods; abandoned 1.16.5 packs (the stage's real audience) will be heavier on rendering and world generation.
- **Classification is mechanical** (names and descriptors; renames only when the owner and descriptor pair up uniquely; field types are not in Mojang's lists). 1.16.5 to 1.18.2 spans two Minecraft versions, so a symbol marked "removed" may be a rename
  that crossed 1.17 and the heuristic cannot pair.
- **Mixin repair, resources (textures, models, sounds) and GUI parity** are not measured at all; the data survey counts files, it does not convert them.

## 8. Reproducing

```
export JAVA_HOME="/c/Program Files/Java/jdk-21"
python tools/compat/fetch_probe_mods.py 1.16.5 <dir> --limit 400 --content
./gradlew :loader:genSrgMojang1165 :loader:genSrgMojang1182 :loader:genSrgMojang1192 :loader:genSrgMojang1201 -Pexperimental.mc1165=true -Pexperimental.mc1182=true -Pexperimental.mc1192=true
python tools/dev/mc_name_diff.py loader/build/mojang-mappings/1.16.5-client.txt loader/build/mojang-mappings/1.18.2-client.txt <out>
python tools/compat/forge_api_index.py <idx>/forge-1.16.5.tsv forge-1.16.5-36.2.42-universal.jar forge-1.16.5-36.2.42-launcher.jar eventbus-4.0.0.jar \
   --rename loader/build/generated/srg-mojang-1165/legacyconnector/mappings/1.16.5/mc-classes.tsv      # and the 1.18.2, 1.19.2, 1.20.1 indexes without --rename
./gradlew gap1165 -Pexperimental.mc1165=true -Pgap.extraRenames=loader/build/generated/srg-mojang-1165/legacyconnector/mappings/1.16.5/mc-classes.tsv \
   -PtargetJars=@<targets.txt> -PgapJars=<dir> -PgapReport=<out>/rawA.txt
python -I tools/compat/gap_stage_analyze.py --detail <out>/rawA.txt.detail.tsv --jars <dir> --table <srg-mojang-1165.tsv> --forward loader/src/main/resources/legacyconnector/forward/1.20.1 \
   --out <ana> --chain 1.16.5,1.18.2,1.19.2,1.20.1 --client 1.16.5=... --client 1.18.2=... --client 1.19.2=... --client 1.20.1=... --forge 1.16.5=... (and the other three) \
   --iddiff 1.18.2:1.19.2=<diff>/member-diff.tsv --iddiff 1.19.2:1.20.1=<diff>/member-diff.tsv --md <symbols.md>
python -I tools/compat/survey_modern_jars.py <dir>
```

The raw run takes about 3 minutes for 442 jars. `docs/data/` is untouched by all of this.
