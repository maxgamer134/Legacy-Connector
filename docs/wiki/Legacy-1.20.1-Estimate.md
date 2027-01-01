# Estimate: legacy 1.20.1 Forge mods (and Sinytra Connector Fabric mods) on NeoForge 1.21.1

Research note. **Roadmap (2026-11-04): 1.20.1 comes before 1.16.5**, right after 1.12.2; groundwork so far is the Forge to NeoForge rename tables under `loader/src/main/resources/legacyconnector/forward/1.20.1/`. Back to [Home](Home.md). Latest pack measurement (506 jars of ATM 9, with native-versus-abandoned split and the baseline to compare re-runs with): **[Legacy-1.20.1-ATM9-Run](Legacy-1.20.1-ATM9-Run.md)**. Written 2026-11-01 from the repository state and general knowledge of the
Forge 47 / NeoForge 21.1 APIs. Figures about third-party APIs were not re-verified against the 1.20.1 sources; check them when the work starts.
**There are no 1.20.1 jars in `test-mods*`** (they hold 1.7.10 and 1.12.2 jars, plus a Curios 1.21.1 jar in `test-mods/modern-deps`), so "which APIs
real mods use most" below is an expectation, not a measurement. Milestone 0 is to collect a corpus and measure it with the tool described in the plan.

## Current state (2026-11-15)

Summary of the Alpha as of this date; the numbered status sections below are the history, and the measured pack runs are in [the ATM 9 run](Legacy-1.20.1-ATM9-Run.md).
`TRANSFORMER_VERSION` 95.

- **Numbers.** ATM 9 pack, 506 jars, offline link check (`atm9_run.py`): 141 link fully (127 the same morning); the rest have unresolved references or
  are engine patches and library jars. A link is not proof that the mod runs. On a headless server the suites `atm9-1201-stable`, `atm9-1201-1`, `-2` and
  `-3` start (reach "Done"); the other batches are not claimed here, and a mod that starts has not been played.
- **Translation.** In-place remap (SRG to Mojang names, Forge to NeoForge), then the Minecraft 1.20.1 to 1.21.1 migration tables (call rewrites, class
  stand-ins, override bridges, handle rewrites), Forge API facades, and **soft links**: a reference to a symbol 1.21.1 lacks is bound to a stand-in
  or helper instead of failing the jar.
- **Removed members and mixins.** Access transformer lines naming members that no longer exist are dropped instead of failing the mod. So are lines
  that would open a field NeoForge's coremod turns into a getter (`Biome.climateSettings`/`specialEffects`, `Structure.settings`, `FlowerPotBlock.potted`):
  the coremod requires them to be private and otherwise refuses the class, which stopped the whole game. The mod's reads of those fields call the
  getter instead (`GetterFieldCompat`), which also returns the value with biome and structure modifiers applied. Mixins whose
  targets changed are repaired or dropped one by one; an accessor interface of a removed field becomes a helper call at its call sites (round 6,
  `WorldGenRegion.structureManager`).
  Shadows of a method whose 1.21.1 counterpart changed its parameter types are retargeted generically (`Mixin1201.retargetShadowWithConvertedTypes`,
  the conversion rules of the call adapter): a registry value became its `Holder` (`Frog.setVariant(FrogVariant)`, effects, attributes, instruments,
  cat and painting variants), the mixin's calls wrap the value in its registered holder (`HolderCompat.holderOf`: the built-in registries, then the
  data-driven registries of the current world, else a direct holder) and unwrap a holder result; an erased generic bridge (`setVariant(Object)`) is never a
  counterpart. A mixin into a class the layer hosts with a stand-in (`PotionUtils`, `Checkbox`...) applies to the stand-in when it declares every member the
  mixin reaches (`stand-in-mixin-targets.tsv`). A mod that adds constants to the enum `MapDecoration.Type` (a `$VALUES` shadow and a constructor invoker)
  is merged into the stand-in enum `LegacyMapDecorationType` like into the real one: the constant it creates is an extension constant, `MapDecorations1201`
  registers a 1.21.1 `MapDecorationType` for it (`legacyconnector:extension/<name>`) and a client renderer asks the decoration's `render(int)` (put back by
  `MapDecoration1201Mixin`, listed as an `E` row so a mod's injection into it applies; the red X is drawn when the mod does not draw).
- **Data conversion** (`DataConverter1201`): pack folder names, recipes (results and ingredients as item stacks), item NBT to data components with the
  rest in `custom_data`, loot functions (`set_nbt`, `copy_nbt`...), item predicates, state predicates, `forge:` to `neoforge:` ids and Forge tags to
  convention tags. **Create 0.5 recipes** (`create:mixing`, pressing, mechanical crafting, sequenced assembly and the rest of the family) are rewritten to
  the Create 6 format, so add-ons' data loads.
- **Forge API.** `ModConfig` facade (`LegacyModConfig`, `ConfigFileTypeHandler`, subclasses by mods), raw network channels that deliver, library networking over
  one payload type (Balm 7, Resourceful Lib 2), `@ObjectHolder`, `Lazy`, `OptionalMod`, brewing (`LegacyBrewing`: the legacy `PotionBrewing` mixes are
  replayed into NeoForge's brewing event), a **recipe serializer adapter** (the legacy `fromJson`/`fromNetwork`/`toNetwork` of code serializers, and the
  vanilla serializers' helpers, over codecs and stream codecs), loot serializer stand-ins, `ItemPredicate` and `MeleeAttackGoal` stand-ins.
- **Tolerance while 1.20.1 mods are loaded** (inactive without them): directions written in capitals in pack files (`"direction": "DOWN"`) are read, a
  block or potion name that does not exist answers the registry default as 1.20.1 did instead of stopping the registry load, an unloaded config value answers its
  default, intrusive holders may be made while the registry is frozen (only from a translated jar's frame).

Known approximate or open:

- The tolerant name lookup is an approximation of a global 1.20.1 behaviour; a pack file naming an absent block becomes air, as then.
- `Tier.getTag()` answers null. The mob effect packet never asks the client to blend. Static animal food fields that mods *write* (`Chicken.FOOD_ITEMS`,
  `Parrot.TAME_FOOD`, Croptopia) have no rule: 1.21.1 foods are tags.
- Not run in a game: the recipe serializer adapter (no mod of the server sets had a code serializer; a set with Create, cfm or Immersive Engineering would),
  `LegacyBrewing` (needs a server with Tinkers' Construct or Create), the Create recipe conversion in game, raw network channels with two peers.
- Loot tables naming `minecraft:sweeping` (now `sweeping_edge`) fail to parse (Better Dungeons chests); `set_nbt` with a potion that is not vanilla still fails.
- Mixin `AccessorMapItem` of Repurposed Structures does not apply (warning only).
- Left by value: `BalmBlockEntity` super calls, `CodecPacketHandler`/`ByteCodec` (Chipped), Jade 15 UI styles, `ModConfig` final-class subclasses beyond the
  facade, banner and cauldron interaction return types, `ClientboundExplodePacket` constructor. List: `tools/dev/agent-tasks/1.20.1-symbols-leftovers.md`.

## 1. How 1.7.10 and 1.12.2 are structured today

| Layer | Where | Size | Role |
|---|---|---|---|
| Loader (FML locator service) | `loader/src/main/java/.../loader` | 69 files; `transform/` about 3,400 lines | Detects the legacy version (`LegacyVersion` enum), translates the jar into `.legacyconnector/cache` |
| Remap | `LegacyRemapper`, `mapping/McpMappings` | 270 + 90 lines | Relocates `net/minecraft`, `net/minecraftforge`, `cpw/mods/fml`, LWJGL 2 into `legacyconnector/v1_x/...`; SRG ids to MCP names |
| Link | `ShimLinker`, `shim/ShimIndex`, `synth/*` | about 390 + 2,800 lines | Resolves every reference against the hand-written shim, else generates a stub class from `hierarchy.txt` |
| Other transforms | `OptionalStripper`, `SideOnlyStripper`, `JavaCompatRedirects`, `AbsentDependencyStubber`, coremod runner, `CrossVersionPackages` | rest of `transform/` | Reproduce legacy loader behaviour, Java 8 to 21 fixes |
| Resources | `resource/LegacyResourceConverter` | 395 lines | Lang, textures, models to 1.21 formats |
| Shim | `src/main/java/legacyconnector/v1_7_10` (1,273 files), `v1_12_2` (1,953 files) | about 3,200 files | A re-implementation of the whole legacy API (Block, Item, World, IBlockState, ...) as views over modern objects |
| Bridges and platform | `org/kylebeep/legacyconnector/v1_7_10/bridge` (181 files), `v1_12_2` (142 files), `core/LegacyPlatform`, `Platform1122` | about 320 files | Run the legacy lifecycle, turn legacy registrations into modern registries, data packs, capabilities, menus, world gen |

The central design fact: **the legacy world is a different class model** (numeric ids and metadata, `World`/`IBlockState`, `IIcon`,
`cpw.mods.fml`), so the shim must re-implement it, and legacy packages are relocated so two `net.minecraft.client` never share a module. That
costs thousands of hand-written classes, which is why 1.12.2 is still "server side only" after months of work.

## 2. 1.20.1 is a different kind of problem

Forge 1.20.1 mods use the *same class model* as 1.21.1: `Block`, `Item`, `BlockEntity`, `ResourceLocation`, `PoseStack`, registries,
`DeferredRegister`, JSON blockstates and models, data-driven recipes/loot/tags, mixins. The difference is a long tail of **signature,
type and format changes** (MC 1.20.2, 1.20.3, 1.20.5/1.20.6 and 1.21 each broke a lot) plus the Forge to NeoForge split. Consequences:

- A hand-written shim of the 1.20.1 API is wasteful: most of it would copy the 1.21.1 classes. No relocation of Minecraft packages is
  needed or wanted (mod code should call the real classes).
- The work is a **bytecode migration tool** (what Sinytra and the "mod porting" tools do offline, here done at load time) plus a **thin
  adapter library** for the pieces whose semantics, not just names, changed. The synth stub generator is still useful for the residue.
- Overridden methods are the hard part: a mod that overrides `BlockEntity.load(CompoundTag)` is not fixed by renaming a call site; the
  translator must add a bridge method (`loadAdditional(CompoundTag, HolderLookup.Provider)` calling `load`), as javac bridge methods do. That
  needs the hierarchy of both versions (the repo already has hierarchy data tooling in `synth/LegacyHierarchyData` and `transform/Hierarchy`).

### 2.1 Names

- 1.20.1 Forge jars are **SRG-named at runtime** (`m_46859_`, `f_46441_`, class names are Mojang names). NeoForge 1.21.1 runs with
  **Mojang names**. Step 1 is SRG to Mojang for 1.20.1: tables come from the 1.20.1 MCPConfig/Forge `joined.tsrg` plus Mojang's mapping file. This is
  the same shape as `McpMappings` (SRG id to name table, id unique, no owner context), so about a day to adapt.
- Step 2 is the 1.20.1 Mojang name to the 1.21.1 Mojang name for everything Mojang moved or renamed (e.g. `net.minecraft.world.Container`
  users to `RecipeInput`, `ItemStack.getTag` to components, `ResourceLocation` constructors, `RenderSystem`/`BufferBuilder` calls). There is no
  ready table. Build one by diffing the two official mapping files (matching through the obfuscated names is unreliable across versions;
  match by structure and fill the rest by hand) and keep it as a data file like `hierarchy.txt`. Expect an automatically derived 60 to 70% (pure moves and renames) and a manual list for the rest.
- Forge to NeoForge: `net.minecraftforge.*` to `net.neoforged.neoforge.*`, `net.minecraftforge.fml.*` to `net.neoforged.fml.*`, `@Mod`
  constructor injection (`IEventBus`, `ModContainer`), `mods.toml` to `neoforge.mods.toml`. Mostly package maps; the semantic part is below.

### 2.2 Main API gaps (Forge 47 / MC 1.20.1 versus NeoForge 21.1 / MC 1.21.1)

| Area | Change | Mechanical? | Adapter needed |
|---|---|---|---|
| Event bus | `MinecraftForge.EVENT_BUS` to `NeoForge.EVENT_BUS`; `@Mod.EventBusSubscriber` kept; `FMLJavaModLoadingContext.get().getModEventBus()` removed (inject into the constructor); many event classes renamed/moved or changed fields (`TickEvent` to `*Tick.Pre/Post`, `RegisterEvent`, `LivingHurtEvent` to `LivingDamageEvent.*`) | Partly | Event translation layer for renamed events (about 40 commonly used) |
| Registries | `DeferredRegister`/`RegistryObject` to `DeferredRegister`/`DeferredHolder`; `ForgeRegistries` to `BuiltInRegistries`; registry objects keyed by `ResourceLocation.fromNamespaceAndPath` | Mostly | `RegistryObject` as a subclass facade of `DeferredHolder` |
| `ResourceLocation` | public constructors gone (`new ResourceLocation(ns, path)` to `fromNamespaceAndPath` / `parse`) | Yes (invoke rewrite of `<init>`) | None |
| Item NBT | `getTag`/`getOrCreateTag`/`setTag`/`hasTag` and `ItemStack` NBT replaced by **data components** (1.20.5) | No | `ItemStackNbt` helper that maps NBT to `CUSTOM_DATA`, and known keys (Damage, display, Enchantments, AttributeModifiers, BlockEntityTag) to their components, both directions. Large, central, lossy at the edges |
| Item construction | `Item.Properties` (food, tool tiers, armor materials, attribute modifiers, `hurtAndBreak(int, LivingEntity, Consumer)`) reworked; `Tier`/`ArmorMaterial` registry based | No | Facades for `Tiers`, `ArmorMaterial` holders, `FoodProperties` builder |
| Block entities | `load`/`saveAdditional` gain `HolderLookup.Provider`; `getUpdateTag`, `getUpdatePacket` same; `onDataPacket` | Via bridge methods | Bridge-method generator (above) |
| Interactions | `Block.use` split into `useItemOn`/`useWithoutItem` (1.20.5); `InteractionResult`, `ItemInteractionResult` | Via bridge methods | Bridge dispatch |
| Capabilities | `LazyOptional`, `ICapabilityProvider`, `getCapability(Capability, Direction)` to `BlockCapability`/`ItemCapability` registered with `RegisterCapabilitiesEvent`; item capabilities attach to item types, not stacks | No | Adapter: `LazyOptional` facade plus a registration shim that reads the mod's `getCapability` overrides. The repo already exposes legacy containers as capabilities (`CapabilityRules`, `BuiltinAdapters`), the same machinery in the other direction |
| Networking | `SimpleChannel`/`NetworkRegistry`/`FriendlyByteBuf` messages to `CustomPacketPayload` + `StreamCodec` + `RegisterPayloadHandlersEvent` | No, but contained | `SimpleChannel` facade that registers one generic payload per message class and keeps the mod's encode/decode lambdas. about a day of work at this project's pace for such a facade |
| Recipes | `Container` to `RecipeInput`; `Recipe`/`RecipeSerializer` use `MapCodec` + `StreamCodec`; `assemble(Container, RegistryAccess)` to `assemble(RecipeInput, Provider)`; custom serializers need codecs | Partly | Bridge methods plus a codec derived from the mod's `fromJson`/`toNetwork`. JSON: result `item` to `id`, `count` stays, ingredient `{"item":..}` unchanged, `nbt` to `components`; **folders become singular** (`recipes` to `recipe`, `loot_tables` to `loot_table`, `advancements` to `advancement`, `structures` to `structure`, `tags/blocks` to `tags/block`) |
| Loot | `LootContext`/`LootParams` renamed; functions `set_nbt`, `enchant_with_levels` and enchantments are **data-driven** since 1.21 (no `Enchantments.*` constants, enchantments are `Holder` from registry); Global Loot Modifier codec changes | Partly | Enchantment lookup helper; loot JSON rewriter |
| Damage, enchantments, worldgen | Damage types data-driven since 1.19.4 (already in 1.20.1); enchantments new in 1.21; noise settings, density functions, structure sets changed formats | Data rewrite | JSON converters per type |
| Entities | `defineSynchedData()` takes a `SynchedEntityData.Builder`; attribute/`MobEffect` holders; `Entity.hurt`/`DamageSource` unchanged mostly | Via bridge methods | Small |
| Rendering | `VertexConsumer.vertex(..).color(..).endVertex()` to `addVertex/setColor`; `BufferBuilder`/`Tesselator` begin/end (1.21); `RenderType`, `RenderStateShard` changes; `BakedModel` quads and `ModelData` APIs; Forge client extensions to `IClientItemExtensions`; item model overrides; `GuiGraphics` mostly stable | Partly | Vertex-call rewrite plus `Tesselator` facade; the existing `Rendering` work (tile renderers, GL emulation) does not apply |
| Menus / screens | `MenuType`, `AbstractContainerMenu` stable; `NetworkHooks.openScreen` to `Player.openMenu(provider, buf writer)` | Yes | Small |
| Config | `ForgeConfigSpec` to `ModConfigSpec`; `ModConfig.Type` | Package map | None |
| Mixins and ATs | Mixins carry refmaps in SRG and target 1.20.1 methods; ATs use SRG names | No | Retarget refmaps SRG to Mojang (1); the mixin *targets* often changed, so many fail (see risks) |
| Mod metadata | `META-INF/mods.toml` to `META-INF/neoforge.mods.toml`, dependency `forge` to `neoforge`, loader/version ranges | Yes | `ModMetadataGenerator` already generates metadata |
| Libraries | Curios, GeckoLib, Patchouli, JEI, Architectury, Cloth Config, Create, Mekanism ... each changed API too (Curios 1.21 uses attribute slots/data components; GeckoLib 4 package stable; Architectury major version bumps; Create 0.5 to 6 is a rewrite) | No | One adapter per popular library, same as Baubles to Curios today |

### 2.3 How Sinytra Connector does it, and what that implies

Connector runs **Fabric mods of the same Minecraft version** on Forge/NeoForge (for 1.21.1 it runs Fabric 1.21.1 mods on NeoForge 1.21.1). It does
not cross Minecraft versions. Its pieces: remap Fabric intermediary names to the runtime mapping, a "Forgified Fabric API" implementing the Fabric API
on top of the loader, a transformer that adapts Fabric mod classes, and a mixin remapping layer. All of it relies on both sides having identical
Minecraft classes. So:

- "Sinytra compatibility" in this project has two readings. (a) Make the 1.20.1 layer coexist with Connector 1.21.1 in a pack: legacy
  Fabric 1.21.1 mods are Connector's job, nothing to do except not break its class loading. (b) Run **Fabric 1.20.1** mods on NeoForge
  1.21.1, which no tool does: intermediary 1.20.1 to Mojang 1.20.1 (Fabric ships its mapping, simple), then the same 1.20.1 to 1.21.1 migration as for Forge
  mods, then hand over to Connector as if the jar were a Fabric 1.21.1 mod (its Fabric API 1.21.1 differs from the 1.20.1 one: `FabricLoader`,
  events, `FabricItemSettings` to `Item.Properties`, networking API v1 to payloads). Reading (b) multiplies the effort of the Forge side by about 1.5 and
  depends on Connector's stability; do it last, if at all. Fabric mods also lean heavily on mixins, the most fragile part.

## 3. Approach options

| Option | Description | Effort | Verdict |
|---|---|---|---|
| A. Hand-written shim like 1.7.10/1.12.2 | Copy 1.20.1 API under a relocated package and re-implement it over 1.21.1 | the largest option (roughly the 1.12.2 effort again: 169k lines), thousands of classes | Reject: duplicates classes that exist in both versions |
| B. **Bytecode migration + thin adapters** | Remap SRG to Mojang 1.20.1, apply a 1.20.1 to 1.21.1 member/class migration table, generate bridge methods for changed overrides, redirect removed APIs to static helper classes, convert resources, translate Forge to NeoForge | about 25 to 30 agent-days to broad coverage (2 to 4 weeks wall-clock); first mods load within 3 to 5 days | Recommended |
| C. Synth only | Like B but resolve every miss with generated defaults | Cheap, loads mods, content silently broken | Use as the residue fallback only |
| D. Wait for ports | Most popular 1.20.1 mods already have 1.21.1 NeoForge ports | 0 | Real alternative: value is limited to abandoned mods; the project rule that mods with 1.21.1 versions get low priority applies strongly here |

Honest value check: the 1.7.10 and 1.12.2 targets exist because those mods have no 1.21 equivalents. For 1.20.1 the abandoned-mod set is much smaller
(1.20.1 is a long-lived version, many modpacks, plenty of mods stopped there: Tinkers' Construct 3 (see Compatibility-and-Status), some Twilight-era
content mods, many Forge-only packs). Pick the corpus before committing.

## 4. Reusable parts

| Part | Reuse |
|---|---|
| Locator, per-jar cache, provenance watermark, translation pool, progress | Directly (add `V1_20_1` to `LegacyVersion`; its `shimPrefix` becomes empty/identity, so that enum needs a mode flag) |
| `LegacyRemapper` (ASM `Remapper` with class/member tables) | Core of steps 1 and 2; table loading from `McpMappings` generalised |
| `CheckJar` / `checkLegacyMod` offline link check | Very valuable: link-check a 1.20.1 jar against the real NeoForge 1.21.1 jar to count missing symbols, i.e. an automatic gap report for the corpus |
| `synth/*`, `AbsentDependencyStubber`, `OptionalStripper`, `SideOnlyStripper` (`@OnlyIn`), `JavaCompatRedirects` (not needed, Java 17 bytecode runs on 21) | Stub residue, `@Optional`-style mod checks, side stripping |
| `ModMetadataGenerator`, `DirectoryMods`, `SplitPackageResolver`, `CrossVersionPackages`, `LegacyMixinPlugin` | Metadata, loading, library clashes |
| `LegacyResourceConverter` | Structure reusable, rules differ (mostly JSON rewrites, not texture/model rewrites) |
| Capability, recipe-to-datapack, loot and biome-modifier bridges | Concepts and `CapabilityRules`/`BuiltinAdapters` shared; the 1.20.1 side is mostly pass-through since the target API is native |
| Everything in `legacyconnector/v1_7_10`, `v1_12_2` and their bridges | Not reusable (different class model) |

New: a version-diff table builder (mapping diff), bridge-method generator, `ItemStack` NBT to components layer, `SimpleChannel` facade, event
renames, JSON format rewriter, per-library adapters, mixin/AT retargeting.

## 5. Effort per component (agent-days of wall-clock work, several agents in parallel)

Rewritten 2026-11-06. The first version of this table was in engineer-weeks (about 60 weeks in total), a conventional estimate that ignored how this
project has actually moved: the first commit is 2026-10-10 and by 2026-11-06 the repository holds the 1.7.10 shim (112k lines), the 1.12.2 shim
(169k lines) and the 1.20.1 groundwork. The numbers below keep the old table's relative sizes, converted at that measured pace (roughly one agent-day of
parallel work per old engineer-week for the mechanical parts, less where tooling already exists).

| Component | Days |
|---|---|
| Version plumbing, corpus collection, gap-report tool (link check against 1.21.1) | 0.5 to 1 |
| SRG to Mojang 1.20.1 table and remapper mode (no relocation) | 0.5 |
| 1.20.1 to 1.21.1 mapping/migration table (diff tooling + manual fix list) | 2 to 3 |
| Forge to NeoForge package map, `@Mod` constructor/lifecycle, config, metadata | 1 |
| Bridge-method generator for changed overrides (block entity, interaction, recipe, entity data) | 1.5 |
| Registry/DeferredRegister/RegistryObject facade, `ResourceLocation`, `ForgeRegistries` | 1 |
| `ItemStack` NBT to data components layer, item properties/tiers/armor/food | 2 to 3 |
| Capabilities facade (`LazyOptional`, attach/provide), item capabilities | 1 to 1.5 |
| Networking facade (`SimpleChannel`) | 1 |
| Events (renames, moved fields, 40+ events) | 1 to 1.5 |
| Recipes and recipe serializers, JSON converters (recipes, loot, advancements, tags, folder renames) | 1.5 to 2 |
| Loot, enchantments, damage sources | 1 |
| Rendering and client (vertex builder calls, model APIs, screens, client extensions) | 2 to 3 |
| Mixin refmap/AT retargeting, mixin target failures triage | 1.5 |
| Worldgen data formats and features | 1 |
| Library adapters (Curios, GeckoLib, Patchouli, JEI, Cloth Config, Architectury; Create not feasible) | 2 |
| Testing, bug triage, corpus runs, compat site data (ongoing, 25% of the above) | 5 |
| **Total to broad coverage** | **about 25 to 30 agent-days, i.e. roughly 1 to 2 weeks of wall-clock time with about five agents in parallel** |
| Fabric 1.20.1 via Connector (reading b) | +4 to 6 |

Still plus or minus 40%, and the long tail after "broad coverage" is open-ended (it is the issue list, as for every version).

## 6. Biggest risks

1. **Mixins.** Forge mods use mixins into vanilla; their targets (method descriptors, injection points, local variable indexes) changed in 1.20.2 to 1.21.
   Mappings cannot repair a changed target. Expect a large share of mods with vanilla mixins to fail or misbehave; each is a mod-specific problem.
   Mitigation: classify by mixin count in the gap report, support the 80% that use few simple mixins, skip the rest with a message.
2. **Item data components.** NBT-based items (tools with custom tags, backpacks, armor with stored data) have no 1:1 form; lossy mapping makes saves and
   tooltips subtly wrong. It is the highest correctness risk and touches almost every mod.
3. **Library ecosystem.** A 1.20.1 mod depends on 1.20.1 versions of Curios, GeckoLib, Create, Mekanism... which will not load; each needs a bridge
   or a 1.21.1 port that has a different API. The long tail exceeds the effort table.
4. **Value.** Most 1.20.1 mods that matter already have NeoForge 1.21.1 ports; the abandoned set may be too small to justify the roadmap slot. Measure first.
5. **Maintenance.** The migration table is tied to 1.21.1; NeoForge 21.x point updates and the project's own move to later Minecraft versions
   (1.21.4+) change many of the same symbols.
6. **Rendering.** Custom `RenderType`/shader/vertex code (GeckoLib-free mods that draw by hand) breaks in many small ways with no compile-time guide.
7. **Sinytra reading (b).** Depends on a third-party transformer whose internals shift between releases.

## 7. Milestones (wall-clock, corrected 2026-11-06)

| # | Milestone | Wall-clock |
|---|---|---|
| 0 | Corpus and gap report | about 1 day |
| 1 | First mod loads on a server | 1 to 2 days |
| 2 | Content registered across the corpus (60%) | 3 to 4 days |
| 3 | Gameplay: block entities, menus, networking, capabilities, client rendering, main library adapters | about 1 week |
| 4 | Breadth: NBT/component edge cases, worldgen, mixin triage | 1 to 2 weeks |
| 5 | Fabric 1.20.1 through Sinytra Connector (reuse it at runtime, do not port it: MIT licensed, about 9 to 10k lines; our part is the 1.20.1 to 1.21.1 migration of the jar) | +3 to 5 days |

## 8. Recommendation

1. Do milestone 0 before committing anything: collect jars and run the link check to turn this estimate into measured numbers. It reuses existing
   tooling and takes about a day.
2. If the abandoned-mod set is meaningful, take **option B** (bytecode migration + thin adapters), never a hand-written shim. Start with the
   data-heavy, API-light mods (content packs, simple tech/magic mods), which pass milestone 2 early.
3. Keep the existing order of the roadmap but treat 1.20.1 as a separate pipeline sharing only the loader plumbing; 1.7.10/1.12.2 work and the
   shim code stay untouched.
4. Postpone Fabric 1.20.1 via Connector until Forge 1.20.1 reaches milestone 3.
5. Mods with a 1.21.1 NeoForge version get the project's `lowpriority` treatment: prefer pointing users at the port.

## 9. Milestone 0 measurements (2026-11-04)

`./gradlew gap1201` (`loader/.../tools/Gap1201`) renames every reference of a jar (SRG ids to Mojang names with a table from `tools/dev/gen_srg_mojang.py`,
Forge classes with `loader/src/main/resources/legacyconnector/forward/1.20.1/*.tsv`) and checks it against the Minecraft 1.21.1 + NeoForge jar, the JDK and the
other jars of the set. First run on 44 Forge 1.20.1 jars from Modrinth (`test-mods4/`, filled with `fetch_probe_mods.py 1.20.1 test-mods4 --content`):

- Plain content and data packs are cheap: Terralith, Dungeons and Taverns and Vein Miner have no (or 3) code references. Small mods miss 0 to 10 members.
- After the renames the misses cluster. Forge API that needs an adapter (jars affected of 44): `FMLJavaModLoadingContext` and mod event bus injection 30,
  `ForgeRegistries`/`IForgeRegistry` 17, `SimpleChannel`/`NetworkEvent`/`NetworkDirection` about 16, `TickEvent` 15, `LazyOptional`/`Capability`/`ForgeCapabilities`
  13, `DistExecutor` and the `NonNull*` function types 11 (trivial to provide), `ConfigScreenFactory`/`ForgeGui`/`IModInfo` 9.
- Minecraft 1.20.1 to 1.21.1 changes: `new ResourceLocation(String)` (32 jars), `ItemStack` NBT (`getTag`, `setTag`, `save`, `of`, `isSameItemSameTags`; 11 to 17),
  the vertex builder (`endVertex`, `uv`, `Tesselator.getBuilder`, `BufferBuilder.begin/end`; 9 to 17), `FriendlyByteBuf.writeNbt/readItem/writeItem`,
  `MobEffectInstance.getEffect`, `BlockEntity.load`, `Component.Serializer`, `Level.gameEvent`; fields: `MobEffects.*`, `Attributes.*`, `Enchantments.*` (now holders/data driven), `Blocks.GRASS`.
- The heavy mods (Create 490 classes, Quark 368, Sophisticated Backpacks 410, Supplementaries 353) are dominated by the other mods they link against and by rendering.
- Design consequence: relocate only the Forge API that no longer exists into a small facade package (`FMLJavaModLoadingContext`, `SimpleChannel`, `LazyOptional`,
  `RegistryObject`, `NonNull*`, `DistExecutor`, ...), pass everything else through to the real classes.

### 9.1 Second run, 2026-11-07: 140 jars, 72 of them abandoned

Full tables, method and the per-jar classification are in **[Legacy-1.20.1-Corpus](Legacy-1.20.1-Corpus.md)**. Summary of what changed against the 44-jar run above:

- The value check of section 3 (option D) is answered: scanning down Modrinth's Forge 1.20.1 list by downloads until 72 abandoned content mods were found (so the 72 is a cap, not a rate), 72 projects have **no** NeoForge 1.21.1 file on Modrinth or
  CurseForge (Alex's Mobs and Caves, Ice and Fire, Botania, Tinkers' Construct, Blue Skies, Species, Enigmatic Legacy, Spartan Weaponry, Goety Revelation, Steam 'n' Rails, Decorative Blocks...).
  Some have unofficial community ports; none counts as an official one. The abandoned set is large, not marginal.
- Tool fixes: the `Dist` annotation lives in its own API jar (it was reported as a missing class in 94 jars), and the mods' own members are now renamed like the references to them
  (library gaps fell from 12,656 to 1,238 fields). Forge API gaps are unchanged by this.
- Abandoned content mods: 8 data-only, 20 cheap (at most 40 Forge/Minecraft symbols, at most 1 mixin class), 21 medium, 23 heavy. Mixin classes: 30 of the 72 have none, 22 have 1 to 5, 20 have 6 or more.
- Top gaps by number of the 72 abandoned jars: `FMLJavaModLoadingContext` 49, `ForgeRegistries`/`IForgeRegistry` 40, `new ResourceLocation(String)` 39, `DeferredRegister.create(IForgeRegistry, String)` 30,
  `ItemStack.hurtAndBreak(int, LivingEntity, Consumer)` 29, `SimpleChannel` 28, `NetworkEvent$Context` 26, `ItemStack.getTag` 25, attribute fields and `AttributeModifier` 22 to 24,
  `SynchedEntityData.define` 24, `Player.broadcastBreakEvent` 24, `MobEffectInstance` 23, `BlockBehaviour$Properties.copy` 22.
- Recommended order (details in the corpus page): mod loading and registries first (about 50 and 40 jars; that alone loads the data-only and several cheap mods), then `ResourceLocation` and the
  attribute/effect holders, networking, `ItemStack` NBT, vertex builder rewrite, capabilities, bridge methods, mixin triage last; heavy mods (Botania, Tinkers', Alex's, Ice and Fire, Blue Skies) are not a target for milestone 2.

## 10. Status 2026-11-08: Minecraft migration

The Minecraft 1.20.1 to 1.21.1 part of the layer (`loader/.../transform/Mc1201Migration`, tables `forward/1.20.1/mc-*.tsv`, helpers
`org/kylebeep/legacyconnector/v1_20_1/migrate/**`). Runs after the SRG/Forge renames in `Forge1201Transformer`; classes it changes get their frames
recomputed (`Mc1201Hierarchy.frameWriter`, mod classes plus the 1.21.1 class tree `mc-hierarchy.tsv.gz` from `tools/dev/gen_mc_hierarchy.py`).

| Mechanism | Table | What it does |
|---|---|---|
| Call redirect | `mc-calls.tsv` | call (or `NEW/DUP/INVOKESPECIAL` constructor) to a static helper; `=`, `=swap`, `=pop`, `=ret` change a call in place. Not applied when a mod class declares the method on the way up |
| Field | `mc-fields.tsv` | `MobEffects.X`, `Attributes.X`, `GameEvent.X`... are `Holder`s (unwrapped), enchantments are `ResourceKey`s (looked up), loot tables are keys, removed fields come from helpers |
| Rename | `mc-classes.tsv`, `mc-members.tsv` | Class and member renames, including lambda targets (`FriendlyByteBuf.Writer.accept` to `StreamEncoder.encode`). JVM dynamic constants keep their original names while their types and bootstrap references are remapped. |
| Bridge method | `mc-bridges.tsv` | overridden method with a changed signature gets the 1.21.1-shaped method calling the mod's: `BlockEntity.load/saveAdditional/getUpdateTag`, `Block.use` to `useItemOn`, `defineSynchedData`, `Recipe.matches/assemble`, `appendHoverText`, `playerWillDestroy`, `Model.renderToBuffer`, `finalizeSpawn`... `super.` calls get the provider/builder from `MigrateContext`; item and entity hooks (`OverrideHooks1201`): `Item.getUseDuration/isCorrectToolForDrops/canBeHurtBy` (a parameter more), `lerpTo`, `ignoreExplosion`, `getExperienceReward` to `getBaseExperienceReward`, `Raider.applyRaidBuffs`, `Mob.canBeLeashed(Player)` (the nearest player), `getPassengersRidingOffset`/`getMyRidingOffset` to the attachment points, `getMobType` to `isInvertedHealAndHarm`, `getEyeHeight(Pose, EntityDimensions)` of a plain entity to its dimensions, `getDefaultAttributeModifiers(slot)` to the stack method plus an `ItemAttributeModifierEvent` listener for items whose prototype already has the component; `mark:` rows (no new method) make the class implement an interface (`LegacyRaritySource`, `LegacyMobTypeSource`, ...) through which the layer reads the old method (`ItemStackLegacyRarityMixin` for the rarity: 1.21.1 has no hook) |

Helpers: `ItemStackNbt` (NBT over `CUSTOM_DATA` plus Damage, display, Enchantments, BlockEntityTag... components), `HolderCompat`, `VertexCompat` and
`CompatBufferBuilder` (`BufferBuilder` is renamed to it; `Tesselator.getBuilder/end`), `MiscCompat`, `RecipeCompat`, `BridgeHelpers`, `ClientCompat`.
**Item data, 1.14.4 to 1.20.1.** The tag a mod gets from a stack is a live view (`LiveItemTag`): its own keys are the stack's custom data, every key vanilla has since moved
into a component is converted both ways when it is read or written (`ItemTagKeys`: enchantments, `display`, `AttributeModifiers`, `HideFlags`, `CanDestroy`/`CanPlaceOn`,
`BlockEntityTag` with its parts, `EntityTag`, `BlockStateTag`, potions, books, fireworks, `SkullOwner`, `Trim`, crossbow, bundle, stew, map and lodestone keys; the number keys
`Damage`, `RepairCost`, `Unbreakable`, `CustomModelData`, `map` in `LiveItemTag`). Only a value that changed is written. What the game cannot take (an unknown enchantment or
block, a malformed name, a book title that is too long) stays in the custom data under the old key and is read back; what the old form cannot name stays in the component. Keys with
everyday names (`pages`, `Items`, `Effects`...) are vanilla's only on the items vanilla reads them from. Limits: a tag a mod puts in and changes afterwards without
fetching it again is not seen, a modifier's name reads as its id, and `BlockEntityTag.SkullOwner` stays block entity data.
Enchantments, trims and banner patterns need a world's registries: written while mods load (a recipe's result), they wait in the old form and move to their
components when a mod reads the stack in a world or the game copies it (`WaitingItemData`).

Measured with `./gradlew gap1201 -Pgap.translate=true` (jars go through the real transformer; 248 Forge 1.20.1 jars of `test-mods4`), Minecraft symbols still
unresolved, distinct/jar occurrences: before (groundwork, `ResourceLocation` factories only) classes 612/1668, methods 1792/9210, fields 526/2417; after
classes 610/1610, methods 1393/4700, fields 291/558. `./gradlew verify1201 -PverifyDir=<-Pgap.translated.dir>` links the translated classes with the JVM verifier:
54 of 73,000 linkable classes are invalid, none involve the migration helpers (API visibility changes, `ModelResourceLocation` no longer a `ResourceLocation`).

Open: `ArmorMaterial`/`Tier` implementations, custom `Enchantment` subclasses (data-driven now), `MobType`, `RenderSystem.getModelViewStack`, `LootDataManager`,
recipe serializers (codecs), datagen, super-constructor calls of changed constructors (only `=swap` ones), mixin triage (see section 13).
## 11. Status 2026-11-08: milestone 1 (Forge API facades)

**Milestone 1 reached:** a Forge 1.20.1 content mod loads and registers its content on a NeoForge 1.21.1 server through the layer. Another Furniture 3.0.4 registers
174 blocks, 159 items, 1 entity type and 4 block entity types (`run-subtest/mods/1.20.1/`, `experimental.forge1201`; the server self test logs
`1.20.1 content registered: ...`), and Calcmod and ClearDespawn construct and finish loading beside it (server reaches "Done"). Facades live in `src/main/java/legacyconnector/v1_20_1`
(Forge classes that no longer exist; the translator prefers them to the rename tables), the runtime half in `org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime`.

| Area | What exists |
|---|---|
| Mod loading | `FMLJavaModLoadingContext`, `ModLoadingContext.registerConfig` (call rewrite), `DistExecutor`, `NonNull*`, `IExtensionPoint$DisplayTest`/`NetworkConstants` (accepted; NeoForge reads no display test), `registerDisplayTest` on `ModLoadingContext`/`ModContainer` (call rewrite: the display test becomes the container's `DisplayTest` extension point, as in Forge; issue 645. `registerDisplayTest` is in the 1.20.x Forge sources; the first Forge 47 build with it is not checked), `IEventBus.register` on classes without subscribers (Forge allowed it), `ForgeSpawnEggItem` to `DeferredSpawnEggItem`, `mods.toml` to `neoforge.mods.toml` with the manifest's `MixinConfigs` as `[[mixins]]`, nested jars in `META-INF/jarjar` (MixinExtras dropped, Forge mods inside translated) |
| Registries | `ForgeRegistries` (+`Keys`), `IForgeRegistry`, tag views over the vanilla registries; `RegistryObject` stays `DeferredHolder` with the missing methods (`isPresent`, `ifPresent`, `map`...) as call rewrites; `DeferredRegister.create(IForgeRegistry, ..)` and `RegisterEvent.getForgeRegistry` rewritten |
| Capabilities | `LazyOptional`, `Capability`, `CapabilityManager`/`CapabilityToken`, `ForgeCapabilities` (item, fluid, energy tied to the NeoForge keys), `ICapabilityProvider`/`Serializable`, `AttachCapabilitiesEvent`; every `getCapability` call goes to `Caps1201`, classes declaring it get the facade interface, and `Forge1201Runtime` registers NeoForge providers for all block entity and entity types of the legacy mods |
| Networking | `SimpleChannel` (one payload type per channel, the mod's own encode/decode), `NetworkRegistry`/`ChannelBuilder`, `NetworkEvent.Context`, `NetworkDirection`, `PacketDistributor`, `NetworkHooks.openScreen`, `PlayMessages$SpawnEntity` |
| Events | `TickEvent` (server, level, player, client, render) posted from NeoForge's `*TickEvent.Pre/Post`; `RegisterCapabilitiesEvent` fired on the legacy mods' buses |
| Tools | `forward/1.20.1/forge-call-rewrites.tsv` (data), `ForgeApiRewrites1201`, `Forge1201ApiTest`; `gap1201` counts facades and call rewrites as present and prints `unresolved Forge-API symbols` per jar |

Measurement on the 60-jar set of the first run (`gap1201`, same jars): unresolved Forge-API symbols **1172** (groundwork facades only) to **599**; part of the drop is the tool now
indexing the FML and bus jars. Not done in the Forge API: generic filtering of `AttachCapabilitiesEvent<T>` (all handlers see all objects), item capabilities (`Item.initCapabilities`), renamed
or removed events that need semantic adapters (`PlayerSleepInBedEvent`, `LivingHurtEvent`...), `ConfigScreenFactory`/gui overlays, `ModList`/`IModInfo` extras, `RecipeBookType.create`
(enum extension), `INBTSerializable` with the old signatures. What blocks milestone 2 outside the Forge API (Minecraft side): mixins that fail hard when a target changed (Clumps,
Spartan Weaponry, Bygone Nether abort the whole launch), data-driven `Enchantment` subclasses, `StairBlock`/`GlassBlock` changes, `ItemPredicate.serializeToJson`, mods registering custom stats in common setup (frozen registries), library mods (GeckoLib, PuzzlesLib, Resourceful Lib, Architectury).

## 12. Status 2026-11-08: data and resources

The `data/**` and `assets/**` side of a Forge 1.20.1 jar is converted at translation time by `loader/.../resource/DataConverter1201.java` (called from `Forge1201Transformer`; a pure function of path
and bytes, unit tests in `DataConverter1201Test`, offline runner `loader/.../tools/Data1201Tool.java`, measurement `tools/compat/data1201.py`). The per-category numbers over the 60 corpus jars
are in [Legacy-1.20.1-Corpus](Legacy-1.20.1-Corpus.md) section 8: before, 19.7k pack files sat in folders 1.21.1 does not read (every data folder was plural in 1.20.1) and about 12k more files had a changed format; after, the checker finds no breaking file.

What is converted:

- **Folders**: `recipes`, `loot_tables`, `advancements`, `structures`, `functions`, `item_modifiers`, `predicates` and `tags/{blocks,items,fluids,entity_types,game_events,functions}` become singular
  (1.21); `data/<ns>/forge/{biome_modifier,structure_modifier}` becomes `data/<ns>/neoforge/...`; `data/forge/loot_modifiers/global_loot_modifiers.json` becomes `data/neoforge/loot_modifiers/...`.
- **Tags**: `forge:` tags become the convention tags `c:` (`#forge:ingots/iron` is `#c:ingots/iron`; plural/segment renames such as `glass` to `glass_blocks`, `cobblestone` to `cobblestones`, `shears` to
  `tools/shear`, derived from NeoForge 21.1's own `data/c/tags`), also the files of `data/forge/tags` (moved to `data/c/tags`, collisions merged).
- **Recipes** (vanilla recipe types; a mod's own type keeps its own format, its serializer reads it): `result` string or `{item,count,nbt}` becomes `{id,count,components}` (stonecutting's sibling `count`
  moved in), item NBT becomes data components where there is a form (potions, enchantments, stored enchantments), other NBT is dropped and counted (`nbt_dropped`); `forge:nbt` ingredients become
  `neoforge:components` where that says the same; a `forge:nbt` ingredient, and a `forge:partial_nbt` one with a mod's own keys, stays as it is and is read by the layer with
  Forge's own test (`StrictNbtIngredient1201`: the same damage and the very same tag; `PartialNbtIngredient1201`: the stack's tag contains the given one); top-level `conditions` becomes `neoforge:conditions`; `forge:conditional` becomes one file per branch (`name.json`, `name_alt1.json`...), of which the first whose conditions hold is loaded, under the id `name` (`ConditionalChoices1201`).
- **Loot tables / modifiers**: `looting_enchant` to `enchanted_count_increase`, `random_chance_with_looting` to `random_chance_with_enchanted_bonus`, `set_nbt`/`copy_nbt` to `set_custom_data`/`copy_custom_data`
  (`{Potion:..}` to `set_potion`), `set_attributes` (uuid dropped, id added, operation names), `enchant_with_levels.treasure` to `options`, `enchant_randomly.enchantments` to `options`, `set_contents.type`
  to `component`, `loot_table` entry `name` to `value`, `match_tool` item predicates, `forge:can_tool_perform_action` to `neoforge:can_item_perform_ability`.
- **Advancements**: `display.icon {item,nbt}` to `{id}`, item predicates in trigger conditions (`tag`/`nbt`/`enchantments`/`potion`/`durability` to `items` and `predicates`), `conditions` to `neoforge:conditions`.
- **`forge:` ids** in `type`/`loader`/`condition` (conditions, biome modifiers, ingredient types, global loot modifier types) become `neoforge:`; ids renamed since 1.20.1 (`minecraft:grass` to `short_grass`,
  `scute` to `turtle_scute`, `sweeping` to `sweeping_edge`); dimension types get the 1.21 `monster_spawn_*` fields; models: `forge:` loaders (`forge:bucket` is `neoforge:fluid_container`), `forge_data`
  (NeoForge throws on it), `forge:item/default` parents.
- **Metadata**: `pack.mcmeta` gets format 34/48 and the open `supported_formats`; `mods.toml` already became `neoforge.mods.toml` (`mandatory` to `type`, loader/minecraft/forge ranges); now also the version
  ranges of other mods' dependencies are opened to `[0,)` (a 1.20.1 range like `[1.20.1-x,1.21)` rejects the 1.21.1 build) and `displayTest` is dropped.
- **Worldgen leniency**: 1.21 aborts the whole world load when one worldgen element does not parse, where 1.20.1 logged and went on. Known cases are repaired (Dungeons and Taverns has a structure set
  `exclusion_zone.chunk_count` of 17 where the codec allows 16, and an `other_set` list where an id is expected).

Server test (NeoForge 1.21.1, `experimental.forge1201=true`): Dungeons and Taverns (data only, 1820 pack files) loads its structure sets, template pools, processors and loot tables; the only remaining
messages are two loot tables naming `minecraft:scute` (fixed since). Six more jars were stripped to their data (no classes, so no registered content) and loaded together: the server reaches `Done`, and
every remaining recipe/loot/advancement/tag/biome-modifier error is `Unknown registry key` for something the stripped mod would have registered in code (items, blocks, feature types, custom conditions);
no parse error of a converted format is left.

What remains (data side): a mod's own recipe types still read the 1.20.1 format (`result.item`, `Ingredient.fromJson`), so the facades for `ShapedRecipe.itemStackFromJson`/`CraftingHelper` must accept the
legacy form; NBT in recipes/loot beyond potions and enchantments is dropped; function files (`.mcfunction`) are renamed but their commands are not converted; plain data packs with overlays
(`1-20-2-overlay`, Terralith) are not mods and are not touched; mods that register enchantments in code are not in the `#minecraft:non_treasure` tag that converted `enchant_with_levels` uses; texture,
sound and lang assets need nothing.

## 13. Status 2026-11-08: library mods (milestone 2, part 1)

Decision per library: a 1.20.1 library that also exists as a native NeoForge 1.21.1 mod under the same mod id is **not translated** when the pack has the 1.21.1 build; the
translated mods link against the installed build, and the API changes that matter are handled by call/field/class/bridge rewrites. Without the 1.21.1 build the pack's own 1.20.1 jar is
translated as before (fallback); with neither, the log says which build to install. This is the Waila-to-Jade pattern without a shim copy of the API: the 1.21.1 libraries keep their package
names, so only the differences need code.

| Piece | Where |
|---|---|
| Table of native libraries (mod id, name, download page) | `forward/1.20.1/libraries.tsv`, `loader/.../NativeLibraries1201` |
| Skip of the 1.20.1 jar when the modern build is installed (a `Bridge` with `configKey native1201`, so the report line reads "replaced by <id>") | `LibraryBridges.replacing` calls `NativeLibraries1201.replacing` |
| Message when a mod's mandatory dependency (mods.toml) is a table library the pack lacks: "X needs Architectury ..., install the NeoForge 1.21.1 build (url)" | `NativeLibraries1201.missing`, logged by `LegacyModLocator` |
| Rewrites, same formats as the Minecraft ones (`Mc1201Tables` reads `lib-X.tsv` after `mc-X.tsv`) | `lib-classes.tsv`, `lib-calls.tsv`, `lib-fields.tsv`, `lib-bridges.tsv` |
| Helpers | `org/kylebeep/legacyconnector/v1_20_1/migrate/{CuriosCompat,PatchouliCompat,ArchitecturyCompat,ArchitecturyEventBuses}` |
| Tools | `./gradlew libApiDiff -Pold=<1.20.1 jar> -Pnew=<1.21.1 jar> -Ppkgs=<internal package prefixes> [-Preport=f] [-Prenames=lib-classes.tsv]` lists the public API of the old build that the new one lacks (`LibApiDiff`); `gap1201` takes `-PtargetJars=@list-file` and now translates with the real shim index, so descriptors match the game's |

What each bridged library needed (measured with `libApiDiff` and `gap1201 -Pgap.translate=true` over 10 abandoned content mods that need these libraries, with the 1.21.1 jars on the target list):

- **Architectury 9 to 13** (6 of the 72 abandoned mods need it, the top library): the API kept its packages and `ResourceLocation` networking. Only `platform.forge.EventBuses` is gone (13 asks the mod
  container for the bus: class rename to a no-op/ModList facade) and `LootEvent.LootTableModificationContext.addPool(LootPool)` now takes a builder (call rewrite through reflection). 22 missing classes in 5 jars (no library) became 4 classes and 1 method
  with the 1.21.1 jar on the class path, and 0 after the rewrites. Not handled: lambdas for `LootEvent.ModifyLootTable` (its first parameter type changed, the call site is an `invokedynamic`), `NetworkManager` receivers/senders with `FriendlyByteBuf`
  (13 uses `RegistryFriendlyByteBuf`: subclass, so most calls link), fluid/registrar internals (`FluidStack` NBT, `RegistrarBuilder.saveToDisc`, `SpawnPlacementsRegistry`, `SimpleTrade`).
- **Curios 5 to 9** (3 mods: Botania, Enigmatic Legacy, Meet Your Fight): `getCuriosInventory`/`getCurio` return `Optional` now (call rewrites to the `LazyOptional` facade), `CuriosCapability.INVENTORY/ITEM` are NeoForge capabilities (field rewrite to facade `Capability`
  objects that carry the entity/item key), the attribute modifier API moved from `UUID` to `ResourceLocation` ids and `Holder` keys (call rewrites for `CuriosApi`/`ICuriosHelper`, and bridge methods so a mod's
  `ICurioItem.getAttributeModifiers(SlotContext, UUID, ItemStack)` / `ICurio.getAttributeModifiers` override is the one Curios calls, converting the keys), `getLootingLevel` (bridge), `playRightClickEquipSound` (generic sound). Result: 27 missing classes became 7 methods and 1 field with
  the 1.21.1 jar, and 0. Not handled: `Item.initCapabilities` + `CuriosApi.createCurioProvider` (needs the item-capability facade of the Forge agents), `CurioEquipEvent`/`CurioUnequipEvent` (events renamed in 9), data generators.
- **Patchouli 85 to 93** (2 mods): the variable API takes a `HolderLookup.Provider`; seven calls rewrite to `PatchouliCompat` (registries of the running server/client). 26 missing classes became 8 methods, and 0.
- **Framework 0.7/0.8 to 0.13** (MrCrayfish; gun mods and their add-ons): messages were classes (`PlayMessage`: encode, decode, handle) registered by class; now they are a
  name, a stream codec and a handler. The old classes live in `v1_20_1/compat/framework`, and `FrameworkCompat` registers them with the native builder on both sides.
  Login data goes out in the configuration phase. Framework 0.4 (1.18.2) is another API and is not covered.
- **GeckoLib 4.8 to 4.9** (a library of many content mods outside the 72; only Soul's Weapons in the corpus): the `core` packages were folded into the API packages. 49 class renames are in `lib-classes.tsv` (generated by matching simple names). **Not enough**: the renderer
  methods content mods override (`actuallyRender`, `renderRecursively`, `preRender`, `createVerticesOfQuad`... colour as four floats became a packed int), `AnimationProcessor`/`CoreGeoModel` internals, the molang `IValue` keyframes, the packet classes and `GeckoLibNetwork` have no rewrites yet.
  This is the next library task (about a day: bridge methods for the renderer overrides, a call rewrite for the colour parameters).
- **Later additions from the corpus runs (2026-12-13).** Resourceful Lib 2's `CodecPacketHandler` joins the other `networking` stand-ins in `LegacyRlNetwork` (its
  constructor takes the bytecodecs codec as an `Object`: the layer is not compiled against that library, `lib-calls.tsv` re-describes the calls). mUtil 7 dropped
  `gui.ToggleableSlot` (stand-in `MutilCompat.ToggleableSlot`) and `PacketHandler.sendToAllPlayersNear` now takes the level (`=args` with the level of the dimension
  key). Create 6 has no counterpart for a Flywheel 0.6 instance factory: `CreateBlockEntityBuilder.instance(...)` is dropped (`CreateBuilderCompat`) and the block entity
  renderer draws the block entity. Architectury `DeferredRegister.create(modId, Registries.ENCHANTMENT)` and `RegistrarManager.get(Registries.ENCHANTMENT)` get the
  layer's legacy enchantment registry (`ArchitecturyRegistryCompat`, put into Architectury's table of custom registries), whose entries become data pack enchantments
  the way Forge registrations do. None of these was checked in a game client.
- **Corpus runs, continued (2026-12-13).** AzureLib's NeoForge 1.21.1 build moved its classes under `mod/azure/azurelib/common/`: `lib-classes.tsv` renames
  the 528 classes (generated from the class lists of the 1.20.1 and 1.21.1 jars). A dedicated server cannot load client classes, and the JVM verifier loads a
  class to check an assignment, so a common helper class that also holds client code fails every call into it there: `Round3Compat`'s model helpers moved
  to `Round3ClientCompat`, and `ServerLinkage1201Test` links every helper class without the client classes. Architectury 9 sent all packets over one channel,
  so a 1.20.1 mod's server never declared the ids it sends, and Architectury 13 has a payload type per id: `ArchitecturyNetCompat` sends an id the server does
  not know over the layer's own payload, and the client hands it to the receiver the mod registered there (without Architectury's packet transformers).
  A tag that includes the Forge tag of its own name names itself once Forge tags are `c:` tags, which overflows 1.21.1's tag sorter: the converter drops
  that entry. The server runs used no client; none of this was checked in a game client.
- **Blueprint 7 to 8 (2026-12-13).** The generated Blueprint call rows were keyed on the Forge `RegistryObject` descriptor, but the call rows are matched
  after the class tables have renamed it to `DeferredHolder`, so none of them matched: the keys are in the renamed form now (the generator too). Blueprint 8
  changed what two registry helpers do with the same signature: `createTrappedChestBlock(name, properties)` now names the block `trapped_<name>_chest`
  (1.20.1's `createTrappedChestBlockNamed`), so the 1.20.1 call goes to the three-argument form with the old `<name>_trapped_chest`. `createLivingEntity` is
  `createEntity`, which lost the Forge client spawn factory; an item helper subclass passes a `DeferredRegister.Items`. The classes Blueprint 8 dropped
  (`EmptyTrigger`, `BlueprintCauldronInteraction`, `BlueprintArmorMaterial`, `BEWLRBlockItem`, `IDataProcessor`/`DataProcessors`) have stand-ins in
  `BlueprintCompat`; `BlueprintRecordItem` is `LegacyRecordItem` and `WoodBlock` is Blueprint 8's `LogBlock`. Tracked data is built from a stream codec
  and saved with a map codec now: both are made from the mod's processor (the saved compound keeps the 1.20.1 keys, inside a `Value` field). Also bridged:
  `RegistryHelper.putSubHelper/getSubHelper` (keyed by the registry key), `DataUtil.registerConfigCondition` (Blueprint 8's own config condition pieces,
  reached reflectively), `DataUtil.addMix` (brewing), `addParrotFood` (the layer's parrot food set, same approximation as `Parrot.TAME_FOOD`),
  `registerParrotImitation` (`Parrot.MOB_SOUND_MAP`) and the `BlueprintItemTier` constructor (a tier takes the blocks it cannot mine as a tag).
  Not bridged: the loot and advancement modifier data providers (data generation only) and Blueprint 7's advancement modifier files, which Blueprint 8
  refuses with "No key should_replace_requirements" while the data loads (the mod still loads).
- **Moonlight 1.20.1 to 1.21.1 (2026-12-13).** Config: `ConfigBuilder.setSynced` sets the builder's type to `COMMON_SYNCED` (a client config cannot be
  synced, as before), `buildAndRegister` is `build` (which registers), `ConfigSpec` is `ModConfigHolder` (`loadFromFile` is `forceLoad`, `getName` is
  `getReadableName`). Network: the old `ChannelHandler`/`Message`/`NetworkDir` API is `LegacyMoonlightNetwork`, which sends every message class through
  the layer's legacy payload channel (`legacyconnector:moonlight/<channel>/<class>`), with the old range defaults and `Context.getSender`. Items:
  `FuelBlockItem` is a stand-in block item, `WoodBasedItem`'s lost burn time goes to a `FurnaceFuelBurnTimeEvent` table (only for wood that burns, as
  before), `ModBucketItem(Fluid, ...)` passes a supplier, `ClientHelper.registerOptionalTexturePack(id)` starts the pack disabled, as before.
  `ModFlowingFluid.Properties.copyFluid(fluid)` used the other fluid's whole fluid type; 1.21.1 builds the type from the properties, so the other type's
  light, density, temperature, viscosity, rarity and entity-independent flags are copied (its sounds are not). Not checked in a game client: the network
  messages, the synced config and the fluid behaviour were only exercised by unit tests and a headless server start.
- **Forge registry overrides (2026-12-13).** Forge 1.20.1 let a mod register its own object under a vanilla name, replacing the vanilla entry; NeoForge 1.21.1
  refuses a duplicate key. Such a registration now keeps the vanilla entry, logs a warning and drops the intrusive holder the mod's object made (otherwise
  the registry refuses to freeze, "Some intrusive holders were not registered"). The mod's replacement is lost. A different object under a mod's own name
  still fails, as a conflict between mods.
- **Registry overrides taken over (2026-12-18, every in-place version: 1.16.5, 1.18.2, 1.19.2, 1.20.1).** Checked against Forge 36, 40, 43 and 47's
  own `ForgeRegistry`/`GameData`: overrides were on by default, the replacement took the old id, and the last registration won. Vanilla blocks needed
  the same state properties. The block's item form and the POI states followed the replacement, and Forge 43/47 pointed the `Blocks`/`Items` statics
  at it. The layer now does the same while the registry is open (`RegistryOverrides1201`, called from `ForgeApi1201.vanillaOverride`):
  - Same id. Registries without intrusive holders (mob effects, POI types, legacy enchantments) rebind the existing holder.
  - Intrusive ones (blocks, items, block entity types) bind the replacement's own holder; the old object's holder keeps its key and gets the same tags.
  - `GameData.getBlockItemMap` and the state-to-POI map are updated. The `Blocks`/`Items` field that held the vanilla object holds the replacement
    (switch `registry.overrideStatics`).
  - The replaced object still answers its key, id and holder, so a vanilla static of it (a block entity type) saves and syncs under the same name.
  - Enchantments: the last registration wins (was: the first, ad5097e40). The generated data pack sits above vanilla's data, so its
    `data/minecraft/enchantment/*.json` wins.
  - Refused as before (the vanilla entry stays): a block with other state properties, a frozen registry, criteria triggers. `registry.overrides = false`
    restores the old behaviour.
  - Server runs: Apotheosis + Placebo take 18 blocks and items in 1.18.2, 1.19.2 and 1.20.1, plus the 5 colliding enchantments with Ensorcellation
    (1.18.2, 1.19.2). CoFH Core 1.16.5 takes the shield and horse armours, Amendments 1.20.1 the leatherworker POI. Every set reached the self test.
  - Apotheosis 1.16.5 (after the coremod guard below lets it boot) takes 20: its blocks, their items, the enchanting table's block entity type and
    shears. Supplementaries 1.19.2 takes the shulker shell.
  - Client scenarios `overrides1165` (CoFH Core + Ensorcellation: shield) and `overrides1192` (Apotheosis + Placebo: cactus, anvil) pass in a
    singleplayer client: the registry entry, the `Blocks`/`Items` constant, a placed block and the item in the hand are the mod's, under the
    vanilla name; the replaced blocks render with the vanilla models. Singleplayer shares the registries with its server, so a dedicated server
    sending ids to a separate client is not tested (ids and keys do not change).
  - Not run: Quark 1.16.5 is client-only on a server. First Aid 1.16.5 fails before registering.
- **`Codec.partialDispatch` (2026-12-13).** Its subtype function answers a `DataResult` of a `MapCodec` in DFU 8 (a `Codec` before): wrapped like the other
  dispatch forms, also when the call names `PrimitiveCodec` as the owner (a dispatch on `Codec.STRING`).
- **Citadel 2.6 to 2.7 (2026-12-13).** `CustomArmorMaterial` (gone in 2.7) is a stand-in base class for mods' armour materials (same numbers: one
  durability for every piece, protection indexed by the piece); `CustomToolMaterial`'s constructor takes the tag of blocks the tier cannot mine, made from
  the old harvest level (vanilla levels 0 to 4); `PacketBufferUtils.read/writeItemStack` (gone) write the stack as 1.20.1's `FriendlyByteBuf` did; every
  Citadel event takes a result again (a TriState where 2.7 has one, ignored where it has none, as a Forge event without a result did). The corpus mods
  that depend on Citadel start on a headless server except Ice and Fire, which next stops at its banner patterns: 1.21.1 made that registry data-driven,
  and a `DeferredRegister` on it never binds (not bridged yet). `EventReplaceBiome` (gone in 2.7) is not bridged; the mod using it still starts. Not
  checked in a game client.
- **PuzzlesLib 8 to 21.1 (2026-12-13).** PuzzlesLib's 1.21.1 build dropped the v2 APIs that 1.20.1 mods use; the layer has stand-ins under the
  old names. Registry v2 (`RegistryManager`, `RegistryReference`) registers through NeoForge's `DeferredRegister` on the mod's bus (spawn eggs are
  `DeferredSpawnEggItem`s); `whenOn`/`whenNotOn` filter the next registration as before. Capability v2: a player capability is a data attachment saved
  through the component's own `write`/`read`, and its respawn strategy (always, keep inventory, returning from the End, never) runs on
  `PlayerEvent.Clone`; `syncToRemote` sends the component on the legacy payload channel. Network v2 (`NetworkHandlerV2`, `MessageV2`) sends every
  message class on that channel (`legacyconnector:puzzleslib/<mod>/<context>/<class>`), with the old send targets and the 64-block default range.
  `AdditionalAddEntityData` is NeoForge's complex spawn data, `PotionBrewingRegistry` goes to the brewing bridge (ingredient recipes, one mix per
  matching item), `DynamicBuiltinItemRenderer` is `ReloadingBuiltInItemRenderer`, `ServerEntityLevelEvents.LOAD_V2` is `LOAD`, and
  `ItemTossCallback.EVENT` is `ItemEntityEvents.TOSS` (its listener takes the player first; the lambda adapter swaps the two). A translated mod sees
  Forge as its loader (`ModLoaderEnvironment.getModLoader()`), since a mod's Forge branch and its other-loader branch otherwise both ran. Two table
  features came with it: a field row can move a field to another class (`Owner.NAME` as the new name), and an `@native` call row also rewrites a call
  to a method the native library still declares. Not bridged: v8's `WritableMessage`, entity, block entity and level capabilities. The corpus mod
  that uses PuzzlesLib 8 starts on a headless server; nothing was checked in a game client (no packet was sent and no player respawned).
- **Mixin and startup crashes from the corpus (2026-12-13).** Generic fixes for crashes that took a whole start down:
  `ForgeRegistry` declares every `IForgeRegistry` method itself, as Forge's concrete class did, so a mixin that shadows `getKey`/`isEmpty`/`getRegistryKey`
  or injects into `getValues` finds them (the bodies used to be in the final subclass); ModLauncher 10's `INameMappingService` and its `Domain` enum
  (gone in modlauncher 11) link to the layer's stand-in; the access transformer lines generated for private game members a jar's code uses no longer
  open the four fields NeoForge's coremod turns into getters (`Biome.climateSettings`, `specialEffects`, `Structure.settings`, `FlowerPotBlock.potted`;
  one write to `climateSettings` made `Biome` fail to load for every mod); a legacy enchantment's data file keeps `max_level` within 1 to 255;
  `Registry.lifecycle` and `registerMapping` go to helpers (the entry's registration info; the id asked for is not kept); and a mod's own
  `getResource`/`getResourceOrThrow`/`open`/`getResourceStack` reads look the 1.21.1 folder name up first (`structures/` is `structure/`). Later the
  same day: Fragmentum 5.6's `PacketPayload.Info(class, encoder, decoder, handler)` becomes the 1.21.1 one (a `legacyconnector:fragmentum/<class>`
  payload type, a `StreamCodec` from the encoder and decoder, the handler); the `defaultModifiers` multimap mods extend in their armour, sword or
  tool constructor reaches the 1.21.1 armour supplier or, for swords and tools, the item's default `attribute_modifiers` component
  (`ModifyDefaultComponentsEvent`); `HealthBoostMobEffect` maps to a public effect stand-in; writes of the four getter-replaced fields set the field
  by reflection, as on Forge (the game keeps reading the modified value); Farmer's Delight knives take tier and properties. Then:
  `FeatureUtils`/`PlacementUtils`/`Pools.createKey("ns:path")` keep the mod's namespace; armour material names that are not valid ids get a cleaned
  layer id; a `DeferredRegister` holder of a registry that is data-driven in 1.21.1 (banner patterns) answers with the mod's own value before a world
  exists and keeps its key for direct holders; a listing of `mods/` (`File.listFiles`, `Files.list`) includes `mods/1.20.1/` (libraries that find
  their own jar); a mod class extending `MinMaxBounds` (an interface now) extends `LegacyMinMaxBounds` with the 1.20.1 fields, constructor and
  factories; Blueprint `criteria` advancement modifiers get the `should_replace_requirements` flag the native Blueprint requires; an abstract
  `@OnlyIn(CLIENT)` method whose signature names a client class keeps its marker (the event bus read it on a server); late registry writes from
  mods constructed in parallel are serialized; `RegistryObject.create/createOptional(name, registryName, modid)` makes the holder by registry name
  (`forge:` registries are NeoForge's); Forge's `GenericEvent` is a stand-in and annotated handlers of `SomeEvent<Foo>` (and `addGenericListener`)
  get only events of that type, as on Forge; a nested library whose native 1.21.1 build is installed is not the mod's own (its bridge rows apply);
  a jar whose minecraft range is an unexpanded `${...}` placeholder is detected by the Forge version it needs; `IntProvider.codec(min, max, codec)`
  is `validateCodec`; a mod's own `IExtensibleEnum` gets Forge's `create(name, args...)` body, so constants other mods add exist (values, valueOf,
  EnumSet); a nested Forge 1.20.1 language provider (a bundled Kotlin for Forge 4.x) is dropped instead of stopping the launch. Still failing
  in the corpus, outside this batch: injector handlers whose target gained a parameter (`saveAdditional`), a mixin shadowing NeoForge's removed
  `IPlayerExtension.getBlockReach`, a duck interface on a vanilla enchantment the layer replaces, and mods built against the older Create
  API. Checked on headless servers only, not in a game client.
- **Base classes NeoForge constructs itself (2026-12-13).** A mod class that extended a Forge class only as a base (a recipe serializer extending
  `NewRegistryEvent`) failed with an `IllegalAccessError`, since NeoForge's class keeps its constructor to itself. Such a class, when it uses nothing of
  that class but the constructor, now extends the ancestor mods may construct (`HostSuperRebase1201`, one table entry so far).
- **Other corpus fixes (2026-12-13).**
  - Forge's `register(Object)` took instance methods only and `register(Class)` the public static ones; the facade now does the same, so a private
    client-only helper is never looked at on a server and a static handler does not run twice.
  - An object a mod puts on its own mod bus and also on the game bus no longer gets its mod bus handlers twice.
  - The same object registered twice under one name through `RegisterEvent` is ignored, as Forge only warned; a different object under a taken name still fails.
  - The classes of a jar's nested jars are peers of its hierarchy: a mod class that extends its nested library's `MobEffect` subclass reaches
    the Minecraft rules. A nested library's static mixin invoker that its own translation replaces by a helper is replaced in the enclosing mod's calls too.
    Before that the call loaded an interface that had left its mixin config.
  - A call row that narrows a Minecraft return type (`TerrainParticle.updateSprite` answered `Particle`) gets a cast back to the old type. Without it,
    the verifier of a common class loaded the client particle classes on a dedicated server.
  - Recomputed frames and method references that became helper calls made the verifier check `ClientLevel` against `Level` or `LocalPlayer` against
    `LivingEntity` where the original class had no such check, so a class of both sides failed to link on a dedicated server. `ClientClassLinks1201` writes
    `Object` in those frames and a cast where the value is used, neither of which loads a class at link time (all sources of the in-place pipeline).
  - `PotionBrewing.addContainer/addContainerRecipe` go to the brewing bridge. `FoodProperties.fastFood/saturationModifier` writes, such as a mod changing
    `Foods.COOKIE`, rebuild the food component of every item that uses that food.
  - The vanilla `RecordItem` constructor's length is read as seconds.
  - Farmer's Delight's `KelpRollItem` is a stand-in, and the `MushroomColonyBlock`/`WildCropBlock` constructors take holders.
  - Architectury's `ArchitecturyRecordItem` is `LegacyRecordItem`, and Create's mounted storage types take a map codec.
  - A legacy `particle` command without the optional position or delta part no longer stops the translation of the jar.

  Checked by unit tests and headless servers of the affected corpus mods; nothing was checked in a game client (the item renderers of
  `BEWLRBlockItem` were never drawn).
- **Cloth Config 11 to 15, Resourceful Lib/Config, Puzzles Lib, Jade, The One Probe, Citadel, Moonlight, Blueprint** are in the skip table (same mod ids) but have no rewrites: their API diffs were not measured (`libApiDiff` is the tool). Bookshelf has no Modrinth NeoForge file.

Measurement (10 content jars of the corpus that need Architectury/Curios/Patchouli, `gap1201 -Pgap.translate=true`): unresolved symbols **845** with no library jars on the target list (every library class missing) to **702**
(the rest is Minecraft/NeoForge/other libraries: JEI 44 classes, EMI 23, Vinery 18, Bookshelf 8, Ears 8 ...), with **0** left in the Architectury, Curios and Patchouli packages (from 22 + 27 + 26 classes in 5, 3 and 2 jars). `verify1201` over the translated jars: 2105 classes, 1772
verified, 332 not linkable here (libraries not on the verifier's class path), 1 invalid (Botania `ModelResourceLocation`, a known Minecraft item, not from the library tables).
Not done: a server run (other game processes were running, the rule is one java at a time; the translated mods were only link-checked), the config switch to force translating a 1.20.1 library even when the modern build exists, library mods other than the above.


### Libraries without their native build (policy, 2026-12-12)

`libraries.tsv` (4th column: comma separated flags) lists libraries whose NeoForge 1.21.1 build has the same mod id. Native build installed: the 1.20.1 copy is not loaded and
mods link against the native API. Native build missing: the 1.20.1 copy is translated as the fallback (data: the table libraries link with 0 to 7 unresolved symbols and run translated),
except libraries flagged `nativeOnly` (Pehkui: its mixin plugin loads game classes before Mixin is ready, so the translated copy stops the launch). Those are not loaded, the jars that
mandatorily depend on them are skipped, and each report line says "needs X: install <url>". Every 1.20.1 jar's report entry carries `note:` lines per dependency (bridged / translated copy /
needs X / missing dependency). The census and link-probe numbers are in `docs/agent-notes/worker-g5-1201-2026-12-12.md`.


## 14. Status 2026-11-08: milestone 2, Minecraft side (mixins and signature changes)

**Mixin triage** (`loader/.../transform/Mixin1201`, called from `Forge1201Transformer`; offline measurement `loader/.../tools/Mixin1201Triage`: `java -cp <asm,asm-tree,gson,tools> org.kylebeep.legacyconnector.loader.tools.Mixin1201Triage <neoforge-merged.jar> <report> <jar-dir>`,
`-Dtriage.tables=<forward/1.20.1>` applies the rename tables first). Corpus of 60 Forge 1.20.1 jars (`test-mods-1201-a`): 50 carry mixin configs (82 configs, 843 mixin classes, 792 target Minecraft/NeoForge classes).
Before: 17 mixin targets and 24 members/`@At` targets named in annotations do not exist in 1.21.1 (140 annotation strings use SRG names, which the refmap used to translate), 24 configs have a plugin. What the layer does now:

- **Names**: SRG names in `method`/`@At(target)`/`@Accessor` strings become Mojang names, the class and member renames of `mc-classes.tsv`/`mc-members.tsv` are applied inside those strings (descriptors too, but never to the `CompatBufferBuilder`-style stand-ins).
- **No aborts**: Mixin aborts the launch on a required config and, whatever the config says, on an injector whose `require` is not met (`InjectionError`). Every injector gets `require = 0`, the config becomes `required: false`, `injectors.defaultRequire: 0`, no refmap;
  an invalid mixin (missing shadow member or accessor target) is then logged and skipped by Mixin itself.
- **Dropped**: a mixin whose targets are all Minecraft/NeoForge classes that do not exist in 1.21.1 (`PotionUtils`, `LootDataManager`, `ForgeGui`...) is removed from its config with a report note (12 in the corpus).
- **Reduced to its interfaces**: a mixin whose target exists but that is given up for one member or super class 1.21.1 lacks (`@Shadow`, constructor
  invoker, moved method, lost parent) keeps the interfaces it adds, with their methods (`MixinInterfaceParts`, as in the 1.7.10 and 1.12.2 lanes); all in-place lanes.
- After translation: 1 unresolved target class and 1 unresolved member (down from 17 and 24; the name-only check does not see changed signatures, so a mixin can still fail to apply at runtime and is then skipped, not fatal).
- **Selectors the refmap used to pin** (`InjectionRepair`, `Mixin1201.mapMember`): the translated jar carries no refmap, and a name-only selector takes
  the first method of that name. Where 1.21.1 declares several (`LootTable.getRandomItemsRaw(LootParams, Consumer)` before the `(LootContext, Consumer)`
  Botania meant), the selector is pinned to the refmap's descriptor; a single overload keeps the bare name. An owner-qualified selector follows its class
  onto a layer stand-in when that stand-in is the mixin's target (1.19.2 `LootTables` is `LegacyLootData`): Mixin rejects a selector naming another class
  than the target, which failed the whole mixin. A 1.19.2 `getDrops(state, LootContext.Builder)` handler gets `Loot1192.wrap` of 1.21.1's
  `LootParams.Builder`. An `@Inject` handler that reads none of its captured parameters drops them all (Mixin takes all or none), so it fits a reshaped
  method or constructor (Steam 'n' Rails' `TextureAtlasSprite` constructor hook, which only registers the sprite).
- **Inner classes under a new outer** (`Mixin1201.rerouteOuterShadow`): 1.19.3 moved the sprite's `AnimatedTexture` and `InterpolationData` into
  `SpriteContents`, so their outer instance is the contents. A legacy mixin's `@Shadow` of the outer sprite becomes 1.21.1's outer field, and each read
  asks `SpriteOwners1192` for the sprite holding those contents (a weak map filled when a sprite is made). An `argsOnly` `@ModifyVariable` whose
  parameter 1.21.1 kept behind added parameters of its type gets the new ordinal (`uploadFrame(frame)` is `uploadFrame(x, y, frame)`, M row). A sprite
  mixin's `@Shadow` of the sprite's old `animatedTexture` reads `contents.animatedTexture` (`Mixin1201.MOVED_FIELDS`, only where the mixin runs in that
  package), and its calls of the old `uploadFirstFrame()` go to the holding sprite's `uploadFirstFrame()` (`OUTER_CALLS`).
- **Vanilla data fixing is guarded** (`Mixin1201.guardDataFix`, runtime `DataFixGuard1201`): every injector handler of a legacy mixin whose targets are
  in `net.minecraft.util.datafix` runs in a try/catch; an exception is logged once per handler and vanilla's result stands (a void handler returns, a
  value modifier answers its input). A mod's data-fix hook can never fail vanilla's loading of saves or structure templates. (Steam 'n' Rails 1.19.2
  hooks `DataFixTypes.update` and runs its own fixer with `DataFixTypes.getType()`, private since 1.20: a 1.19.2 row reads it through
  `DataFixTypesAccess1192`; without it the soft link answered null and every vanilla village template failed to load.)
- **A mixin of a method that moved to an unrelated class moves whole** (Forge 1.19.2 `Screen.renderTooltipInternal` is 1.21.1
  `GuiGraphics.renderTooltipInternal`; a tooltip library's `ScreenMixin` hooks its start, end and the point after drawing). The split-off copy
  (`$Moved`) takes the C row's receiver helper for its `(Screen) this` (`MixinTargetClientCompat.screenOf`: the screen being drawn), extends `Object`
  when it used nothing of the parent it extended to look like the old target, and keeps a `@Shadow` the new target declares itself
  (`GuiGraphics.tooltipStack`, `ShadowsToSuper`). The original loses the handlers that moved and any missing shadow only its field initializers set.
  An S row may now remap a locals-capturing `@Inject`: optional columns give the new point's ordinal, the new method's locals at that point and, per
  old captured local, its index there. The tooltip's "after drawing" point (the third `ItemRenderer.blitOffset` use, gone since 1.20) becomes the
  one `popPose()`, and the handler gets the pre event, width, height and drawn position it had in 1.19.2, not the positioner sizes 1.21.1 stores
  first (`ScopedCaptures1201Test` checks each map against the 1.21.1 bytecode). Forge 43's tooltip hooks take the caller's own font before the
  item's tooltip font (`Tooltips1192.fontFor`), as Forge 43 did; 1.21.1's hooks would prefer the item's. Not checked in a game client.
- **Retyped captures** (`InjectionRepair`): a MixinExtras `@ModifyReturnValue` handler captures a prefix of its target's parameters. When 1.21.1 retyped
  one it captured, a parameter that still carries the old value is converted back on entry into the same slot, so the handler reads what it read in
  1.20.1: a map id `int` is a `MapId` (`id()`), a registry object is a `Holder` of it (`value()`). A retyped parameter the handler never reads is
  dropped from it (`(int, ItemStack, boolean)` of `EnchantmentHelper.getAvailableEnchantmentResults`). Injections into the removed
  `EnchantmentHelper.getEnchantments(ItemStack)` are not dropped: they move to `getEnchantmentsForCrafting` (`mixin-targets.tsv`).
  An `@Inject` or a head/argument `@ModifyVariable` whose selector names the full old descriptor follows the one 1.21.1 overload that differs only in
  such captured parameters, and converts them the same way (`retypedOverload`: `HumanoidArmorLayer.renderTrim` takes the armor material as a
  `Holder`, the handler gets the layer's material view); two fitting overloads, or any other difference, leave the injection as it was.
- **Accessors and invokers** of a member 1.21.1 retyped, renamed or moved go to the row of the call tables (`$get$`/`$set$`/`$put$field`); an invoker also
  takes the row of a super class of its target. When the class table moved the target to a stand-in that only inherits the member (`MeleeAttackGoal`), an
  accessor interface targets the 1.21.1 class itself (`accessedGameClass`).
- **Colour constants, left as they are.** 1.21.1 packs the four `1.0F` colour arguments of `renderToBuffer` into one int, so a `@ModifyConstant` of the
  n-th `1.0F` in its callers finds nothing and changes nothing. Of 380 Forge 1.20.1 jars searched on 2026-12-25 one mod does this
  (`LivingEntityRenderer.render`, one constant), so there is no general translation. Hooks on the call itself (`@ModifyArg`, `@ModifyArgs`, `@WrapOperation`)
  are another shape, handled by `CallShape1201` and the rows of `mixin-targets.tsv`.
- Not done: mixin config plugins still run unchanged (they read Forge's `LoadingModList`, which the facades answer); mixins that target another mod's class are untouched.

**Signature changes** (tables in `forward/1.20.1`, helpers in `org/kylebeep/legacyconnector/v1_20_1/migrate`):

- New generic in-place rule `=args` in `mc-calls.tsv` (spills the old arguments to fresh locals and builds the new ones, with optional static helpers `Class.method@a+b`): `ArmorItem(ArmorMaterial, Type, Properties)` (holder + durability from the material), `ShapedRecipe`/`ShapelessRecipe`
  without the id (pattern object), `FlowerBlock(MobEffect, int, ...)`, `LootItemConditionalFunction(LootItemCondition[])`, `TemptGoal`, `FollowOwnerGoal`; `=swappop` drops the second to last argument (`CustomRecipe(id, category)`).
- Widgets: 1.20.1's `AbstractWidget.render` called the private `updateTooltip()` every frame, and mods widen and override it for dynamic tooltips. 1.21.1
  has no such method; an override marks its class `LegacyTooltipUpdater` (`mc-bridges.tsv` `mark:` row), `AbstractWidgetLegacyTooltipMixin` calls it at the
  end of the final 1.21.1 `render` of a visible widget, and `super.updateTooltip()` goes to `Members1201ClientCompat.updateTooltip` (1.20.1's own). A
  private mod method is never bridged (it overrode nothing in 1.20.1).
- Stand-ins (classes renamed to facades): `ArmorMaterial` (interface, built into a 1.21.1 `ArmorMaterial` holder and cached by `ArmorCompat`), `ArmorMaterials` (wraps the vanilla ones), `MobType` (answered from entity type tags), `LootDataManager` (`MinecraftServer.getLootData()` over the reloadable registries).
- `Tier` implementations get `getIncorrectBlocksForDrops()` from their `getLevel()` (bridge). `BlockSource` (a record now) calls go to helpers. 33 class renames (`ChunkStatus`, options screens, `BlockPathTypes` to `PathType`, `GlassBlock` to `TransparentBlock`, `FrameType`, `BootstapContext`...),
  `SpawnPlacements.Type` constants, `RenderSystem.getModelViewStack()` (a `PoseStack` mirroring onto the JOML stack), `Registry.register` after the registries froze (custom stats and similar entries in common setup, the registry is opened for that one entry), `CriteriaTriggers.register`,
  `ItemStack.getUseDuration/getTooltipLines/getAttributeModifiers`, `FoodProperties.getEffects`, `Recipe.getId` (looked up in the server's recipe manager), `EnchantedBookItem.getEnchantments`, `Commands.performPrefixedCommand`, `VertexConsumer.defaultColor`, small utilities.

Measured on the 60 jars (`gap1201 -Pgap.translate=true`), Minecraft symbols still unresolved, distinct/occurrences: before classes 83/217, fields 76/115, methods 717/1288; after classes 49/129, fields 75/113, methods 643/1072.
`verify1201` over the translated classes: 26,635 linked and verified (26,594 before), the same 2 invalid (`invokevirtual` of a method that became protected in another package, `AnalogLeverBlock.getShape`, `CeilingBannerBlock.getDrops`; not caused by the migration).
Unit tests: `Mixin1201Test`, and `Mc1201MigrationTest` for `=args`, `=swappop` and the `Tier` bridge.

Open: custom `Enchantment` subclasses (data-driven in 1.21: needs a conversion of the subclass to an enchantment definition, `Enchantment.Rarity`/`EnchantmentCategory` are gone), `AbstractTreeGrower` (`TreeGrower` is final), recipe serializers and `LootItemFunctionType`/`LootItemConditionType` (serializers became codecs),
`DyeableArmorItem`/`DyeableLeatherItem`, `PortalInfo`, `Score`/scoreboard, `ServerAdvancementManager.getAdvancement`, datagen providers (`RecipeProvider`, `LootTableProvider`), `ImageButton`/`ObjectSelectionList` constructors, `Options.renderDebug`.
Not yet run in a server: the mixin and migration changes were verified offline (unit tests, `gap1201`, `verify1201`, the mixin triage tool); the server test of mixin-carrying mods (`run-subtest/mods/1.20.1`: Clumps, AttributeFix, NoChatReports, EasyAnvils, VisualWorkbench, PickUpNotifier...) is still to do.

## 15. Status 2026-11-08: GeckoLib, Farmer's Delight, Citadel, Create, first server runs (milestone 2, part 2)

- **GeckoLib 4.8 to 4.9**: the renderer API moved the colour from four floats to one packed ARGB int in 37 methods. `./gradlew libApiDiff` now reports these as `colour` lines (also when the type variable erases differently per class), and
  `tools/dev/gen_geckolib_1201.py` turns them into `lib-calls.tsv` rows (new call mode `=colour`: `GeckoCompat.pack(FFFF)I` is inserted before the call, which keeps its target and gets the new descriptor) and `lib-bridges.tsv` rows (a mod class that overrides the
  old method gets the new one, which unpacks the colour with `GeckoCompat.red/green/blue/alpha`). Hand written: `GeckoLib.initialize/shadowInit` (no-op), `AnimationController.setTransitionLength`, the eight armor bone getters (they take the model now), `GeoModel.handleAnimations`.
  Measured with `gap1201 -Pgap.translate=true` over Soulslike Weaponry and Mowzie's Mobs: GeckoLib symbols missing 18 (Soulslike: 3) to 0 for Soulslike, Mowzie 33 to 19. Left: calls of the removed no-argument bone getters from mod code (need a
  reflection helper or a compile dependency on GeckoLib), `applyMolangQueries`, `GeoArmorRenderer.renderToBuffer` (SRG `m_7695_` override, handled by the Minecraft `Model.renderToBuffer` bridge only for Minecraft owners), `RenderUtils`, `GeckoLibNetwork`/packets, molang `IValue` keyframes.
- **Farmer's Delight 1.20.1 to 1.21.1**: its `ModItems.X` / `ModBlocks.X` registry fields were `RegistryObject`s and are `Supplier`s (`Holder` for effects) now. `LibApiDiff` reports `retype` lines and `tools/dev/gen_lib_fields_1201.py` writes 368 `lib-fields.tsv`
  rows that convert the value back to a `DeferredHolder` (`RegistryCompat`); the same generator serves every library that does this. Nether's Delight and Delightful: field gaps 87 to 29. Left: the `CommonTags$Items` tag constants (now `c:` tags), `Configuration` specs,
  `KnifeItem`/`WildCropBlock` constructors (tool and effect changes of 1.21), `ToolActionIngredient`, `ModEnchantments`, recipe builder datagen.
- **Citadel 2.6 to 2.7**: the colour rows of `AdvancedModelBox.render` etc. are generated (2 rows). Alex's Mobs and Ice and Fire still miss `Citadel.sendMSGToAll/sendMSGToServer` (Citadel messages became payloads), `PacketBufferUtils.read/writeItemStack`, `CustomToolMaterial`/`CustomArmorMaterial` (the
  tier/armor material rework), `Event.Result` events; both mods are dominated by Minecraft gaps (153 and 88 methods) anyway. Not worth more until those are in.
- **Create 6.0.8 to 6.0.10**: not bridged. The 1.21.1 build replaced Ponder by its own library and Registrate changed; 77 methods in 8 classes were unresolved for Steam 'n' Rails (`CreateSceneBuilder.*`, `CreateRegistrate.*`, `IconButton.withCallback`), 3,744 symbols differ in total. Create add-ons are a milestone of their own.
- **Server runs** (`runServerSubTest`, NeoForge 1.21.1, `experimental.forge1201=true`, 1.21.1 libraries in `mods/`, mods in `mods/1.20.1/`): (1) Curios 9.5.1 plus the 1.20.1 Curios jar and Pillager Deterrent: the report says "replaced by curios (legacy curios API bridged)", the 1.20.1 Curios was not translated,
  `1.20.1 content registered: 2 blocks, 3 items`, the server reached its self test and stopped cleanly. (2) Architectury 13 plus the 1.20.1 Architectury jar and Cave Dust / Meet Your Fight: the library jar was skipped; Cave Dust (a client mod) fails on the dedicated server ("class Screen for invalid dist DEDICATED_SERVER", expected), Meet Your Fight fails at
  `RecordItem` (removed in 1.21, music discs are components: Minecraft migration). (3) Enigmatic Legacy with Curios, Patchouli and Caelus: translated fine, but its mixins abort the launch (mixin targets that no longer exist), which the Minecraft/mixin agent owns. So no run exercised Curios code paths yet (`CuriosCompat` is link-checked only);
  a Curios-using mod without mixins or removed Minecraft classes is needed.

## 16. Status 2026-11-08: milestone 2, Forge API side

Measured with `./gradlew gap1201 -Pgap.translate=true` over the 60 jars of `test-mods-1201-a` (the Forge API symbols the translated classes still miss, summed over the jars):
**594 before, 174 after** (the tool itself first had to learn to show the facades to the translator in translate mode; without that it reported 917). `verify1201` over the translated classes: 2 invalid of 26,944 linked
(both Minecraft-side `protected` access, not the facades). Two changes to the tool: `-Pgap.translate` now hands the translator the real shim index (before, the facades were invisible to it, every facade
class counted as missing: 917), and `@file,dir` target lists work together with the facade class directories.

| Item | What was done |
|---|---|
| `getCapability` on any receiver | `forge-call-rewrites.tsv` wildcard rules take any receiver as `Object`; before, the helper descriptor carried the call's owner type (`ItemStack`, `Player`, a mod class), so everything except an exact `Object` receiver was a `NoSuchMethodError` waiting to happen |
| `AttachCapabilitiesEvent<T>` filtering | `AttachGuards1201` (translator): a handler method with a generic signature (`AttachCapabilitiesEvent<Entity>`) gets an `instanceof` guard at its head; `IEventBus.addGenericListener(..)` (4 overloads) is redirected to a helper that filters by the object. Lambdas have no generic signature and are covered by the `addGenericListener` path only. The runtime attaches lazily on the first `getCapability` of an object (block entities, stacks, levels, entities), by identity, and an exception in a handler is logged once instead of failing the lookup |
| Saving attached capabilities | `CapsSave1201`: providers that implement `INBTSerializable` are written as `ForgeCaps` into entity, block entity and chunk NBT and, for levels, into the dimension's `data/capabilities.dat`, as Forge did (mixins on `Entity.saveWithoutId/load` and `BlockEntity.saveWithoutMetadata/loadWithComponents`, NeoForge chunk data events). A stack's are kept in its `legacyconnector:forge_caps` component, and two stacks are the same only when they would save the same (`Caps1201.sameStack`, Forge's `areCapsCompatible`). A level file that cannot be read is kept beside the new one as `capabilities.dat.damaged-<n>` (five copies at most, none twice). 1.12.2 mods' world capabilities (Forge 1.10 on) have a file of their own, `data/legacyconnector_capabilities_1122.dat` (`WorldCapabilities1122`); it starts with what Forge 1.12.2 itself left in that folder's `capabilities.dat` (known by its missing `DataVersion`). A provider that cannot read its data has it saved again |
| Item capabilities | classes declaring `initCapabilities(ItemStack, CompoundTag)` get `Caps1201$InitCapabilities1201`; the provider is created per stack (first), then the attach event's providers; `super.initCapabilities` is answered "none"; `Forge1201Runtime` registers NeoForge `ItemCapability` providers (items, fluids, energy) for every such item so NeoForge code sees them |
| Event adapters | `Forge1201Events` posts the old event from its replacement and applies the outcome: `LivingAttackEvent` at the start of `hurt` as in Forge (both sides, before the invulnerable, creative and difficulty checks; `LivingAttackEvent1201Mixin`), `LivingHurtEvent` (cancel, `setAmount`) and `LivingDamageEvent` (1.20.1 meaning) inside `actuallyHurt`, before the armor and after the absorption, as Forge's patch posted them (`LivingEntityHurtEvents1201Mixin`, `PlayerHurtEvents1201Mixin`), `LivingEvent.LivingTickEvent` from `EntityTickEvent.Pre`, `ShieldBlockEvent` from `LivingShieldBlockEvent`, `EntityItemPickupEvent` from `ItemEntityPickupEvent.Pre` (cancel or `DENY` blocks), `PlayerSleepInBedEvent` from `CanPlayerSleepEvent`; facades in `legacyconnector/v1_20_1/net/minecraftforge/event/entity/**`. `Event.Result` is a facade enum; `setResult/getResult/hasResult` on NeoForge events are kept per event object (`@event.` rules); `setCanceled/isCanceled/isCancelable` on NeoForge event classes that are not `ICancellableEvent` go through `eventSetCanceled`/`eventIsCanceled`/`eventIsCancelable`; `SleepingTimeCheckEvent` comes from `CanContinueSleepingEvent` |
| Amount of a hit | NeoForge never reads `actuallyHurt`'s amount again (the damage is in the entity's `DamageContainer`), so an old mod's mixin that changes it, or an old mob's override that passes another amount to `super`, did nothing. `HurtAmount1201` compares the amount with the one the layer passed on, at the start and after the armor, the enchantments and the hurt event, and sets the container to a changed one from there on. Only for entities whose class an old mod mixes into there (`LegacyHookTargets.changesHits`) or wrote; all others keep NeoForge's rule. Not covered: a changed return value of `getDamageAfterMagicAbsorb` |
| Class moves and renames | `ToolAction(s)` to `ItemAbility/ItemAbilities`, `IForgeShearable`, `ICondition` and the condition classes (`common/conditions`), `IForgeMenuType`, `ForgeFlowingFluid`, `ForgeEventFactory` to `EventHooks`, `ForgeHooks` to `CommonHooks`, `ForgeConfig`, `MobSpawnEvent.FinalizeSpawn`, `SpawnPlacementRegisterEvent`, `TextureStitchEvent.Post`, `EmptyHandler`, `IForgeBlock`, `ForgeBiomeModifiers.*`, `ForgeAdvancementProvider` (curated renames); member renames in the new `forward/1.20.1/forge-members.tsv` (`Tags.Items.STRING` to `STRINGS`..., `getToolAction`, `getNewTarget`, `getScrollDelta`) |
| New facades | `IEntityAdditionalSpawnData` (bridges to `IEntityWithComplexSpawn`), `IPlantable`/`PlantType`, `ForgeSoundType`, `IShapedRecipe`, `MissingMappingsEvent` (never fired until 2026-12-20; since then posted per registry when a world opens whose `level.dat` registry snapshot names entries the game lacks, Forge's own snapshot or the one the layer writes with each save, and mods' remaps become NeoForge registry aliases that are saved with it: `MissingMappings1201`), `EventNetworkChannel` (no delivery), `ForgeVersion`/`MCPVersion`, `INBTSerializable` with the old signatures (the new ones are default methods, so NeoForge code can save the object; `ICapabilitySerializable` extends it) |
| Gui | `IGuiOverlay`, `ForgeGui` (a `Gui` subclass), `NamedGuiOverlay`, `VanillaGuiOverlay` (each constant maps to the NeoForge layer that draws it), `RegisterGuiOverlaysEvent` (posted to each legacy mod's bus from `RegisterGuiLayersEvent`, forwards to it), `RenderGuiOverlayEvent.Pre/Post` (from `RenderGuiLayerEvent`); `ConfigScreenHandler.ConfigScreenFactory` is re-registered as `IConfigScreenFactory` on the mod container at client setup. Client side, compiled and linked, not run |
| Recipes and NBT | `CraftingHelper` facade (`getItemStack` in the 1.20.1 `item/count/nbt` form, `getNBT`, `processConditions`, `register` for ingredient and condition serializers, which are remembered but not consulted: a mod's own ingredient type is not understood by 1.21.1); `ShapedRecipe.itemStackFromJson` rewrite; `ItemStackHandler`/`FluidTank`/`FluidStack` NBT, packet and tag methods rewritten to the registry-aware or component forms (`ForgeApi1201.registries()`), `FluidUtil.getFluidHandler` returns a `LazyOptional`; `RecipeBookType.create` and `RecipeBookCategories.create` add enum constants at runtime (`LegacyEnums`); `LazyOptional.map/orElseGet/orElseThrow/filter` take the `NonNull*` functions; `NetworkHooks.getEntitySpawningPacket`, `SimpleChannel.sendTo`, login-packet builder methods (no-ops), `ForgeRegistries.FLUID_TYPES` as a `Supplier`, `Keys.BIOME_MODIFIERS`, `IForgeRegistry.getDelegateOrThrow` |

Not done: `IIngredientSerializer`/`AbstractIngredient` as working ingredient types (Ingredient is final in 1.21.1; needs `ICustomIngredient` + codecs), `ITeleporter`, `ForgeSlider`, `ForgeHooksClient`, `ModelEvent.RegisterGeometryLoaders.register(String, ..)`, `Event.Result` semantics on NeoForge's own events (`RightClickBlock.setUseBlock` and similar are
TriState-based now), `FluidStack(Fluid, int, CompoundTag)` constructors, `GlobalLootModifierProvider` datagen, `NeoForgeMod.*_REACH`/`WATER_TYPE` attribute fields (Minecraft side), `ModList`/`IModInfo` extras (nothing in the corpus needs more than FML 4 offers).

Server test (`run-subtest/mods/1.20.1`, Another Furniture, AttributeFix, Comforts, Tom's Storage, Veinminer, Lootr, Farmer's Delight, Carry On): no run reached the "1.20.1 content registered" line in this session. Each blocker found was fixed on the Forge side (Lootr's `ModConfigSpec.setConfig`, Farmer's Delight's `CompoundIngredient` subclass, Comforts' `SleepingTimeCheckEvent`) or is Minecraft-side and belongs to the other agents: Farmer's Delight `Enchantment` subclass (final), Lootr `loot.Serializer`, mixins that abort the launch (Carry On, Farmer's Delight; the test copies had the manifest `MixinConfigs` stripped, which in turn broke Another Furniture's `FireBlockAccessor` cast: a test artifact). Mod-less checks passed: `./gradlew compileJava --rerun generateShimIndex check`, `verify1201`.

## 17. Status 2026-11-07: Terramity (Forge 1.20.1, GeckoLib content mod)

Terramity 0.9.8 (MCreator generated, no newer version, needs GeckoLib, Caelus, Curios and Patchouli) is the first full content mod through the 1.20.1 layer: offline 0 unresolved Minecraft symbols (from 46 methods and 5 classes), server `Done` with 207 blocks, 754 items, 81 entity types and 19 block entity types, client in a world with blocks and GeckoLib mobs/bosses rendering (`docs/screenshots/1.20.1/`).
Generic fixes it needed (no mod-specific code): custom `Enchantment` subclasses (a stand-in `LegacyEnchantment` registered in a registry of its own plus a generated data pack entry per enchantment, `LegacyEnchantments`); overrides of methods that became final (`mc-overrides.tsv`: `LivingEntity.getDimensions` to `getDefaultDimensions`); `@Mod.EventBusSubscriber` renamed to NeoForge's annotation (classes without subscribers, or with only client ones, are adjusted); constructor rewrites for tools, arrows, stairs, buttons, plates, liquids, buckets, flowers; private `SpawnPlacements.register` / `MenuScreens.register` through reflection; `RecordCodecBuilder` codecs registered as `MapCodec` (loot modifiers); GeckoLib `CoreGeoBone` calls made virtual; Caelus and `PotionUtils` stand-ins; many small signature helpers (`EntityCompat`, `ClientCompat`).
Not done: enchantment hooks (`doPostAttack`...), `Item.getDefaultAttributeModifiers` overrides, brewing recipes, first-person held model of GeckoLib items, GUIs not exercised, world generation not checked.

## 18. Status 2026-11-08: ATM 9 top blockers (datagen, items, hooks)

Measured with `tools/compat/atm9_run.py` over the 506 ATM 9 jars (layer 0.4.7 plus this branch, own re-run of the baseline first): jars that link **53 to 79**, jars with unresolved references 435 to 409, unresolved
jar/symbol pairs **26,994 to 21,890 (-19%)**. 60-jar corpus (`gap1201 -Pgap.translate=true`, `test-mods-1201-a`): Minecraft symbols classes 49/129 to **31/64**, fields 75/113 to **67/99**, methods 643/1072 to **432/628**
(distinct/occurrences; the "before" is section 14, the corpus is unchanged); `verify1201`: 27,238 classes linked and verified, 3 invalid (2 were known `protected` access cases; the third, `RegUtils.lambda$regBlockItem$1`, is a
merge of a class of another mod the verifier can see now). Server run not done (two game processes of other agents were already running).

| Blocker (jars before to after) | What was done |
|---|---|
| Datagen: `ShapedRecipeBuilder.unlockedBy` 112 to 0, `RecipeProvider.<init>` 96 to 0, `LootTableProvider$SubProviderEntry` 89 to 0, `BlockLootSubProvider.<init>` 62 to 0, `FinishedRecipe` 65 to 21 | `Datagen1201` (loader, runs in `Forge1201Transformer` before the migration): a class that extends or implements a `net.minecraft.data`/model-generator/`neoforge.common.data` class, is named like a provider or builder (`*RecipeProvider`, `*LootTableProvider`, `*TagsProvider`, `*RecipeBuilder`, a `datagen` package...) or is nested in one becomes an empty shell (constructors throw, static fields and `<clinit>` stay because tag providers double as `TagKey` holders, no instance fields or methods, no interfaces); any other method that takes a `GatherDataEvent`, uses a datagen-only class, or has one in its descriptor returns its default value, abstract ones go. A kill switch for measuring: `-Dlegacyconnector.keepDatagen=true`. Unit test `Datagen1201Test` |
| `critereon.*` (46 to 46), `AdvancementHolder$Builder` 58 to 11 | Custom advancement triggers (`AbstractCriterionTriggerInstance`, `DeserializationContext`, `ItemPredicate.fromJson`) are runtime code and stay: they need the `Criterion`/codec rework |
| Items: `RecordItem` 42 to 0, `DyeableLeatherItem` 33 to 0, `ItemStack.serializeNBT` 50 to 0, `PotionUtils` / `Enchantment$Rarity` / `Holder.get` were already 0 on master (Terramity work) | stand-ins `LegacyRecordItem` (an item with the disc's sound and length; **does not play in a jukebox**: that needs a `jukebox_song` data pack entry), `LegacyDyeableLeatherItem` (the `dyed_color` component); `ApiCompat` helpers; missing `LegacyPotionUtils` members; 17 more `Potions.*` constants (`Potions.EMPTY` is water, as `getPotion` answers) |
| Loot/particles: `loot.Serializer` 56 to 0, `ParticleOptions$Deserializer` 45 to 0, `ParticleType.<init>` 43 to 0 | `LegacyLootSerializer`, `LegacyConditionalFunctionSerializer` (reads the `conditions` array), `LootCompat.codec` (a `MapCodec` that hands the serializer the JSON object; nested loot objects come as JSON, the Gson context is plain); `LootItemFunctionType`/`LootItemConditionType` constructors are `=args` rows. `ParticleType`: constructor drops the deserializer, bridge `codec()` to `MapCodec` and a generated `streamCodec()`; `LegacyParticleDeserializer` interface |
| NeoForge: `CommonHooks` 43 to 0 (burn time, crops growth, block break, critical hit, left click, living drops), `ForgeHooksClient` 47 to 0 (renamed to `ClientHooks`), `TierSortingRegistry` 39 to 0, `ITeleporter` 32 to 2, `Tags$Items` constants 21 to 0 for the common ones (armor, heads, colored glass and a few more tags remain, 1 to 6 jars each), `BuildCreativeModeTabContentsEvent.accept(Supplier)` 24 to 0, `RegisterGeometryLoaders.register(String,..)` 48 to 0, `RegisterAdditional` 41 to 0, `RenderLevelStageEvent.getPartialTick` 34 to 0, `FluidStack` constructors 32 to 1 | facades `TierSortingRegistry` (names and order kept, correctness answered from the incorrect-blocks tag) and `ITeleporter` (`Entity.changeDimension(level, teleporter)` calls `placeEntity` then a `DimensionTransition`); `ApiCompat`/`ApiCompatClient`; `forge-members.tsv` rows for the `c:` tag names (`COBBLESTONE` to `COBBLESTONES`, `TOOLS_BOWS` to `TOOLS_BOW`...) |
| Also (next tier of the ranking) | `SaplingBlock`/`AbstractTreeGrower` (`LegacyTreeGrower` over `TreeGrower` keys), `TorchBlock` particle argument, `BucketPickup`/`LiquidBlockContainer`/`BonemealableBlock`/`ArrowItem` (calls and bridges for the added `Player`/weapon parameters), `Screen.mouseScrolled(DDD)`, `MobRenderer.render` (call and bridge), `NbtIo` over `Path`, `BlockEntity.saveWithoutMetadata`, `DataResult.getOrThrow(boolean, Consumer)`, fluid/item buffer writes, `NeoForgeMod.WATER_TYPE`, `IForgeItem`/`IForgeBlockEntity`/`IForgeMobEffect` to the `I*Extension` interfaces |

Lesson from the run: a helper row whose descriptor is derived from the old argument types (`=args` with `Class.method@N`) must declare the helper parameter with exactly that type; a mismatch shows up as a reference to the helper itself in the next probe
(`ApiCompat.noPlayer(LevelAccessor)` unresolved in 29 jars), so the probe also checks the layer's own helpers.

Remaining top blockers on the ATM 9 set (jars): custom advancement triggers and `critereon` (46), `EntityRenderersEvent.AddLayers.getSkin` (31), `Options.renderDebug` (29), `AbstractProjectileDispenseBehavior` (26), `CauldronInteraction.WATER` map type (24),
recipe serializers `fromNetwork`/`fromJson`/`toNetwork` (23/22/20, codecs), `ItemStack.ATTRIBUTE_MODIFIER_FORMAT` (23), `ForgeRegistry` (22), `CraftingRecipe.getRemainingItems(Container)` (22), `UnbakedModel.bake` (22), `PathPackResources` (20),
`DeferredRegister.makeRegistry` (20), `PortalInfo` (20), `RecipeWrapper` (19), `MapDecoration.Type` (18), `DiggerItem.<init>` with tag (18), `Entity.getMyRidingOffset` (18), `IFluidBlock` (18). Not run in a game: everything here is link level, like sections 10 to 16.

## 19. Status 2026-11-08: ATM 9, registries and small Forge facades

ATM 9 re-run (`atm9_run.py`, 506 jars): unresolved jar/symbol pairs **21,890 to 21,700**, jars that link unchanged at 79 (409 with unresolved references). New facades (`legacyconnector/v1_20_1/net/minecraftforge/...`): `RegistryBuilder` (Forge settings, adapted to NeoForge's builder and callbacks), `IForgeRegistry.AddCallback/ClearCallback/BakeCallback/CreateCallback/ValidateCallback`, `IForgeRegistryInternal`, `RegistryManager` (`ACTIVE.getRegistry`), `ForgeRegistry` (abstract base of the wrapper: `getID`, `getValue(int)`), `IFluidBlock`, `items.wrapper.RecipeWrapper` (takes an `IItemHandlerModifiable`), `NonNullLazy`; call rewrites `DeferredRegister.makeRegistry(Supplier)` and `NewRegistryEvent.create(RegistryBuilder)` (both return `Supplier<IForgeRegistry>`). Jars before to after: `RegistryBuilder.disableSaving` 18 to 0, `makeRegistry` 20 to 0, `IFluidBlock` 18 to 0, `RecipeWrapper.<init>` 19 to 0, `NonNullLazy` 13 to 0, `RegistryManager.ACTIVE` 12 to 0, `NewRegistryEvent.create` 14 to 6 (other descriptor forms), `ForgeRegistry` (all members) 78 to 55.
Known limit: `makeRegistry` copies the non-final fields of the Forge builder onto NeoForge's builder by reflection; callbacks are applied only for `NewRegistryEvent.create`. Not done: recipe serializer codec bridge (`fromNetwork`/`fromJson`/`toNetwork`), `EventHooks.getMobGriefingEvent`, `ForgeChunkManager`, `ModLoader`, `ForgeTier`, `AbstractIngredient`/`StrictNBTIngredient`, `RightClickBlock.getUseBlock`, `PathPackResources`, `ModConfig` constructors, `CapabilityProvider`. Not run in a game or server; `gap1201`/`verify1201` on the 60-jar corpus and a server test were not repeated in this session.

## 20. Status 2026-11-08: Minecraft-side blockers of the ATM 9 run, round 2
## 20b. Status 2026-11-08: Minecraft-side blockers of the ATM 9 run, round 2

Fresh baseline on master with `tools/compat/atm9_run.py` (506 jars): links 79, jars with unresolved references 409, unresolved jar/symbol pairs 21,890. After this round: links **81**, jars with unresolved references **407**, pairs **21,505 (-385, -1.8%)**; the big single-symbol blockers are gone, but most jars have many other misses, so few jars flip to linking.

| Blocker (jars) | What was done |
|---|---|
| `Options.renderDebug` 29 | the loader now rewrites dropped **instance fields**: `mc-calls.tsv` rows named `$get$field` / `$set$field` (descriptors `()T` / `(T)V`, helper takes the receiver) replace `GETFIELD` / `PUTFIELD`; `ClientCompat.getRenderDebug/setRenderDebug` read and toggle the `DebugScreenOverlay` |
| `AbstractProjectileDispenseBehavior` 26 | stand-in class `LegacyProjectileDispenseBehavior` (the old `execute`/`getProjectile`/`getPower`/`getUncertainty` over `DefaultDispenseItemBehavior`), `mc-classes.tsv` |
| `CauldronInteraction.WATER` 24 | `WATER/LAVA/POWDER_SNOW/EMPTY` fields read as `InteractionMap`, `MiscCompat.cauldronMap` returns its `map()`; `newInteractionMap()` registers a named map |
| `ItemStack.ATTRIBUTE_MODIFIER_FORMAT` 23 | `none` field row with `MiscCompat.attributeModifierFormat` |
| `CraftingRecipe.getRemainingItems(Container)` 22 | call row to `RecipeCompat.getRemainingItems`, and an `invokespecial` (super call) `=args` row that converts the `Container` with `BridgeHelpers.input` |
| `UnbakedModel.bake` 22 | bridge (`0,1,2,null`: the mod's 4-argument override is called from 1.21.1's 3-argument one) and a `=pop` call row |
| `PortalInfo` 20 | stand-in `LegacyPortalInfo` (the four public fields); `ITeleporter.getPortalInfo` default |
| `MapDecoration.Type` 18 | stand-in enum `LegacyMapDecorationType` with `holder()` (`MapDecorationTypes` by reflection); `addTargetDecoration`/`addDecoration` convert it |
| `AddLayers.getSkin(String)` 31 | `ClientCompat.getSkin` ("slim"/"default" to `PlayerSkin.Model`) |
| smaller | `BucketItem.getFluid` (17, the `content` field), `MobEffectInstance.save(CompoundTag)` (18), `ShapedRecipe.getRecipeWidth/Height` and `Advancement.getId` renames (`mc-members.tsv`) |

Not done (still the top Minecraft-side blockers): custom advancement triggers (`DeserializationContext` 46, `AbstractCriterionTriggerInstance` 42, `ContextAwarePredicate.ANY` 29, `SerializationContext` 27): a bridge needs stand-ins for the JSON context classes, an instance class implementing `SimpleCriterionTrigger.SimpleInstance`, and a `Codec` that reads the JSON object through the mod's `createInstance(JsonObject, ContextAwarePredicate, DeserializationContext)`
(plus the predicate `fromJson`/`toJson` family: `ItemPredicate.fromJson`...); `FinishedRecipe` 21, `ParticleTypes.ENTITY_EFFECT` 20 (now `ParticleType<ColorParticleOption>`), `Block.getCloneItemStack` 4-argument form 20, `Entity.canChangeDimensions()` 18 and `getMyRidingOffset` 18, `DiggerItem.<init>` with tag 18, `Pack.readMetaAndCreate` 18, `ObjectSelectionList.<init>` 17, `BuiltInRegistries.POTION` type 17, `EnchantmentHelper.enchantItem` 17, `VertexConsumer.vertex` 14-argument 17, `DataResult.get()` 16, mixin accessors on `RandomizableContainerBlockEntity.setLootTable` 16. `PathPackResources` (20) belongs to the Forge-API side (`net.minecraftforge.resource`). Mod subclasses that inherit a renamed member (`ShapedRecipe.getRecipeWidth` called through the mod's own subclass) are not matched by `mc-members.tsv` (owner is the receiver type). No server run was done in this round (the processes limit was reached by other agents); verified by the unit tests (`Mc1201MigrationTest`), `./gradlew compileJava --rerun generateShimIndex check` and the ATM 9 link probe.
## 21. Status 2026-11-08: recipe serializer codec bridge and more Forge API

ATM 9 (506 jars): unresolved jar/symbol pairs **21,700 to 21,495** (section 19 started at 21,890); jars that link still 79. A class of a mod that declares the 1.20.1 serializer methods (`fromNetwork(ResourceLocation, FriendlyByteBuf)`...) gets `codec()` (a `MapCodec` that reads the JSON through `JsonOps` and calls the mod's `fromJson`) and `streamCodec()` (the `toNetwork`/`fromNetwork` pair over the registry buffer) added by `Mc1201Migration.addRecipeSerializerCodecs`; calls of `fromJson`/`fromNetwork`/`toNetwork` on any `RecipeSerializer` go to `RecipeCompat` (the legacy method when the object has one, the codec of a NeoForge serializer otherwise). Limits: the recipe id is not known to a codec (a placeholder `legacyconnector:unknown` is passed), encoding to JSON is not supported (data generation only).
Other additions: `ForgeTier` facade (level picks the vanilla "incorrect for" tag), `PathPackResources` facade, `FriendlyByteBuf.read/writeRegistryId(Unsafe)` helpers, `RightClickBlock.get/setUseBlock/UseItem` as `Event.Result`, `AnvilUpdateEvent.setCost(int)`, `ForgeSpawnEggItem.fromEntityType`. Jars before to after: `RecipeSerializer.fromJson` 24 to 0, `toNetwork` 20 to 0, `ForgeTier` 15 to 0, `AnvilUpdateEvent.setCost` 15 to 0, `fromEntityType` 13 to 0, `getUseBlock` 14 to 2, `RegistryId` 16 to 9, `PathPackResources` 30 to 13 (the rest are `ResourcePackLoader.createPackForMod`).
60-jar corpus (`probe.py --mc 1.20.1`): 6 of 60 link, 7,329 unresolved symbols (2,995 classes, 2,796 methods, 1,538 fields; no earlier number in this metric). Not done: `verify1201` on the translated classes and a server test were not run in this session; `EventHooks.getMobGriefingEvent`, `BuildCreativeModeTabContentsEvent.getEntries`, `CapabilityProvider`, `ForgeChunkManager`, `ModLoader.get`, `ModContainer.addConfig`, `StrictNBTIngredient`/`AbstractIngredient`, `FluidHandlerItemStack(ItemStack,int)`.
## 22. Status 2026-11-08: soft link (stand-ins for symbols 1.21.1 lacks)

A reference to a Minecraft 1.21.1 or NeoForge symbol that does not exist used to count against the whole mod, and a class that merely mentioned a missing class could fail to verify and take the registration of the mod's content with it. `SoftLink1201` (loader, runs after the whole jar is migrated; config `experimental.forge1201.softlink`, default on) now replaces what cannot link by a stand-in, as the older-version pipelines do with synthesized classes:

- a call of a missing method or constructor calls `SoftLink1201Runtime.fail(symbol)`, which logs the symbol once (capped) and throws `UnsupportedOperationException` when, and only when, it runs; the arguments are popped and the default of the result type is left, so the stack-map frames stay valid (a constructor call on `this` throws directly and that class gets its frames recomputed);
- a read of a missing field gives the default (null, 0), a write is dropped; `instanceof` of a missing class is false; `new`, casts, arrays and class literals of it fail when executed; a `catch` of it is dropped; a missing interface is removed from the class;
- a mod class whose superclass is missing (e.g. `AbstractIngredient`) is reported but not changed: code assigns it to the original type.

Only provable gaps are touched: the owner must be a class of the jar or of the generated 1.21.1 index (`mc-members.index.gz`, made by `tools/McMembers1201Tool` from the NeoForge merged jar), and every class on the way up must be known; chains that leave into another mod or a library, and Mixin classes, are left alone. Each stand-in is a `Soft link: ...` note per symbol in the translation report, and the offline gap report keeps those symbols as unresolved, so the compatibility site never rates such a mod above "loads". `verify1201` on the 60-jar corpus: 27,246 classes link and verify (27,238 without soft link), the same 2 known `protected` access cases invalid; about 1,250 symbols in 29 of the 60 jars are stood in.

Server batches were not run: more than two game processes of other agents were running the whole time. `tools/dev/make_batch_1201.py <mods dir> <target> <fragment>...` builds a batch (seeds plus required dependency jars) from a read-only pack folder; `test-mods-1201-batch*/` is gitignored.

## 23. Status 2026-11-08: Minecraft-side blockers, round 3 (advancement triggers and the rest of the list)

ATM 9 link probe (506 jars): links 79 to **82**, jars with unresolved references 409 to **406**, unresolved jar/symbol pairs 21,890 to **21,002 (-888, -4.1%)** (this round alone: 21,505 to 21,002). 60-jar corpus (`gap1201 -Pgap.translate=true`): Minecraft symbols classes 31/64 to **24/37**, fields 67/99 to **61/76**, methods 432/628 to **404/570** (distinct/occurrences). `verify1201`: 27,274 classes linked and verified (27,238 before), the same 2 invalid (protected access across packages: `CeilingBannerBlock.getDrops`, `AnalogLeverBlock.getShape`).

| Blocker (jars) | What was done |
|---|---|
| Custom advancement triggers: `DeserializationContext` 46, `AbstractCriterionTriggerInstance` 42, `ContextAwarePredicate.ANY` 29, `SerializationContext` 27 (all 0 now) | `mc-classes.tsv` renames four classes to stand-ins: `LegacySimpleCriterionTrigger` (extends 1.21.1's `SimpleCriterionTrigger`; its `codec()` is a `Codec` that converts the input to JSON with the ops of the decode in progress, decodes the `player` predicate with `ContextAwarePredicate.CODEC`, and calls the mod's `createInstance(JsonObject, ContextAwarePredicate, DeserializationContext)`; encoding calls the instance's `serializeToJson`), `LegacyCriterionInstance` (implements `SimpleInstance`, `getCriterion`, `serializeToJson`, `player()`), `LegacyDeserializationContext`, `LegacySerializationContext`. `CritCompat` holds the JSON helpers: `ItemPredicate`/`EntityPredicate`/`LocationPredicate` `fromJson`/`serializeToJson`/`fromJsonArray` (through the 1.21.1 codecs), `ContextAwarePredicate.toJson`/`fromElement`, `EntityPredicate.fromJson(obj, name, ctx)`, and the `ANY` constants (`none` field rows: the predicate builders' empty result; `ContextAwarePredicate.create()`). `ItemPredicate.matches` becomes `test`, `Listener.getTriggerInstance` becomes `trigger`. Registration was already `CriteriaTriggers.register` to `MiscCompat.registerTrigger`. Not run in a game: a trigger fires only with an advancement that names it |
| `FinishedRecipe` 21 | `LegacyFinishedRecipe` stand-in interface |
| `ParticleTypes.ENTITY_EFFECT` 20 | field row to `MiscCompat.entityEffectParticle` (the witch swirl: the 1.21.1 particle takes a colour option, the old call passed the colour as speed) |
| `Block.getCloneItemStack` 5 arguments 20, `BlockState.getCloneItemStack` 13 | call rows (also `super` calls) re-describe the call with `LevelReader`; bridge for the mod's override |
| `Entity.canChangeDimensions()` 18, `getMyRidingOffset()` 18 | calls to `MiscCompat` (the entity's own level twice; no offset), bridge from the mod's `canChangeDimensions()` to the two-level method |
| `DiggerItem.<init>` with tag 18, `ObjectSelectionList`/`ContainerObjectSelectionList.<init>` 17+10 | `=args` rows (attributes into the properties; the bottom coordinate dropped) |
| `EnchantmentHelper.enchantItem(random, stack, level, treasure)` 17, `VertexConsumer.vertex` 14 floats 17, `DataResult.get()` 16, `RandomizableContainerBlockEntity.setLootTable` (static 16, instance with seed 12) | `MiscCompat`/`VertexCompat` helpers (the enchantments come from the server registry; `addVertex` with a packed colour; `Either` of value and error; loot table key and seed) |
| `mc-members.tsv` limitation | `Mc1201Migration` renames a Minecraft member called through a mod class (`MyRecipe.getRecipeWidth()` where `MyRecipe extends ShapedRecipe`) when no mod class declares it: the rows are tried against every Minecraft ancestor |

Still open (top of the fresh ranking, jars): recipe serializers `fromNetwork`/`fromJson`/`toNetwork` 23/22/20 (Forge-API side), `ItemStack.equals(ItemStack, boolean)` 19, `Pack.readMetaAndCreate` 18 (needs the new `PackLocationInfo` and a `ResourcesSupplier` adapter), `BuiltInRegistries.POTION` 17 (now a plain `Registry`; the old type was a `DefaultedRegistry`, which cannot be faked without a wrapper), `MobEffect.getAttributeModifierValue`/`getAttributeModifiers` 16, `MobRenderer.setupRotations` 16, `NbtUtils.writeGameProfile` 16, `VertexFormat.getElements` 16, `EnchantmentHelper.getTagEnchantmentLevel` 16 (stand-in `LegacyEnchantment` arguments), `BlockModel.bake` 15, `ModelBakery.MISSING_MODEL_LOCATION` 15, `ShapedRecipe.assemble/matches(CraftingContainer)` 15, `ClientboundAddEntityPacket.<init>(Entity)` 15, `RecipeManager.byType` 14, `LootTableReference` 14; the predicate leftovers `EnchantmentPredicate.<init>` 12, `StatePropertiesPredicate` fromJson/ANY 6+4, `MinMaxBounds.fromJson` 5.

## 25. Status 2026-11-08: soft link policy and `MobEffect.addAttributeModifier`

Crash report (Born in Chaos, Forge 1.20.1): `StunMobEffect.<init>` called `MobEffect.addAttributeModifier(Attribute, String, double, Operation)`, which 1.21.1 changed to `(Holder<Attribute>, ResourceLocation, double, Operation)`; the soft link stand-in threw during registration and took the mod and the game down. Two fixes:

- Real migration: `mc-calls.tsv` row to `HolderCompat.addEffectModifier` (attribute wrapped as a holder, the UUID string turned into `legacyconnector:modifier/<sanitized uuid>`).
- Soft link policy (`SoftLink1201.call`): a stand-in for a missing non-static method that returns the receiver class or a supertype of it (builder-style setters) now **returns the receiver** after logging once (`SoftLink1201Runtime.note`); a missing method with a void or primitive result called from `<init>`, `<clinit>` or `lambda$static$`/`lambda$new$` is a logged **no-op**. Everything else still throws only when executed. Tests: `SoftLink1201Test`.

## 26. Status 2026-11-08: ATM 9 ranking round (method handles, recipes, enchantment helpers, creative tab entries)

ATM 9 link probe (506 jars): links 81 to **82**, unresolved jar/symbol pairs 19,297 to **18,789 (-508)** (own re-run of the same day as baseline). Generic changes:

- **Method references follow the call rules**: `Mc1201Migration.redirectHandles` rewrites a method handle (`ItemStack::of`, `Foo::new`) to the static helper of a `mc-calls.tsv` row, and `CallRewrites1201` turns `ResourceLocation::new` into the `parse`/`fromNamespaceAndPath` factory (`ResourceLocation.<init>(String)` was the top Minecraft symbol, 33 jars).
- `ShapedRecipe`/`ShapelessRecipe` `assemble`/`matches` with `CraftingContainer` (calls, `super` calls, and bridges for the mod overrides; `RoundCompat.craftInput`/`craftingContainer`), `LivingEntityRenderer.setupRotations` (scale argument), `ItemStack.equals(ItemStack, boolean)`, `IShearable` (player argument; call and bridge rows), `BuildCreativeModeTabContentsEvent.getEntries()` (`LegacyTabEntries`, a `MutableHashedLinkedMap` view that forwards to the event), `EnchantmentHelper` `hasFrostWalker`/`hasBindingCurse`/`hasVanishingCurse`/`getFireAspect`/`getKnockbackBonus`/`getTagEnchantmentLevel`/`deserializeEnchantments`, `EnchantmentInstance.enchantment`, `BuiltInRegistries.POTION`/`PAINTING_VARIANT` (typed `Registry` now), `NbtUtils.read/writeGameProfile`, `new ClientboundAddEntityPacket(Entity)`, `CriticalHitEvent` getters and `ForgeEventFactory.getMobGriefingEvent` renames, `ModLoader.get()` facade.

Not done, and why: `Pack.readMetaAndCreate` (the `ResourcesSupplier` interface has two abstract methods now, so a lambda written for 1.20.1 cannot be adapted by a call row), `AbstractIngredient`/`StrictNBTIngredient` (a mod subclass needs an `ICustomIngredient` adapter), `ForgeChunkManager` (tickets need a `TicketController` registered on the mod bus before loading finishes), `ModContainer.addConfig`/`ModConfig` constructors, `MobEffect.getAttributeModifiers` (templates are private in 1.21.1), library packages (REI/EMI/TOP/Create/Catnip/Flywheel: their own 1.21.1 builds exist or are far larger than a bridge).
## 24. Status 2026-11-08: mixin injection failures must not abort the launch

Wither Storm crashed the bootstrap with `InjectionError: LVT ... has incompatible changes` in `AbstractSkeleton::performRangedAttack`: an `@Inject(locals = LocalCapture.CAPTURE_FAILHARD)` whose captured locals differ in 1.21.1. `require`/`defaultRequire` do not cover that error (it is raised while injecting, after the target matched), so `Mixin1201` now rewrites every injector's `locals` to `CAPTURE_FAILSOFT` (everything but `NO_CAPTURE`); Mixin then logs a warning naming the mixin and mod and skips only that injection. Together with the existing `required: false`, `defaultRequire: 0`, per-injector `require = 0` and dropping of mixins whose target class is gone, a translated mod's mixin cannot kill the game for target, descriptor or locals mismatches; the per-jar report line counts the relaxed captures. Still impossible: errors thrown by the mixin class itself (invalid `@Shadow`/accessor are only logged), a `@Redirect`/`@ModifyArg` that matches with wrong semantics, or a mixin that applies cleanly but behaves wrongly; a config plugin cannot know beforehand whether an injection will fit.

## 28. Status 2026-11-08: ingredients, packs, chunk tickets, mod configs, Create

ATM 9 (506 jars): links 82 to **85**, unresolved pairs 18,789 to **18,655** (Create and its Flywheel/Ponder/Catnip libraries now count as obsolete when the native build is present). Generic changes:

- **NBT ingredients**: `StrictNBTIngredient`/`PartialNBTIngredient` are renamed to `Ingredient` (it is final in 1.21.1) and their `of` factories go to `DataComponentIngredient` (`RoundCompat.strictIngredient`/`partialIngredient`; NBT is the custom data component). **Not done: `AbstractIngredient` subclasses** (a mod class cannot extend the final `Ingredient`; would need a rewrite of every use site to an `ICustomIngredient` wrapper), `CraftingHelper.register` stays a remembered no-op.
- **Packs**: `Pack$ResourcesSupplier` is renamed to the one-method stand-in `LegacyResourcesSupplier` (so 1.20.1 lambdas link); `Pack.readMetaAndCreate` builds the `PackLocationInfo`/`PackSelectionConfig` and adapts the supplier; `new PathPackResources(String, Path, boolean)` builds its location info.
- **ForgeChunkManager** facade over `TicketController`: one controller per 1.20.1 mod id registered on `RegisterTicketControllersEvent`, the mod's validation callback adapted (`TicketHelper` shows the pair of sets again); a request without a controller falls back to the vanilla forced chunk.
- **Mod configs**: `new ModConfig(...)` goes through `ConfigTracker.registerConfig`, `ModContainer.addConfig` is then a no-op, `getConfigData`/`save` read the loaded config. `MobEffect.getAttributeModifiers()` (built with `createModifiers(0)`) and `getAttributeModifierValue`.
- **Create**: `libraries.tsv` rows for `create`, `flywheel`, `ponder`, `catnip` (the pack's Create 6.0 for 1.20.1 and the native 1.21.1 Create 6 share most class names; addons are not checked offline against it).
## 27. Status 2026-11-08: library and other-mod references (Jade, JEI, Architectury, native library table)

The "library or other mod" part of the ATM 9 ranking was mostly **classes of mods that are not on the probe's class path** (The One Probe, EMI, REI, Waila/WTHIT, JourneyMap, CraftTweaker, Game Stages, JEI, Jade: 9,485 symbols), not API drift. Two measurement changes and a set of bridges:

- **The probe can check against the real 1.21.1 library jars.** `GAP1201_LIBS=<folder of NeoForge 1.21.1 mods>` (environment of `tools/compat/probe.py`/`atm9_run.py`) adds them to the target list, and `Gap1201` now indexes jar-in-jar libraries (`META-INF/jarjar`: Create carries Registrate, Flywheel and Ponder). On a 97-jar subset of ATM 9 with the libraries of an ATM 10 folder (Jade, JEI, Curios, Patchouli, GeckoLib, Architectury, Create, Citadel, Cyclops...) the library/other-mod symbols fall from 15,173 to 6,803, and what is left is real drift or classes of mods the folder lacks.
- `GAP1201_ASSUME_NATIVE=prefix,prefix` (off by default) does not count references into API packages of libraries the pack would install as native 1.21.1 builds when no jar is at hand (for example `mcjty/theoneprobe/,dev/emi/emi/,me/shedaniel/,mcp/mobius/waila/,journeymap/client/api/,com/blamejared/crafttweaker/,net/darkhax/gamestages/`); it cannot see signature drift, so use it only to rank what is left (5,346 symbols on the subset).
- `libraries.tsv` gained REI, WTHIT (mod id `waila`), JourneyMap, CraftTweaker and Game Stages (they have native NeoForge 1.21.1 builds; the 1.20.1 copy is skipped when the build is installed, and translated as a fallback otherwise).
- **Bridges (`lib-calls.tsv`, `lib-classes.tsv`, helpers `JadeCompat`, `JeiCompat`, `ArchitecturyCompat`)**: Jade 15 provider registration (`IComponentProvider<Accessor>` parameters), `ITooltip.getElementHelper/remove`, `IElementHelper.text`, `Identifiers` to `JadeIds`; JEI 19 `ForgeTypes` to `NeoForgeTypes`, `getCraftingCategory`, `useNbtForSubtypes`, `IPlatformFluidHelper.create` (fluid holders); Architectury 13 `FluidStack.getTag` and `create(..., CompoundTag)` (custom data component).
- Left (largest first): Botarium energy/fluid API (3 jars), Refined Storage 1 API (RS 2 is another API), Structure Gel (abandoned), Resourceful Config/ByteCodecs, GeckoLib `GeoModel.setCustomAnimations` override, Citadel packets, Cyclops Core (a mod with its own drift), Waila/WTHIT plugin API as such (the classes are WTHIT's; their signatures were not checked).

## 32. Status 2026-11-08: library round 2 (native libraries no longer shadowed, client-only mods deprioritised)

- `Gap1201` no longer indexes the 1.20.1 copy of a library that has a native 1.21.1 build (`libraries.tsv`) over the real 1.21.1 classes (Jade, GeckoLib... were being checked against their own 1.20.1 jars); `-Dgap.keepNativeLibs=true` restores that. A library is left out only when its native 1.21.1 build is installed beside the set, as the game decides. The survey finds those natives by itself (the native mod jars among the targets, the parent folder when the surveyed jars sit in a version folder such as `mods/1.20.1/`, native jars among the surveyed ones; `-Pgap.nativeMods=<jars or folders>` names them instead; with none found every library is assumed replaced, as before); otherwise it is translated as the fallback and the survey sets the fallback roots (`NativeLibraries1201.fallbackRoots`), so its callers keep their own API instead of being rewritten to the native build's shapes (Moonlight + Amendments + Supplementaries without a native Moonlight: 685 -> 230 missing classes, 518 -> 54 missing methods). The survey also indexes what the game has beside the set as present (the dev client's runtime libraries, written by the gap tasks: FML, mergetool's `Dist`...; the natives it found), lists references into mods or libraries that are not in the set under "Optional, not in this set" (printed with their count, outside the totals: that code runs only when the mod is installed), and translates the jars in parallel (`-Pgap.threads`, default half the cores). Full ATM9 set: 1790 -> 117 missing classes, 1450 -> 885 methods, 401 -> 298 fields, 332 -> 34 unresolved symbols in mixins, 8 -> 3.5 minutes. `GAP1201_LIBS` takes several folders separated by `;`. Citadel events (`TriState` result) are bridged (`CitadelCompat`).
- Full ATM 9 run (506 jars) with the ATM 10 mods plus EMI, REI, Collective and Forge Config API Port as 1.21.1 libraries: **95 links / 20 obsolete / 391 unresolved**. Client-only mods (mods.toml client side, mostly `client` classes, or recipe viewer / minimap / overlay mods by name) are 26 of them (3 link, 3 obsolete, 20 unresolved); without them: 92 links / 17 obsolete / 371 unresolved. Client-only libraries (REI/EMI/JEI plugin APIs, Jade/WTHIT overlay APIs, JourneyMap) get no further work.
- Still open for content mods: Balm (`Balm.initialize` takes a runtime context, networking is payload based), Botarium (no 1.21.1 jar found on the machine), Refined Storage 1 API (RS 2 is another API), Resourceful Lib/Config networking, Create 6 block entity `read/write(CompoundTag, boolean)` and recipe params, GeckoLib `GeoBone` matrix API.
## 31. Status 2026-11-08: registration-time constructors, recipe holders, class stand-in keys

Fresh ATM 9 baseline after the other rounds merged (506 jars): 96 links, 13,932 unresolved pairs; after this round 13,736 (own re-run, `--out build/atm9_r4`). Generic changes:

- **`mc-classes.tsv` is keyed by the name after the Forge renames.** The mapper looked the table up only for names the Forge rename left unchanged, so a stand-in for a class that NeoForge also lacks (`StrictNBTIngredient`, `PartialNBTIngredient`) never applied; now `Mapper.map` consults the table with the renamed name.
- **Registration-time constructors** (a throw there takes the mod and the game down): `new BlockSetType(...)` (11 arguments), `new PaintingVariant(w, h)`, `new BannerPattern(hash)`, `Rarity.create(name, color)` (was the nearest vanilla rarity; since 2026-12-14 a declared constant, see "Run-time enum constants"), `new Explosion(...)` (both old forms), `BowlFoodItem` (stand-in `LegacyBowlFoodItem`), `ComponentContents.EMPTY`, `ItemEntity.setThrower(UUID)`.
- **Recipe holders**: `RecipeManager.byType`, `CachedCheck.getRecipeFor`, `getRemainingItemsFor`, `RecipeCraftingHolder.setRecipeUsed`/`getRecipeUsed` convert between recipes and `RecipeHolder` (id found through `RecipeCompat.getId`, `legacyconnector:unknown` when the manager does not hold it).
- **Crafting grids that keep their stacks elsewhere** (1.13.2 to 1.20.1): old recipes asked a grid slot by slot, 1.21.1 reads its list. A mod's own class
  below the game's grid that only answers `getItem(slot)` (a network's or a block entity's grid) gets its list from its slots (`OwnGrids1201`).
- **A mod's own method under a game method's name** (1.13.2 to 1.20.1): on Forge the game's methods had SRG ids, so a mod's `getScale()` was its own whatever Mojang calls the game's. Renamed, it would override the game's, and a text field whose `setCursorPosition` calls the game's `moveCursorTo` came back to itself. `SelfCallCollisions` gives such a method the suffix `$mod`, together with every interface of the mod that a class below answers with it: when a game class above it had that name and descriptor under an SRG id (`srg-methods.tsv`, built from MCPConfig), or got the method only after the jar's version (`forward/new-game-methods.tsv.gz`, `tools/dev/gen_new_game_methods.py`). Names that Forge declares itself (`forward/forge-own-names.tsv`), jars written with Mojang's names, overrides with a narrower result and methods a library's type declares (of the set, of an installed native library; or may declare, when the library is absent: a warning in the log names the method and the missing class) keep theirs. Calls, method references, lambdas, overrides and mixins (selectors, points, shadows, invokers; `MixinsOfRenamed`) follow the rename, in the jar and in the other jars of the set, also where the game class is above a third jar's class: the scan of a jar leaves such cases open (`ClassInfo.selfCallBelow`) and every jar that asks decides them alike. A name in a string (reflection) is only reported.
- **Empty containers in recipe lookups** (1.13.2 to 1.20.1): 1.21.1's recipe manager answers nothing for an input that calls itself empty and asks no recipe; the old game asked every recipe. A mod's container handed to a lookup never calls itself empty (`BridgeHelpers.ContainerInput`), so a container without slots, or one that holds only a fluid, still reaches the mod's recipes. Limits: an empty crafting grid looked up with the normal crafting type, and furnace, blasting, smoking, campfire, stonecutting and smithing lookups with an empty input, use the game's own input classes and find nothing. No mod that needs one of these is known.
- **The whole crafting grid** (1.13.2 to 1.20.1): the game's table hands a recipe only the part of the grid between the first and the last filled row and column; the old game handed over the whole grid. A mod's recipe sees the whole grid again, the items in their slots (`CraftingInputPlace1201Mixin`, `BridgeHelpers.GridContainer`): a strict shape with an empty row or column at its edge (GregTech's extruder shapes and casting molds) never matched. Its `getRemainingItems` answers for the whole grid, of which the table gets the part it reads; what a recipe leaves in an empty slot outside that part is lost.
- `isPathfindable`, `canSustainPlant` and `setTame` rows were written here and by the Minecraft middle round at the same time; the duplicates were dropped.

Not done: `AbstractIngredient` subclasses (the class `extends` a final class; a rewrite would have to turn every `new Sub(...)` into the vanilla `Ingredient` of a generated `ICustomIngredient` and every use of the subclass type into `Ingredient`, with an `IngredientType` and `MapCodec` per subclass), `MobBucketItem` with suppliers (vanilla keeps type/fluid/sound in final fields), `LootTableReference`, `CommandRuntimeException`, `Score`, `SkinManager`.

## 33. Status 2026-11-08: library round 3 (Create block entity NBT, library jar-in-jar order, what needs no bridge)

- Full ATM 9 run: links **95 to 108**, unresolved jars 391 to 377, non-client jars 105 links / 18 obsolete / 357 unresolved (client-only jars: 3 / 3 / 20). `Gap1201` indexes jar-in-jar libraries after all top-level target jars, so a mod's bundled old library copy no longer shadows the installed one.
- **Create 6 block entities**: `SmartBlockEntity.read/write(CompoundTag, boolean)` gained the registry provider; mod overrides get a bridge (`lib-bridges.tsv`), `super` calls and `writeSafe` get the provider from `MigrateContext` (`BridgeHelpers.providerFor`, `=args` rows incl. `KineticBlockEntity`/`GeneratingKineticBlockEntity`).
- **Balm and Resourceful Lib/Config need no bridge**: every ATM 9 jar that calls them (Waystones, Cooking/Farming for Blockheads, Crafting Tweaks, Inventory Essentials, Nether Portal Fix, Trash Slot; Ad Astra, Chipped, Handcrafted, Creeper/Enderman Overhaul, Tempad) has a native 1.21.1 build, which is the right answer; Balm networking is payload based and Balm 21 initialises with a platform load context, so a bridge would be large for no content mod that lacks a native build. Botarium (Ad Astra, Argonauts) was added to `libraries.tsv`.
- Open: Refined Storage 1 API (RS 2 is another API: for the side-by-side loading mechanism), `GeoModel.setCustomAnimations` in 9 jars (the descriptor exists in GeckoLib 4.9.3; the jars most likely bundle their own GeckoLib copy, which the probe indexes first), Create recipe params / `ProcessingRecipe`, Create `SimplePacketBase`/`AllPackets` networking, Citadel packets.
## 34. Status 2026-11-08: side-by-side libraries (several game versions of one library)

> **Update 2026-12-13 (#519): Citadel no longer runs side by side.** Both copies mix into `LivingEntity` and define the same synched-data ids, so player creation crashed (`Duplicate id value for 20!`); Citadel is bridged to the native build (the `sideBySide` flag is gone from `libraries.tsv`, the `lib-calls.tsv` rows apply, the 1.20.1 Citadel jar is not loaded while the native one is installed). Side by side stays for libraries without mixins and entity data (switch `experimental.sideBySideLibraries.include`). The evidence below is historic.

Libraries are not bridged one by one: a 1.20.1 library whose 1.21.1 build has another API (Citadel: Alex's Mobs 1.21 needs Citadel 2.7, Alex's Caves 1.0 for 1.20.1 needs 2.6) now runs next to the native build as an isolated unit (`SideBySide`, `SideBySidePlanner`; decision order in [Bridges](Bridges.md#library-decision-order), config `experimental.sideBySideLibraries`). In `Forge1201Transformer` the classes of the library's package roots are relocated by the `Mapper` before any table lookup (so the native-build tables never touch them), then string constants, annotation values (`@Mod`, `@Mod.EventBusSubscriber(modid)`, mixin targets), `ModList.isLoaded("<id>")`, the toml (`rewriteToml`), mixin config names/package/plugin, services files and access transformers follow. The fingerprint of the plan is part of the translation cache key. The same plan also isolates two legacy versions of one library (`dropDuplicateMods` keeps both and gives the older version's copy `<id>_l<version>`).

Evidence (server batch with native Citadel 2.7.1 for 1.21.1, Citadel 2.6.2 for 1.20.1 and Alex's Caves 2.0.2 from the ATM 9 folder): the mod list shows `Citadel 2.7.1 (citadel)` and `Citadel 2.6.2 (citadel_l1201)` next to `Alex's Caves (alexscaves)`; the module layer resolves, both mixin configs apply (the isolated one with priority 2000 and a renamed config; its injector handlers carry a `_l1201` suffix; the library's refmap file is dropped because the native config would find it by name), and `Citadel.<init>` of the relocated copy runs. Three problems found on the way are fixed generically: service files naming providers the jar does not contain (Citadel's `net.sourceforge.jaad...` made both modules export that package), a dependent's `MixinConfigs` manifest entry naming the library's config, and `KeyDispatchDataCodec.codec()` (Codec in 1.20.1, MapCodec in 1.21.1; `MiddleCompat.keyDispatchCodec`). `ForgeApi1201.busRegister` now registers the valid `@SubscribeEvent` methods one by one when an object has a method for the other bus (Citadel registers itself on the game bus with a `ModConfigEvent` handler). Open: the batch then stops at Citadel's `ServerProxy` (an `@EventBusSubscriber` class with an instance `@SubscribeEvent` method, which NeoForge rejects) - a plain translation gap of Citadel 2.6.2 that also exists without side-by-side - so Alex's Caves does not reach registration yet. Other limits: mixins of the isolated copy that inject into the same vanilla instruction as the native copy lose their injection (logged, not fatal); members merged into a vanilla class by name (`setGlobalTickLengthMs`) conflict with the native copy's and the later one is skipped; registry ids the library registers under its own namespace would clash with the native build's (none seen for Citadel).

## 35. Status 2026-11-08: crash-class constructors, enchantment/stem/armour stand-ins

Baseline of this loop (after the other agents merged): 34,303 unresolved pairs over 506 jars (34,127 without the 21 client-only jars the heuristic `kp_client.py` finds; the number grew because native libraries are no longer shadowed, see section 32). Work done: `mc-classes.tsv` entries are looked up after the Forge rename (StrictNBT/PartialNBT ingredients now map); constructor-time in-place `=args` rewrites that also cover `super(...)` calls (Explosion, projectiles, cooking/smithing recipes, `ServerGamePacketListenerImpl`, foliage placer types, mushroom/sand blocks); registration-time constructors (`BlockSetType`, `PaintingVariant`, `BannerPattern`, `Rarity.create`, trunk/foliage/decorator types, `LootPoolEntryType`, `SmithingTemplateItem`); stand-ins `LegacyProtectionEnchantment`/`LegacyDamageEnchantment`/`LegacyVanishable`/`LegacyMegaTreeGrower`/`LegacyDyeableArmorItem`/`LegacyStemGrownBlock`/`LegacyCommandRuntimeException`; `LootTableReference` to `NestedLootTable`; advancement enchantment predicates; saved data `get`/`save(File)`, text serializer leftovers, `PotionBrewing.addMix` (queued for `RegisterBrewingRecipesEvent`), `LootContext.Builder.create`, `SpawnPlacementType` check, `BowItem.customArrow` bridge, `isPathfindable` rows, `SaplingGrowTreeEvent` to `BlockGrowFeatureEvent`. Tooling: a scan of the translated jars (`SoftLink1201Runtime.fail/note` sites inside `<init>`, `<clinit>` and static lambdas) is how the constructor-time list was found; it showed 14,733 such sites in 506 jars, mostly Fabric-named classes of the .connector folder and client code. Open: `AbstractIngredient` subclasses, `ICustomPacket`, `FluidHandlerItemStack` (needs a data component type), `LootPoolSingletonContainer` subclasses, `Deserializers`/`LootDataId`, Aquaculture/ToolBelt client classes on a dedicated server (needs the server log).

## 36. Status 2026-11-08: Citadel side by side reaches registration; Alex's Caves, ingredient subclasses, #218

> **Update 2026-12-13 (#519): Citadel no longer runs side by side.** Both copies mix into `LivingEntity` and define the same synched-data ids, so player creation crashed (`Duplicate id value for 20!`); Citadel is bridged to the native build (the `sideBySide` flag is gone from `libraries.tsv`, the `lib-calls.tsv` rows apply, the 1.20.1 Citadel jar is not loaded while the native one is installed). Side by side stays for libraries without mixins and entity data (switch `experimental.sideBySideLibraries.include`). The evidence below is historic.

Server batch (native Citadel 2.7.1, Citadel 2.6.2 legacy, Alex's Caves 2.0.2; `run-subtest/mods` + `mods/1.20.1`): the isolated Citadel now loads, and Alex's Caves passes mod construction, registration and the data load (it stops in feature placement of the first chunk, see below). Fixes on the way, all generic:

- `@Mod.EventBusSubscriber` classes with **instance** `@SubscribeEvent` methods in their hierarchy (Citadel proxies): `Subscribers1201` removes the annotation and the `@Mod` constructor registers the static handlers (`ForgeApi1201.subscribeStatics`); Forge ignored the instance ones. A `DeferredRegister.register(bus)` of an isolated library is not attached (the native copy registers the same ids).
- `isPathfindable(state, level, pos, type)` overrides (1.16 to 1.20; 1.20.5 dropped level and pos): the bridged override gets the level and position of the pathfinder's path type check (`PathContext1201`, set by `PathfindingContextMixin` around `WalkNodeEvaluator.getPathTypeFromState`), else an empty level at the origin. It got null before, and a block that read its neighbours crashed the server tick (Blue Skies' dripstone).
- Forge's event bus (4.0 to 6.0) loaded every class through `EventAccessTransformer`, which made each non-private `@SubscribeEvent` method and its class public; its `register(Class)` then read the public statics. `SubscriberAccess1201` makes the same change at translation, so a package-private handler runs as it did on Forge (Tinkers' Construct's `static void commonSetup`, which sets up its material registry: without it no tool had materials). Private handlers stay out, as on Forge.
- **#218 (Fisk's Superheroes)**: a `@Mod` constructor taking `FMLJavaModLoadingContext` gets a public `(IEventBus, ModContainer)` constructor (`ModConstructors1201`); the original becomes package private.
- **Methods final since 1.20.1** (Create's fake player overriding `LivingEntity.eat`, a reload listener overriding `getContext`: IncompatibleClassChangeError at class load): `ClassShape1201.openFinalOverrides` gives the jar a `public-f`/`protected-f` access transformer line for each such method a class of the jar overrides. The list is `mc-final-methods.txt.gz`, generated by `tools/dev/gen_mc_final_methods.py` (never hand-picked) as a diff: final in 1.21.1 and present but not final in 1.20.1 (Mojang's 1.20.1 client jar and mappings); NeoForge classes have no vanilla 1.20.1 side and are listed when final. 51 methods: 9 vanilla, 42 NeoForge.
- **`AbstractIngredient` subclasses**: `Ingredient` is opened by the access transformer (`public-f`), the facade `AbstractIngredient` extends it and hands NeoForge a `Bridge` (`ICustomIngredient`) that forwards to the subclass; the ingredient type (codec, network form) is made from the 1.20.1 `IIngredientSerializer` and registered by `CraftingHelper.register`. Not run in a game yet (no ATM 9 mod using it reached recipe loading).
- Soft link: a constructor whose **argument** class is missing now pairs its `new` as well (it left an uninitialized object and a VerifyError); `Datagen1201` no longer shells worldgen classes called `BlockStateProvider`; enum extension `create` calls (`Rarity`, `MobCategory`, `SpawnPlacementType`, `PathType`, `Raid.RaiderType`, `ItemDisplayContext`) map to the nearest vanilla constant or a lambda (since 2026-12-14 declared constants, see "Run-time enum constants"; `SpawnPlacementType` is an interface in 1.21.1, the lambda is exact); `SimpleCookingSerializer`/`SimpleCraftingRecipeSerializer` factories (stand-in interfaces: the lambdas of the mod implemented the 1.20.1 method), `EntityDataSerializer.optional/simple/simpleEnum`, `EntityDimensions(float, float, boolean)`, `LootItemConditions.or/andConditions`, particle option codecs, `DECORATED_POT_PATTERNS`, `SmithingTemplateItem.createArmorTrimTemplate`.
- Data: int providers (`{"type": "minecraft:uniform", "value": {...}}` became flat in 1.20.2), biome `spawners` of a mod's own mob category (at first moved to `monster`; since 2026-12-24 they stay under the mod's category, `MobCategoryNames1201`), structure set exclusion zones naming a tag.

Open on this batch: the mixins of Alex's Caves with `@Shadow` members whose signatures changed (`LivingEntity.hasEffect(MobEffect)`, `Mob.dropCustomDeathLoot`, `AbstractMinecart.getHurtTime`, `Frog.setVariant`) do not apply, and the first chunk fails in feature placement (`MinecartChest has not defined synched data value 8`, the minecart mixin's data accessor). Real-libraries baseline of the ATM 9 probe (`GAP1201_LIBS` = the ATM 10 mods folder): 112 jars link, 22,609 unresolved pairs (22,486 without the 21 client-only jars).

## 37. Status 2026-11-08: entity data a mixin adds to a vanilla class; Alex's Caves server reaches "Done"

Server batch (native Citadel 2.7.1 + legacy Citadel 2.6.2 + Alex's Caves 2.0.2): the dedicated server now finishes starting ("Done"), with 352 blocks, 555 items and 83 entity types of Alex's Caves registered. The last blocker was `MinecartChest has not defined synched data value 8`: the mod's mixin reserves entity data ids on vanilla classes (`SynchedEntityData.defineId(Entity.class, ...)` in static fields) and defines them in a handler at the end of `Entity.<init>`; 1.21.1 collects the data in a builder before the entity exists and `build()` refuses ids nobody defined. `LegacyEntityData.defineId` (call row) records the ids reserved on `net.minecraft` classes, `SynchedEntityDataBuilderMixin` defines the missing ones with the default of their serializer at the start of `build()`, and `MiscCompat.define` called on an existing entity just sets the value. `Mixin1201.defineSynchedDataHandler` also moves an `@Inject` into `defineSynchedData()` to the builder signature (handler gets the builder, which is remembered for `define`). Open: a self test reports `FakePlayer has not defined synched data value 19` (a Player level id nobody defined: another mixin with a serializer without a default; players joining would hit it), the mixins with changed `@Shadow` members still fail as a whole (logged, skipped).

## 38. Status 2026-11-08: first content batch (12 mods) on the server; abstract events, wrong bus listeners, JiJ in META-INF/jars

Server batch of 14 ATM 9 content mods (Aquaculture, Croptopia, Cyclic, Farmers Delight, Tool Belt, Twigs, Artifacts, Comforts, Elevator ID, Iron Furnaces, Lootr, Naturalist, Tombstone, plus Architectury/Curios/GeckoLib/Cloth Config fallbacks): the failures at mod construction were, in order, each fixed generically: nested jars named in `META-INF/jarjar/metadata.json` but stored in `META-INF/jars/` (Artifacts: MixinExtras and Expandability) are translated or dropped like the others; classes the tables rename onto layer classes (Architectury `EventBuses`) are no longer also written into the jar (a package in two modules); `@EventBusSubscriber` classes whose handlers listen to an abstract event (ExplosionEvent, AdvancementEvent, PlayerEvent...) are registered by the main class for every concrete subclass (`ForgeApi1201.concreteEvents`; NeoForge refuses abstract events, Forge delivered all subclasses; Lootr, Iron Furnaces); `addListener` of an event of the other bus is ignored as in Forge (Artifacts registered `RegisterCapabilitiesEvent` on the game bus); subscriber classes whose handlers all take client events or `FMLClientSetupEvent` get `Dist.CLIENT` (Naturalist: reading the methods of the class loaded `ClientLevel` on the server, the Aquaculture/ToolBelt class of failure); `PlayerEvent.ItemPickupEvent` maps to `ItemEntityPickupEvent.Post`; the `NetworkEvent` payload events exist; a codec lambda rewrite now counts as a change (the class lost its stack limit and failed to verify); `ICustomPacket`, `FluidHandlerItemStack(ItemStack, int)` (a layer data component for the fluid), the drop rule for mixins whose `@Shadow` members do not exist in 1.21.1 (`Mixin1201.missingShadow`). Result: 12 of 14 construct. Left: Tombstone (`TombstoneModConfig extends ModConfig`, final in FML, which no access transformer reaches), Croptopia (EpheroLib uses `EventListenerHelper.getListenerList`/`ListenerList`), Cyclic (`BlockSimpleHopper` calls the now protected `getInteractionShape` on another block: a verify error; needs the methods widened or the call routed), Aquaculture reached registration only partly (not checked further). `FakePlayer has not defined synched data value 19` is still open: the id belongs to LivingEntity (vanilla has 8 there in 1.21.1), reserved by code that did not define it for players.

## 39. Status 2026-11-08: protected block methods, listener tables, FakePlayer data, batch rows

- The 12-mod batch of section 38 now constructs all but Tombstone (it subclasses `ModConfig` with its own `ConfigFileTypeHandler`: FML internals, not translatable) and registers up to a failure inside Architectury's fallback copy (`arch$registryName` is added to `EntityType` by a mixin of the 1.20.1 copy; with the native Architectury installed the call does not exist). Croptopia/EpheroLib: `EventListenerHelper`/`ListenerList`/`IEventListener` facades (detached, empty tables). Cyclic: calls of the now protected `BlockBehaviour` shape methods on another block (`Blocks.HOPPER.getInteractionShape(...)`) go through `BlockCalls1201` (method handles, same virtual dispatch); call rows ending in `@virtual` leave `super` calls alone. A broad access transformer for these methods cannot be used: NeoForge recompiles Minecraft with it and the vanilla overrides must be widened too.
- `FakePlayer has not defined synched data value 19` fixed: a mixin on `SynchedEntityData.defineId` records every accessor handed out, whoever asks (a native mod's id had no definition for players), and `build()` defines holes with the serializer default. The server self test of the Alex's Caves + Citadel batch passes (Done, 6 of 6 silent-failure checks). A real client join was not tried.
- `SynchedEntityData.hasItem` (gone) is answered through `get`. Batch results are recorded with `tools/compat/from_client.py` (18 mods rated "loads": the run stopped at registration, no self test).

## 40. Status 2026-11-08: Architectury members, animal ingredients, regression check of Terramity (server)

- Terramity (regression check after today's changes), server: 207 blocks, 754 items, 81 entity types, 19 block entity types, "Done", 6 of 6 silent-failure checks: unchanged from section 17. The client join and a screenshot were not taken (a client of another run held the slot).
- Batch of 13 content mods without a native Architectury (Artifacts needs it and was left out): construction passes for all; 750 blocks, 1485 items, 99 entity types, 121 block entity types register. Fixed on the way: Architectury 9's interface-injected members (`arch$registryName`, `arch$getFluid`, `arch$tab`) answered from the registries; removed animal ingredient and food fields (`Chicken.FOOD_ITEMS`, `Cat.TEMPT_INGREDIENT`, `Pig`, `AbstractHorse`, `Strider`, `Parrot.TAME_FOOD`); `ItemStack.areCapsCompatible` takes any object; `SleepingLocationCheckEvent` posted from `CanContinueSleepingEvent`; `SimpleChannel.MessageBuilder.ToBooleanBiFunction`; `Capability.addListener`; `DataResult` static calls as interface calls (Datafixer Upper 8); a lambda over a captured codec for a `MapCodec` type interface (`() -> codec` in Farmers Delight placement modifiers).
- Open: a `LootTableLoadEvent` handler of one of the mods asks for the enchantment registry while the server registries are not there yet (`Missing registry: minecraft:enchantment`), which stops the load; the fallback Architectury 9 copy registers a biome modifier with a plain codec; Tombstone (`ModConfig` subclass with its own `ConfigFileTypeHandler`) is not translatable.

## 41. Status 2026-11-08: batch 2, data shapes and reflection on changed fields

Batch of 13 content mods (no native Architectury): the server now loads past registration, the loot table load and most recipes, and stops at the advancement load: Lootr's `GenericTrigger` implements `CriterionTrigger` directly (the `SimpleCriterionTrigger` stand-in covers subclasses only; a direct implementer needs `codec()`). Fixed on the way: loot table handlers read enchantments through the registries of the reload (`MigrateContext.remember` from a `LootTableLoadEvent` listener; the lookups use the provider, not a `RegistryAccess`); `Field.get`/`set` in mod code hand out the three `LootPool` lists as arrays and take arrays back (`ForgeApi1201.fieldGet/fieldSet`, the idiom of mods that add loot to tables); `MinMaxBounds.Doubles/Ints.fromJson`; loot `block_state_property` values given as booleans become strings; tag files with `"replace": "false"` (a string); an ingredient class that extends `Ingredient` directly gets the constructor opened (access transformer) and a `Bridge` made by its 1.20.1 serializer. Not fixed: the fallback Architectury 9 biome modifier registers a plain `Codec` through a path other than `DeferredRegister` (use the native Architectury); the Terramity client join/screenshot regression check (a client of another worktree, PID 35668, held the only slot; it was started 9 hours earlier by a different checkout, so it was left alone).

## 42. Status 2026-11-08: direct CriterionTrigger implementers, batch 3 reaches Done, Terramity client check

- A class that implements `CriterionTrigger` itself (Lootr GenericTrigger, no `SimpleCriterionTrigger` base) gets a generated `codec()` (`CritCompat.directCodec`): it reads the conditions as JSON and calls the mod createInstance(JsonObject, DeserializationContext).
- Batch of 16 content mods (Aquaculture, Croptopia, Cyclic, Farmers Delight, ToolBelt, Twigs, Comforts, Elevator, Iron Furnaces, Lootr, Naturalist and dependencies), server: Done; rows recorded as loads with from_client.py.
- Remaining errors of that run: recipes naming modded items missing from the registry (aquaculture hooks), forge: tags that became c: tags, Curios API missing (no native Curios in the test folder), naturalist sound ids.
- Real client regression check (Terramity with Patchouli, Caelus, Curios, GeckoLib): joins a superflat world, held legacy item renders (docs/screenshots/1.20.1/terramity-join-regression.jpg).

## 43. Status 2026-11-08: conditions, empty subscriber classes, tag spellings

- A class annotated with an event bus subscriber but without handlers is loaded for its static initializer (Forge did; Aquaculture Hooks registers its hook items there): Subscribers1201 now replaces the annotation by a load of the class. Aquaculture: 123 items, hook recipes parse.
- Recipe condition serializers (CraftingHelper.register) are registered as codecs in neoforge:condition_codecs, also late (common setup, like Farmers Delight); condition classes get a generated codec(); IConditionSerializer is bounded by ICondition like Forge so mod bridge methods match.
- Convention tag spelling: tools/shields to c:tools/shield (also bows, crossbows, fishing rods, tridents, shears).
- Silent failure check: a sound registered under one key naming another sound of its own namespace passes (Naturalist). Batch of 16 mods: Done, 6 of 6 checks; remaining recipe errors are mod data bugs (a recipe with type forge:mod_loaded, a settings file in the recipes folder).

## 44. Status 2026-11-08: empty tags, own-jar mixins, batch 4 reaches Done

- Unknown c: tag references (recipes, loot tables, advancements, tag files) get an empty tag file generated by the data converter (NeoForge list in c-tags.txt, taken from the jar); tools/spear, shield etc. checked against that list.
- Mixin shadow/accessor drop rules also fire for @Accessor of a field whose type changed (Croptopia LootPool.entries) and ignore JDK interfaces above the target (curios ApplyBonusCount).
- mods.toml with both mandatory and type in a dependency no longer gets a second type (Tectonic: TOML error).
- Sapling growers are asked for their feature key when a tree grows (TreeGrowerLegacyMixin), not at registration (Deeper and Darker read unbound holders in a static initializer).
- A mod mixin config may apply to a class of its own jar (Polymorph sets its API services through a mixin on its own class); IConfigSpec.self(), ItemParser.parseForItem/ItemResult.nbt added.
- Batch of 12 mods (Deeper and Darker, Dungeons and Taverns, Polymorph, Tom storage, Traveler backpack, another furniture, Terralith, AttributeFix, Natures Compass, Carry On, global packs, Veinminer): Done, 6 of 6 checks, rows recorded. Open: Traveler backpack RecipeUtils static init (45 recipes), capability registration of two mods, two Deeper and Darker mixins. Tectonic, Towns and Towers and Cataclysm need libraries not in the test folder.

## 45. Status 2026-11-13: ATM 9 gap round (links 116 to 136), dependency findings, JourneyMap Integration

- **Measurement.** `python tools/compat/atm9_run.py <ATM 9 mods> --no-native` with `GAP1201_LIBS=<ATM10 mods folder>` (the 1.21.1 builds of Jade, JEI, Create, GeckoLib, Curios, Architectury...): before 116 links / 21 obsolete / 369 unresolved (273 need layer support, 93 miss another mod's API, 3 a JDK/library class); after **136 links / 21 obsolete / 349 unresolved** (252 / 94 / 3). Without `GAP1201_LIBS` the same set reads 99 links, because every reference into JEI, Jade, Create, GeckoLib... is then "missing".
- **What the "missing mod" class is.** 133 of the 369 unresolved jars reference a class that exists in no jar of the ATM 9 or ATM 10 folder. The big ones are all libraries that are already in `libraries.tsv` and have a native 1.21.1 build, but whose 1.21.1 jar the offline run does not have: The One Probe API (38 jars), REI (31), EMI (28), CraftTweaker (12), Game Stages (8), WTHIT (7). Those are probe artifacts: in a game the native build is installed. Put their 1.21.1 jars into the `GAP1201_LIBS` folder (or pass `GAP1201_ASSUME_NATIVE`) to count them. Absent optional integrations (TFC, Agricraft, Better Combat, PMMO, Vivecraft, Xaero...) are not gaps either. The rest is real API drift of mods the pack has (Create 17 jars, GeckoLib 15, Farmer's Delight 10 (`ModEffects.COMFORT/NOURISHMENT` are `Holder`s now, `ModCreativeTabs` suppliers), Balm 8, Resourceful Lib 8, Botarium 5, Refined Storage 1 API 5, Titanium 5, Cyclops 4).
- **Libraries worth listing next (native 1.21.1 build, same mod id, not in `libraries.tsv`):** CC: Tweaked (`computercraft`, 3 jars), Titanium (`titanium`, 5), Cyclops Core/Common Capabilities (`cyclopscore`, 4), Diet (`diet`, 2), Configured (`configured`, 2), Xaero's minimap (client). Not added without a check of the API drift of their dependents.
- **JourneyMap Integration (jmi) regressed from "links" to unresolved on 2026-11-08** with the commit that put JourneyMap into `libraries.tsv`: from then on the 1.20.1 JourneyMap jar is no longer indexed (its copy is replaced by the native build), and JourneyMap 6 (1.21.1) moved its API from `journeymap.client.api.*` to `journeymap.api.*` (and rebuilt it; the 1.21.1 jar holds no `journeymap/client/api` class at all), so the 116 API classes jmi references are gone. Not a dependency-resolution bug. A fix would need the 1.20.1 API package kept (side by side) or a bridge from the 5.x API to the 6.x one; it is a client-only integration, so not done.
- **Mod events.** Calls on events a mod defines itself (and on the Forge event facades) now reach the `@event.` cancel/result rules (`ForgeApiRewrites1201.apply(node, modEvents)`); a mod event annotated `@Cancelable` implements NeoForge's `ICancellableEvent`, so `setCanceled` is honoured by the bus.
- **Signature rows** (`GapCompat`, `mc-calls.tsv`, `mc-bridges.tsv`, `mc-classes.tsv`, `mc-members.tsv`): the crafting grid helper `RoundCompat.craftInput(CraftingContainer)` (26 jars named a descriptor the helper lacked), `MobEffect.applyEffectTick` returning a boolean (override bridge with `const:true` result adapter, call row), `ArrowItem.isInfinite` (Player to LivingEntity), `Block.getExpDrop` (override bridge: random, fortune and silk touch from the tool), `BlockState/Block.isValidSpawn`, `BlockState.neighborChanged` (renamed `handleNeighborChanged`), `BlockSourceImpl`/`PositionImpl` (a `BlockSource` record and `Vec3`), `StructureManager.getStructureWithPieceAt(pos, key)`, loot table ids of brushable blocks and minecarts, `SpawnData`, the jigsaw piece constructor, `Player.triggerRecipeCrafted`, the forget-chunk packet, `DamageSource.isIndirect`, `SimpleContainer.createTag/fromTag`, `BaseContainerBlockEntity.setCustomName` (through the `custom_name` component), `AreaEffectCloud` potions, `EnchantmentHelper.getRandomItemWith`, `CropBlock.getGrowthSpeed(Block, ...)`, packets that moved to `protocol.common` (1.20.2), the `FinishedRecipe` stand-in members a data generator read, `ForgeRegistries.Keys.COMMAND_ARGUMENT_TYPES`, and Forge's item pickup / sleeping time / sapling growth hooks (`ForgeApiTail1201`).
- **Tooling.** `GAP1201_TRANSLATED_DIR=<dir>` (probe.py) keeps the translated jars of a gap run for inspection.
- **Left, by value (jars blocked, weighted by how few other symbols the jar has):** `Checkbox.<init>` as a super constructor of a mod's own subclass (SecurityCraft, elevatorid, observable: needs a class stand-in), `HorseArmorItem` (stand-in needs a registered armor material holder), Farmer's Delight `ModEffects` holders (7), `Recipe.getId` still reported for polymorph/Paraglider although the call is rewritten (cause not found), `Player.findRespawnPositionAndUseSpawnBlock` (6), Refined Storage 1 `appendHoverText` (cross-jar override with the old tooltip signature, 3 jars), Forge `NetworkDirection.buildPacket` / `ICustomPacket.getThis` / `eventNetworkChannel` (8), `AdvancementList` (10), `GeoRenderer.reRender` / `GeoModel.setCustomAnimations` (GeckoLib 4.x, 8), `ModLoadingException.<init>` (2).

## 46. Status 2026-11-13: mixin target proof, handler re-signing, per-injection degradation

`Mixin1201` used to rename strings and drop `require`; an injection whose 1.21.1 target gained a parameter then failed with "Invalid descriptor ... Expected (...)"
(issue #250: `ItemStack.getTooltipLines` gained `Item.TooltipContext`), and one whose target is gone cost the whole mixin. The new package
`loader/.../transform/mixin1201/` (algorithm after Retromod's `AutomaticMixinTranslator`, MIT, see `THIRD_PARTY_NOTICES.md`) proves every injector against the
member index the gap report uses (`mc-members.index.gz` + `mc-hierarchy.tsv.gz`, plus `mc-static.index.gz` for static methods; `McMembers1201Tool` writes all of them, and
`mc-lambdas.index.gz`: what each lambda of 1.21.1 does, by which a hook into a numbered lambda finds it in the NeoForge build that is running, or is refused with a log line):

- **Exact**: the method exists as written, or (name only) the handler's captured parameters are a prefix of one overload. Untouched.
- **Signature changed, parameters added**: the old parameters (the selector's descriptor, else the refmap's, else the handler's captured list) reappear in order in
  exactly one overload, same return type, at most three added. The selector gets the new descriptor, the `@Inject` handler gets the added parameters (ignored,
  `HandlerResigner`: descriptor, local slots, parameter annotations, `@Local(index)`), `@At(target)` of a call that gained parameters follows. A handler whose `@Local`
  capture is of the added type, a static target of an instance handler, ambiguous alignments, changed return types and removed or retyped parameters are not repaired.
- **Gone** (method or class missing, proven by a complete indexed class chain) or **not repairable**: only that injection is removed (the selector from its annotation,
  the annotation from its handler, the handler from the class) with one report line `Mixin <class>.<handler>: injection into <selector> dropped: <reason>`; the mixin
  class and the mod stay. SRG/intermediary names no table moved and lambdas are never judged.

`./gradlew` offline measurement: `Mixin1201Survey <report> <jars>` (class `transform/Mixin1201Survey`, no game).

## 47. Status 2026-11-13 (second round): cross-jar hierarchy, networking that delivers, stand-ins

- **Measurement** (`atm9_run.py ... --no-native`, `GAP1201_LIBS` = ATM 10 mods folder): before **137 links / 21 obsolete / 348 unresolved** (run line: 242 gap_shim, 94 gap_mod, 3 gap_lib); after **155 links / 22 obsolete / 329 unresolved** (231 / 87 / 2). One jar that had linked only through a probe artifact (a GeckoLib/Curios copy shaded as jar-in-jar by another mod, which the game never uses) moved to a real Curios row (`SlotContext.getWearer`, fixed).
- **Cross-jar hierarchy** (`Mc1201Hierarchy.peers`, `Forge1201Transformer.scan`): the other 1.20.1 jars of the set tell a jar their supertypes and the declared methods that migration tables name. A call through a library class of another jar (`super.appendHoverText(...)` via Refined Storage `BaseBlockItem`, mcjty `BaseItem`, Cyclops `ItemBlockNBT`, `super.invalidateCaps()` via Mantle/ShetiPhian base block entities) now reaches the rules of Minecraft's classes; a method a peer declares itself keeps its old signature (its own translation keeps it). Jars replaced by a native library are not peers. When the chain leaves the set (an absent or native library), `@special` super-call rules with a static helper apply by name and descriptor.
- **Interface method handles** (`Recipe::getId`, `Collectors.toMap(Recipe::getId, ...)`): `H_INVOKEINTERFACE` handles were never redirected, so rules for interface methods only covered direct calls (polymorph, Paraglider, and the `Recipe.getId` rows of Botania, Create, IE...).
- **Stand-ins and helpers**: `LegacyCheckbox` (constructors, subclasses, `setTooltipDelay`), `LegacyHorseArmorItem` / `LegacyDyeableHorseArmorItem` (a keyed material holder, texture name as before), `LegacyAdvancementList` (+ `AdvancementCompat`: `ClientAdvancements.getAdvancements()`, `AdvancementHolder.getDisplay/getParent/getCriteria/getChatComponent`), `PredicateCompat` (`new ItemPredicate()` and the eight-argument constructor, `NbtPredicate.ANY`, `StatePropertiesPredicate.ANY`, `EnchantmentPredicate.NONE`), `Round2Compat` (`Player.findRespawnPositionAndUseSpawnBlock`, `UUIDTypeAdapter`, `Screen.renderDirtBackground`, `SharedConstants.filterText`). `Advancement$Builder` keeps its name (an identity row; it was derived as `AdvancementHolder$Builder`, which does not exist).
- **Networking**: `EventNetworkChannel` is a real channel: one payload type per channel name carrying the raw bytes both ways, posting `ServerCustomPayloadEvent` / `ClientCustomPayloadEvent` (payload buffer, `Context`) to the channel's own bus on the main thread; `NetworkDirection.buildPacket(Pair, name).getThis()` and `SimpleChannel.encodeMessage` wrap mod-encoded bytes for any registered channel (`RawChannels`). Not run in a game: CoFH Core (#271) is the check (client and server both send and receive a packet).
- **Farmer's Delight** is now a native library (its rows existed; `ModEffects.COMFORT/NOURISHMENT` `Holder`s are converted by the generated `lib-fields.tsv` rows). The general rule for a dependency's static field that became a `Holder` is `tools/dev/gen_lib_fields_1201.py` over `libApiDiff`; run it per library.
- **Libraries measured and not added**: CC: Tweaked (17 dependents), Titanium (4), Cyclops Core + Common Capabilities (7): with their native builds in the target set none of the dependents changed from unresolved to linking (CC: Tweaked even lost one, `Capabilities`), so they stay translated. Diet and Configured have no jar in either folder (nothing to measure).
- **Not a layer gap**: `integrated_api` in the ATM 9 folder is the Fabric jar (`-fabric`, intermediary names), so `ResourcefulRegistries.create(Registry, String)` of the Forge integrated_* mods cannot resolve against it.
- **Left, by value**: `GeoModel.setCustomAnimations` / `GeoRenderer.reRender` (the remaining jars have a mod class of their own in the chain), `Recipe.getId` on classes of native libraries (Farmer's Delight recipes), `MeleeAttackGoal.getAttackReachSqr`, `Holder.get()` receivers, `BlockModel.bake` (15), `EntityRenderersEvent$AddLayers.getRenderer` (13), `QuadBakingVertexConsumer.<init>` (12), `ItemPredicate.<init>()V` for the remaining receivers (6), the REI/EMI/TOP/CraftTweaker APIs (probe artifacts: add their 1.21.1 jars to `GAP1201_LIBS`).

## 48. Status 2026-11-14 (third round): native libraries in the measurement, client model API

- **Reproduce.** `GAP1201_LIBS` takes several folders (`;`-separated): the ATM 10 mods folder plus a scratch folder with the NeoForge 1.21.1 builds Modrinth has (header `User-Agent: KyleBeep/legacy-connector-linkprobe`, `versions?game_versions=["1.21.1"]&loaders=["neoforge"]`): The One Probe 1.21_neo-12.0.9, REI 16.0.799, EMI 1.1.24, CraftTweaker 21.0.38, WTHIT neo-12.10.3, Blueprint 8.2.0, Caelus 7.0.1, Mantle 1.12.35. Not on Modrinth for 1.21.1 (so still "missing" in the offline run): Game Stages (7 jars), Botarium (no 1.21 build at all; `libraries.tsv` lists it as native, which no installable build backs), KumaAPI.
- **Measurement** (`atm9_run.py ... --no-native`): round two 155 links / 22 obsolete / 329 unresolved; ATM 10 folder alone with the added libraries 167 / 22 / 317 (the REI, EMI, TOP, WTHIT, CraftTweaker blockers of 27 to 38 jars vanish; only EMI `getNbt`, CraftTweaker `ActionAddRecipe` and Jade/Bookshelf drift remain); after the fixes below **169 links / 22 obsolete / 315 unresolved** (226 gap_shim, 78 gap_mod, 2 gap_lib).
- **Probe fix.** The gap index skipped nested native libraries of the 1.21.1 target jars too (Create 6 carries Ponder with Catnip); now only a 1.20.1 mod's nested copy is skipped.
- **Client model API.** `BlockModel.bake/bakeFace`, `FaceBakery.bakeQuad`, `UnbakedGeometryHelper.bakeElementFace/bakeElements`, `IUnbakedGeometry.bake` (call rows and an override bridge) lose the model location parameter; `SpriteContents.<init>` takes `ResourceMetadata`; `createUnbakedItem(Mask)Elements` take the sprite contents through a stand-in sprite; `EntityRenderersEvent.AddLayers.getRenderer` returns a `LivingEntityRenderer` again; `QuadBakingVertexConsumer(Consumer<BakedQuad>)` and `.Buffered` are the stand-in `LegacyQuadBakingVertexConsumer` (a quad goes to the consumer at the fourth `endVertex`; `Mc1201Hierarchy.STAND_IN_SUPERS` lets the `VertexConsumer` call rules reach it). Helpers: `Round3Compat`.
- **Handles.** `Holder::get` (an in-place rename rule) was never applied to method handles; renames that keep the descriptor now are.
- **Architectury 13.** `NetworkManager.sendToPlayer/sendToPlayers/sendToServer/toPacket` take a `RegistryFriendlyByteBuf` (call rows convert); `FluidStack.setTag/write(CompoundTag)`.
- **Library field diffs.** `libApiDiff` for Create 6.0.6 to 6.0.10, Balm 7 to 21 and Resourceful Lib 2 to 3: no static field needs a `Holder`/`Supplier` row (the four Create registry fields are `DeferredHolder` already). The drift is API: Balm networking (payload types), Resourceful Lib `networking` (new packet API), Create recipe builders.
- **Not done, next by value:** Balm networking and `initialize`; Resourceful Lib packet API; Jade 15 UI styles; `MeleeAttackGoal.getAttackReachSqr/checkAndPerformAttack` (stand-in goal calling the legacy overrides); `ItemPredicate` subclasses (final record now; Apotheosis, Mekanism, Forbidden Arcanus); `Advancement$Builder.addCriterion`; `IFriendlyByteBufExtension.writeFluidStack`; Create `ProcessingRecipeBuilder` factory/params; `Recipe.getId` on native library classes (Farmer's Delight).

## 49. Status 2026-11-14: run-time measurement of the linking ATM 9 mods (server), first fixes

Tooling: `tools/dev/verify.sh` searches the read-only ATM 9 folder for `1.20.1` lines and takes `lib <jar>` lines from the ATM 10 folder (native 1.21.1 libraries); `tools/dev/gen_suites_1201.py` writes the batches `atm9-1201-<n>` from `docs/data/probe.json` (96 content mods of the 155 that link, dependencies added); `tools/dev/measure_1201.py <suite>...` runs a batch, reads the mods FML names in "Loading errors encountered", removes them and their dependents, and repeats until the server starts (`build/devtools/m1201/<suite>.json`). `verify.py` reads the failures (`mods_failed_1201`, `failed_mods_1201`) and the new runtime line `Legacy 1.20.1 mods: N loaded, K failed` (`mods_loaded_1201`).

Result of the last full run (96 mods; batches 2, 3, 1 start; 4 to 7 stop at the first unfixed cause): 44 registered content, 31 constructed without content, 27 failed on their own, 20 failed only because a dependency failed. Failures by cause (first frame), most frequent first:

| cause | mods |
|---|---|
| ~~mixin `@Accessor` on `CriteriaTriggers.CRITERIA` does not apply~~ fixed 2026-11-14 (see below) | ~~YUNG's API (+7 dependents), Potion Blender~~ |
| final vanilla class extended: `ItemPredicate` (Mekanism `CustomItemPredicate`), `ModConfig` (Ars Nouveau) | Mekanism (+3), Ars Nouveau (+1) |
| `Lazy` is a class in NeoForge (a mod lambda targets it) | RFTools Base, mcjtylib (+3) |
| common setup: `BlockState` null (`Block.defaultBlockState` order) | Cable Tiers, Extra Disks (Refined Storage addons) |
| config value read before load | addonslib, mcjtylib |
| blockstate property missing in `registerDefaultState` | Macaw Bridges, Macaw Lights |
| Cyclops Core: ingredient components not initialized after construction (ObjectHolder-like injection) | Common Capabilities (+5) |
| `KeyDispatchDataCodec.of`, protected `getSoundType`, `DeferredHolder.lazyMap`, Curios `ICurioItem`, `DataVersion`, client class in a lambda, duplicate sound key, `ClassFormatError` duplicate bridge method | one each |

Fixed in this round (all generic): duplicate `[[mixins]]` (a table already in mods.toml, or a manifest config that lives in another jar) crashed the whole start; a hand-built `FileConfig` given to `spec.setConfig` collided with FML's own write of the same file (CoFH Core, #271); config unload handlers that read values; SuperMartijn642 Core Lib (defaulted registry views for potion and painting variants, lazy enchantment registry, `CraftingHelper` field names, `ModAnnotation.EnumHolder`); Cyclops Core (subscriber methods of superclasses, `IEnvironment.Keys.NAMING`, loot modifier registry as supplier, `AttachCapabilitiesEvent(Class, T)`, method references to `forge-call-rewrites` helpers, `CriterionTriggerInstance` no longer a datagen class, which emptied trigger instances). Counts: batch 3 went from 7 to 6 own failures plus cascades; the SuperMartijn642 mods (4) and CoFH Core load cleanly.

Suites with baseline: `cofh1201` (1 mod), `sm642-1201` (3), `atm9-1201-stable` (14 mods of batch 2 that load). Next: the `CriteriaTriggers` accessor, `Lazy` stand-in, `ItemPredicate` stand-in, then re-run all batches.

**CriteriaTriggers accessor (fixed).** Cause: 1.21.1 has no `CriteriaTriggers.CRITERIA` (the triggers live in `BuiltInRegistries.TRIGGER_TYPES`) and no `register(CriterionTrigger)`; the mods' interface mixins (YUNG's API `getValues()` with `@Accessor("CRITERIA")`, Potion Blender `@Invoker("register")`) were skipped by Mixin ("No candidates were found"), leaving the static interface method calling a method that was never merged (`NoSuchMethodError getValues$..$md$`). Fix (`Mixin1201.standInRemovedStaticMember`, table `REMOVED_STATIC_MEMBERS`): the static accessor/invoker of a known removed member loses its annotation, the interface mixin is dropped from its config when nothing else is left in it, and all call sites of the jar go straight to `MiscCompat.criteriaTriggerMap()` (a registry-backed Map view whose `put` registers late) or `MiscCompat.registerTrigger`. Call sites must be redirected because a class inside a mixin package that no config lists cannot be loaded (`IllegalClassLoadError`). `TRANSFORMER_VERSION` 49. Measurement (`measure_1201.py`): batch 5 (Potion Blender): 8 failed / 17 started before, 7 / 18 after (Potion Blender loads); batch 6 stopped at the first unfixed cause with a YUNG parallel error before, now starts (19 mods, 17 started, 2 failed: Cristel Lib `ComponentArgument.textComponent`); batch 7 (the YUNG's mods): did not start before, now 7 of 7 start. Not run in a game: the YUNG's structure mods generating structures is the check.

## 50. Status 2026-11-14 (fourth round): library networking, MeleeAttackGoal and ItemPredicate stand-ins

- **Measurement** (`atm9_run.py ... --no-native`, `GAP1201_LIBS` = ATM 10 mods folder + the scratch folder of section 48): before **169 links / 21 obsolete / 316 unresolved** (run line 225 gap_shim, 80 gap_mod, 2 gap_lib); after **172 links / 21 obsolete / 313 unresolved** (224 / 78 / 2). Three jars changed class: Inventory Essentials and Trash Slot (Balm networking and `initialize` were all they lacked) and Botarium's own jar (see below: it is no longer skipped as a native library, so its own members resolve). The other Balm, Resourceful Lib, MeleeAttackGoal and ItemPredicate jars lose those rows but each still carries another unresolved symbol (see "Left").
- **Library networking, one payload type.** `LegacyLibChannel` is a single NeoForge payload type (`legacyconnector:lib_packets`, registered optional in `Forge1201Runtime`) that carries any packet of a 1.20.1 library networking API: the id, then the bytes the mod's own encoder wrote; it decodes with the decoder registered under that id and calls the registered handler on the main thread (`reply` works inside a handler). Over it:
  - **Balm 7** (`BalmNetworkCompat`, rows in `lib-calls.tsv`): `registerClientboundPacket/registerServerboundPacket(id, class, encoder, decoder, handler)`, `sendTo`, `sendToTracking` (position and entity), `sendToAll`, `sendToServer`, `reply`, plus `Balm.initialize(modId, init)` and `BalmClient.initialize` (Balm 21 wants the mod's load context: built from the mod's own event bus), and `DefaultContainer.serialize/deserialize` (registry provider). The receiver (Balm's `BalmNetworking`) is only passed through: Balm 21 is no compile dependency and its payload-type registry is bypassed.
  - **Resourceful Lib 2** `networking` package (`LegacyRlNetwork`, class renames in `lib-classes.tsv`): `NetworkChannel` (all constructors, `registerPacket`, the eight send methods), `Packet`, `PacketHandler`, `PacketContext`, `DatalessPacketHandler`, `NetworkDirection`. Resourceful Lib 3 dropped the package for `network` with packet types.
  - Not done: `CodecPacketHandler` (its constructor takes `bytecodecs.ByteCodec`, a jar-in-jar library the layer does not compile against; Chipped), `PacketHelper` (YABN codecs), `SyncConfigMessage` (Crafting Tweaks), Balm `BalmBlockEntity.load/saveAdditional` super calls (its hierarchy is a native library the translator cannot see), `BalmModels`, `BalmItems.registerCreativeModeTab`.
- **`MeleeAttackGoal`** is the stand-in `LegacyMeleeAttackGoal` (class rename in `mc-classes.tsv`, subclass of the real goal): it keeps `getAttackReachSqr(target)` (the 1.20.1 default) and `checkAndPerformAttack(target, distanceSqr)`; the 1.21.1 hook `checkAndPerformAttack(target)` calls the 1.20.1 one with the larger of the squared distances to the target's entity and position, so a goal that overrides either keeps its timing and reach. Cataclysm, Alex's Mobs, Blue Skies, Creeper Overhaul, Naturalist, Occultism, Iron's Spells and Twilight Forest no longer name a missing method.
- **`ItemPredicate` subclasses.** The record is final, and javac refuses to extend it, so the base class cannot be shipped as source: `Mc1201Migration.swapItemPredicateSuper` gives a class that extends `ItemPredicate` the superclass `<package>/$LegacyItemPredicate`, and `ItemPredicateStandIn1201` writes that class (constructor `()` = matches anything, `test` calls the mod's `matches`, `matches` defaults to the vanilla test, `serializeToJson`) into the translated jar. At run time the JVM needs `final` off the record: `accesstransformer.cfg` has `public-f net.minecraft.advancements.critereon.ItemPredicate` (the NFRT compile classpath keeps the record final, because that step rewrites sources, where records are implicitly final; the transformer at launch works on bytecode). **Not run in a game**: if the AT does not take effect, the classes of the 1.20.1 mods that extend it fail with `IncompatibleClassChangeError`, as before. `ItemPredicate.register(id, factory)` is a call row to `CritCompat.registerItemPredicate`: `ItemPredicate.fromJson` consults the registered factories by the `type` key before the vanilla codec.
- **Quad baking and Mantle.** The remaining `QuadBakingVertexConsumer` rows are all Mantle's own jar (`MantleItemLayerModel.buildQuad/buildSideQuad` with the stand-in in their descriptors): Mantle has a native 1.21.1 build (`libraries.tsv`), its 1.20.1 classes are not indexed, so its own members look missing. The stand-in takes effect (the descriptors show it, and every other jar that used the constructor links); the rows are a probe artifact and never run.
- **Botarium** left `libraries.tsv`: no 1.21 build exists, so the entry promised a native replacement that cannot be installed. The 1.20.1 jar is indexed again like any mod, and its dependents stay translated against it (five jars drift on its API).
- **Verification.** `tools/dev/gate.sh` passes (compile, shim index, check; `Round4Libs1201Test` covers the call rows, the class renames, the `ItemPredicate` swap and the generated class). `verify.sh`: `atm9-1201-stable` and `sm642-1201` PASS with the baseline numbers; `cofh1201` FAILS in this checkout with and without these changes (`AccessDeniedException` moving `cofh_core-common.new.tmp.toml` onto `cofh_core-common.toml`, a Windows file lock during config loading, checked by stashing the changes and re-running), so it is not a regression of this round.
- **Left, by value:** `BalmBlockEntity` super calls (3 jars), `CodecPacketHandler`/`ByteCodec` (Chipped, and the bytecodecs users), `SyncConfigMessage`, the Jade 15 UI styles, `Advancement$Builder.addCriterion`, `IFriendlyByteBufExtension.writeFluidStack`, Create `ProcessingRecipeBuilder`, `Recipe.getId` on native library classes, `ModConfig` (Ars Nouveau, final like `ItemPredicate`; the same generated-base approach applies).
## 51. Status 2026-11-14: batch 5/6 failures (`textComponent`, `HEALTH_FUNCTION_FOR_TYPE`)

- **`ComponentArgument.textComponent()`** (Cristel Lib and its dependent t_and_t): 1.21.1 takes a registry lookup. Call row in `mc-calls.tsv` to `CommandArgCompat.textComponent` (a vanilla registry lookup in a `CommandBuildContext`, cached).
- **`ArmorMaterials.HEALTH_FUNCTION_FOR_TYPE`** (CodeChickenLib `SimpleArmorMaterial.Builder.durabilityFactor`, used by ProjectRed Exploration): the private table of the 1.20.1 enum is now a public field of the `LegacyArmorMaterials` stand-in (also the source of `getDurabilityForType`). Second defect of the same path: the mod sizes `new int[4]` and loops `ArmorItem.Type.values()`, which has the new `BODY` slot in 1.21.1 (`ArrayIndexOutOfBounds`). `ArmorItem$Type.values()` in 1.20.1 jars is a call row to `ArmorCompat.typeValues` (the four 1.20.1 slots). `TRANSFORMER_VERSION` 52.
- **Measurement** (`measure_1201.py`): batch 6 before 19 mods / 17 started / 2 failed (Cristel Lib + dependent), now 19 / 19 / 0. Batch 5 before 25 mods / 18 started / 7 failed, now 25 / 18 / 7 but the causes moved: ProjectRed Exploration itself now constructs; it only fails as a dependent of ProjectRed Core (`net.neoforged.fml.OptionalMod` is gone in FML 4), next to `rftoolsbase` (`Lazy` is a class) and `mcjtylib` (config read before load). Fixing `OptionalMod` would take the five ProjectRed mods to started.
- **OptionalMod** (transformer 53): `net.neoforged.fml.OptionalMod` (Forge `fml.OptionalMod`, gone in FML 4) maps to the stand-in `LegacyOptionalMod` (`of(modId)`, `of(modId, supplier)`, isPresent/get/ifPresent/map/flatMap/filter/orElse*, backed by `ModList`). Batch 5: 25 mods, 18 -> 23 started; the remaining two are `rftoolsbase` (`Lazy`) and `mcjtylib` (config read before load), the other workers' causes. ProjectRed core, illumination, integration, transmission and exploration all start.
- Suites `atm9-1201-stable`, `cofh1201`, `sm642-1201` pass (a first run with other agents' servers active failed on a Windows config write; a rerun was clean).

## 52. Status 2026-11-14: run-time measurement, batches 1, 2 and 4 on TRANSFORMER_VERSION 50, three more causes

Re-run of `tools/dev/measure_1201.py atm9-1201-1 atm9-1201-2 atm9-1201-4` (caches cleared; a concurrent second run of the script in one worktree breaks the Gradle build of the first, run one at a time). Before (v50): batch 1 25 mods, 11 started, 14 failed; batch 2 18 / 14 / 4; batch 4 25 / 17 / 8 (42 of 68 started, 26 failed including dependents). After (v54): 13 / 14 / 17 started = 44 of 68, 24 failed. Suites `atm9-1201-stable`, `cofh1201`, `sm642-1201` still PASS.

Failures after the fixes, own causes first (mods blocked = itself + dependents):

| cause | mods blocked |
|---|---|
| AE2: the next blocker after the three fixes below is `AEConfig.instance()` read in an item constructor run from a static initializer (config object not yet created at that point) | ae2 (+3: ae2things, aeinfinitybooster, appflux) |
| `ItemPredicate` final (other worker) | mekanism (+1) |
| `ModConfig` final, mod subclasses it with its own `ConfigFileTypeHandler` (Ars Nouveau `ANModConfig`) | ars_nouveau (+1) |
| client class (`LocalPlayer`) loaded in a bootstrap lambda on the server | irons_spellbooks (+1) |
| Bookshelf API drift (`RegistryDataProvider`) | botanypots (+1) |
| Curios 1.21 lacks `ICurioItem` | cataclysm (+1) |
| `VerifyError: Bad access to protected data` (after the duplicate-bridge fix) | mowziesmobs (+1 mowzies_cataclysm) |
| `DataVersion` check of Structurize | structurize (+1) |
| config value read before load | addonslib (+1) |
| protected `getSoundType` access from a library class | absentbydesign |
| duplicate sound key / `Block.defaultBlockState` null / blockstate property missing / menu registry frozen | copperagebackport, cabletiers, mcwlights, ae2insertexportcard |

Fixed in this round (all generic, `TRANSFORMER_VERSION` 54):

- **Intrusive holders while the registry is frozen** (`MappedRegistryIntrusiveHolderMixin`): a 1.20.1 mod that constructs items in a static initializer during mod construction (AE2 `AEItems`) failed with "Registry is already frozen" in `Item.<init>`; the frozen check of `createIntrusiveHolder` is skipped only when a frame of the stack belongs to a translated legacy jar (`@WrapOperation`, stack inspected on the frozen path only; the holder map still exists; the later registration takes the holder out of it).
- **`KeyDispatchDataCodec.of(Codec)`** (1.21.1 takes a `MapCodec`): call row to `MiddleCompat.keyDispatchOf`. Unblocks Lithostitched and CTOV.
- **Duplicate bridge methods** after a renamed return type (`CoreGeoBone getParent()` and `GeoBone getParent()` both become `GeoBone getParent()`; `ClassFormatError: Duplicate method name`): `Forge1201Transformer.dropDuplicateBridges` removes the synthetic duplicate. Mowzies' Mobs gets past the class format error.
- **`SmithingTemplateItem` super constructor** (`=args` row adding the empty `FeatureFlag...`; the former static factory row could not serve `super(...)` calls of subclasses).

Not done: `ModConfig` stand-in (a subclass needs `ConfigFileTypeHandler`); AE2 config order; the rest of the table. Site data (`from_client.py`) was not updated: it rates mods from the final run's report and log, which lacks the failed mods this measurement is about.

## 53. Status 2026-11-14: McJty family, Common Capabilities, the "silent" batch 3 (run-time round 2)

Measurement (`measure_1201.py`, one server at a time, `VERIFY_PORT_BASE` picks free ports now): batch 5 25 mods, 20 start before the merge (ProjectRed was the rest), rftoolsbase and mcjtylib load; batch 3 28 mods, 22 start, reaches Done (before: no Done, "no start, no error found"). Suites `atm9-1201-stable`, `cofh1201`, `sm642-1201` pass (cofh1201 failed once with a config write race, passed on rerun). `TRANSFORMER_VERSION` 58 (after merging master). After the merge batch 5 (with ProjectRed fixed on master and the Paraglider row below) starts all 25 mods and prints Done; batch 3 stays at 22 of 28.

| cause | fix |
|---|---|
| `Lazy` is a final class in NeoForge; a lambda targets it (RFTools Base) | facade interface `net.minecraftforge.common.util.Lazy` (`of`, `concurrentOf`; lambdas are non-caching suppliers as in Forge); facades win over the NeoForge rename |
| `@ObjectHolder` did nothing (no annotation in NeoForge; Common Capabilities' ingredient components stayed null: "ingredient component is not initialized") | facade annotation + `ObjectHolders1201` (class and field level, registry by name or field type, mods' own registries); injected after every `RegisterEvent` and at load complete; log line "1.20.1 object holders: N filled, M without an entry" |
| mcjtylib "Cannot get config value before config is loaded" (a `ModConfigEvent.Loading` handler reads the client spec while the server config loads) | mixin `ConfigValueUnloadedMixin`: an unloaded `ConfigValue.get()` answers the default as Forge did, only when a translated legacy jar is on the stack (`util/LegacyCallers`, verdict kept per value, stack walked only on the unloaded path); native mods keep NeoForge's exception |
| batch 3 "silent no start": `uncaught parallel processing error` (a `ClassCastException` in the registry freeze; FML prints no stack, the crash report has it) | mods set `BlockBehaviour(.Properties).lootTableSupplier` (a `Supplier<ResourceLocation>`) through their own mixin accessor or reflection (SuperMartijn642 Core Lib, Integrated Dynamics): mixin `BlockLootSupplierMixin` wraps the location into the loot table key |
| LionFish API data registry `ClassCastException MapCodecCodec -> MapCodec` | `Codec.dispatch/dispatchStable/dispatchMap` call rows adapt the subtype codec function (`RoundCompat.mapCodecs`) |
| Paraglider `ParagliderUtils.checkBargainRecipes` `ClassCastException` (`RecipeHolder` in the list `getAllRecipesFor` returns; batch 5 never printed Done) | call row to `RecipeCompat.getAllRecipesFor` (unwraps the holders) |
| Integrated Dynamics `ModList.getModContainerByObject` | rewrite to `ForgeApiTail1201.modContainerByObject` |

Tooling: `measure_1201.py` says why a run without a failed mod did not start (port bind, failed Gradle task, mods loaded but no Done) and prints the crash report's first frames for an anonymous parallel error; `verify.sh` honours `VERIFY_PORT_BASE`.

Still open: Mekanism `ItemPredicate` final (other worker), Macaw Bridges blockstate property order, Mystical Agriculture `DeferredHolder.lazyMap`, Extra Disks (`BlockState` null in common setup), a Refined Storage recipe with a null `LegacyEnchantment`.

## 54. Status 2026-11-23: particle libraries (Photon/LDLib, issue #322), mixin target remap, particle end hook

Magic Evolved 2 draws its spell effects through Photon (`/photon fx ...`); nothing showed. Causes, in the order they hid each other (verified in a real client, with and without the performance mods, by spawning effects and reading the main render target after the frame):

- **`ParticleRenderType.end(Tesselator)` is never called by 1.21.1.** Photon's queue type collects its particles in `render` and draws them with its own shaders in `end`, and its old `begin` starts no builder, so the 1.21.1 engine (null builder = skip the type) never rendered its particles at all. The `begin` bridge (`Round10ClientCompat.particleHandOver`, bridge row `call:...@this+0`) now hands the engine an empty builder whose `build()` (called after the type's particles) runs the mod type's own `end(Tesselator)` (reflection, cached, one log line). A type whose old `begin` did start a builder is unchanged. The new `this+N` form of the bridge `call:` result passes the receiver to the helper.
- **Mixin injections whose target parameters were reordered or removed** (`LevelRenderer.renderLevel(PoseStack, float, long, boolean, Camera, ...)` to `(DeltaTracker, boolean, Camera, ...)`, Forge's `ParticleEngine.render(PoseStack, BufferSource, LightTexture, Camera, float, Frustum)` to the 5-argument NeoForge one) were dropped by `InjectionRepair` (only added parameters are repairable). New `forward/1.20.1/mixin-targets.tsv` + `mixin1201/TargetRemap`: `M` rows give the new descriptor and the source of every old parameter (new parameter index, or a static helper of `MixinTargetCompat`), the handler gets a 1.21.1-shaped wrapper that rebuilds the old arguments and calls it (the injector annotation moves to the wrapper); `A` rows rename an `@At(target)` call. Rows: `renderLevel`, `ParticleEngine.render` (method and at-target). `Refmaps` now also reads refmaps called `...-refmap.json` (the old descriptor is the hint). The Forge call `ParticleEngine.render(PoseStack, ...)` in a handler becomes `MixinTargetCompat.particleRenderOpaque` (opaque types and mod types; translucent vanilla types come in the level renderer's own passes).
- **`Particle.shouldCull()`** (Forge's frustum switch) is bridged to `getRenderBoundingBox(float)` (unbounded when it answers false); 1.21.1 culls by that box alone, so an emitter at the origin box was culled everywhere.
- **`BufferUploader.drawWithShader/draw(null)`**: 1.21.1's `build()` answers null for a builder that got no vertex (1.20.1's empty `RenderedBuffer` drew nothing), Photon's loop threw a NullPointerException on the first empty particle type every frame and caught it with `printStackTrace` (tens of thousands of log lines). The calls now go through null-safe helpers (`mc-calls.tsv`).

Open: a cache that survived `rm -rf .legacyconnector/cache` made a test game load an older translation (check `ModList.getModFileById(..).getFile().getFilePath()` against the cache folder when a fix seems to have no effect; deleting the whole `.legacyconnector` folder fixed it). Test recipe: `SCENARIO=control tools/dev/quick-shots.sh` with the three jars, then `tools/dev/js.sh` to run `photon fx photon:windtwister block 0 149 5` as the integrated server's player (player is at 0 150 0) several times in a row and read the frame with `Screenshot.takeScreenshot(mc.getMainRenderTarget())`. Screenshots: `docs/screenshots/magic-evolved-2/`.

## 3x. Soft link policy (graded stand-ins), load-path report line, failure attribution (worker G8, 2026-12-12)

Why: a stand-in that throws on a load or world-start path stops the server for every mod (measured: `StateHolder.getValues()` during server start). The policy is decided from the SHAPE of the missing member (`SoftShape1201`, loader) and the call site, never from the mod:

| Shape of the missing member | Treatment | Runtime call | What the caller sees |
|---|---|---|---|
| non-static, returns the receiver's class or a supertype (builder) | FLUENT | `note` | the receiver; one warning per symbol |
| `void` (notification, listener registration, setter), unless it writes or reads data (next row) or its name starts with insert/extract/transfer/shrink/consume/split/grow/give/take/drain/fill (THROW) | NOOP | `noop(site)` | nothing happens; counted |
| puts data into a tag or JSON object or reads it from one: name write/save/store/commit/flush/serialize/encode/dump, or `void` and given one; returns nothing, boolean, a tag or JSON; also setDirty/markDirty (1 January 2027) | LOST | `lost(site)` | an error line once per member and mod ("this data isn't kept", also in the report), then nothing, false, an empty tag or an empty object. It does not throw: the game catches a failure around a whole block entity, entity, chunk or player file and leaves all of it out, and around a level's saved data it catches none |
| its name says it writes or reads, and it is given a stream, a reader or writer, a channel or a packet buffer, or writes or reads a file (also a member of the buffer, of NbtIo or of a region file) | THROW | `fail(site)` | a file that is cut off must not take the place of a good one, and whoever reads a packet with a hole takes every later value for another |
| query: getter-like name (get/is/has/can/should/contains/find/count/size/test/...), at most 3 simple arguments, returns boolean or a number | DEFAULT | `defaulted(site)` | 0 / false |
| query returning String | DEFAULT | `defaulted` | "" |
| query returning Collection/List/Iterable, Set, Map (new mutable empty), Optional, Stream, Iterator | DEFAULT | `defaulted` | the empty one |
| query returning any other reference or an array | DEFAULT | `defaulted` | null |
| a field the 1.21.1 class lacks, which the mod never writes | (field) | | the default: 0, false, null, an empty array, a tag key that matches nothing |
| a field the 1.21.1 class lacks, which the mod writes (any class of the jar) | side store (2026-12-21) | `fieldGet*`/`fieldSet*` | what the mod wrote on that object (weak keys by identity; a static field: one slot), the default before any write |
| primitive result of a non-query name | DEFAULT only inside `<init>`/`<clinit>`/their lambdas, else THROW | | |
| constructors, factories (create/new/make/build/of/from/copy/parse/register/...), data movers returning a value, non-query reference results, any call on a class 1.21.1 lacks | THROW | `fail(site)` | `SoftLinkException` (an `UnsupportedOperationException`) naming mod and member |

`site` is `symbol @ class` of the translated caller, so counts are per mod and member. NOOP and DEFAULT stand-ins are counted in `Degraded` (category "member missing in 1.21.1 answered by a stand-in") per mod and member, warned once per member and mod, and listed in `logs/legacyconnector-degraded.txt`. `-Dlegacyconnector.softlink=strict` turns NOOP and DEFAULT into `SoftLinkException`s (our own tests keep regressions visible); the counts are kept in both modes. The report line of each mod carries `Soft link policy: n FLUENT (...), n DEFAULT (...), n NOOP (...), n THROW (...)` (first symbols) and `Load path: N unresolved reference(s), M reachable while the game loads, K of those throw when executed: ...` (`LoadPath1201`, Java counterpart of `tools/compat/load_path.py`: roots are the `@Mod` class initializers/constructors and lifecycle/registry/setup handlers, edges are calls, method handles and class initializers, approximate by name and descriptor).

Attribution (`FailureAttribution1201`): a log filter on the root logger sees every ERROR/FATAL event with a throwable; when the stack or a cause passes through a translated mod's module (`ModOwners1201`, module name to FML mod id), it logs one line "Legacy 1.20.1 mod 'X' caused an error during <phase>: <missing class/member or root message>. ... remove this mod or install what it needs" and, for a FATAL event or a start failure, marks the mod in `.legacyconnector/quarantine.tsv` so the next launch leaves it out. Phases: loading, server start, running.

Construction containment (`ModConstructors1201.containFailures`, runtime `LoadGuard1201.containConstruction`): the body of every translated `@Mod` constructor after its `super(...)`/`this(...)` call runs inside a handler. While the game loads, a throwable from it (a class the mod needs is missing, a changed API) is put on that mod like a failing registry-event handler: logged, listed as a load failure, written to the quarantine, and the constructor returns, so FML's loading state stays clean and the later lifecycle and client registration events still reach every other mod (FML would otherwise refuse them all, and a mod whose key mapping was never registered crashes the client later). FML constructs a generated entry class (`ModConstructors1201.entryClasses`: `<Main>_LcModEntry` carries the `@Mod` annotation and the main class's single public constructor) that builds the main class inside the same handler, so a main class that cannot be linked (its methods name a class of a library's 1.20.1 API that the native build no longer has: `NoClassDefFoundError` from `Class.getConstructors()`) and a failure in the arguments of `super(...)` are contained too; `ModContainer.getMod()` still answers the main class's instance. Native mods, `VirtualMachineError`s, FML's registration of the mod's `@EventBusSubscriber` classes (a subscriber class that cannot be loaded still stops the start) and `-Dlegacyconnector.noLoadContainment` keep FML's behaviour.

## 55. Status 2026-12-10: JavaScript coremods, registry stand-ins

- **JavaScript coremods** (`META-INF/coremods.json`): NeoForge runs them with its own coremod engine, whose API class is
  `net.neoforged.coremod.api.ASMAPI`. `JsCoremods1201` rewrites each listed script in the translated jar: Forge's `ASMAPI` becomes NeoForge's,
  Forge class names go through the same renames and package moves as the bytecode (never to a facade class), SRG member names
  (`m_1234_`, `f_1234_`, `func_`, `field_`) become Mojang names, and `ASMAPI.mapMethod`/`mapField` become identity calls, since the host
  already runs with Mojang names.
- **A registry entry that cannot be created** no longer takes the game down. NeoForge fails the whole `RegisterEvent` on one throwing
  supplier, rolls every registry back to vanilla and stops; the mod's later entries that read the failed one then fail too ("Trying to access
  unbound value"). `ForgeApi1201.drRegister` and `registerEventValue` register a plain stand-in block or item under the id instead and log
  the cause once (`LegacyConnector/Registry`). Other registries still fail: they have no neutral stand-in.
- **`=args` rows take float constants** (`8.0F`) for a parameter 1.21.1 added that 1.20.1 hard-wired in the super call:
  `WitherRoseBlock(MobEffect, Properties)` becomes `WitherRoseBlock(Holder, 8.0F, Properties)`.
- **Static `@Invoker`s of removed methods follow the call table.** A static invoker of a Minecraft method that 1.21.1 lacks
  (`PotionBrewing.addMix` moved to the brewing builder) used to be skipped by Mixin, and its call sites then failed with
  `NoSuchMethodError ...$md$...`. When `mc-calls.tsv` redirects plain calls of that method to a static helper with the same descriptor, the
  invoker's body now calls the helper, its call sites go to the helper directly, and the interface leaves its mixin config. An invoker
  without a value targets `invokeFoo`/`callFoo` as `foo`, as Mixin does.

## 56. Status 2026-12-12: 1.20.1 mods on the native Curios, Caelus, Patchouli and GeckoLib builds

The 1.20.1 and 1.21.1 APIs were compared with `libApiDiff` (Curios 5.14.1 to 9.6.1, Caelus 3.2.0 to 7.0.1, Patchouli 85 to 93, GeckoLib 4.8.6 to 4.9.6)
and the changes without a row in `forward/1.20.1/lib-*.tsv` were added:

- **Curios attached to a stack.** Mods attach a curio with `AttachCapabilitiesEvent<ItemStack>` or `initCapabilities` (`CuriosApi.createCurioProvider`).
  Curios 9 asks NeoForge's item capability, which knew nothing of those providers; `CuriosCompat.registerCapabilities` answers it from them.
- **Equip events.** `CurioEquipEvent`/`CurioUnequipEvent` are `CurioCanEquipEvent`/`CurioCanUnequipEvent`, their `Event.Result` is a `TriState`.
- **Overrides Curios 9 does not call**: the ones by slot name (`canEquip(String, LivingEntity, ItemStack)` and the rest) and the tooltip methods
  without a tooltip context.
- **Modifier UUIDs.** A legacy UUID gives the same modifier id everywhere, so a modifier added as an object is found again by its UUID.
- **Patchouli**: custom components and variable serializers get the method with the registry provider. **Caelus**: `RenderCapeEvent`, `canFly`.
- **GeckoLib**: `MolangParser.setValue`/`setMemoizedValue`, `applyMolangQueries(animatable, time)`, `getPackedOverlay` and `renderInGui` without the
  partial tick, `stopTriggeredAnimation`. An argument map entry `N>getter` in a bridge row reads an old parameter from a getter of new parameter N.
  mclib's `Variable` and `LazyVariable`, its subclass, are both 4.9's one `Variable`; `MolangParser.register` puts the mod's object into `MathParser`. On a
  dedicated server, where 4.9's variable table cannot load (it names client classes), the layer keeps the variables itself.

- **Old hooks without a counterpart** are called through an interface the translator puts on the class (`mark:` and `self:` result entries of a bridge
  row): a mod's own `SerializableDataTicket` gets a codec over its `encode`/`decode`, `ItemArmorGeoLayer.getVanillaArmorResource`/`getArmorBuffer`
  overrides feed `getVanillaArmorBuffer`, and `curioAnimate` runs from a client tick listener that is only added when a mod has one.
- **GeckoLib packets** built by hand or sent to a Forge `PacketTarget` use 4.9's payloads. Curios' data builders and equip triggers link; data
  generators do not run in a game.

## Run-time enum constants

Forge 1.20.1 let mods add enum constants at run time (`IExtensibleEnum`, `X.create(name, ...)`); NeoForge 1.21.1 only accepts constants declared
before the enum class loads (`enumExtensions` in `neoforge.mods.toml`, a JSON list of name, constructor and arguments). The loader pass
`EnumExtensions1201` finds each `create` call the migration pointed at its helper (`RoundCompat.createGrassColorModifier`, `createRarity`,
`createRarityStyled`, `createMobCategory`, `createRaiderType`, `createDisplayContext`, `ClientCompat.createArmPose`), declares a
constant for it in `META-INF/legacyconnector/enumextensions.json` of the translated jar and rewrites the call's name argument to the declared field
name. The field name follows NeoForge's rule (it must start with the mod id: `ENCHANTED_FOREST` of mod `mymod` becomes `MYMOD_ENCHANTED_FOREST`);
the serialized name is the mod's own when it already has the `modid:` prefix NeoForge requires, else `modid:name`. Constructor values NeoForge
cannot take from JSON (a color function, an entity type, a style operator) are `null` there; when the mod's `create` call runs, the helper
(`EnumBind`) finds the declared constant and writes the mod's values into its fields, so the constant behaves as the mod built it.

`PathType` is not extensible in NeoForge 1.21.1 (FML refuses it): `createPathType` gives the vanilla type standing for "another kind of block"
with the mod's default malus (`DAMAGE_OTHER` -1, `OPEN` 0, `BREACH` 4, `DANGER_OTHER` 8, `DAMAGE_FIRE` 16, else the nearest), with a warning; a mob
that sets its own malus for that vanilla type applies it to the mod's blocks too. The declared entries are checked against FML's own extender
(`EnumExtensionsFmlTest`: FML reads the enum as an internal name, `net/minecraft/world/item/Rarity`).

Limits: a `create` whose constant name is not a string constant in the bytecode (computed at run time, or the same string reused) cannot be
declared; the translation report lists it ("Enum extensions: not declared") and the helper returns the nearest vanilla constant with an error in
the log. The enum's `name()` carries the mod-id prefix where the mod's own name lacked it, so code comparing `name()` with the old name differs;
a serialized name without the `modid:` prefix is written with it (biome JSON naming such a grass color modifier by its unprefixed name does not
decode).

## JavaScript coremod hooks in vanilla classes

A legacy JS coremod inserts calls to the mod's static hooks into vanilla classes. When a hook's signature names a type the layer migrated in mod
code (`Enchantment` became `LegacyEnchantment`), the loader gives the hook a vanilla-typed overload (`CoremodHookBridges1201`: converts the
arguments with `LegacyEnchantments.legacyOf`, calls the hook, converts the result back with `vanillaOf`), and the coremod guard
(`JsCoremods1201.GUARD`) points the call the script inserts at it. A hook naming a layer type without a two-way conversion is still skipped and
logged ("skipped the legacy coremod patch"). The guard also skips a static hook the patch puts right after an original instruction when the hook
wants a final JDK class (`UUID`, `String`, a boxed number) and the instruction yields another type, which would be a VerifyError: Apotheosis 1.16.5
canonicalises the UUID `AttributeModifier.load` read from the tag (so 1.16's identity checks against `Item.BASE_ATTACK_DAMAGE_UUID` match), where
1.21.1 holds a `DataResult` and ids are `ResourceLocation`s compared by equality, so vanilla already does what the patch added. An original instruction the patch replaces one for one (`instr.set(old, new)`: a field read, a call, a `NEW` with its constructor call) is checked as well: the guard follows the new value to the instruction that takes it and skips the patch when no value can be both types (`lcValueTypes`, the class tree of the game types the script names). A mod's own class proves nothing, so such a patch runs as before. The guard may use only classes NeoForge's coremod sandbox allows (`JsCoremods1201Test`).

**Moved targets (2026-12-21).** A patch of a vanilla method 1.21.1 no longer has never matches, and the mod quietly loses what it added. When 1.21.1 has
a method with the same local slots for what the patch reads, a row of `coremod-targets.tsv` (forward stage folders; old owner, name, descriptor as the
script names them, then the 1.21.1 owner, name, descriptor) moves the patch there: the guard rewrites the target before it checks the slots, logs
"legacy coremod patch ... moved to ...", and still skips a patch whose slots do not fit. LibX 1.18.2 stores the world seed at the end of
`WorldGenSettings(seed, ...)`; 1.19.3 moved the seed to `WorldOptions(seed, ...)`, slot 1 in both (client scenario `libxseed1182`).
When the slots differ but the patch only hooks one thing, a 7th column names an adapter of the guard: it runs the patch on a small copy of the old method, takes
the static hook the patch added there, and calls that hook at the same point of the 1.21.1 method. `jigsaw-elements` does so for a hook asked for each building
of a village pool (1.14.4 and 1.15.2 mods that allow a building once per village). A patch that adds anything else is skipped and logged.

**World data after loading (2026-12-24).** A 1.19.2 script may patch `WorldLoader.load` where it calls `WorldDataSupplier.get` for a pair of world data and
registries (SandBox adds its template pool extensions there). 1.21.1 returns one object and keeps the registries in layers, so the guard gives the patch the pair
and the frozen registries it expects at the point where the layers are complete (`lcWorldData`, helper `v1_19_2/migrate/WorldData1192`). A patch that fails is undone as before.
Covered by a unit test on the game's own `WorldLoader.load`; not run with the pack yet.

## Pack-run fixes (2026-12-14)

From ATM 8 (1.19.2, through the 1.20.1 pipeline) and ATM 9 starts. All of these are generic:
- **`Files.list` over a jar.** `Files.list` of a path inside a zip file system (the blueprint packs Structurize lists in its own jar) lists the
  entries again. The `mods/` listing bridge (`ForgeApiTail1201.filesList`) only applies to the default file system.
- **Own methods typed with `ModConfig`.** When a jar subclasses `ModConfig` (the subclass moves to `LegacyModConfig`), its own static and private
  methods that take a `ModConfig` take `Object` and convert it at entry (`LegacyModConfig.modConfigOf`). One of its lambdas passing the subclass
  failed verification (`ModConfigSubclass1201.widenOwnConfigParameters`).
- **Unbound data generation references.** Method references whose receiver is a data generation shell (`RegistrateBlockLootTables::dropSelf`), and
  references to methods of vanilla data generation classes that are gone (1.19.2's `BlockLoot`), get the no-op stub of other shell references.
- **`new Component.Serializer()` / `new Style.Serializer()`.** In 1.20.1 these were Gson type adapters, which mods registered on their own
  `GsonBuilder`. 1.21.1 keeps the class names, but they are not adapters any more, so Gson threw `IllegalArgumentException`. The constructor rows
  build `LegacyComponentSerializer` adapters instead. They read and write through the 1.21.1 codecs, with the 1.20.1 answers for a non-object
  style and for an empty style.
- **Static accessors of removed fields.** A static `@Accessor` getter and `@Mutable` setter of a field 1.21.1 removed (`TabButton.TEXTURE_LOCATION`,
  which Cumulus Menus uses to swap the tab sheet) call a helper pair (`Mixin1201.REMOVED_STATIC_FIELDS`). `TabButtonCompat` keeps the value, and
  while a mod's sheet is set, `TabButtonLegacySheetMixin` draws tab buttons from it with the 1.20.1 nine-slice. Not checked in a client.

## Block spawn rules and experience super calls (2026-12-18)

- **`isValidSpawn` overrides.** A block's own Forge 40-47 `isValidSpawn(state, level, pos, placementType, entityType)` (1.21.1 has no such block
  method) is asked where Forge 47 asked it, in the on-ground spawn check about the block under the mob (`NaturalSpawner` patch; mark
  `LegacySpawnRuleSource`, mixin `LegacyBlockSpawnRuleMixin`). A call of it without an override, and its super call, answer the state's spawn
  predicate (Forge's default), never the placement type's whole test. Forge 36-37's `canCreatureSpawn` (the same method before Forge 40 renamed it;
  1.16.5 and 1.17.1 jars, rows in stage A2, which both chains run) is asked the same way. Not checked in a game client.
- **`getExpDrop` calls.** `block.getExpDrop(state, level, random, pos, fortune, silkTouch)` asks the block with a tool carrying those levels; a
  super call inside an override answers the game class the block extends (an ore's, a spawner's or a sculk block's experience, none for a plain
  block) without going back through the bridged override. Not checked in a game client.

## Mixin injectors of moved and merged methods (2026-12-19)

- **Effect ticks.** 1.20.1 ticked poison, wither, regeneration, hunger, saturation and instant health/damage in `MobEffect.applyEffectTick`; 1.21.1
  ticks each in an override that never calls the base. A legacy mixin of the base method gets a copy holding only its `applyEffectTick` injectors,
  aimed at those six classes (`mixin1201/EffectTickOverrides`), so its handlers run there at the same points; a cancel skips the effect's action and
  keeps the effect. The base method and native mods' injections into it are untouched.
- **Some injectors of a class move.** A `C` row moved a mixin only when all its injectors selected the moved method and it had no shadows. Now the
  moving injectors go into a copy (`Mixin1201.splitMoved`, `mixin1201/InjectorCopy`) that moves on its own, listed beside the original in the
  mod's mixin config. Shadows the copy uses become plain references to the class that declares them (`mixin1201/ShadowsToSuper`: Mixin looks a
  shadow up in the target class only), when the 1.21.1 index shows the member as public or protected. A handler that uses a field of its own
  mixin, an accessor, invoker, overwrite or a super call is not copied; the report names it. A `C` row whose local type is `=` says the method
  body moved unchanged (`Player.checkRidingStatistics` is `ServerPlayer`'s since 1.20): captured locals are allowed, and `@At` targets owned by
  the old class follow to the new one (checked against the 1.21.1 bytecode by `MovedMixinTargets1201Test`). An `M` argument token `this` hands
  the new target instance to a static handler (`NbtUtils.update(fixer, type, ...)` is `type.update(fixer, ...)`).
- **Moves to GuiGraphics.** 1.20 moved `ItemRenderer.renderGuiItem(stack, x, y, model)`, `renderGuiItemDecorations` and Forge's
  `Screen.renderTooltipInternal` into `GuiGraphics`. A `C` row's seventh column `this=Helper.method` gives handlers that took the mixin for the old
  class (`(ItemRenderer) this`) the helper's object for the new instance (the game's item renderer, with that `GuiGraphics` made the one the mod's
  1.19.2 item calls draw into); without such a helper a class moves only when the new owner extends the old one (a handler would otherwise fail its
  cast), and the report names it. An `M` row flag `locals` says the new body keeps the old locals: a handler capturing them gets a wrapper that passes
  them on (LegendaryTooltips' pre-event capture). Iceberg's tooltip mixin stays out: it shadows Forge's `Screen.tooltipFont`, which `GuiGraphics` lacks.
  Forge 1.16's `renderGuiItem(stack, x, y)` and `tryRenderGuiItem(entity, stack, x, y)` follow the same way to `renderFakeItem` and the private
  `renderItem(entity, level, stack, x, y, seed, guiOffset)` (which every `GuiGraphics.render(Fake)Item` goes through, as every 1.16
  `renderAndDecorate(Fake)Item` went through `tryRenderGuiItem`), and 1.16's `ClientWorld.onEntityRemoved(entity)` to
  `ClientLevel$EntityCallbacks.onTrackingEnd(entity)`. The split-off copy names itself in its handlers' debug tables: Mixin checks the type javac
  recorded for `this` against the new target's hierarchy and refused the copy otherwise (client scenario `aw-moved-hooks`).
- **A field write replaced by a call.** 1.19.2 `MerchantScreen.render` set `ItemRenderer.blitOffset` before drawing each offer; 1.21.1 pushes the pose
  at the same place with the same locals. An `S` row of the method's own name moves an `@Inject` at the field write to that call (FIELD becomes
  INVOKE), and its locals-capturing handler then follows `render(GuiGraphics, ...)` (Inventory Profiles Next).
- **Raw channels nobody owns.** A 1.20.1 packet on a channel that no `SimpleChannel`/`EventNetworkChannel` of the receiving side owns travels as
  the layer's `legacyconnector:legacy_raw_payload`. Forge 1.20.1 ended such a packet in the listener's `handleCustomPayload` on the game thread: the
  client logged "Unknown custom packet identifier", the server asked `NetworkHooks.onCustomPayload`, and mods with their own packet systems (Steam 'n'
  Rails) read their channels at those calls in a mixin. NeoForge's `handleCustomPayload` makes neither call and the layer leaves it as it is: the
  listeners get a layer method `lc$unownedPayload` (`ClientPacketListenerPayload1201Mixin`, `ServerPacketListenerPayload1201Mixin`) that makes the old
  call, `LegacyRawPayload.handle` (game thread) calls it once per such packet, and S rows of `mixin-targets.tsv` move mods' injectors at that call into
  it (a name-only selector is named in full when the new method is one the layer adds, an E row). The warning goes to a silent logger (1.21.1 prints no
  such line); a packet no injector takes is reported once per channel and ignored, as before. Not tested with a client connected.
- **A parameter known only at the caller.** 1.21.1 `Mob.canBeLeashed()` dropped the player using the lead. Its one caller, `Entity.interact`, asks
  it through `canHaveALeashAttachedToIt()`; `EntityLeashingPlayer1201Mixin` holds the player for that call, and the `M` row hands it to handlers of
  `canBeLeashed(Player)` (`MixinTargetCompat.leashingPlayer@`). An `onlyIf=Helper@` test takes no argument: handlers run only while that player is
  known, never with a null one. `setLootTable(ResourceLocation, long)` handlers run in `setLootTable(ResourceKey)`; the seed is the block entity's as
  it stands there (1.21.1 sets the new seed right after).
- **The stack constructor every stack passes.** Forge 1.20.1 built stacks from an item and copies through `ItemStack(ItemLike, int, CompoundTag
  capNbt)`; 1.21.1 does so through the private `ItemStack(ItemLike, int, PatchedDataComponentMap)`, which an `M` row names (no capability data).
  Decoded stacks pass it too in 1.21.1, so such a handler also sees those (Iron's Spells skips stacks that already hold their data).
- **Conditions on a reshaped call.** A `W` row also takes a MixinExtras `@WrapWithCondition` of a call that returns nothing: the wrapper of the new
  call answers what the handler answers. An operand token `Helper@` gives a value the new call no longer takes (`GameRenderer.renderItemInHand`
  dropped the pose stack: the handler gets a fresh one).
  A 10th column `in=name` limits a `W` row to injectors into that method (1.21.1 `ServerEntity.sendPairingData` sends through NeoForge's
  `PacketAndPayloadAcceptor`, while `sendChanges` still broadcasts through a `Consumer`); a redirect of a void call whose new call answers its
  receiver returns the receiver; an operand may widen to `Object`. The row gives the operand count when the call's owner is not a game class.
- **Targets that became static.** An `M` row whose new target is static (`Screen.getTooltipFromItem(Minecraft, ItemStack)`) makes a handler that
  never reads the mixin instance static before its wrapper is built; one that reads it is dropped.
- **Merged methods.** `onlyIf=` takes several tests joined by `&`. `EnchantmentHelper.doPostDamageEffects` / `doPostHurtEffects` handlers run in
  `doPostAttackEffectsWithItemSource` for a living attacker (and a living victim); `getKnockbackBonus` handlers run in `modifyKnockback` for melee
  hits, and the level they add changes the strength by as much; `ClientLevel.addPlayer` handlers run in `addEntity` for players.
- None of this was checked in a game client; the 1.19.2 mixins of Botania, Steam 'n' Rails, AE2, AE2WTLib, LegendaryTooltips, Iceberg and Inventory
  Profiles Next were translated offline.

## Old methods the layer puts back for legacy mixins (2026-12-19)

Some 1.19.2/1.20.1 methods that mods inject into no longer exist in 1.21.1, and their work moved somewhere without a stable name (a lambda, a shared
compiler). The layer puts the old method back on the class as a copy with the old locals in their order (an `E` row of `mixin-targets.tsv` tells the
mixin checks it is there), so the mods' injectors apply as written. The game goes through a copy only when a legacy mixin applied to that class
(`LegacyMixinPlugin` sets a property per class: `legacyconnector.legacyRebuildTask`, `legacySpriteLoader`, `legacyTextureAtlas`); otherwise the
1.21.1 code runs unchanged.

- **Section compile.** 1.20.1 `RebuildTask.compile(x, y, z, pack)` built one section (`RebuildTaskLegacy1201Mixin`; wire and overlay mods).
- **Sprite reading.** 1.20.1 `SpriteLoader.loadSprite(location, resource)` read one atlas texture (`SpriteLoaderLegacy1201Mixin`); the metadata
  sections and NeoForge's sprite constructor come from the atlas load.
- **Zip packs.** 1.20.1 `FilePackResources.getOrCreateZipFile()` and the `file` field (`FilePackResourcesLegacy1201Mixin`, `$get$`/`$set$` rows of
  `mc-calls.tsv`). A shadow of a method an `E` row puts back counts as present.
- **1.19.2 atlas loading.** `TextureAtlas.lambda$getBasicSpriteInfos$2(name, resourceManager, queue)` read a texture's size and queued its
  `TextureAtlasSprite.Info` (the frame size); `getLoadedSprites(resourceManager, stitcher, mipLevel)` answered the stitched sprites
  (`TextureAtlasLegacy1192Mixin`). The sprite loader uses the queued frame size and keeps any sprite a mixin put in the list in place of another.
  A `T` row moves an `@At` at the old `Info` constructor to the stand-in's (`LegacySpriteInfo1192`, whose `width`/`height` mods write). A 1.19.2
  sprite class that copies the sprite it replaces (images, position) writes the inherited `u0`-`v1` (opened by the access transformer) and
  `mainImage`; `LegacyAtlasSprite1192.adopt` gives it the replaced sprite's contents. 1.19.2's `PngInfo` is the 1.16.5 stand-in (`PngInfo1165`).
  `getBasicSpriteInfos(resourceManager, names)` (the loop over the per-texture step) and `getResourceLocation(name)` (a texture's file) are back too:
  a library's variant for ModernFix injects at the loop's return and reads each texture's metadata again through the file. The loader reaches the
  step through the loop, one texture at a time and serialized per atlas (mixins gather into plain maps), with a resource manager that answers the
  texture's 1.19.2 file with the resource the 1.21.1 atlas source found (`TextureResources1192`: a 1.21.1 sprite name need not be a file). A legacy
  mixin that throws there costs only that texture's legacy frame size (logged once); it no longer rolls back the resource reload.
- **1.16-1.19.2 pack read points.** Libraries that serve a pack's overrides folder inject into the old `FilePackResources.getResource(String)` (a stream), `hasResource(String)` and the depth-limited `getResources(type, namespace, path, maxDepth, filter)`, and into `FolderPackResources`' `getFile`/`listResources` walk. `FilePackResourcesLegacy1201Mixin` puts the zip ones back (E rows; with 1.19's `getResources(type, namespace, path, filter)` and 1.20.1's `getOrCreateZipFile()`, one owner for every legacy version) and `FolderPackResources1165` has the folder ones. When a legacy mixin hooks one of the zip read points (`LegacyPackReads1201`, through `LegacyHookTargets`), 1.21.1's zip reads go through them; when one applied to the folder class (`LegacyMixinPlugin.LEGACY_FOLDER_PACK`), pack folders open as `FolderPackResources1165` (`FolderPacksLegacy1182Mixin`; packs with overlays still open as 1.21.1's). Checked in a client (scenario `atm7checks1182`): a zip and a folder resource pack with an overrides folder; the override replaces the pack's lang file and listings match 1.18's (including the library's own listing quirks).
- **Mod packs.** Forge 1.19.2-1.20.1 built each mod's own pack in `ResourcePackLoader.createPackForMod(IModFileInfo)`, which returned the
  `PathPackResources`; mods hook it to set the pack up (a texture library reads the mod's `pack.mcmeta` there and serves an overrides folder of
  connecting models). NeoForge 1.21.1's method returns a supplier of vanilla path packs, so the old one was never called for the packs the game
  reads. For files of hosted mods the supplier is now `LegacyModPacks1201` (`ResourcePackLoaderLegacy1201Mixin`): each opening is the old method's
  answer at NeoForge's location (`mod/<id>`), with overlays opened as before; other mods keep NeoForge's. The stand-in pack has Forge's
  `cacheManager` field: Forge's `ResourceCacheManager` is a stand-in that never caches (`shouldUseCache()` is false; 1.21.1 packs read the disk).
- **Title screens.** Forge 1.20.1's `TitleScreenModUpdateIndicator` (the version-check mark on the Mods button, which mods with their own title
  screens extend or build from the Mods button they find by its `fml.menu.mods` label) is a stand-in drawing NeoForge's icon from NeoForge's check,
  as NeoForge's `ModsButton` does. Its factory sizes the indicator with `init(minecraft, width, height)` (1.20.1's `resize` did that; 1.21.1's
  `resize` no longer sets the screen's game). 1.20.1's `TitleScreen.warningLabel` (the 32-bit Java notice, gone in 1.21.1 with its class) reads as
  null through an accessor (`$get$warningLabel` row; the class is `LegacyWarningLabel1201`). Client scenario `aether1201-title`.
- **Underwater mining.** 1.20.1's `EnchantmentHelper.hasAquaAffinity(entity)` (`LegacyQueryMethodsMixin`; 1.21.1's Aqua Affinity raises the
  submerged mining speed attribute instead) answers whether that attribute is already 1 or more. `Player.getDigSpeed` asks it at the underwater
  multiplier (`PlayerAquaAffinityLegacy1201Mixin`, `LegacyQueries1201`): when a mod's injection answers true the multiplier is at least 1. Without
  one nothing changes. Client scenario `artifacts1201-sinking`.
- **End platform.** 1.20.1's `ServerPlayer.createEndPlatform(level, spawn)` built the obsidian platform a player arriving in the End stands on;
  1.21.1 builds it for every entity in `EndPortalBlock.getPortalDestination`. The method is back (`ServerPlayerEndPlatformLegacy1201Mixin`, body:
  1.21.1's platform) and a player's platform goes through it (`EndPortalBlockEndPlatformLegacy1201Mixin`), so a mod's injection that builds its own
  platform runs. Other entities get 1.21.1's. Client scenario `betterendisland1201-platform`.
- **Exit portal.** 1.20.1's `ServerPlayer.getExitPortal(level, exitPos, isNether, border)` (the nether portal a player arrives at) is back
  (`ServerPlayerExitPortalLegacy1201Mixin`, answers empty) and is asked for players before 1.21.1's search in `NetherPortalBlock.getExitPortal`
  (`NetherPortalBlockExitPortalLegacy1201Mixin`); a portal a mod's injection answers (a remembered return portal) is used while its corner is still a
  portal block. The player's portal process counts as inside the portal during the call, as in 1.20.1.
- **Ingredient serializer.** Forge 1.20.1's `Ingredient.getSerializer()` is back (`IngredientSerializerLegacy1201Mixin`, answers the vanilla
  serializer) so mods' injections into it apply; a library that hands Forge the serializer of its own ingredient classes that way is asked by
  `CraftingHelper.serializerOf` (network and JSON writing) when the class does not declare one.
- **Mob type.** 1.20.1's `LivingEntity.getMobType()` (1.21.1: entity type tags) is back (`LivingEntityMobTypeLegacy1201Mixin`) and answers from
  the tags. For an entity whose class does not answer it itself, an UNDEAD answer (a mod's injection, an undeath effect) inverts healing and harming
  (`isInvertedHealAndHarm`) and blocks poison and regeneration (`canBeAffected`), as 1.20.1 did; legacy callers (`MiscCompat.getMobType`) ask the
  method too. Smite and Bane of Arthropods (1.21.1: entity predicates on the `sensitive_to_smite` / `sensitive_to_bane_of_arthropods` type tags)
  pass for an entity whose put-back method answers UNDEAD / ARTHROPOD (`EntityPredicateLegacyMobType1201Mixin`). Client scenario `eidolon1201-undeath`.
- **Own model classes.** A `BlockModel` subclass that overrides the six-argument `bake(baker or bakery, owner, sprites, state, location, guiLight)`
  (1.19.2 and 1.20.1 shapes; 1.20.2 dropped the location) is baked through 1.21.1's five-argument bake (`mc-bridges.tsv`), the location being the
  owner model's name.
- Checked in a game client (no performance mods): the wires of a 1.20.1 wire mod draw; a 1.20.1 and a 1.19.2 connected-texture mod (and its texture
  library) bake their blocks through the library's own model, and a wall of their glass connects. With the performance mods (Sodium, Iris and the rest of the
  graphical-test set) the 1.20.1 ones connect as well. A 1.20.1 glass mod that only declares connecting models in its overrides folder connects. Not covered: a 1.19.2 pack's overrides folder (the
  library's 1.19.2 pack mixins use 1.19.2's pack API, `getResource(String)`, `hasResource`, `getResources`; no 1.19.2 jar of the checked packs
  declares one) and the variants of those mixins written for a performance mod's atlas code.
- **Tool dig speed.** 1.20.1's `DiggerItem.speed` (a field mods and scripts read and write; 1.21.1 keeps it in the item's default Tool component) reads
  the speed of the item's own rule; a write builds a new Tool component (the new speed in the rules that carried the old one) and applies it as the
  item's default through NeoForge's own `Item.modifyDefaultComponentsFrom`, whose window is opened for that one call, so NeoForge's interning and
  validation apply (`DiggerSpeed1201`; 1.19.2 rows too). NeoForge's `ModifyDefaultComponentsEvent` cannot carry it: it fires before load complete,
  when 1.20.1 script mods write the speed. Difference: stacks created before the write keep the old default Tool component (in 1.20.1 the
  speed was on the item, so every stack saw the write); at load complete such stacks exist only where a mod keeps one in a static field. Client scenario `kubejs1201-digspeed`.

## 57. Registry entries through a library's registrar; FML's wrapper (issue #903)

A translated mod that registers through a native library (Moonlight's `RegHelper`, any NeoForge `DeferredRegister` the library owns) never passed the
layer's deferred register, so one failing entry ended that registrar's `RegisterEvent`, the later entries stayed unbound and common setup stopped the game.

- Every supplied entry passes `RegisterEvent.register(registry, name, supplier)`: an entry with a translated mod on the failure's stack gets the same
  plain stand-in as an entry of the mod's own register (blocks, items, mob effects; `LibraryEntries1201`, `RegisterEventStandInMixin`).
- `ModContainer.acceptEvent` wraps what a listener throws in a `ModLoadingException` (the cause sits in its issue), so a missing API there was reported as
  "not a missing API". `FailureAttribution1201.unwrapLoading` looks inside.
- A start that failed no longer holds the loading screen for the 120 s of the legacy stitch event (`SetupWait1182`).
- Library rows: Moonlight's `FuelItem`, `Utils.rayTrace` and `ClientHelper.getModel(ModelManager, ResourceLocation)` (all gone in its 1.21.1 build).

## 58. Answers old mods get from the game (2026-12-31)

Covered by unit tests, not yet seen in a game:

- **Capability handles end with their block.** The `LazyOptional` of a vanilla container is kept per object and ended when the block goes or changes, as Forge's
  `invalidateCaps` did (`Caps1201`).
- **Saved data keeps 1.20.1's names**: a renamed item, potion or entity id is resolved through the registry's aliases, `AttributeModifier.save` writes the old keys,
  a banner layer carries the hash name its mod gave the pattern (`BannerCodes1201`), and a plain `CustomName` in an `nbt` predicate is compared in the form
  1.21.1 saves. `ItemStack.CODEC` reads both forms and writes 1.21.1's.
- **Slot limits**: a container, slot or `ItemStackHandler` without a limit of its own takes 64 for a translated mod, as before; the game's own keep 99 for the game (`StackLimits1201`).
- **Block experience** is asked before a player's break; `spawnAfterBreak` gets `false` from a player's break (Forge passed that) and `true` elsewhere. A break without a player (explosion, piston, machine) gives what the block's `getExpDrop` answers for a 1.20.1 Forge mod, and nothing for one of 1.13.2 to 1.19.2, as Forge had it (`BlockExperience1201`).
- **Hooks**: the creative mode question (`creative-reads.tsv`), the bow, saved player data, `Commands`, Forge's registry callbacks, and `scanDirectory`, whose
  handlers get the former folder name and have their changed files converted (`ScanHooks1201`, `ScannedData1201`). A hook that finds no place counts in the report's "dropped" number.

Not covered: hooks on `prepare` that read the listener's own folder field, hooks at the bow's shot that take the method's arguments, the original name of a
stored attribute modifier, commands typed with a data tag show red on the client although they run, experience of ores broken by an explosion.

## 59. The armour texture hook, capabilities during construction, absorption hearts (issue #905)

- **`HumanoidArmorLayer.getArmorResource(entity, stack, slot, type)`**, Forge's own method up to 1.20.1, is back in the game's armor layer
  (`HumanoidArmorResourceLegacy1201Mixin`, an `E` row in `mixin-targets.tsv`), so a mod's injection into it lands. The layer asks it for each piece it draws
  (type null, "overlay" for the untinted second texture); without a mod it answers with the texture the game chose, and for any other stack by Forge's rule
  (`ArmorTexture1201`). Before, such an injection was dropped and the worn piece looked for a texture named after its material.
- **A mod's own copy of a put-back method** (Hexerei brings `getArmorResource` and `renderModel` in its mixin of the armor layer) takes the put-back's place
  when Mixin merges it, and then answered for the armour of modern mods too. A plain or `@Unique` copy that the jar itself calls gets a name of its own
  (`MixinAddedMembers1201`), its calls follow; `@Overwrite`, injections and a copy that nothing in the jar calls still reach the put-back. An `E` row says
  `override` where Forge declared the method in an interface or a class above (`getCapability`, `onSheared`): such an answer keeps its name.
- **`ArmorMaterial.getName()` of a modern material** has its namespace (`mod:name`, the first layer's id), as 1.20.1's texture path needed it.
- **Capabilities of an entity that is still being made.** Forge 1.16.5 to 1.20.1 gathered them last in `Entity`'s constructor. The layer attaches them at the
  first question, so a mob that asked for its own in `defineSynchedData` got an answer too early and used fields its class had not set yet ("Mob.armorItems is
  null"); it could not be made at all. Until that constructor has ended, `getCapability` answers empty and nothing is attached (`Caps1201`, `EntityForgeCapsMixin`).
- **`LivingEntity.setAbsorptionAmount`** goes through `LegacyAbsorption`: 1.21.1 clamps the hearts to the attribute `max_absorption`, which is 0 without an
  effect, so golden hearts that a mod gives directly were lost. Not covered: a call through a mod's own entity class that itself declares the method.
- The rows and mixins serve 1.16.5 to 1.19.2 mods as well (same methods, same order in the constructor). Not tested in a game client.
