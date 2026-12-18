# Bridges

Library bridges and engine bridges. Back to [Home](Home.md); see also [Architecture](Architecture.md).

## Outdated dependencies

Libraries that were never updated are replaced by their modern equivalent instead of being loaded, when that mod is
installed (the same idea as Connector Extras bridging Trinkets to Curios):

| Legacy library | Modern replacement | Status |
|---|---|---|
| Baubles 1.0 (`baubles.api`) | [Curios](https://www.curseforge.com/minecraft/mc-mods/curios) | Baubles is skipped; `IBauble` items become curios in the ring/necklace/belt slots; `BaublesApi.getBaubles` reads the Curios slots. |
| NotEnoughItems (`codechicken.nei`) | [JEI](https://www.curseforge.com/minecraft/mc-mods/jei) | NEI is skipped; mods' `NEI*Config` plugins run; each legacy recipe handler becomes a JEI category drawn by the handler itself ([details](#nei--jei-recipe-categories)); NEI-hidden items are hidden in JEI. NEI always came with CodeChickenLib, so without a 1.7.10 CodeChickenLib jar its API (`codechicken.lib`: `GuiDraw`, `Rectangle4i`, ...) is bridged too (a modern CodeChickenLib in the pack does not count); NEI's GUI hooks (`INEIGuiHandler`, `INEIGuiAdapter`, `API.registerNEIGuiHandler`) are accepted and ignored, as JEI lays out its own panel; so are NEI's options screen entries (`codechicken.nei.config.Option`, `DataDumper`, `API.addOption`: real shim classes, so a plugin's own dumper subclasses verify). Subtypes an item listed when it registered but no longer lists once the world loaded (its variants were rebuilt from config or another mod's state) are hidden from the recipe viewers too, unless the item still names that subtype. |
| JEI 4 (`mezz.jei.api`, 1.12.2 only) | [JEI](https://www.curseforge.com/minecraft/mc-mods/jei) | A JEI 1.12.2 jar is skipped; `@JEIPlugin` plugins run on the modern JEI and each legacy category becomes a modern one drawn by the category itself ([details](#jei-112--jei-recipe-categories)). |
| Waila / HWYLA (`mcp.mobius.waila`) | [Jade](https://www.curseforge.com/minecraft/mc-mods/jade) | Waila is skipped; legacy head/body/tail/stack providers show their lines in Jade and NBT providers sync server data to the client ([per version](#waila-and-nei-per-legacy-version)). |
| Forestry 4.x (`forestry.api`, 1.7.10) | [Forestry Community Edition](https://modrinth.com/mod/forestry-community-edition) 3.0.0-alpha9 | Forestry 4 is skipped; addons such as Gendustry and Magic Bees run as Forestry CE addons ([details](#forestry-4--forestry-ce)). |
| CraftTweaker 4 (1.12.2) | CraftTweaker for NeoForge 1.21.1 | Native `/ct` runs subcommands and completions registered through `CTChatCommand.registerCommand`. The bridge also supports item-stack conversions, ore ingredients and validated actions. |
| Better Questing 3 quest state (1.12.2) | FTB Quests and FTB Teams on 1.21.1 | Addons can resolve migrated quest IDs, read prerequisites, and query or change their player’s team progress and reward claims. See [Migrated quest state](#migrated-quest-state). |
| Fluidlogged API (`git.jbredwards.fluidlogged_api`, 1.12.2 only) | 1.21 waterlogging and `FluidState` (built in) | Always on: the Fluidlogged jar and its coremod are not loaded; mods' calls (`FluidloggedUtils`, `FluidState`, `IFluidloggable`, the events) read and write the block's waterlogged state, and fluids flow and render through the 1.21 path. Water sources only; a block needs a waterlogged state (legacy blocks that implement `IFluidloggable` get one); 1.21.1 doors cannot be waterlogged; legacy world generation does not waterlog. Hook replay: `tools/dev/agent-tasks/coremod-sites-1122.md`, round 7. |
| Patchouli 1.12 (`vazkii.patchouli.api`, 1.12.2 only) | [Patchouli](https://modrinth.com/mod/patchouli) | The legacy Patchouli is skipped; legacy mods' books are shown by the modern one ([details](#patchouli-books)). |
| CoFH RF API (`cofh.api.energy` 1.6.4/1.7.10, shaded by most tech mods; Redstone Flux `cofh.redstoneflux` 1.12.2, a separate mod) | NeoForge Energy capability (built in) | Always on: RF tiles and items expose `IEnergyStorage` (1 RF = 1 FE), so modern cables and machines connect. The API is re-implemented in the shim of each version, so the Redstone Flux library jar is not loaded either (`bridges.cofhEnergy.enabled=false` loads it). See [Energy per version](#energy-per-version). |
| MixinBooter 1.12.2 (`zone.rong.mixinbooter`) | NeoForge’s Mixin runtime | The shim exposes early and late loader interfaces, the configuration context and the hijacker API. Legacy Connector selects mixin resources during translation. MixinBooter’s dynamic queue and hijacking callbacks are not executed by that selector. |
| GTNH Mixins API (`com.gtnewhorizon.gtnhmixins`: `IEarlyMixinLoader`, `ILateMixinLoader`, `LateMixin`, the `IMixins`/`ITransformers` catalogues and their builders; 90+ GTNH mods implement it) | none (the library is an engine mod, never loaded) | Always on (`bridges.gtnhmixins.enabled=false` leaves the references unresolved): the API lives in the 1.7.10 shim so the mods link and load; the layer does not apply their 1.7.10 mixins, so the catalogues only report which classes apply. |
| Tinkers' Construct add-ons (1.12.2) | [Modern Foundry](https://www.curseforge.com/minecraft/mc-mods/modern-foundry) or [Neo Tinkers'](https://www.curseforge.com/minecraft/mc-mods/neotinkers) | Add-ons' Tinkers API calls (`TinkerFluids`, materials, the client render API) are bound to the installed mod's equivalents; the original Tinkers API classes come from the 1.12.2 Tinkers' Construct jar in `mods/1.12.2/api/`. If that jar is found anywhere in `mods` while Modern Foundry or Neo Tinkers' is installed, it is not loaded as a mod: Legacy Connector moves it to `mods/1.12.2/api/` (kept if a copy is already there) and maps the `tconstruct` id to `modernfoundry` (`mods.alias.tconstruct` overrides it) ([setup](#original-1122-apis-alongside-a-native-replacement)). What add-ons register in the old Tinkers registries is written as data for the installed mod (`compat/tinkers/FoundryTinkers1122`, toggle `bridges.tconstruct1122.enabled`, one summary line in the log): materials (definition, head/handle/grip/binding stats, bow stats as limb, bowstring materials), their traits as native modifiers of the same name and level, material items (`material` recipes), `material_fluid`/`material_melting` for castable materials, melting, table and basin casting (ingot, nugget, block, ore and dust shapes of every `MaterialIntegration` and `registerOredictMeltingCasting` call, as common tags guarded by `tag_filled`), alloys, smeltery fuels and entity melting. A material, alloy or fluid the installed mod already has keeps the native one. Not mapped: tool types built on the old `ToolCore` (they stay 1.12.2 items without a tool station recipe; a tool whose parts are the old mod's own content is not built at all, PlusTiC's laser gun), the drying rack, part melting and part casting (the native mod handles parts by material), and traits with no native modifier of that name (see the optional stand-in below). |
| MixinBooter API (1.12.2: `zone.rong.mixinbooter`) | **NeoForge's Mixin** | Coremods that enqueue mixins through MixinBooter run on the mixin engine NeoForge already has; the MixinBooter jar is not loaded |
| CraftTweaker 1.12 API (`crafttweaker.api`) | **CraftTweaker** (native) | Legacy add-on commands run in the native command tree; legacy ingredients and item stacks convert to native ones, and legacy actions go through native CraftTweaker |
| Thaumcraft 6 API (1.12.2) | **Thaumaturge** | TC6 addons link against a local TC6 API backed by the native mod (aspects, recipes, ancient stone and tile stairs) |
| Better Questing quests (1.7.10, 1.12.2) | **FTB Quests / FTB Teams** | Automatic with FTB Quests installed: the legacy jar is not loaded and `config/betterquesting/DefaultQuests.json` is converted at server start ([details](#better-questing-automatic-conversion)). The offline tools in `tools/compat/betterquesting` remain the reference and import saved progress |
| Hardcore Questing Mode quests (1.7.10) | **FTB Quests** | Automatic with FTB Quests installed: the legacy jar is not loaded and `config/hqm/quests.hqm` is converted at server start ([details](#hardcore-questing-mode-automatic-conversion)) |
| Avaritiaddons extreme crafting (1.12.2) | **Re:Avaritia** | Extreme crafting recipes and content map to the native mod's |
| MineTweaker 3 API (1.7.10, `minetweaker.*`) | **CraftTweaker** (native) | The MineTweaker 3 jar is not loaded while CraftTweaker is installed; add-ons' actions run through native CraftTweaker, ingredients and stacks convert, add-on commands appear under `/ct`. ZenScript is not run: native scripts use CraftTweaker's own language |
| Thaumcraft 4 API (1.7.10, `thaumcraft.api`) | **Thaumaturge** | Optional provider mod (`examples/thaumaturge-tc4-api`) that takes the API and Thaumcraft 4's own classes from your Thaumcraft 4 jar in `mods/1.7.10/api/` (library mode: none of its content runs): add-on arcane, crucible and infusion recipes and item aspects become Thaumaturge recipes and aspect data, TC4 essentia tiles connect to Thaumaturge's essentia transport, wand vis maps to Thaumaturge wands, `ConfigItems`/`ConfigBlocks` stacks stand for Thaumaturge items from a role table; infusion enchantment recipes are not bridged (Thaumaturge has no counterpart). Server-tested only, not in a client |
| Tinkers' Construct 1.7.10 add-on registrations (materials, smeltery, casting, alloys, fuels, part items) | **Modern Foundry** or **Neo Tinkers'** | The old mod is not run; what its add-ons register is written as data for the installed mod (details in the 1.7.10 table below) |

| IC2 EU, BuildCraft MJ, Forge fluids, `IInventory` | NeoForge Energy / Fluid / Item capabilities (built in) | Always on: legacy tiles and items are capabilities by default (EU at `energy.fePerEu` = 4 FE, MJ at `energy.fePerMj` = 10 FE; `.in`/`.out` suffixes set each direction, 0 turns it off, see [Configuration](Configuration.md)). Details in [Addon-API](Addon-API.md#capabilities). |

Without the modern mod, the legacy library is translated and loaded as usual (except the RF API, which needs none).

Mods that only make sense on 1.7.10's engine or launcher (performance/bug-fix patches such as FastCraft or Hodgepodge,
ID extenders, LWJGL 3 ports) are not loaded; client mods (JourneyMap, Inventory Tweaks, ...) are;
`legacyconnector-report.txt` says why.

New bridges are declared in `loader/.../LibraryBridges.java` (bridges for one specific mod, such as Avaritiaddons, in `loader/.../compat/CompatLibraryBridges.java`, which the table includes) and implemented under the shim namespace.

## 1.7.10 native-successor bridges

The same idea as the 1.12.2 bridges: when the modern successor is installed, the API of the legacy mod that other legacy mods call is backed by the
native mod, and data with a native format is converted. Link probe with the real jars (`checkLegacyMod`): CraftTweaker 3.0.13 (replaced by the bridge) with ModTweaker2 0.9.6
links with 0 unresolved references and no synthesized classes.

| Legacy mod | Native mod | What is bridged | Not bridged / unverified |
|---|---|---|---|
| MineTweaker 3 (`minetweaker.*`, mod id `MineTweaker3`) | CraftTweaker | `MineTweakerAPI.apply(IUndoableAction)` goes through CraftTweaker's action pipeline (outside a script run it applies directly, as the 1.12.2 bridge does); `IIngredient`, `IItemStack`, `IOreDictEntry`, `ILiquidStack`, `IngredientAny/Or/Stack`, `WeightedItemStack`, `MineTweakerMC` conversions in both directions; `MineTweakerAPI.server.addCommand/addMineTweakerCommand` and `MineTweakerImplementationAPI.addMineTweakerCommand` attach add-on commands as children of `/ct` (never replacing a native child); `registerClass`, `registerBracketHandler` and `registerRemover` are accepted and logged. The MineTweaker3 jar is skipped while CraftTweaker is installed. Toggle `bridges.minetweaker1710.enabled`. Code: shim `legacyconnector/v1_7_10/minetweaker`, runtime `compat/minetweaker/MineTweakerHost1710`, loader entries in `CompatLibraryBridges`. | ZenScript is not executed: MineTweaker 3 scripts (`recipes.addShaped`, `mods.*` bindings of ModTweaker2) are not translated to CraftTweaker 21's language, so those add-ons' script bindings do nothing; NBT `IData` accessors, `IBlock`, world and recipe-manager APIs are absent. Not run in a game. |
| Thaumcraft 4 (`thaumcraft.api`) | Thaumaturge | Provider mod `examples/thaumaturge-tc4-api` (standalone build; no Thaumcraft class is in its jar: `META-INF/legacyconnector/legacy-classes.txt` lists `thaumcraft/api/**`, `common/**`, `client/**`, `codechicken/**` and the loader takes them from your own Thaumcraft 4 jar in `mods/1.7.10/api/`, `LegacyApiDonors`; the classes load as code, Thaumcraft's own mod never runs). `getObjectAspects`/`generateTags` answer what add-ons registered with `registerObjectTag` first, then Thaumaturge's item aspect index (an add-on that reads its own registrations back, as Thaumic Energistics does for AE2 items, would otherwise search for minutes: its postInit went from 297 s to 0.15 s); warp maps to `WarpHelper`; research keys resolve through `Tc4ResearchKeys` and the six TC4 categories exist (`Tc4Research`), research an add-on registered itself counts as known; wand vis is taken from Thaumaturge wands (`WandAccess`); `hasDiscoveredAspect` is always true. `ConfigItems`/`ConfigBlocks` are filled with unregistered stand-ins (the original class of that name where it builds without arguments, so add-ons' casts such as `ItemWandCasting` or `ItemJarNode` work); `thaumcraft4-roles.tsv` lets 49 of them stand for Thaumaturge items per damage value (`LegacyItems.legacyItemOf`/`setBlockItem`), and recipes that use the ones that keep their own class (`itemResource`) are translated through the same table. Data pack content written from what add-ons registered: arcane workbench (shaped, shapeless), crucible and infusion altar recipes in Thaumaturge's recipe types (research gating is not written; arcane vis is the sum of the primal costs, no crystals), and item aspects into the `base_aspects` data map. TC4 aspects map by tag to Thaumaturge's (`compat/thaumcraft/Tc4Aspects`). Tiles implementing `IEssentiaTransport` get Thaumaturge's essentia transport capability. It stands down when a real Thaumcraft 4 is in the pack. Toggle `bridges.thaumcraft1710.enabled`. | Server-tested only (headless server, no client): Automagy, Forbidden Magic, Thaumic Exploration, Thaumic Horizons, Thaumic Tinkerer and Thaumic Energistics (with Applied Energistics 2) load and reach postInit with the bridge; add-on recipes: arcane 155/23, infusion 107/31, crucible 96/0 (written/skipped). Not bridged: infusion enchantment recipes (Thaumaturge has no infusion enchantments), `registerEntityTag`, infusion recipes with an NBT output, research gating of recipes and add-on book entries, wand caps, rods and foci of add-ons (Thaumaturge's foci are components of one focus item), golem cores and upgrades, wisp essence, crystal cluster blocks, `generateVisEffect`, the crafting-grid helper. Recipes whose inputs have no Thaumaturge item are skipped and listed by field name in the log (`Thaumcraft 4 skipped recipe input`). No client run. |
| Tinkers' Construct 1.7.10 | [Modern Foundry](https://www.curseforge.com/minecraft/mc-mods/modern-foundry) or [Neo Tinkers'](https://www.curseforge.com/minecraft/mc-mods/neotinkers) | The old mod is not run: no blocks, items or recipes of its own. Its classes stay available to add-ons, and the materials, melting, casting, alloys, fuels and material items that add-ons register through them are written as data for the installed mod. Content holders add-ons read (`TinkerSmeltery.moltenIronFluid`, `TinkerTools.toolRod`, the smeltery controller, the crafting stations, ...) hold the installed mod's objects before the add-ons' preInit (`compat/tinkers/TinkersStatics1710`, generic filler `LibraryStatics1710`); a molten fluid the installed mod lacks (tin, ardite, aluminum brass, ...) is the 1.7.10 fluid of that name, registered as the original did, and the smeltery's named fluid types (`FluidType.getFluidType("Iron")`) are registered for them. Holders with no single counterpart (`searedBlock`, `metalPattern` part casts, the `ToolCore` tools) stay null, so add-on code that needs them still fails (Mariculture's Titanium tool parts stop its Tinkers plugin in postInit). `bridges.tconstruct1710.enabled=false` turns the data export off. |

### Optional Tinkers stand-ins (trait and modifier code)

A legacy trait or modifier whose name the installed mod has no modifier for is plain Java in the add-on. Two optional native mods, built separately against Neo Tinkers' or Modern Foundry (one jar per native mod), run that code on the native tools: `tinkers_legacy_1122` registers the modifier module `tinkers_legacy_1122:legacy_trait` and `tinkers_legacy_1710` registers `tinkers_legacy_1710:legacy_modifier`. When one is installed, the export writes a native modifier `<stand-in>:<name>` with that module for each such trait (1.12.2) or add-on `ItemModifier` (1.7.10) and uses it in material traits and modifier recipes; without it those traits are left out (the summary line says so). The modules call `compat/tinkers/LegacyTraits1122` and `LegacyToolMods1710`, which convert the arguments and call the add-on's code:

| | 1.12.2 `ITrait` | 1.7.10 `ActiveToolMod` |
|---|---|---|
| Mapped | `damage`, `onHit`, `afterHit` (a miss is `afterHit` with `wasHit` false), `miningSpeed`, `afterBlockBreak`, `onToolDamage`, `onUpdate` | `baseAttackDamage` + `attackDamage`, `afterBlockBreak`, `damageTool` (cancels the damage), `updateTool` |
| Not mapped | `onArmorTick`, `beforeBlockBreak`, `blockHarvestDrops`, `isCriticalHit`, `knockBack`, `onBlock`, `onPlayerHurt`, `onToolHeal`, `onRepair`, `getAttributeModifiers`, tooltips | `beforeBlockBreak`, `knockback`, `doesCriticalHit`, `lateAttackEntity`; `ItemModifier.modify` (stat changes when applied) |

The legacy code sees a copy of the tool as a legacy stack whose tag names the trait and its level (1.12.2: root `Traits` and `Modifiers`; 1.7.10: the key in `InfiTool`); what it writes to that copy does not reach the native tool, and the 1.7.10 `ToolCore` argument is null. A call that throws is logged once per trait and hook. Not verified in a game client: the hooks have not been exercised with a real tool yet (server self tests only check that the modifiers load).


## Better Questing automatic conversion

With FTB Quests installed (bridge `betterquesting`, toggle `bridges.betterquesting.enabled`), the legacy Better Questing jar (and its bq_standard expansion) is not loaded. At server start, before FTB Quests loads its book, `compat/betterquesting/QuestBookBridge` converts `config/betterquesting/DefaultQuests.json` (format 2.0.0) into `config/ftbquests/quests` (chapters, `lang/en_us.snbt`) and, when needed, `kubejs/startup_scripts/legacyconnector_bq_task_groups.js` (OR task groups, ore-dictionary and dependency-only tasks, the same script as the offline tool). It is a Java port of `tools/compat/betterquesting/convert.py`; object IDs and slot layout are identical.

- Items resolve through the layer's registries at runtime: numeric 1.7.10 IDs (`id:2`), 1.7.10 names and 1.12.2 names. Stacks with NBT, wildcard damage and unknown IDs are unresolved: the task becomes a custom task and the reward a non-claimable placeholder, listed in `config/legacyconnector/betterquesting-unresolved.tsv`. Ore-dictionary tasks need the 1.7.10 ore dictionary (1.12.2 books keep them as custom tasks). Only overworld, nether and end location tasks map; other dimensions are gap rows. Unsupported task and reward types degrade the same way instead of aborting.
- Idempotent: `config/legacyconnector/betterquesting-conversion.json` records a hash of the source book and of every written file. An unchanged source does nothing; a changed source is converted again only if the written files are untouched. If you edited them, or quest files exist that the layer did not write, they are left alone and the new conversion is staged under `config/legacyconnector/betterquesting-staged/`.
- Saved progress (`QuestProgress.json`) and party data are not imported: that needs the legacy-player to FTB-team routing only the pack author knows (`tools/compat/betterquesting/import_progress.py`). Addons that call the Better Questing API are not supported while the bridge is on.
- Verified: unit tests with synthetic books (`QuestBookBridgeTest`) and every JSON field name the converter writes exists in the FTB Quests 2101.1.39 classes. Not verified in a running game: that FTB Quests loads the written book, and event ordering against FTB Quests' own load.

## Hardcore Questing Mode automatic conversion

With FTB Quests installed (bridge `HardcoreQuesting`, toggle `bridges.hqm.enabled`), the legacy Hardcore Questing Mode jar is not loaded (its blocks, items and the quest book item are gone; FTB Quests' book replaces it). At server start, before FTB Quests loads its book, `compat/hqm/HqmBridge` reads `config/hqm/quests.hqm` (HQM 4.x bit stream, file versions 17 to 22, `HqmBinaryReader`; when that file is absent, the JSON sets in `config/hqm/QuestFiles`, `HqmJsonReader`) and `HqmConverter` writes `config/ftbquests/quests/chapters/hqm_<set>.snbt` and `lang/en_us.snbt`. The ID scheme and file shapes are those of the Better Questing converter, and the same idempotence rules apply (`config/legacyconnector/hqm-conversion.json`; an edited or foreign book is left alone and the new conversion is staged in `config/legacyconnector/hqm-staged/`). With FTB Quests absent or `bridges.hqm.enabled=false` nothing here runs and HQM loads as a legacy mod.

| HQM | FTB Quests |
|---|---|
| quest set | chapter (`hqm_<n>`), description as subtitle |
| quest | quest at the same position (1 unit = 20 HQM pixels), big icon = size 1.5, icon, description, prerequisites as dependencies, "parents required" as `min_required_dependencies`, repeat as `repeat_cooldown` |
| detect, consume, consume QDS, craft items | one `item` task per required stack (consume sets `consume_items`; craft is approximated as holding the item; NBT is dropped, matching is by item type) or a `fluid` task |
| kill mobs | one `kill` task per mob (vanilla 1.7.10 mob names and modded `namespace.Name` ids that resolve to a registered entity) |
| location | one `location` task per place, a box of the radius (overworld, nether and end only) |
| death | `stat` task `minecraft:deaths` |
| rewards | `item` rewards; the reward choice list becomes a `choice` reward |
| reputations, reputation tasks, reputation rewards, quest triggers, option links, bags | not mapped: a custom task or a non-claimable placeholder reward and a row in `config/legacyconnector/hqm-unresolved.tsv` |

HQM runs the tasks of a quest in order; FTB Quests completes them in any order. Saved progress (`HardcoreQuesting/players.dat` in the world) is not imported: it is keyed by player name and team, which would need routing to FTB teams the converter cannot know. Items resolve through the layer's 1.7.10 registries at runtime; stacks that do not resolve become a custom task or a placeholder reward. Verified: unit tests with a synthetic bit-stream book (`HqmBridgeTest`) and the real quest book of a modpack parse and convert (226 quests, 8 sets); FTB Quests field names were checked against the 2101.1.39 classes. Not verified in a running game: that FTB Quests loads the written book, item resolution against real registries, and the event ordering against FTB Quests' own load.

## Migrated quest state

In a converted FTB book, reserve the long ID `0x0002000000000000 + legacyId` for each original, nonnegative Better Questing quest ID. For example, legacy ID 42 becomes `000200000000002A`. Other FTB IDs remain available for native content. The Java bridge exposes the reserved quests through `QuestingAPI.getAPI(ApiReference.QUEST_DB)`, including lookup by ID, sorted bulk lookup, prerequisites, unlocks, completion, and reward claims. Server-side setters record progress in the current member's FTB team. The native reward definition determines whether each claim belongs to one player or the whole team.

Pack authors must convert the book, its task and reward definitions, and historical team data separately. Addons that create custom factories, edit the legacy database or draw Better Questing screens require an implementation for the native book. The original Better Questing jar takes precedence when present. Set `bridges.betterquesting1122.enabled=false` to disable the migrated state bridge for a pack.

## Original 1.12.2 APIs alongside a native replacement

When an addon needs original Java classes that a native mod no longer ships, place a personal copy of the original Forge jar in `mods/1.12.2/api/`. If the native mod has a different ID, set `mods.alias.<legacy-id>=<native-id>` in `config/legacyconnector.properties`. The native provider must be installed and side-by-side libraries enabled. Keep the original jar out of the regular mod folders.

A 1.12.2 mod jar whose mod id a native mod of the pack already holds (the same mod, ported: Twilight Forest 1.12.2 beside Twilight Forest
1.21.1) is not run: it serves its 1.12.2 add-ons as the native mod's API library from where it is (loader `NativeSuccessorApis1122`,
switch `experimental.nativeApiLibraries`, on by default); the jar is not moved, renamed or written. With the switch `false` both copies are
left as they are and the log names the clash. Jars a library bridge replaces are left to the bridge, and `mods.nativeApi.exclude = id, id` keeps a jar running as a mod. The 1.12.2 Tinkers' Construct
and Mantle jars beside Modern Foundry or a modern Mantle also serve in place.

### Providers that take classes from your own copy (`legacy-classes.txt`)

A provider (a native mod that answers a legacy mod's API with another mod, `legacyconnector-legacy-api-for` in its `neoforge.mods.toml`) can
list in `META-INF/legacyconnector/legacy-classes.txt` the classes of the legacy mod that add-ons still link against and it does not
implement itself (one pattern per line; `*` stays inside one folder, `**` spans folders). The provider jar then holds only its own code. Put your
own copy of the legacy mod in `mods/<version>/api/`: each launch it is translated like any legacy jar (never loaded as a mod) and the listed
classes are added to a copy of the provider in the cache, which loads in place of the provider; the provider's own classes win over a listed
class of the same name (loader `LegacyApiDonors`). Without the copy the game shows a warning and the provider loads without those classes.
That jar is not used as an API library of its own. A copy of the legacy mod elsewhere in `mods` means the pack runs the real mod, and the
provider stays out. Example: `examples/thaumaturge-tc6-api` (Thaumcraft 6 API on Thaumaturge).

Legacy Connector extracts the classes under each original mod entry point's package into a local library. It relocates those classes and their 1.12.2 callers together. The native mod owns its original packages, resources and lifecycle. The extracted library contains no other original resources, service registrations, automatic subscribers or configuration registrations. The one exception is textures: the jar's `assets/<ns>/textures/**` are extracted to `.legacyconnector/api/assets/` and served as the bottom-most "API library textures" pack, because add-ons draw them (TAIGA's molten fluids and their buckets use `tconstruct:blocks/fluids/molten_metal`); a mod's own copy of the same texture wins. The library's object holders (`@GameRegistry.ObjectHolder` classes and fields) hold the native mod's blocks, items and effects of the
same name (`v1_12_2/bridge/ApiLibraryHolders1122`, run with every holder pass); a native version that renamed something names it in the
`id` rows of its `modern-names` table (`core/ModernNames`: Twilight Forest's `force_field` is `violet_force_field`, `frosty` is
`frosted`). A holder typed with the original mod's own class (`BlockTFPortal`) stays null. APIs that rely on the old mod's startup callbacks or register data in an old registry still need an adapter. For example, an original Mantle jar supplies Pulsar classes to Natura beside modern Mantle, while Tinkers material addons are read from the old material registry and written as native data (`FoundryTinkers1122`, see the Tinkers row above).

Twilight Forest 1.12.2 beside Twilight Forest 1.21.1 has such an adapter, for add-ons like Electroblob's Wizardry's Twilight Forest Spell
Pack (`transform/compat/TwilightForestApi1122`, runtime `compat/twilightforest/TwilightForestNative1122`; not with
`experimental.nativeApiLibraries = false`, where the add-on runs on the original Twilight Forest 1.12.2 jar):

- its proxy is a common proxy whose `spawnParticle` spawns the native particle of the same name on the client;
- `TFConfig.dimension.dimensionID` is the 1.12 id of the native dimension;
- its packet channel registers the mod's messages when it is made.

Not covered yet: its shield capability (`CapabilityList.SHIELDS` stays null), so the Spell Pack's Fortification gives no shields.

A library that keeps its content in plain static final `Block`/`Item` fields, filled by its own static initializer
(Farmer's Delight Legacy's `ModBlocks.RICH_SOIL`), would hand add-ons objects the game never registered: such a field holds the native
block or item of the object's registry name instead (or of the field's name under the library's id), when the native mod has one.

Farmer's Delight Legacy 1.12.2 beside Farmer's Delight 1.21.1 has an adapter for its add-ons (Twilight Delight Legacy;
`compat/farmersdelight/FarmersDelightNative1122`, from the generated data pack). What the add-ons register through the old API becomes
the native mod's data:

- cooking pot recipes (`CookingPotRecipeApi`) are `farmersdelight:cooking` recipes (ore dictionary ingredients as their tags, the serving
  container, cooking time and experience);
- cutting board recipes (`CuttingBoardRecipeApi`) are `farmersdelight:cutting` recipes; a knife recipe takes `c:tools/knife`, so every
  knife of the pack cuts it;
- blocks a heat source predicate accepts (`HeatSourceApi`, asked without a world) and the add-ons' stoves are in `farmersdelight:heat_sources`;
- items of the old mod's knife classes are in `c:tools/knife` and `farmersdelight:tools/knives`.

Recipes whose results are all the old mod's own items are left out (the native mod has its own). Not covered yet: knife hunting drops
(`HuntingDropRecipeApi`), and the add-ons' own blocks built on the old mod's classes (a Fiery Cooking Pot) still run the old code with
only the add-ons' recipes.

## Library decision order

A legacy library (any jar other legacy mods depend on) can clash with a native NeoForge 1.21.1 jar of the same mod id or with another legacy
version's copy. For every version the layer decides, in this order:

1. **Native bridge**: the library is re-implemented in the shim on top of the modern mod (Baubles to Curios, Waila to Jade, NEI to JEI, RF to NeoForge energy), or
   it is a 1.20.1 library of `libraries.tsv` whose native build is API compatible (Architectury, Curios, GeckoLib, Patchouli, Cloth Config, Resourceful Lib,
   Jade, ...): the legacy jar is skipped and its dependents link against the native build. Report: `native bridge: replaced by <id>`.
   **Automatic fallback for code-only libraries.** Whether a bridged library is *code only* is decided from the 1.20.1 jar (`LibraryState1201`): no use of
   `DeferredRegister`/`RegisterEvent`/`NewRegistryEvent`/`RegistryBuilder` or Architectury's registries, no network channels, no capabilities and no mixin config
   with mixin classes (a mixin patches vanilla, so two copies would both patch it; a config is recognised by its content, any name: `x.mixin.json`, `mixins.x.json`). The `libraries.tsv` flags `codeOnly` / `stateful` (4th column, next to `sideBySide`)
   override a wrong guess. When a code-only library's native build is installed, its 1.20.1 copy is in the pack and a mod that depends on it has references the native
   build does not have (`LibraryApiCheck1201`: class gone after the table renames, or method not declared on the native class or its supertypes, no call/member row
   for it, nor a JDK supertype's method such as `ordinal()`; fields and Forge-named descriptors are not judged), the planner runs the 1.20.1 copy as a unit (step 2) instead of leaving the references unresolved,
   and says so in the report line of the library (`side-by-side: ... Cloth Config API is code only (...) and the installed native build lacks references of x.jar (n, e.g. ...)`).
   A mod whose library copy is not in the pack gets the note `installing the 1.20.1 copy of the library lets this mod load`; judged for it are classes of the
   native build's packages to the fourth segment (`net/blay09/mods/balm` does not cover `net/blay09/mods/waystones`) or of a package named after the library
   (`net/darkhax/bookshelf/api`), never classes of a 1.20.1 jar of the pack (the mod's own, an add-on's). Stateful libraries (content, shared
   state) keep the bridge rows; the big ones only (GeckoLib, Architectury, Curios, Patchouli, Caelus, Citadel, Blueprint, Bookshelf, Create, Farmer's Delight, EMI, PlayerAnimator),
   small ones get the report note. Classification of the big ones: `docs/agent-notes/worker-g11-1201-2026-12-12.md`; run the detector with
   `loader/.../tools/LibraryState1201Report <jar>...`, and the whole fallback over a folder (detector verdicts, link-check misses per dependent, planner notes)
   with `./gradlew libraryFallbackSurvey1201 -PlegacyDir=<1.20.1 jars> -PnativeDir=<NeoForge 1.21.1 jars>`. Survey of 2026-12-13 (150 popular 1.20.1 mods from
   Modrinth, native builds of 30 libraries): the link check reported misses for 10 dependents, every sampled one a real API change of the native build (Architectury
   `render(..., DeltaTracker)`, Balm `registerCreativeModeTab` argument order, Puzzles Lib `ModConstructor.construct`, Xaero `getDimensionKey`, Moonlight and
   Rhino package moves); false positives were the absent-copy notes of 4 mods (their own or an add-on's classes in the author's namespace) and the code-only verdict
   of two mixin libraries whose configs are named `*.mixin.json` (Konkrete, FerriteCore), both fixed.
   **Nested copies.** The same happens to a library a 1.20.1 mod carries in its own jar-in-jar (`META-INF/jarjar/`) when a native build of all its mod ids is
   installed (top level or nested in a native mod): FML keeps one copy per mod id, the native one, so the nested 1.20.1 copy is normally dropped. When the
   enclosing mod references classes of its copy that the native build no longer has (`LibraryApiCheck1201` against the copy's classes, never a mod name list),
   the copy is kept and hosted side by side instead (`transform/NestedCopies1201`): its packages move under the relocation prefix, its mod id becomes
   `<id>_l1201` (its `jarjar/metadata.json` artifact gets the same suffix) and the enclosing mod's references link to it. Report:
   `Nested x.jar runs side by side as [...]: the installed native build lacks classes this mod uses (e.g. ...)`. Example: a 1.20.1 mod that bundles Infiniverse
   1.0 next to a native mod that bundles Infiniverse 2.0 (which dropped `UnregisterDimensionEvent`).
   **Only libraries run as a second copy.** A 1.20.1 jar that is not a library of the table (`libraries.tsv`) and whose native 1.21.1 build is installed
   is left out for that build: a mod hosted twice would put the same blocks, items and recipe types into the game twice. Its dependents link against the
   native build, and members that build lacks are reported as soft links. Report: `left out: the pack has this mod twice, ... Remove one of the two copies
   from the mods folder`, naming the content the copy has (`LibraryState1201.content`: registry use such as `DeferredRegister`, or files under `data/` or `assets/` other
   than `assets/<ns>/lang/`). `experimental.sideBySideLibraries.include` keeps a jar as a unit.
   **Add-ons are wired to the native build.** A 1.20.1 add-on of such a mod (or of any native library) names classes of the 1.20.1 API. A class the native
   build moved to another package of the same library, found by its simple name once under the same first three package segments, is relinked there
   (`NativeClasses1201.moved`; several candidates: no guess). A class the native build does not have becomes a soft-link stand-in like a missing
   Minecraft class (an interface the add-on's class implements is dropped from it, uses throw only when executed), and methods of native library
   classes are judged against the native jar. Report: `Native library API: N class(es) moved (relinked), M class(es) and K method(s) missing
   (stand-ins)`; executed stand-ins are counted in `legacyconnector-degraded.txt`. Members of a library class are judged by method only (fields stay unknown).
2. **Side by side** (`experimental.sideBySideLibraries`, default on): when the native API cannot be bridged (rows marked `sideBySide` in `libraries.tsv`,
   no table library carries the marker since 2026-12-13: Citadel did, but has mixins and entity data and is bridged to the native build now) or another legacy version holds the same mod id (CodeChickenLib for 1.7.10 and 1.12.2), the legacy copy runs as an isolated unit next to
   the other one. Report: `side-by-side: citadel loads as citadel_l1201 next to its other copy ..., packages [...] relocated under ...`.
3. **Skipped** with a report line (switch off, `exclude`, no packages to isolate, or the older rule "another file holds the same mod in a newer version" within one version).

An isolated unit has: a distinct FML mod id `<id>_l<version>` (mods.toml `modId`, `[[dependencies.<id>]]` headers, `@Mod` value, `@Mod.EventBusSubscriber(modid)`,
the dependents' dependency entries and `ModList.isLoaded("<id>")` calls); its Java packages relocated under `legacyconnector_relocated/sbs_<version>/` in the library
and in every mod of the same legacy version (class references, descriptors, annotation and string constants such as `Class.forName` and mixin targets, `META-INF/services`
files and their contents, access transformers, mixin config `package`/`plugin`); renamed mixin configs (`x_l1201.mixins.json`); and a unique translated jar name,
so module names never clash. Registry namespaces and `assets`/`data` stay the library's own (`citadel:` ids resolve for the dependents). When the native build of
the same mod is installed (a 1.20.1 copy next to its 1.21.1 build, kept for the translated add-ons that link against the 1.20.1 classes), the copy defers to it:
its mods.toml orders it after the native build; its deferred registers register only the entries an add-on put into them through the library's API and only
under ids the native build lacks (its own entries are the native build's); objects it built and never registered are dropped before the registry freeze; its
duplicate trigger, default-attribute and config registrations are skipped or renamed (`<name>_l1201.toml`); its `data/<id>/` and `assets/<id>/` files and its
mixins are left out (they would shadow or patch over the native build's); its saved data is kept under `<name>_l1201`; and its game-bus listeners (added in
code, or `@EventBusSubscriber` classes, whose annotation is removed at translation) are not registered (its game logic would run a second time against the
native build's objects). Its mod-bus work still runs. Copies of libraries without a native build keep all of that. One exception: when two legacy versions of one mod are
both hosted in full and the isolated older copy is of the 1.7.10 family (1.2.5 to 1.7.10), that copy registers its content under its unit id
(Tinkers' Construct 1.7.10 next to 1.12.2: `tconstruct_l1710:...`, the 1.12.2 copy keeps `tconstruct:...`). Both copies registered the same names
before, and the second registration of each was dropped. Those versions have no asset files named after registry ids, so nothing else moves; legacy
lookups by name (`GameRegistry.findItem("TConstruct", ...)`) are unchanged. A world that already holds the older copy's items under the shared
names reads them as the newer copy's. Report line: `side-by-side: ... its content registered as <id>_l1710:...`. Older versions (1.4.7 to 1.12.2) already relocate packages shared
with modern mods or another version through `CrossVersionPackages`; the unit adds the id isolation there. Per-library overrides: `experimental.sideBySideLibraries.include`/`.exclude`.
Implementation: `loader/.../SideBySide.java` (plan, relocation), `SideBySidePlanner.java` (decision), `Forge1201Transformer` (1.20.1 application).

## Items later vanilla added

Old mods added items their Minecraft lacked and modern vanilla now has (mutton, rabbit hide, prismarine shards, copper ingots, the 1.8
stones). Such a mod item stands for the vanilla item: its stacks are the vanilla item in the modern game, so every vanilla use (smoker and
campfire recipes, wolves, other mods' recipes and tags) takes it, and the vanilla item reads back to the mod's code as the mod's own item, so
its checks, recipes and trades still match. An item qualifies when its registry name (Beta: its translation key) is the name of a plain
modern vanilla item its version had no counterpart of ("raw"/"cooked" in either order, an "item" prefix allowed), and it is plain itself:
no subtypes, no damage, not a block, a food without a potion effect, and no methods of its own beyond looks, names, tooltips and eating.
Items with behaviour of their own stay the mod's. 1.2.5 to 1.7.10: `v1_7_10/bridge/VanillaEquivalents` (blocks: the 1.8 stones);
1.12.2: `v1_12_2/bridge/LaterVanilla1122`; Beta: `vb1_7_3/LaterVanillaB173`; shared rule `core/LaterVanillaItems`. 1.20.1 mods are modern
items already.

## Mods of different legacy versions together

Every legacy version runs on its own shim, so a 1.12.2 stack is a `legacyconnector.v1_12_2...ItemStack` and a 1.7.10 one a
`legacyconnector.v1_7_10...ItemStack`, both views of a modern stack. Mods of all versions (Beta 1.7.3, 1.2.5 to 1.7.10, 1.12.2, and 1.20.1
translated in place) meet through that modern object. One copy of a mod serves the mods of every version; nothing needs a second copy.

- **Calls into another version's classes.** A class only another version's jars hold is linked to as it is (`CrossVersionPackages` keeps
  shared packages apart). When the call's descriptor holds the caller's game types (stack, item, block, block state, world, entity, NBT
  compound, fluid stack, tile entity), the loader (`transform/CrossVersionCalls`) turns it into `invokedynamic`, linked at first call by
  `core.crossversion.CrossCalls`. The member is found by name, arity and convertible types. Each argument and the result go through
  `CrossVersion.convert`: to the modern object, then to the other version's view (or kept modern for a 1.20.1 mod). Class files older than
  Java 7 (most 1.7.10 mods) cannot hold `invokedynamic`; they get a generated static helper that hands the boxed arguments to
  `CrossCalls.invoke`. Constructor calls become factory calls. A class that extends or implements another version's class gets bridge
  methods with the other version's types, so the parent's calls reach its overrides, and its `super(...)` call converts its arguments.
  Calls whose descriptors hold no game types link unchanged. Each family registers its kinds of game object in `CrossVersion1710`,
  `CrossVersion1122` or `CrossVersionB173`.
- **Native 1.21.1 mods calling a hosted legacy library.** A native mod written for a library's 1.21.1 release finds the hosted 1.12.2 or
  1.7.10 jar's classes under the same names (legacy jars keep their package names), but every member that takes or returns a game
  object names the old version's class (`worksWith(World, BlockPos, EnumFacing)` where the 1.21.1 release has `worksWith(Level, BlockPos,
  Direction)`). While mods are discovered, `transform/NativeCrossCalls` lists the classes of native jars whose constant pool names a class
  only a hosted legacy jar holds (cached per jar in `.legacyconnector/cache/native-cross-calls.txt`); a Java coremod of the loader
  (`NativeCrossCallsCoreMod`) hands those classes, as they load, to the same rewrite as above with the modern game types as the caller's
  own: calls become `invokedynamic` linked by `CrossCalls`, and overrides of the hosted classes get bridges in the hosted shape. The
  modern types that convert are the ones both families register (stack, item, block, world, entity, player, NBT compound, fluid stack,
  block entity, position, vector, box, direction, resource location, effect, hit result; block state and hand on 1.12.2 only). Not
  covered: a library whose member names changed between the releases (the call fails at its first use, naming the member), subclasses of
  a rewritten native class, and values typed `Object` or as a collection. Jar-in-Jar jars of native mods are scanned too, two levels
  deep (a mod shipped as a thin jar around its real one). Some classes of a hosted jar are never matched: those in a package a native
  jar defines itself (its own copy of the API answers), those outside the package roots of the hosted jar's own mods (a bundled copy of
  another project's API, such as a ComputerCraft API inside a 1.12.2 jar: the native mod means that project's own release), and those
  the game's class path already holds. A native mod registers with a library in its common setup, which on the hosted mod comes after
  its postInit (legacy phases run in the last registry event): an API that closes registration at postInit (a driver registry) would
  refuse it. So a hosted mod whose classes native mods call runs its postInit and loadComplete later, in `InterModEnqueueEvent`'s work
  queue, after every mod's common setup (`core/LegacyLifecycle`; the loader names those mods in `legacyconnector.nativeCalled`). What
  such a mod registers in postInit then comes after the registries are frozen; it is left out and counted as `late_registration`.
  Switch: `legacyconnector.nativeCrossCalls=false`.
- **Loading screen.** The check below reads every legacy class once, so on a first launch, or after the mod set changes, the early
  loading window shows a bar, "Checking legacy mods across versions (n/total): file". Later launches use the cache and show no bar.
- **Which other-version mods count as loaded.** For each version, `transform/CrossVersionFit` checks every member its jars call on another
  version's classes: name, arity, static or not, inherited members included. A mod the version's code never links to, or names in a
  string (reflection: `Class.forName`, members looked up by name), stays absent: that use cannot be checked. If the version links to it and
  all of the members exist, that mod counts as loaded for the
  version: `Loader.isModLoaded`, `@Optional` and integrations run. If the API was rewritten between the versions, the mod stays absent
  for that version, as before, and the log names one missing member. A rewritten API needs an adapter in `compat/` that feeds the
  other version's registry (Tinkers' Construct 1.12.2 add-ons on 1.7.10 Tinkers is one, see `compat/tinkers/Tinkers1122On1710`). The
  result is cached in `.legacyconnector/cache/cross-version-fit.txt` and reaches the runtime as `legacyconnector.crossVersionMods`.
- **One ore dictionary.** Each version keeps its own lists, but `getOres`, `getOreIDs`, `getOreNames` and `doesOreNameExist` also answer
  with what the other versions registered (`core.crossversion.CrossOreDict`), converted, from the first registration on. The modern tags
  that registrations are exported to only exist once data packs load. Wildcard metadata stays wildcard.
- **Inter-mod messages.** An FMLInterModComms message to a mod of another version goes to that version's queue (`CrossImc`). NBT and
  stacks arrive as that version's types; strings, and 1.12.2 resource locations as text, arrive as strings. A message to a 1.20.1 mod
  goes through NeoForge's `InterModComms`. The other way, a 1.20.1 (or any NeoForge) mod sends with `InterModComms.sendTo("<legacy mod id>", ...)`.
  Legacy mods are NeoForge mods under their modern ids, so the message is queued for them, but their IMC phase ran during registration.
  At NeoForge's IMC phase `CrossImc.deliverModern` moves those messages to the legacy mod's own queue and dispatches a second IMC event
  with them, as FML did for messages sent after a mod's IMC phase (`LegacyPlatform.lateInterMod`).
  Both shims also carry FML's private IMC members under FML's names and signatures (`enqueueMessage(Object, String, IMCMessage)`,
  `enqueueStartupMessage`, `IMCMessage(String, Object)`, `IMCMessage.setSender`): mod APIs (the MineFactory Reloaded API copy many mods bundle)
  reach them by reflection to send a value of any type.
- **Reflection on the legacy API.** A `getDeclaredMethod`/`getMethod` lookup on a shim or synthesized class that finds nothing under the exact
  signature takes the only shim method of that name whose parameters accept the requested types; anything still missing is logged once per
  member ("A legacy mod looks up ... by reflection", logger `LegacyConnector/Reflection`), so every FML or Forge internal that mods reach
  by reflection shows up in the log, and the shim can then get it under its original name.
- **Repeated stack traces.** Legacy mods often catch an error in code that runs every tick and call `printStackTrace()` (a tile
  entity's update loop), which floods the log when the error repeats. The loader sends those calls to `ThrowableCompat`, which prints the
  same trace (exception class and top frames) in full three times, then one line at 10, 100, 1000... repeats with the count.
- **Sign text from structure generators (1.7.10).** Generators write `signText` straight after placing a sign and never mark it changed
  (the sign was the tile entity itself on 1.7.10). Sign views handed out during a generation step are written back to their modern signs
  when the outermost step ends; a sign without a level yet gets the text on the block entity alone.
- **Mod fences (1.7.10).** `BlockFence` has 1.7.10's fence shape for mods' fences that extend it: a post with a bar to each connected
  side, collision 1.5 blocks high, not opaque, render type 11, and connections to fence gates. Vanilla fences keep the modern shape.
- **Baubles' slot array.** `InventoryBaubles.stackList` mirrors the Curios slots when the inventory is made (`PlayerHandler` makes one
  per call); entries a mod replaces go to their slots on `markDirty` or `syncSlotToClients`.
- **1.20.1 advancements built in code.** `new Advancement(id, parent, display, rewards, criteria, requirements, telemetry)` builds the
  1.21.1 record in its holder (`AdvancementCompat.newAdvancement`).
- **Field of view.** `EntityRenderer.getFOVModifier` (1.7.10 and 1.12, which mods call by reflection) answers with the FOV the modern
  renderer projects the world with (`GameRenderer.getFov`: smoothed over ticks, the FOV Effects setting, NeoForge's FOV event). Mods that
  draw with a projection of their own (cloud layers, sky blocks) then stay in place against the terrain when the FOV changes.
- **Weather of their own.** Legacy mod dimensions (1.7.10 and 1.12.2) keep their own rain and thunder state and timers instead of
  mirroring the overworld's (`core/DimensionWeather`, attached to the dimension's `DerivedLevelData` by a mixin when the level loads;
  saved as `data/legacyconnector_weather.dat` in the dimension's folder). The level's own weather cycle runs on it, legacy world info
  writes in that dimension reach it, sleeping there clears it, and `/weather` run there sets it. A new dimension starts with the
  overworld's current weather. Config `dimensions.ownWeather` (on); off = vanilla's shared weather.
- **Mods' own game rules (1.7.10).** Rules a mod creates with `addGameRule` are shared by every dimension of the server, as 1.7.10's
  were. The modern `/gamerule` cannot reach them, so a mod's rule named after a vanilla one (`<prefix>_doWeatherCycle`, ...) also
  answers false while that vanilla rule is off: `/gamerule doWeatherCycle false` stops a mod's own weather cycle (seasonal rain
  events that set the overworld's rain on their own timer).
- **Derived world info (1.12.2).** `DerivedWorldInfo` ignores every write, as 1.12's did; a mod dimension's subclass no longer writes
  the overworld's weather and time.
- **Which legacy mods count as loaded.** The loader's list of legacy mods on disk names each jar's version family
  (`1.12.2:twilightforest`); `Loader.isModLoaded` of a family answers true for its own family's mods, bridged libraries and declared
  APIs, and a mod of another family only when its API links there (the cross-version fit). Before, a 1.12.2 jar or API library counted
  for 1.7.10 mods too: DragonAPI saw Twilight Forest 1.12.2 as its 1.7.10 version, read wood blocks that do not exist, and ChromatiCraft's
  progression classes failed to initialize.
- **/kill.** The modern command deals `genericKill` damage; legacy code sees it as `outOfWorld`, the damage 1.7.10's and 1.12's /kill
  dealt, so mods' damage guards (shields, death prevention) let it through as they did.
- **Clicks on blocks with parts.** Pipes, ducts and multiparts work out which part was clicked by tracing the player's ray again on the
  server (`RayTracer.retraceBlock` of CodeChickenLib, CoFH and their bundled copies), from the eye along `getLook`. The modern click packet
  carries the exact hit point but no rotation, so the server's rotation can lag behind the click and the retrace misses a thin duct arm or
  picks another part (a wrench that did nothing on a duct). While a legacy block's `onBlockActivated` or an item's `onItemUse`/`onItemUseFirst`
  runs, the clicking player's `getLook`/`getLookVec` point from the eye at the hit point the client sent (`core/ClickAim`; 1.7.10 and 1.12.2).

Switch: `legacyconnector.crossVersion=false` turns all of this off (other-version mods are absent again, calls are not rewritten).
Not covered: a value only reflection hands over (`Method.invoke` with the caller's types), collections of game objects (a `List<ItemStack>`
parameter passes the list as it is).

## Waila and NEI per legacy version

The bridged package roots are the same on every version (`mcp/mobius/waila/`, `codechicken/nei/`, `codechicken/lib/`, `baubles/`); a bridge
is on for a pack when Jade/JEI/Curios is installed and `bridges.<waila|nei|baubles>.enabled` is not `false` in `config/legacyconnector.properties`.

| Legacy version | Waila -> Jade | NEI -> JEI | Baubles -> Curios |
|---|---|---|---|
| 1.7.10 | `IMC "Waila" "register"` callbacks; head, body, tail and stack providers; NBT providers (server data synced through Jade); `TipList` as the tooltip list | recipe handlers, hidden items, catalysts (see below) | `baubles.api` |
| 1.6.4, 1.5.2, 1.4.7 | the 1.7.10 shim, plus `registerXProvider(provider, blockId)` by numeric id (`facade/.../IWailaRegistrar`) | the 1.7.10 shim plus the 1.6.4 `API.hideItem(int)` facade | resolved to the 1.7.10 shim when a mod uses it (no Baubles API existed on CurseForge before 1.7.10; no 1.4.7 / 1.5.2 / 1.6.4 mod of the test sets uses it) |
| 1.12.2 | `@WailaPlugin` / `IWailaPlugin.register(IWailaRegistrar)` (HWYLA 1.8 API incl. `ModuleRegistrar`, `ConfigHandler`, `ITaggedList`), block and entity providers, NBT providers | `IConfigureNEI` + `API.hideItem` (items hidden in JEI); recipe handlers do not exist on 1.12 NEI | capability API |

Multipart (FMP) providers, block decorators and custom tooltip renderers are accepted and ignored.

## Bridges at a glance

Two kinds of bridge exist. *Library bridges* replace an outdated legacy library by its modern equivalent (the table
above); *engine bridges* map a legacy system onto the 1.21 one it corresponds to. Status for 1.7.10:

**Implemented**

| Bridge | Legacy side | Modern side |
|---|---|---|
| Baubles → Curios | `baubles.api` | Curios slots |
| NEI → JEI | `codechicken.nei` | JEI categories and hidden items |
| JEI 1.12 → JEI | `mezz.jei.api` (1.12.2) | JEI categories, catalysts, click areas, hidden items |
| Waila → Jade | `mcp.mobius.waila.api` | Jade tooltips |
| Forestry 4 → Forestry CE | `forestry.api` (1.7.10) | species, effects, flowers, mutations, housings, machine recipes, fuels, backpacks ([details](#forestry-4--forestry-ce)) |
| Patchouli 1.12 → Patchouli | `vazkii.patchouli.api` | books, multiblocks, custom components ([details](#patchouli-books)) |
| CoFH RF → NeoForge Energy | `cofh.api.energy` | `IEnergyStorage` (1 RF = 1 FE) |
| Blocks and tile entities | `Block`, `TileEntity`, metadata | registered blocks and block entities, one per legacy block plus one per block subtype that has an item ([flattening](#block-subtypes-flattening)) |
| Items and ItemStacks | `Item`, `ItemStack` damage/NBT | one item per metadata subtype, `CUSTOM_DATA` NBT (a legacy tag written back after the stack's data changed elsewhere writes only the keys it changed, so a tag a mod held on to does not undo others' writes) |
| Recipes and smelting | `GameRegistry` / `CraftingManager` / `OreDictionary`, custom `IRecipe` classes (IC2, AE2, Blood Magic, Witchery ...) | data-pack recipes, tags; a custom recipe is a `legacyconnector:legacy_recipe` that matches and crafts through the legacy object |
| Entities | `Entity`, spawn/save/load, mob AI | entity types, spawns, saving |
| Fluids | Forge `Fluid` / containers, fluid blocks, buckets | fluid types; 1.12.2: source/flowing fluids held by the fluid blocks and buckets ([details](#1122-fluids)) |
| Villagers | `VillagerRegistry` ids, skins, trade handlers, village creation handlers | `minecraft:villager_<id>` professions (a vanilla villager with another job, so Jade names its mod "Minecraft"; named after the mod's skin file, e.g. "Wizard"), trades, clothes layer; some new unemployed villagers take a legacy profession; legacy village buildings are elements of the vanilla village house pools with their 1.7.10 share (see [World generation](World-Generation.md)) |
| GUIs and containers | `GuiHandler`, `Container` | menus and screens |
| Networking | FML `SimpleNetworkWrapper` / channels, tile update packets | NeoForge payloads; tile updates ride the block entity data packet (a mod's own `S35PacketUpdateTileEntity` subclass with its own wire format, such as a sync of only the changed fields, goes as its class and bytes and is rebuilt for the tile's `onDataPacket`) |
| Commands | `ICommand`, server command manager | Brigadier; arguments suggest what the command's `addTabCompletionOptions` (1.12.2: `getTabCompletions`) returns |
| Dimension physics | `WorldProvider` gravity, fall damage and sound attenuation (Galacticraft's `IGalacticraftWorldProvider`) | gravity attribute, fall damage multiplier, client sound volume per dimension |
| Chest loot | `ChestGenHooks.addItem` for dungeon, mineshaft, pyramid, stronghold, village and bonus chests | an extra pool on the matching vanilla chest loot table; chests that legacy structures fill from one of these categories get the matching modern loot table instead, so the pack's loot (and modern mods' loot modifiers) applies |
| Fishing loot | `FishingHooks` fish, junk and treasure entries (MineFactoryReloaded's junk) | a global loot modifier swaps a catch of the same category for a mod entry with its 1.7.10 weight share |
| Brewing | `Item.getPotionEffect` ingredients, `PotionHelper` potion values and requirements | one brewing recipe running 1.7.10's potion values: mod ingredients and mod-effect potions brew as in 1.7.10 (redstone, glowstone, gunpowder apply), vanilla potions stay vanilla, water breathing (pufferfish) is back |
| Biomes, world types, mod dimensions | `BiomeGenBase`, `GenLayer`, `WorldProvider` | data-driven biomes placed by climate (a TerraBlender region), legacy world types as their own biome source, `legacyconnector:dim_<id>` |
| World generation | `IWorldGenerator`, decorators | one placed feature per legacy generator (`<mod>:legacy_worldgen/<generator>`) and one per generator for the layer below y=0 (`<mod>:legacy_worldgen_deep/<generator>`), added by biome modifiers |
| Events | Forge/FML event buses | NeoForge event bus |
| Sounds, potions, creative tabs | `SoundHandler`, `Potion`, `CreativeTabs` | sound events ([details](#sounds)), effects, tabs |
| Stats and achievements | `StatList`, `AchievementList`, `StatBase.addStat` | general stats count in their modern counterparts, mod stats become custom stats named after their legacy key (OpenBlocks' bricks dropped); the stat file reads them back |
| Translations | `.lang` files, `LanguageRegistry`, `StatCollector`/`StringTranslate`/`I18n`, vanilla 1.7.10 keys (`tile.stone.name`) | converted `lang/<code>.json` files, a generated lang file, and legacy keys resolved on a miss of the modern language ([translations](#translations)) |
| Coremods that patch mods | `IClassTransformer` plugins | applied to mod classes before translation |
| Java 8 → 21 | reflection hacks, removed JDK classes | `ReflectionCompat`, `ResourceCompat`, JDK stand-ins |
| API drift between mods | a library method whose return type changed | relinked to the installed signature |

**In progress / partial**

| Bridge | State |
|---|---|
| Entity rendering, armour and held items | bridged (including the player renderer and its `RenderPlayerEvent`s, creeper and large chest models, flame and breaking particles), not verified in game for every mod |
| Block rendering (`ISimpleBlockRenderingHandler`, TESRs) | Handlers draw in the world (Tinkers' tables, AE2, AgriCraft crops), renderers can bind vanilla textures by their 1.7.10 names, blocks that colour themselves (leaves, grass, `colorMultiplier`) are biome tinted; a single-colour handler quad on a block face has 1.7.10's face shade divided out and gets modern shading and ambient occlusion (tinted blocks, OpenBlocks' elevators), other single colours get AO; per-vertex colour is still missing, some handlers (Tinkers' drying rack, barricades) still draw nothing |
| Dimension sky/fog/clouds | Implemented (see *Mod dimensions*); Twilight Forest's fog and Galacticraft's planets work, but the skies of other mods' dimensions are not all verified |
| Portal placement | Twilight Forest's portal works; other mods' portals are not verified |
| Coremods that patch Minecraft itself | 1.7.10, experimental: the hooks their transformers insert into the original classes are listed at translation time (`CoremodHookScan`, needs the 1.7.10 client jar) and called from the matching modern places (`CoremodSites`); places without a modern counterpart yet do nothing ([Coremods](Coremods.md); 1.12.2 and the pre-1.7 versions are replayed too). Without the jar: DragonAPI's recipe list and smelting hook and Fisk's hooks are handled one by one |
| Mods built for a different version of another mod | only return-type drift is relinked (Binnie's mods against Forestry 4.2.16 still fail) |
| 1.12.2 | alpha: most of the API mods use is implemented on both sides; see the status table and issue #64 |
| 1.20.1, 1.16.5, 1.2.5 bridges | planned, in that order |

## The One Probe 1.12 → Jade

The 1.12.2 TOP API (`mcjty.theoneprobe.api`, plus the `apiimpl`, `config` and `TheOneProbe` classes mods reach into) is re-implemented in the shim
(`legacyconnector/v1_12_2/mcjty/theoneprobe`); a TOP 1.12.2 jar is not loaded when Jade is installed (`bridges.theoneprobe1122.enabled`). A modern
TOP is left alone (the legacy providers reach Jade only; feeding a native TOP the same way is a possible follow-up).

- **Collection** (`compat/top/TopBridge1122`): the `getTheOneProbe` IMC callback (a `Function<ITheOneProbe, Void>`) is run after every legacy mod's postInit; direct
  `TheOneProbe.theOneProbeImp.registerProvider(...)` calls work at any time. Block, entity, config providers and display overrides are kept with the
  registering mod. The log prints "Ran N The One Probe callback(s): ... per mod (block+entity): ...".
- **Running** (`TopServer1122`): Jade asks the server for data when the player looks at a legacy block with a tile entity or a hosted entity; the server wraps
  player, world and state as legacy objects and runs, in TOP's order, the config providers, the display overrides, the block's own
  `IProbeInfoAccessor`/`IProbeInfoEntityAccessor`, then the providers. Sneaking gives `ProbeMode.EXTENDED`. A provider that throws is skipped and named once in the log.
- **Wire format** (`TopNode`): the tree (text, item, item label, progress bar, entity name, vertical/horizontal layouts) is saved into Jade's server data
  (capped at 96 nodes). The client (`compat/jade/LegacyJadeTop1122`) flattens layouts into lines (a horizontal layout is one line), resolves `{=x=}` style
  classes and `{*key*}` translations and draws text, small item icons and Jade progress bars.
- **Not drawn**: icons (`icon(...)`), custom `IElement`s and entity portraits (the name is shown); blocks without a tile entity get no data (Jade only asks
  tile entities). `DefaultProbeInfoProvider` is a no-op (Jade shows names, harvest info and tanks itself).

## Forestry 4 → Forestry CE

1.7.10 Forestry addons (Gendustry, Magic Bees, ...) are written against Forestry 4.x's `forestry.api`. With Forestry Community Edition
(3.0.0-alpha9) installed, the legacy Forestry jar is skipped and that API is re-implemented in the 1.7.10 shim (generated signatures from
`tools/gen_forestry_api_1710.py`, neutral bases from `tools/gen_forestry_bases_1710.py`) on top of the modern Forestry (runtime
`compat/forestry`). Every legacy manager class installs the bridge when first touched. `bridges.forestry.enabled=false` turns it off.

| Legacy | Becomes |
|---|---|
| Bee species (`IAlleleBeeSpecies`, branches) | Forestry CE bee species and genus data (`data/<mod>/bee_species`, `taxon`), generated; colours, products, specialties, climate, genome, lang. Species of a namespace a modern mod also uses (Magic Bees Modern) get a `legacy_` prefix |
| Mutations (`IBeeMutation`, conditions) | `forestry:bee_mutation` recipes with Forestry CE's conditions (temperature, humidity, biome tag, day/night, dates, block below); legacy custom conditions still apply for legacy callers |
| Effects, jubilance, flower types | Forestry CE registrations from the bridge's plugin (`LegacyForestryPlugin`); they run the legacy mod's own `doEffect`/`doFX`, `isJubilant` and flower rules |
| Bee items, genomes, housings | modern bee items; legacy genomes and `IBee`s are views of modern individuals; a legacy `IBeeHousing` runs Forestry CE's beekeeping logic (`createBeekeepingLogic`), modifiers and listeners both ways, errors as Forestry 4-named error states |
| Machine recipes (carpenter, centrifuge, squeezer and container, fermenter, moistener, still, fabricator and smelting) | Forestry CE recipes in the generated recipe pack (`data/legacyconnector/recipe/legacy_forestry/...`), Forestry 4 numbers (squeezer remnant percent becomes 0-1) |
| `FuelManager` | Forestry CE fuel data maps (fermenter, moistener, rainmaker, peat engine, biogas engine); bio generator fuels have no counterpart |
| Backpacks (`addBackpack`) | real Forestry CE backpacks (T1 normal, T2 woven, APIARIST naturalist) under the defining mod's namespace, tinted with the legacy colours |
| Apiarist armour (`IArmorApiarist`, helper) | Forestry CE's bee protection capability on legacy armour; the helper counts modern apiarist armour too |
| Tabs `tabApiculture`, ... | Forestry CE's creative tabs |
| Forestry 4 item names (`findItem("Forestry", ...)`, `Forestry:sturdyMachine` in recipes) | the Forestry CE items; a name with subtypes (`beeCombs`, `craftingMaterial`, `pollen`, ...) is one legacy item whose metas are the CE items in Forestry 4's order; subtypes CE dropped (pulsating dust, charged/omega drops) read as the first CE item of the name |
| Forestry 4 internals addons extend (`IApiary`, `IApiaryInventory`, `ApiaryBeeListener`, `BeeGenome.getSpecies`, `ItemInventory`, `ContainerItemInventory`, `GuiForestry`) | exact-class re-implementations in the shim (Magic Bees' magic apiary and effect ring); item inventories keep Forestry 4's NBT layout, `GuiForestry` draws only the background (no ledgers) |

Trees, butterflies, circuits and farms are not bridged (their managers stay null, as on a Forestry 4 install without those plugins).

## Legacy pack scripts as data

`core/scripts/LegacyScripts` reads a legacy pack's recipe scripts and turns their recipe statements into modern data: recipes and item tags
of the generated data pack, and a filter that leaves the recipes they removed out of the recipe list (`RecipeManagerEmulationMixin`).
No script engine runs and no extra mod is needed; the result is the same in single player and on a server, and `/reload` reads edited
scripts again.

| Folder | Language | Notes |
|---|---|---|
| `legacy-scripts/1.7.10/` (`*.zs`) | MineTweaker 3 ZenScript | items named as 1.7.10 names them |
| `legacy-scripts/1.12.2/` (`*.zs`) | CraftTweaker 4 ZenScript | skipped while the original CraftTweaker 4 runs them (see below) |
| `legacy-scripts/groovy/` (`*.groovy`) | GroovyScript | items named as 1.12.2 names them |

Translated statements: crafting (`recipes.addShaped`/`addShapedMirrored`/`addShapeless`, CraftTweaker 4 recipe names, GroovyScript
`crafting.addShaped`/`addShapeless` and the `shapedBuilder()`/`shapelessBuilder()` chains), crafting removals (by output, by recipe name,
`removeAll`), furnace (`furnace.addRecipe`, GroovyScript `furnace.add`, removal by output or input) and ore dictionary entries
(`<ore:x>.add/addAll/remove`, `ore('x').add`, `oreDict.add/remove`: the ore name's item tag). Values: variables (`val`, `var`, `def`),
`<mod:name:meta>`, `<ore:name>`, `item('mod:name', meta)`, `ore('name')`, `* count`, `a | b` alternatives, lists; matching modifiers
(`withTag`, `anyDamage`, `reuse`, ...) are read as the plain item. An item is looked up as the script's version names it, then as a
modern id, so a 1.7.10 script can name a modern mod's item and a modern version's id (Name-Mappings, "Modern versions' ids") works too.
`<mod:name:*>` means subtype 0. Mod handlers (`mods.*`), loops, functions and other statements are not recipe data the layer can
express: each is logged with its file and line (`LegacyConnector/Scripts`), and the rest of the file still applies.

Mods' own recipe files need no translation: Reika's custom recipe files (DragonAPI) and NTM's JSON recipe configs are read by the mods
themselves, and their item lookups by name (`GameRegistry.findItem`/`makeItemStack`, `Item.itemRegistry`, all `ItemBridge.byName`) fall through to modern items as well.

## CraftTweaker 4 scripts and LootTweaker

Legacy recipe callbacks can exchange items through `CraftTweakerMC.getItemStack` and `getIItemStack`. A Java
adapter can pass a CraftTweaker 21 stack's `getInternal()` to the shim's `CraftTweakerMC.fromModern` and wrap
`CraftTweakerMC.toModern(legacyStack)` with native `IItemStack.of`. This preserves native components when a
legacy add-on changes stack count or damage. Ore entries retain their dictionary name and can expose their item alternatives.

`CraftTweakerAPI.apply(IAction)` delegates to CraftTweaker 21 during a native script run. Calls from a Forge
lifecycle callback validate and run synchronously, as in 1.12.2. A rejected action logs `describeInvalid()`.
A dedicated-server check exercised Universal Tweaks' Thermal Expansion fertilizer conversion, AbyssalCraft
Integration's stack and ore conversions, and valid and rejected actions in both execution contexts.

Packs using the original `CraftTweakerAPI.registerClass`, `GlobalRegistry` or ZenScript compiler extensions can
run the original 1.12.2 compiler beside CraftTweaker 21. Keep the native CraftTweaker jar in `mods/`, place the
original CraftTweaker 4 jar in `mods/1.12.2/`, and set `bridges.crafttweaker1122.enabled=false` in
`config/legacyconnector.properties`. The original compiler runs its own lifecycle and loads the original add-on
registrations. It reads `legacy-scripts/1.12.2/` and writes `crafttweaker.log` in the game directory. Native
CraftTweaker reads `scripts/` and reports results in `logs/crafttweaker.log`. Activate each recipe in one folder
to avoid applying it twice. A pack running only the original mod continues to use its usual script directory.

A dedicated server with CraftTweaker 4.1.20.711 and 21.0.38 loaded ZenUtils 1.27.2, LootTweaker 0.4.1,
AbyssalCraft Integration 1.11.3, InWorldCrafting 1.2.0 and ContentTweaker 4.10.0 through their legacy lifecycles.
A 1.12 script resolved the iron-ingot bracket while a separate 1.21 script executed in the same run. Loot table
changes still require a drop test against the host loot pipeline.

In the 1.12.2 Forge shim, the network holder accepts a custom `NetworkChecker` and forwards compatibility queries,
including the remote mod versions and side. A dedicated-server test exercised LootTweaker's responses to matching,
absent and incompatible versions. The modern login protocol does not exchange the old Forge mod/version map.

## Patchouli books

With the modern Patchouli (NeoForge 1.21.1) installed, 1.12.2 mods' Patchouli books work through it and the 1.12 Patchouli jar is skipped
(`bridges.patchouli.enabled = false` loads the 1.12 jar instead; without the modern mod it loads as usual).

* **API** (`legacyconnector/v1_12_2/vazkii/patchouli/api`, implementation in `compat/patchouli`): `PatchouliAPI.instance` with `getBookStack`,
  `openBookGUI`, `setConfigFlag`/`getConfigFlag`, `registerMultiblock`/`getMultiblock`/`makeMultiblock`, the state matcher factories (1.12
  `IBlockState` and `Block` arguments become modern states), `registerTemplateAsBuiltin`, `serializeItemStack`/`deserializeItemStack` and
  the ingredient variants. Multiblocks and matchers are built when first used and registered with Patchouli once every mod's blocks exist
  (1.12 mods build them in preInit). `ICustomComponent` and `IComponentProcessor` implementations are also modern ones, so the class names in
  a book's json work; `@VariableHolder` string fields are filled from the page variables. The `BookEvent` classes exist but are not posted yet.
  Classes mods use that are not API (`vazkii.patchouli.client...`, `common...`) are not provided.
* **Books as resources.** 1.12 mods keep books in `assets/<mod>/patchouli_books/<book>/` (`book.json`, `<lang>/{categories,entries,templates}`).
  The modern Patchouli (1.20+) finds books by scanning each mod jar for `data/<mod>/patchouli_books/<book>/book.json` and requires
  `use_resource_pack: true`, with the contents in the resource packs (`assets/`), as in 1.12. So the loader writes the converted `book.json`
  into the translated jar's data folder (`PatchouliBookJson`, no registries needed) and stages the original folder under
  `legacyconnector_legacy/` (the originals stay in assets for the 1.12 Patchouli); the runtime writes the converted contents to the generated
  client resource pack when it is built (`PatchouliBooks`, unit tested; `PatchouliBooks1122` supplies the ids from the registries):
  items `mod:item:meta` become the flattened item (`mod:item_3`), also in icons, `spotlight` pages and template components; multiblock
  `mapping` blocks go through the state bridge (`mod:block[meta=3]`); `crafting` recipe names become the id of the data-pack recipe the
  layer generated (`mod:name_code`); `smelting` pages (1.12 names the input item) become recipe pages of the generated furnace
  recipe, or a `spotlight` of the input when there is none; page types get `patchouli:`; template pages and includes get the book's
  namespace; template component types get `patchouli:` (the modern reader drops unknown types, which left every template page blank);
  `advancement` locks are kept for vanilla advancements and for the mod advancements the layer converted (see [1.12.2 advancements](#1122-advancements));
  a lock on any other advancement would hide the entry for good and is dropped; values 1.12 processors return are read as modern ids (stacks are
  serialized with the modern item id, renamed vanilla entities such as `zombie_pigman` get their modern name); resource ids are lower-cased;
  `creative_tab` maps the 1.12 tab names to modern tabs (an unknown tab is dropped).
* **The book item.** `getBookStack("mod:book")` returns the modern guide book stack with its `patchouli:book` component, wrapped for legacy
  code (the `patchouli:guide_book` item is visible in the legacy item registry, so 1.12 recipes and loot that name it work, and a stack with
  the 1.12 NBT tag `patchouli:book` becomes the modern book stack and back).
* **Other legacy versions.** The loader bridge (`LibraryBridges`: `Bridge("patchouli", "vazkii/patchouli/api/", "patchouli", "patchouli")`,
  `bridges.patchouli.enabled`, skipping the legacy Patchouli jar) does not depend on the Minecraft version: it applies to every legacy version
  that is or will be added. Patchouli exists for 1.12.2 and for 1.14 to 1.20; the 1.20.1, 1.19.2, 1.18.2 and 1.16.5 layers are in-place remaps
  onto NeoForge 1.21.1, so their `PatchouliAPI.get()` calls resolve against the real modern API directly and only the books need converting.
  Each version adds one `BookConverter` (interface and registry `BookConverter.BY_VERSION`, with a unit test): 1.12.2 is the table above; for
  1.14 to 1.20 the files are already in `data/` with the modern structure, and the converter has to turn `mod:item{nbt}` stacks into
  `mod:item[components]`, move the contents to the resource pack (`use_resource_pack`), and map renamed fields (`extend`, multiblock `pattern`
  keys, `advancement`/`flag`). No converter is registered for them yet because those layers do not exist.

## 1.7.10 fluids in the world

A 1.7.10 fluid block stays a legacy block in the world (its modern fluid exists for tanks, stacks and buckets), so the engine's fluid physics
do not see it. `LegacyBlockCore.entityInside` gives entities in it the motion 1.7.10 gave every block of the water or lava material,
whatever mod made it: drag 0.8 in water and 0.5 in lava, a fall of 0.02 per tick instead of the normal one, a lift of 0.04 while jumping,
the block's own flow (`velocityToAddToEntity`, scaled 0.014 as `handleMaterialAcceleration` did), no fall damage, fire put out in water,
fire and damage in lava. It runs once per entity per tick, skips flying players and water-material plants (those hold vanilla water already),
and other liquid materials get no motion, as in 1.7.10. Swimming poses, the underwater fog and drowning are not emulated.

## Waterlogging of legacy blocks

1.7.10 had no waterlogging. A legacy block whose vanilla base class waterlogs in 1.21 (stairs, half slabs, fences, walls, panes and bars,
ladders, trapdoors, signs, chests, ender chests, leaves; `LegacyWaterlogging.waterloggable`) gets a waterloggable host
(`LegacyWaterloggedBlockAdapter`, `LegacyWaterloggedEntityBlockAdapter`: the vanilla `waterlogged` property, buckets and flowing water
through `SimpleWaterloggedBlock`). Legacy tracks waterlog through their rail host (1.7.10 and 1.12.2, `gen_block_hosts.py`). Every other
legacy block keeps a plain host, which flowing water washes away. Legacy writes (`World.setBlock`, `setBlockMetadataWithNotify`) set the
property from the water source at the position, so a metadata change keeps the water and a generator's stairs in the sea are waterlogged,
as modern structures place them. Blockstate files key variants by `meta` only, which matches the waterlogged states too.

## 1.12.2 fluids

`FluidBridge1122` registers every Forge 1.12.2 `Fluid` the way a 1.21.1 mod adds a fluid. Each one gets a `FluidType` (density, viscosity
as swim speed, temperature, luminosity, gaseous fluids are not swimmable, fill/empty sounds, the legacy name; on the client
`client/Fluids1122` gives it the legacy still/flowing/overlay textures, added to the block atlas, and its colour). A fluid whose block is a
fluid block (`BlockFluidClassic`, `BlockFluidFinite`, any `BlockFluidBase`, or a mod's `BlockLiquid`) gets a source and a flowing
`BaseFlowingFluid` (`<mod>:<fluid>`, `<mod>:flowing_<fluid>`), and its block (`Legacy1122FluidBlock`) holds their states: level 0 is the
source, other levels are flowing states with the level scaled to 1-8 (`quantaPerBlock`; finite fluids by their quanta). So the fluid renderer
draws it in the block's legacy render layer (the block model is not drawn), entities swim and are pushed through vanilla code, and worldgen
lakes placed with the fluid block are fluids too. The legacy block still flows by its own `updateTick` (the modern fluid never ticks or
spreads), so `canDisplace`, `displaceIfPossible`, `onEntityCollision` effects, mixing in `neighborChanged` and `drain`/`place` keep running.
A fluid with a block or a universal bucket (`FluidRegistry.addBucketForFluid`) gets a bucket: the mod's own `ItemBucket(fluidBlock)` when
it has one, else a generated `BucketItem` `<mod>:<fluid>_bucket` (NeoForge's fluid container model: the vanilla bucket with the fluid's
texture and colour; in the Tools tab). The empty vanilla bucket picks a source up through the legacy `drain` (`BucketPickup`); a filled bucket
places the legacy block at level 0. Legacy code sees the generated bucket as Forge's universal bucket with the fluid in its tag (Forge's
format), so `FluidUtil.getFilledBucket`, `UniversalBucket.getFilledBucket(ForgeModContainer.getInstance().universalBucket, fluid)` and
`FluidBucketWrapper` work even in preInit, before the modern bucket exists, and recipes using that stack get the modern bucket. The buckets
have NeoForge's fluid item capability (tanks and pipes fill and empty them). Not mapped: a fluid block that is neither `BlockFluidBase` nor
`BlockLiquid` (a bare `IFluidBlock`) and a `BlockLiquid` of no registered Forge fluid stay plain legacy blocks; gases render like liquids
(the modern fluid renderer has no upward fluids).

## 1.12.2 advancements

1.12 mods ship advancements as `assets/<mod>/advancements/**.json` (read from the mod's jar); the modern game reads `data/<mod>/advancement/**.json` in
another format. `Advancements1122` converts every file when the data pack is built (item subtypes, entity types, recipes and biomes need the
registries) and serves the result from the bottom data pack, so world data packs replace or remove them like any mod's advancement; the
conversion rules are `AdvancementConverter1122` (pure JSON, unit tested). The server logs `1.12.2 advancements of mod jars: N converted ...` and,
once started, `1.12.2 advancements loaded by the server: X of N`.

- **Display:** icon `{item, data}` becomes `{id}` of the flattened item (an unknown item shows a barrier), title/description text components,
  `frame`, `background`, `hidden`, `show_toast`, `announce_to_chat` and `parent` carry over (mod advancements whose parent does not exist become roots).
- **Rewards:** `experience`, `recipes` (ids of the generated data pack recipes, `mod:name_code`) and `loot`; `function` is dropped (logged).
- **Vanilla triggers** become the modern conditions (`items` with `data` become the list of the item's flattened subtypes): `inventory_changed`,
  `consume_item`, `enchanted_item`, `item_durability_changed`, `used_totem`, `filled_bucket`, `placed_block`, `enter_block`, `recipe_unlocked`, `tick`,
  `location` (biome, dimension, position, vanilla structures), `changed_dimension`, `effects_changed`, `player_killed_entity`, `entity_killed_player`,
  `player_hurt_entity`, `entity_hurt_player`, `tame_animal`, `bred_animals`, `summoned_entity`, `villager_trade`, `cured_zombie_villager`,
  `construct_beacon`, `brewed_potion`, `levitation`, `nether_travel`, `impossible`. Entity predicates become `entity_properties` conditions.
  What cannot be expressed (an entity, item or block the layer did not register, a structure of a mod's own world generator, a trigger 1.21 does
  not have) makes that criterion `minecraft:impossible` and is listed in the log once per kind; NBT and damage-type conditions are dropped.
- **Triggers of mods** (`CriteriaTriggers.register(new MyTrigger())`): the criterion becomes `legacyconnector:legacy` carrying the original conditions;
  when a player's advancements start listening, the mod's own `ICriterionTrigger.deserializeInstance` parses them and its `addListener` gets a
  legacy listener whose `grantCriterion` awards the criterion. Mods keep firing their triggers from code as in 1.12.
- **Code:** `AdvancementManager.getAdvancement`, `EntityPlayerMP.getAdvancements().grantCriterion/revokeCriterion/getProgress` are views over the
  modern server's.
- **Not done:** 1.12 `.mcfunction` rewards, `killing_blow` and damage-type conditions, item/entity NBT conditions.

## 1.7.10 and 1.11.2 achievements

1.7.10 mods' achievements (`new Achievement(...).registerStat()`) and `AchievementPage`s are written to the generated data pack as advancements
(`Achievements1710`): each page is a tab (a generated root named after the page; achievements of no page, or hung off vanilla ones, are in a
"Legacy achievements" tab), parents are kept, the icon is the achievement's item, title and description are the achievement's translation keys.
The criterion is `impossible` and is awarded from `EntityPlayer.addStat` when legacy code earns the achievement (and at login for those already
recorded), so the advancements screen shows what the legacy record says. Earning one shows the vanilla advancement toast and chat line, with
1.7.10's wording: the toast says "Achievement get!" (`AdvancementToastAchievementMixin`) and chat says "%s has just earned the achievement %s"
(`AdvancementAnnouncementAchievementMixin`, with a fallback text for clients without the layer). The tab roots unlock silently. Vanilla
achievements earned by legacy code add nothing: the game's own advancements stand for them.

1.11.2 mods (hosted on the 1.12.2 shim, which has the 1.11.2 achievement API: `Achievement`, `AchievementList` with its UPPER_CASE tree,
`AchievementPage`) go through the same generator and player record (`Achievements1112`, one advancement namespace for both versions); see
[Legacy 1.11.2](Legacy-1.11.2.md).

## Possible book bridges

Other book systems that could be shown as modern Patchouli books by a generic converter (not implemented; the effort is for a generic
conversion of the content into `book.json` + entries, not a per-mod fix):

| Legacy book system | Modern equivalent | Effort |
|---|---|---|
| Guide-API (1.7.10 and 1.12 `amerifrance.guideapi`) | Patchouli (or the Guide-API port) | Medium: books are registered in code (`IGuideBook`, categories, entries, pages of text/recipes/images); a generic walk of the registered structure could write Patchouli categories and entries |
| Thaumonomicon (Thaumcraft 4/6 research) | none (progression system, not a book) | High: research has prerequisites, aspects and a puzzle UI; only a read-only entry list is realistic |
| Lexica Botania (Botania 1.7.10 lexicon) | Botania's own Patchouli book | Low for the book itself (modern Botania ships it), but the legacy lexicon is mod-internal; only entry text could be exported |
| Tinkers' Construct manual (1.7.10 and 1.12) | Tinkers' Construct's modern Patchouli-style manual | Medium: pages are an in-jar XML and a custom page renderer; text/image/recipe pages map, interactive ones do not |
| Forestry and Mystcraft books | none | Forestry's handbook is not a book system; Mystcraft's notebooks are items holding data, not documentation |
| NEI handbook / Waila-style help | JEI | Already covered by the NEI bridge |

## NEI → JEI recipe categories

Every `TemplateRecipeHandler` a mod registers through its `NEI*Config` plugin becomes one JEI category
(`<mod>:nei_<handler class>`, 166 pixels wide like NEI's recipe area; 65 high, or 130 for handlers that show one
recipe a page). Its title is the handler's `getRecipeName()` (translated when it is a key); its icon and catalysts are the
machines that run it: the stacks registered with NEI's `API.addRecipeCatalyst`, else the mod's block or item whose name best
matches the title and the handler's class name, else the mod's block whose tile entity class is named for the title ("Arcane
Infusion": the Runic Matrix, `TileInfusionMatrix`; the title's last word counts double), else the vanilla machine of the `crafting`/`smelting`/`brewing` ids. `<mod>` (the
mod JEI names) is the machine's mod, else the mod whose jar holds the handler, else the mod most of its results come from. Its recipes are the ones the handler lists for its overlay id and the ids of its transfer rectangles; JEI's
"recipes / uses of this item" ask the handler with `loadCraftingRecipes("item", stack)` / `loadUsageRecipes("item", stack)`, as
NEI did. Each recipe keeps the handler instance that loaded it and its index there, and JEI's `draw` runs the handler's own
`drawBackground(i)` and `drawForeground(i)` (which calls `drawExtras(i)`) inside the legacy GUI render context, at NEI's origin
(where the handler's `PositionedStack`s are). So whatever the handler draws appears: the machine picture, fuel/energy/fluid
gauges, progress bars, temperatures, text. `TemplateRecipeHandler` implements NEI's defaults (`drawBackground`: region
(5, 11, 166x65) of `getGuiTexture()`; `drawForeground`: rebinds it, then `drawExtras`; `drawProgressBar` in its eight
directions); `cycleticks` follows the clock, so progress bars animate. A handler whose drawing throws is logged once.

A mod with three or more crafting tables of its own (The Lord of the Rings' faction tables) gets one category for all of them in EMI,
`<mod>:nei_tables`, titled "<mod name> Crafting", with every table as a workstation; each recipe shows the table it is made at (cycling
through them when several tables share a list) in a slot under its result.

Texture names: `getGuiTexture()` is a legacy location string. Domain-qualified names (`witchery:textures/gui/distiller.png`)
map like any legacy texture. Reika's handlers return class path files (`/Reika/RotaryCraft/Textures/GUI/blastfurngui.png`) and
bind them through DragonAPI's `ReikaTextureHelper` (raw GL ids, see [Rendering](Rendering.md)); if such a name reaches the texture
manager anyway (`new ResourceLocation("/Reika/...")`) it is read from the mods' class path with its original case and
registered once as `legacyconnector:classpath/<path>` (a missing file gets the missing texture once, never a lookup per frame).

Fluid slots: NEI had none (handlers drew tanks themselves). A cached recipe of the layer's own handlers can implement
`NeiBridge.FluidSlots` to add fluid inputs and outputs (legacy `FluidStack` or 1.4.7-1.5.2 `LiquidStack`, via
`NeiBridge.fluidSlot`); JEI indexes them, so "uses" of a fluid find the recipe.

Mods without an NEI plugin whose machine recipes are plain lists get small handlers under `compat/mods` (keyed by the mod's
classes, read by reflection, inert without the mod): BuildCraft 1.4.7-1.6.4 Assembly Table and Refinery, Railcraft 1.4.7 Rock
Crusher and Rolling Machine, Forestry 1.4.7-1.5.2 Carpenter, Squeezer, Centrifuge, Fermenter, Still, Bottler, Moistener and
Thermionic Fabricator.

Vanilla recipes while mods load: 1.7.10's `CraftingManager.getRecipeList()` held the vanilla recipes from the start and mods derive from
them in their load phases (Thermal Expansion's sawmill tries a crafting grid on every `logWood` stack for its planks). Before a server's
recipe manager exists the list serves the vanilla pack's shaped and shapeless recipes, read from the game's own data pack with tag
ingredients expanded from the pack's tag files (`core/ModernCrafting`, `VanillaRecipes1710`); smelting is seeded the same way
(`core/ModernSmelting`). Once a server runs the recipe manager answers (modern mods' and data packs' recipes too).

Fluid gauges in legacy GUIs: JEI looks up uses and recipes of what is under the mouse. For a legacy container screen the layer answers with
the fluid of a CoFH GUI gauge (`compat/cofh/CofhGuiTanks`, read by reflection) and with the stack an NEI object handler names for the spot
(`compat/jei/LegacyGuiIngredients`); slots stay JEI's own.

Crafting stations: a legacy block whose tile entity looks recipes up in the crafting manager (`CraftingManager.findMatchingRecipe`,
or `getRecipeList()` plus `IRecipe.matches`, in the tile class, its superclasses or nested classes) is a catalyst of JEI's crafting
category, so its "uses" list every crafting recipe (BuildCraft's Autocrafting Table and Advanced Crafting Table). Found from the
bytecode, then confirmed per subtype by creating that subtype's tile entity (`v1_7_10/bridge/CraftingStations`).

Mods' own crafting tables: a mod with a special workbench often copied vanilla's crafting manager: a class with a list of `IRecipe`s,
a `(InventoryCrafting, World) -> ItemStack` lookup and a `getRecipeList()` or static list (Shadow World's Shadow Workbench, 5x5). Many
never had an NEI handler. `compat/nei/LegacyCraftingManagers` finds such classes in the mod jars (bytecode, among classes whose name
holds "craft", "recipe" or "manager"), reads the list through the manager's getter, instance or static field, and registers an NEI
handler for it, so it becomes a JEI or EMI category like any NEI handler (titled after the class: "Shadow Crafting"; catalyst: the mod's
block whose name matches best). The grid is as big as the biggest recipe (3x3 drawn from the crafting table's picture, up to 7x7
built from its slot, arrow and result frame). Recipes of any class are read: the vanilla and ore dictionary ones, and a mod's own class
by its fields (int width/height and a cell array: shaped; a list: shapeless). Skipped: vanilla's own list, and a manager an NEI
handler of the mod already names (its class in the handler's constant pool). A table that also crafts everything the game's table does
copies vanilla's recipes into its own list (Shadow World copies all of them): recipes with the result and ingredients of a crafting
table recipe are left out of the category, which keeps the table's own.
A recipe holder keeps several tables in one class: static `IRecipe` lists, one per table, and a static lookup that is handed one of
them (`(List, InventoryCrafting, World) -> ItemStack`; LOTR has one list per faction's crafting table). Each list's table is the mod's
block named after the field: by its shown name, or by its registry id, which often keeps the field's name when the shown name does not
("highElvenRecipes": `highelvencraftingtable`, shown as "Lindon Crafting Table"; ids without separators match by containment; words
such as "crafting" and "table" don't identify a table). A list no block is named after is not a table's (a lookup list for another
mechanic) and shows nothing. Every recipe shows once: the recipes only one table crafts are that table's category, titled as the game
names it; recipes several tables share (the same shape, cells and result) are a category of their own with all of those tables as its
machines (EMI's bottom row), titled after those tables and their common name ("Haradric, Umbaric & Gulfen Crafting Tables").
Machine matching of every NEI handler also looks at items a mod keeps out of its creative tabs (by registry id), and at every subtype
of every item: NEI's item list is filled from each item's `getSubItems` for its own creative tabs (and the null tab), so the machines of
a multi-block item (Mariculture's Sifter, Vat, Crucible Furnace, casters) are found by their own names. A name that is still an
untranslated key (`tile.x.name`) matches by its registry path's words instead. A table's copies of the game's recipes are matched with
the ore dictionary entries that were still empty when the copy was made as wildcards, so they are left out too.

Furnace-style machines: a mod without NEI handlers may keep a machine's recipes like vanilla's smelting list: a class with its own static
instance (or a static getter of itself), a `Map` and an `(ItemStack) -> ItemStack` lookup (Eternal Frost's Ice Oven and Frosted Furnace).
`compat/nei/LegacyMachineRecipes` reads the maps (key: stack, item or block, also `meta -> result` maps; vanilla's smelting list is
skipped) and shows them in furnace layout, one category per machine (titled after the class: "Frozen Furnace Recipes" -> the block that
matches), with the recipes several machines share in one category listing all of them. Mods that register NEI handlers of their own
are skipped (their handlers already show them).

Handlers that list everything only for an id nothing names (NEI reached them through single-item lookups): when the overlay and
transfer-rectangle ids list nothing, the string constants the handler's `loadCraftingRecipes(String, Object...)` compares against
are tried (not "item", "liquid", "fluid", "fuel").
`-PneiDump` on `runServerSubTest` logs each handler's recipe count, fluid recipes, catalysts and the crafting stations ("NEI DUMP").

## Creative listing of 1.4.7 to 1.6.4 mods

A 1.4.7 to 1.6.4 block or item has a creative tab only when the mod called `setCreativeTab`. RedPower 2's world blocks (ores, rubber
wood, leaves, sapling) set none and list their stacks through the Forge hook `Block.addCreativeItems(ArrayList)` (or `getSubBlocks`),
which NEI and the search list read; no tab did. The modern creative screen and JEI only show what a tab lists, so those items existed but
could not be found. Rule (`CreativeTabBridge.registerUnlistedTabs`): for mods of source version 1.4.7, 1.5.2 or 1.6.4, an item with
no tab whose block or item class (the mod's own, below the shim base) declares `addCreativeItems`, `getSubBlocks` or `getSubItems` joins
a tab `legacyconnector:unlisted_<mod>` named after its mod, with exactly the stacks that listing returns. Items without such a listing
(multiblock parents, technical blocks) stay hidden, as in the original. The mod's own `addCreativeItems` is called directly when
it declares one (shim `BlockFlower` is 1.7.10's coloured flower and would list nine vanilla subtypes for RedPower's plants block).

## Block subtypes (flattening)

A 1.7.10 block has 16 metadata values, and its item usually lists some of them as subtypes (wool colours, Chisel variants,
machine types). Legacy Connector registers one modern block per legacy block with the metadata as a `meta` property, and one
modern item per subtype (see "Subtype ids" below). Modern code takes a block item's block and places or compares its
default state (EvilCraft's display stand per planks item, Rechiseled, Cyclops Core's `BlockHelpers`, framed and copycat
blocks), so with one block every subtype came out as metadata 0 (EvilCraft even made duplicate creative tab stacks, see
`CreativeTabDuplicateMixin`). As in the 1.13 flattening, each subtype now has a block of its own
(`v1_7_10/bridge/BlockFlattening1710`, config `blocks.flattenSubtypes`, default on):

- For every metadata value `N > 0` that a subtype item places (`ItemBlock.getMetadata(damage)`), a *member* block
  (the subtype's id, `mod:name_N` before naming) is registered once all legacy mods have loaded. It is the same legacy block (a `LegacyBlockAdapter` with the
  base block's properties and behaviour) whose default state is metadata `N`. The subtype item's `BlockItem.getBlock()`,
  `Item.byBlock` and the member's `asItem()` point at each other, the member is named after its subtype, and it gets the
  mineable/tool tier tags of its own metadata.
- A member also holds the metadata values the block drops as that subtype (`damageDropped`): a birch log rotated to
  metadata 5, 9 or 13 stays in `name_1`. Its `meta` property only has those values (a single value: no property). Metadata
  without an item of its own stays in the base block `mod:name`, which keeps its id and all 16 values. Each legacy block
  gains at most 16 block states however many subtypes it has.
- Legacy code sees no difference: `World.getBlock`/`getBlockMetadata` read any member, `setBlock`/`setBlockMetadata`
  write the member that owns the metadata. A metadata change that moves the state to another member of the same legacy
  block is not a new block: no `breakBlock`/`onBlockAdded`, the tile entity stays (the host block entity type accepts
  every member), scheduled ticks and block events queued for the legacy block still run (`ServerLevelBlockFamilyMixin`) and the
  client keeps its block entity (`LevelChunkBlockFamilyMixin`). `LegacyBlockAdapter.metaOf(state)` reads the metadata of
  any member; `LegacyBlockAdapter.META` is only the base block's property.
- Models: a member's blockstate file points at the base block's per-metadata models (`block/name_mN`).
- Saved worlds hold `mod:name[meta=N]` base states. When a chunk loads, states whose metadata a member owns now are moved
  into it, in place (same legacy block and metadata, tile entity kept). With `blocks.flattenSubtypes = false` the members are
  still registered, nothing points at them, and the same conversion moves their states back into the base block: switching
  either way loses no block.

### 1.12.2: ore blocks split by their block tags

A 1.12.2 block is one modern block with a `meta` property (`Legacy1122Block.META`). A block tag names a whole block, so a block that holds
ores of several metals, grounds or mining levels cannot have exact block tags: Thermal Foundation's `ore` (copper, tin, silver, lead, aluminum,
nickel, platinum, iridium, mithril) could only be in `c:ores`, not in `c:ores/copper`. After postInit (`SubtypeBlocks1122.register`, before the
deepslate variants) every plain legacy block (no tile entity, no fluid) that has an ItemBlock and ore dictionary `ore*` entries is checked, from its
own data only: for each stack metadata the key is its `c:ores/<metal>` tags, its ground (`OreHost`: stone, sand, gravel, netherrack, end stone),
and the harvest tool and level of its state. When the keys differ the block is split into one modern block per group of equal keys:

- The group of the first subtype stays the original block `mod:name`; every other group is `mod:name_<lowest stack metadata of the group>`
  (a `SubtypeBlock1122`: the same legacy block behind it, the same `meta` property with the same values, the same `getStateFromMeta`/`getMetaFromState`,
  drops, pick block, hardness, sounds). Items are unchanged (`mod:name`, `mod:name_1`, ...); an item places the block that holds its metadata
  (`Legacy1122BlockItem.getPlacementState`), `Item.byBlock` of each block is its first subtype item. Blockstate files of the other blocks are copies of the
  original's (`TwinOreAssets1122`).
- `StatesBridge1122.toModern` sends a legacy state to the block that holds its metadata (`SubtypeBlocks1122.canonical`), so world generation by
  metadata, `World.setBlockState` and `getBlockState` of a legacy mod see no difference; `toLegacy` already reads `META` from any `Legacy1122Block`.
- Block tags (`ToolTags1122`) are computed per block from its own subtypes: `c:ores`, `c:ores/<metal>`, `c:ores_in_ground/<ground>`, `mineable/<tool>` and the
  `needs_*_tool` tier. Thermal Foundation's nine metals and five fluid ores (oil sand, oil shale, destabilized redstone, energized netherrack, resonant
  end stone) each get their own tags. Item tags were already exact per subtype.
- Deepslate variants (`TwinOres1122`): the variant of the original block keeps its id and items; each other block with stone ores gets
  `mod:name_N_deepslate` (blocks only; the items stay the variant's). A variant of the original block none of whose stone ores is in the original
  (`compat`: Thermal's `ore_fluid_deepslate`, since oil sand is not a stone ore) only exists for old saves and carries no tags.
- Saved worlds: the original block (and the original's deepslate variant) keeps all sixteen values, so a chunk saved before the split loads as before.
  `SubtypeBlocks1122.normalize` (on `ChunkEvent.Load`) moves its states whose metadata another block holds now into that block, in place (palette check first,
  no block updates; these blocks have no tile entity). Nothing is lost whichever order mods and saves were made in; a split that is not done (an id is taken,
  two groups place the same block metadata) leaves the block as it was.
- Not split: blocks with tile entities or fluids, and blocks without ore dictionary `ore*` entries (their per-subtype tags are not told apart). Blocks that
  differ only in a tool tag but are no ores keep one block.
- Not flattened: blocks whose items all place metadata 0 (the subtype lives in the tile entity), deepslate ore twins (one
  twin per legacy block, all metadata), and a member id another block already has (that subtype stays in the base block).

Subtype ids: every subtype item and member block is named after itself, never `<base>_<number>` when anything names it
(`core/NameMappings.subtype`). Candidates in order: its English name when that differs from damage 0's; else its display name
(`getItemStackDisplayName`, formatting dropped) when that differs, for mods that put a colour or tier in front of one shared name key;
its name key when that differs from damage 0's; then `<base>_<own name>`. The first one that is not the base's id and not taken wins
(Artifice's `bucket` subtypes are `fuel_bucket`, `creosote_bucket`, `bitumen_bucket`). The numbered id (`bucket_1`) stays an alias, so
saved worlds, recipes and commands that use it still resolve. Only a subtype nothing tells apart keeps the number.
Some mods can only name a subtype once they have fully loaded (RotaryCraft builds machine names from its own item tables, others from the
entity list or a language file their own loader reads), so it is registered under its number first. Once every mod has loaded, and again
when a world starts (the client's languages are loaded then), the layer asks every numbered subtype for its name and keeps the answers in
`config/legacyconnector/learned-names.txt` (`core/LearnedNames`, English only): from the next start on those subtypes have their names, the number
an alias. Names a mod built from an error ("Invalid item: java.lang...Exception") are never used. Every subtype name is kept in that file (a cache, read
before asking the mod), so an id stays the same on every start, even one where the mod cannot name the subtype. 1.12.2 subtypes are named
the same way (`ItemBridge1122.subtypeId`, English name from the generated translations). Two unregistered 1.6.4 blocks or items with the same
name get the class name as suffix (`_v2` only when that is taken too).

1.12.2 is not flattened yet: there an `ItemBlock` is one modern item (no per-subtype items), so the flattening would first
need per-subtype block items.

## What vanilla objects hold (1.7.10)

`Blocks.*`, `Items.*` and the vanilla renderers are shells over the modern game, but mods read their 1.7.10 fields and cast
them to 1.7.10 classes, so each shell holds what 1.7.10's constructor stored, for every vanilla object of a kind (not only
the one a mod was seen reading):

- **Block constructor fields:** each vanilla stair holds its full block and metadata (`BlockStairs.field_150149_b`/`field_150151_M`:
  oak stairs = planks 0, quartz stairs = quartz block, ...), double slabs are `isFullBlock`, the sticky piston `isSticky`, the
  powered repeater and comparator `isRepeaterPowered` (`VanillaBlockFieldsTest`).
- **Block items:** every vanilla block item is the 1.7.10 item class (`ItemMultiTexture` with its name table for dirt, planks,
  saplings, sand, logs, flowers, stone bricks, walls, quartz; `ItemCloth` for the dyed blocks; `ItemSlab`, `ItemLeaves`,
  `ItemColored`, `ItemLilyPad`, `ItemDoublePlant`, `ItemAnvilBlock`, `ItemPiston`, `ItemSnow`), so a mod that casts
  `Item.getItemFromBlock(Blocks.red_flower)` or edits its name array works.
- **Icon fields of vanilla slots:** after the icon stitch, the object in each vanilla slot (the shell, or a mod's block that
  replaced it) gets vanilla's icons in the icon fields of its vanilla class that are still empty (leaves, logs, planks,
  sandstone, flowers); arrays a mod filled are kept.
- **Entity renderers:** `RenderManager.entityRenderMap` answers 1.7.10's renderer for every vanilla entity class (all mobs,
  projectiles, items, XP orbs, paintings, leash knots, falling blocks, TNT, lightning); a mod reading one to draw, wrap or
  subclass never gets null. They draw only for mod entities that extend a vanilla one; vanilla entities keep their modern
  renderers.
- **Resource packs:** a pack the player chose is a `FileResourcePack` when it came from a zip and a `FolderResourcePack` when
  it came from a folder (built-in and server packs are a plain `AbstractResourcePack`), all served from the modern pack with
  1.7.10 paths mapped; the same holds for 1.12.2's repository.
- **Block queries:** a vanilla block whose shim class does not answer a query itself answers it from the modern block at the
  position, the way 1.7.10's own class did: collision boxes (every box of the shape: fences, stairs, the end portal frame;
  none for air, liquids, fire), outline and bounds (ray traces and selection of doors, cake, cocoa), passability
  (`getBlocksMovement`: open doors, water but not lava), power source, comparator output, placement and survival
  (`canPlaceBlockAt`, `canBlockStay`) and piston mobility. Drops come from the modern loot table (`getDrops`), and the
  1.7.10 drop methods of the vanilla classes (glowstone dust, melon slices, gravel's flint, no drop for fire or packed ice)
  answer vanilla's values too. `tools/dev/scan_vanilla_overrides.py .` lists the queries 1.7.10's vanilla classes override
  that neither the shim class nor this rule answers. Left: redstone ore's and tripwire's entity callbacks (the modern blocks run
  them natively for every entity) and the cake's item-render bounds (the cake item is a flat icon).
- **What 1.7.10's registration gave each object:** a vanilla block shell takes 1.7.10's own values: hardness, resistance, light, opacity,
  slipperiness, step sound, material, creative tab, neighbour brightness, random ticks, and per metadata the map colour, dropped item
  and damage, and the usual quantity. A vanilla item takes its creative tab, 3D rendering, enchantability and rarity per metadata.
  None of these are guessed from the modern block (before, every shell sounded like stone, rails were plants, ice was not slippery and
  no vanilla object had a tab). The values come from `vanilla-objects.tsv`, written by the vanilla oracle (Development, "Vanilla
  oracle"). Stack sizes, durability and subtypes stay the modern item's, because its stacks live in modern inventories. Blocks 1.7.10
  did not have derive their values from the modern block as before.
- **Stairs:** as in 1.7.10, a mod's stairs hand resistance, walking, clicks, activation, ticks, placement, breaking, brightness
  and map colour to their model block, and keep the model's explosion resistance. Vanilla stairs act natively.
- **Containers, potions, listings:** a modern block entity with faces (`WorldlyContainer`: brewing stands, shulker boxes, other
  mods' machines) is an `ISidedInventory` with its own face rules; a mod's brewing stand subclass keeps 1.7.10's. Vanilla
  potions are instant where the modern effect is (instant health and harm) and act in `performEffect`/`affectEntity` through
  the modern effect. The potion item lists 1.7.10's brewing values and the spawn egg its vanilla eggs (`getSubItems`).
- **Mobs:** a vanilla animal's view answers `canMateWith` with the modern animal's rules. A mod's mob that extends a vanilla mob and
  keeps its drops drops that mob's modern loot table, as 1.7.10 dropped the vanilla mob's items.
- **Spectators:** 1.7.10 had no spectator mode, so legacy code sees a spectator as creative (`capabilities.isCreativeMode`,
  `ItemInWorldManager`, `PlayerControllerMP`): mods spare creative players their hazards (cold, heat, a dimension's curse).

## Mods' tracks (1.7.10, 1.12.2)

A block of a class extending `BlockRailBase` (Railcraft's, LOTR's and other mods' tracks) is a real 1.21 rail: its host is
`LegacyRailBlockAdapter`, a `BaseRailBlock` in `minecraft:rails` (block and item tag), so minecarts, minecart items, dispensers, mob pathing,
vanilla rails next to it and other mods see a rail. It keeps everything else of a hosted legacy block (its own placement, shape solving, drops,
tile entity and rendering: the host forwards to the same `LegacyBlockCore` as every other legacy block, and falls back to `Block`'s own behaviour,
never the vanilla rail's). The legacy track answers as the rail (`LegacyRails`): the shape a cart follows is Forge's `getBasicRailMetadata`
(it may depend on the cart: switch tracks), with the top speed (`getRailMaxSpeed`), the pass callback (`onMinecartPass`: boosters, detectors,
launchers), `isFlexibleRail` and `canMakeSlopes`. 1.7.10's track metadata 0-9 is `RailShape`'s order (bit 8: the powered flag of tracks that
cannot curve, which take no curve here either); the state's `shape` property follows the metadata, and a shape vanilla's rail logic gives
the track (a vanilla rail connecting to it) is written back to the metadata.

**Host classes.** Java gives a class one superclass, so the logic of a hosted 1.7.10 block lives in `LegacyBlockCore`, and its two host classes,
`LegacyPlainBlockAdapter` (a `Block`) and `LegacyRailBlockAdapter` (a `BaseRailBlock`), with their tile-entity twins `LegacyEntityBlockAdapter` and
`LegacyEntityRailBlockAdapter` (both `LegacyEntityHost`), forward to it every method the core marks `@HostOverride`. `LegacyBlockAdapter` is the
interface all of them share (`block()` is the host as a block). The two hosts and `LegacyBlockHostBase` are generated: after changing a
`@HostOverride` method of the core run `py -3 tools/dev/gen_block_hosts.py` (`LegacyBlockHostsTest` fails until then).

**Registry swaps.** A host is bound to its legacy block, not built into it: 1.7.10 add-ons extended another mod's block by writing their own
block object (usually an instance of a subclass) into the registry's raw tables, and the game then ran the new object everywhere. Each core
holds its legacy block and a `LegacyBlockCore.Binding`: what that block's class overrides (harvest, ray trace, bounds, collision, light,
explosions, ...) and the shapes cached from it, immutable and replaced in one write. `LegacyBlockCore` keeps the cores of each legacy block
(base, flattened members, deepslate twin). A write that puts another object at a name or id one already holds is a swap: the id map's
object -> id and id -> object tables (`ObjectIntIdentityMap.field_148749_a`, `field_148748_b`), the registry's object -> name view
(`RegistryNamespaced.field_148758_b`, `forcePut` included), `putObject` and `addObject` over an existing name. `RegistryNamespaced.recordSwap`
then calls `BlockBridge.adoptModBlock`, which rebinds every core of the original (a new `Binding` read from the replacement's class, cached
shapes and answers dropped), points the name, id, modern-block, per-state and lookup-slot tables at the replacement, makes the original's item
block place it (`ItemBridge.adoptBlock`) and writes what the replacement's constructor set (hardness, sound, light, ...) into the modern block;
after the registries are frozen (add-ons swap in postInit) it also rebuilds the states' shape caches. The modern block, its states, its id
and its item stay the same, so worlds are unaffected. A replacement of an unrelated class is adopted the same way; what the modern block's kind
fixed at registration stays (a tile entity on a host without block entities, a rail, the material's properties) and is logged with the swap.
A replacement that registered a modern block of its own stays a name/id alias. The log line names the block, both classes and the mod that
swapped (`RegistrySwapRebindTest`; the fixture add-on `LegacyTestSwap` swaps `LegacyTest:machine` in postInit).

**Swaps of the numeric-id versions (1.2.5 to 1.6.4).** These mods replaced a block through `Block.blocksList`: they cleared the id
(`blocksList[id] = null`) and constructed their own block on it (Timber's logs, ChiselRetro's carvable stone; an offline scan of the 1.2.5 to 1.6.4
corpora found only this form in mods), more rarely they stored a block object there. The id table (`Ids`) sees the first at the replacement's id
claim and the second when it compares `blocksList` with itself (`Ids.reconcileBlocks`, after postInit), and reports both to `BlockSwaps164`. The
replacement takes the replaced block's place when its mod registers it (`BlockBridge.register` then registers no block of its own) or, if it is
never registered, after postInit: a vanilla block lends it its name, id and world reads (`adoptVanilla`), another mod's block its hosts
(`adoptModBlock`, as above). A block constructed on an id that is taken without being cleared is no replacement (1.6.4 threw; here it moves to a
free id and the conflict is logged) (`NumericIdBlockSwapTest`).

**Item swaps.** Items are swapped the same way in every version. Each modern item of a legacy item (a variant, an item block, a deepslate ore's
item) forwards through a `LegacyItemBinding`: the legacy item and what its class overrides (name, rarity, book enchanting, record use), replaced in
one write. A 1.7.10 write of another item object over a mod's item (the same registry tables and calls as for blocks) and, in 1.2.5 to 1.6.4, an
item constructed on an id its mod cleared in `Item.itemsList` or stored there (BuildCraft 1.4.7 puts its own ItemBlock in place of the one its
block got; `Ids.reconcileItems`, `ItemSwaps164`) call `ItemBridge.adoptModItem`: every modern item of the original is rebound, the name, id,
block and lookup tables answer the replacement, and variants found later run it too. The modern items, their ids and every stack stay. The
replacement's own properties (stack size, durability, attack and armor modifiers from its `getAttributeModifiers`) become the modern items'
default components: through `ModifyDefaultComponentsEvent` for a swap while mods load (legacy postInit runs before NeoForge builds them), and
for a later one (loadComplete, a postInit deferred for native callers, in game) by rebuilding the item's defaults as
`Item.modifyDefaultComponentsFrom` does (access transformer on `Item.components`). Stacks made before a late swap keep the old defaults in their
own component map, so the adapters answer stack size and durability from the item's current defaults (`getMaxStackSize`/`getMaxDamage` of
`IItemExtension`) and `ItemBridge.onAttributeModifiers` (`ItemAttributeModifierEvent`) gives them the current modifiers. One thing stays: whether
such an old stack wears by damage, which `ItemStack.isDamageableItem` reads from the stack's own map (logged with the swap when it differs). A
vanilla item replaced on its id stays `VanillaReplacements`' case (its recipes make the replacement) (`ItemSwapRebindTest`, `NumericIdItemSwapTest`).

**Beta 1.7.3.** ModLoader mods replace a block the same two ways through `Block.BLOCKS`. Mods load before the bridge registers anything
(`BridgeB173.registerAll` runs after `ModsLoaded()`), so the block that holds an id then is the one that becomes the modern block and the replaced
one is left out (`BridgeB173.holdsItsId`, `BlockSwapB173Test`); a replaced vanilla block stays the vanilla modern block, and mods' reads of the id
answer the replacement. Constructing on a taken id throws, as in Beta. A replacement made after registration (in game) is not followed; no mod
in the Beta corpus makes one (SinglePlayerCommands only clears ids at run time).

**Not waterlogged.** `BaseRailBlock` is a `SimpleWaterloggedBlock`, whose methods read a `waterlogged` property that legacy tracks do not have
(water flowing onto a track threw). The rail hosts answer for it instead: flowing water and dispensed fluids wash the track away and drop it, as
legacy fluids did (lava without a drop), a player's bucket pours beside it, and an empty bucket takes nothing from it.

**1.12.2.** The same, with the 1.12.2 names: a block of a class extending the 1.12.2 `BlockRailBase` is hosted by `Legacy1122RailBlock` (with tile
entities: `Legacy1122EntityRailBlock`), in `minecraft:rails` (block and item tag, `ToolTags1122`); every other block by `Legacy1122PlainBlock`
(`Legacy1122EntityBlock`, `Legacy1122FluidBlock` and the deepslate ore twin `TwinOreBlock1122` extend it). The logic is `Legacy1122BlockCore`;
`Legacy1122Block`, the type all hosts share, is an interface (`block()` is the host as a block, `stateForMeta(meta)` a state of a metadata value
with its rail shape in line: use it rather than `setValue(META, ...)`), `Legacy1122EntityHost` the one of hosts with tile entities. The hosts and
`Legacy1122BlockHostBase` come from the same generator (`Legacy1122BlockHostsTest`). The rail answers are `Legacy1122Rails`: the shape a cart
follows is the track's own Forge `getRailDirection(world, pos, state, cart)` (its `EnumRailDirection`, whose order is `RailShape`'s), with
`getRailMaxSpeed`, `onMinecartPass`, `isFlexibleRail` and `canMakeSlopes`; tracks that cannot curve are the ones built with `isPowered`. A 1.12
track keeps its shape in its own state property (`getShapeProperty()`), packed into the metadata by its own `getMetaFromState`: the modern state's
`shape` follows the shape of the metadata's legacy state, and a shape vanilla's rail logic gives the track is written back through the track's state
(`withProperty(getShapeProperty(), ...)`, other properties such as powered kept) when its property and metadata can hold it. Block ids, the
`meta` property and saved states are unchanged; a state saved before tracks were rails takes its `shape` from the metadata at its next shape
update (carts follow the legacy shape meanwhile).

A 1.12 mod's own minecart (hosted by `EntityHost1122`; a track mod may also swap every vanilla cart for its own on spawn) runs 1.12.2's
Forge-patched rail physics from the shim's `EntityMinecart`, as 1.7.10 mod carts run 1.7.10's: `onUpdate` (gravity, rail or derailed movement,
turning, picking up mobs, cart pushes, `MinecartUpdateEvent`), `moveAlongTrack` (slopes, rider push, golden rail brake and boost,
`onMinecartPass`), `moveMinecartOnRail` capped by `getMaxSpeed()` (the rail's `getRailMaxSpeed`, then `getCurrentCartSpeedCapOnRail`, 1.2 at
most), drag (0.96, 0.997 with a rider), Forge's air speed/drag settings and the cart-to-cart collision. Each step is a method the mod's cart may
override; `MATRIX` (the rail shapes' end points) is public, since mods' own `moveAlongTrack` reads it. A vanilla rail answers by its modern shape,
a mod's track through its own hooks. Views of game carts keep the modern cart's physics.

## Late block properties and mod fluids (1.7.10)

- A block of the water material that is no fluid block (underwater plants, corals) holds a water source, as a waterlogged block does
  (`LegacyBlockCore.getFluidState`; the 1.12.2 host does the same). 1.7.10's flowing water never entered a block of its own material and
  entities swam in it; the modern fluid washes out every block that does not block motion and drops it, so each such plant a generator placed in
  the sea came loose when the water beside it updated: thousands of item entities after a few minutes of exploring the oceans, until the server
  froze.
- Some mods register a block inside `setBlockName` (in a base class) and only then call `setStepSound`, `setHardness`,
  `setResistance`, `setLightLevel` or `setTickRandomly`. The modern block is built at registration, so after preInit and after
  postInit `LegacyBlockCore.refreshAll` writes the late values into the block, its properties and its states (the log
  counts the blocks it changed).
- A mod fluid block has no modern fluid state. A bucket's `FillBucketEvent` is asked with 1.7.10's trace (`World.rayTraceBlocks`,
  which stops on a legacy source block), and an empty bucket that no handler took fills from `FluidContainerRegistry` (the
  filled container the fluid's mod registered for the bucket), draining the block through `IFluidBlock` when it is one.

## Common tags for legacy content (1.7.10, 1.12.2 and the versions on the 1.7.10 shim)

Besides the ore dictionary tags (`c:ingots/...`, `c:ores/...`) and the tool/enchantable tags of "Mining tags", the generated data pack lists legacy content in the
tags other mods read (`tags.common.enabled`, default on; names checked against NeoForge 21.1.268 `Tags` and vanilla 1.21.1). Only facts the legacy objects carry are used; no mod names.

| Tag | Registry | Legacy fact |
|---|---|---|
| `c:bosses`, `c:capturing_not_supported`, `c:teleporting_not_supported` | entity type | 1.7.10 `IBossDisplayData`; 1.12.2 `isNonBoss() == false` (mob catchers and teleport items refuse them) |
| `minecraft:undead` / `arthropod` / `illager` | entity type | `getCreatureAttribute()` of a class that declares it (asked on an allocated instance, no constructor run). The vanilla tags that include them (`sensitive_to_smite`, `inverted_healing_and_harm`, `ignores_poison_and_regen`, `can_breathe_under_water`, `sensitive_to_bane_of_arthropods`) follow by NeoForge's own tag nesting |
| `minecraft:aquatic`, `minecraft:can_breathe_under_water` | entity type | `EntityWaterMob` subclass; `canBreatheUnderwater()` for the second |
| `c:foods` | item | every `ItemFood` (and the foods of the ore dictionary lists below) |
| `c:foods/fruit`, `vegetable`, `berry`, `raw_meat`, `cooked_meat`, `raw_fish`, `cooked_fish`, `bread`, `cookie`, `dough`, `soup`, `candy`, `pie` | item | ore dictionary names `listAllfruit`, `listAllveggie`, `listAllmeatraw`, `listAllporkcooked`, `listAllfishraw`, `foodBread`, ... (added next to the private tag recipes keep using, so no recipe starts to accept vanilla items); wolf-favourite meat that a smelting recipe turns into another food is raw and cooked meat |
| `c:tools/shear`, `bow`, `ranged_weapon`, `fishing_rod`, `igniter`, `melee_weapon`, `mining_tool`, `shield` | item | `ItemShears`, `ItemBow`, `ItemFishingRod`, `ItemFlintAndSteel`, `ItemSword`/`ItemAxe`, `ItemPickaxe`, `ItemShield` (1.12.2) (`c:tools` and `c:armors` include the vanilla `minecraft:swords`... and `*_armor` tags the layer already fills) |
| `c:buckets`, `c:buckets/milk` | item | `ItemBucket`, the universal bucket (1.12.2), `FluidContainerRegistry` buckets (1.7.10) |
| `c:gaseous`, `c:milk`, `c:honey`, `c:experience` | fluid | `Fluid.isGaseous()`; the conventional names `milk`, `honey`, `xpjuice`/`experience` |

Mod fluids are never put in `minecraft:water`/`lava` by this (1.12.2 does that for fluids of the water/lava material, see "1.12.2 fluids"). Tag files from
several writers are merged (`core/tags/TagFiles`). Dump the membership on a headless server with `tools/dev/server-scripts/common-tags-dump.js`.

## Legacy commands and permission nodes as NeoForge permissions

Each legacy command (1.7.10 `ICommand`, 1.12.2 `ICommand`) and each 1.12.2 `PermissionAPI.registerNode` node is also a NeoForge `PermissionNode<Boolean>`
(`permissions.native.enabled`, default on): `<modid>.command.<name>` for commands, the 1.12.2 node string for nodes (`ftbutilities.claims.modify` is mod
`ftbutilities`). A permission mod (LuckPerms, FTB Ranks) can then grant or deny them. The node's default is the legacy answer (the command's own
`canCommandSenderUseCommand` / `checkPermission`, the `DefaultPermissionLevel` of a node), so with NeoForge's default handler the result is what it was. Only real
players are asked: the console, command blocks and fake players keep the legacy check.

Timing: NeoForge gathers nodes in `handleServerStarting`, before the legacy mods' `serverStarting` handlers register their commands. A node cannot be added later,
so a command registered after the gathering keeps the legacy check in that run and is remembered in `.legacyconnector/permission-nodes.txt`; the next start gathers it as a
node. Nodes registered in mod init (all 1.12.2 `registerNode` calls, commands registered at init) are native from the first start. A 1.12.2 mod that installs its own
`IPermissionHandler` keeps it (its nodes stay its own). `-Dlegacyconnector.permissionSelfTest=1` logs a self test (operator and player against a level-2 and a level-0 node).

## Better Combat weapon data

`compat.betterCombatWeapons` (default on): one `data/<namespace>/weapon_attributes/<item>.json` per legacy weapon item, `{"parent": "bettercombat:sword"}` (or `axe`,
`pickaxe`) by legacy class (`ItemSword`, `ItemAxe`, `ItemPickaxe`; subclasses inherit; an item that is a sword only by enchantability is not a weapon). Format, path and
preset names are those of Better Combat's 1.21.1 branch (README "Weapon Attributes"; presets in `data/bettercombat/weapon_attributes`: no preset exists for hoes and shovels, so they get none). Reach comes from the preset. The files do nothing without Better Combat.

## Mining tags

Modern tools decide speed and drops from block tags, so the layer writes them from the legacy harvest rules
(`v1_7_10/Data1710`, `v1_12_2/bridge/ToolTags1122`):

- The declared tool and level (`setHarvestLevel`, or an override of `getHarvestTool`/`getHarvestLevel`) give
  `mineable/<tool>` and `needs_<tier>_tool`. A block that declares no tool but whose material needs one (rock, iron, anvil)
  is a level-0 pickaxe block, as in Forge.
- The material also sped up tools on its own, whatever tool the block declared: the axe on wood, plants and vine, the
  pickaxe on rock, iron and anvil, the sword (1.5x) on plants, vine, coral, leaves and gourd (1.7.10 `func_150893_a`,
  1.12 `EFFECTIVE_ON`). Those blocks join `mineable/axe`, `mineable/pickaxe` and `sword_efficient`, so a wood block that
  never called `setHarvestLevel("axe")` is still mined fast by an axe. These tags only set speed: drops still need the
  declared tool only where the material requires one.

## Translations

1.7.10 had two tables: the server's `StringTranslate` (what `StatCollector` reads) and the client's `Locale` (`I18n`, which
replaced the server table once resources loaded). FML read every mod jar's `assets/<domain>/lang/en_US.lang` into the server
table before constructing the mods, so mods translate in static initializers: ReactorCraft builds its ore names
(`ore.cadmium` -> "Cadmium Ore") in the constructor of its ore enum, and ElectriCraft and RotaryCraft do the same. How the
layer serves each source:

- Lang files of a jar become `assets/<ns>/lang/<code>.json` (loader, `LegacyResourceConverter`), which the client loads like
  any mod's. Before the first 1.7.10 mod is constructed, `Platform1710` also reads every legacy jar's `en_US.lang` into
  `GeneratedTranslations`' bundled table (`LanguageRegistry.mcc$loadLanguagesFor`), as FML did: `StatCollector` answers from it
  on the server and on a client whose languages are not loaded yet. These entries are not exported again.
- Code-registered strings (`LanguageRegistry.addStringLocalization`/`addName`, writes to `StringTranslate.languageList`) go to
  `GeneratedTranslations`, exported as `assets/legacyconnector/lang/<code>.json` of the generated pack on every reload.
- Vanilla 1.7.10 keys (`tile.stone.name`, `item.ingotIron.name`, subtypes such as `tile.cloth.red.name` or
  `item.dyePowder.blue.name`, entity and attribute names) map to their modern keys (`VanillaNames.modernKey`, through the legacy
  wrapper of the vanilla block or item, so the key names the modern object the bridge maps it to). The legacy `getLocalizedName`
  of a vanilla wrapper returns the modern block's name: ChromatiCraft's hidden ores name themselves `Blocks.stone.getLocalizedName()`.
- On the client, a key the loaded languages miss is looked up in all of the above (`ClientLanguageLegacyKeysMixin` ->
  `LegacyLang`), so strings registered after the last resource reload and legacy vanilla keys also resolve in a
  `Component.translatable` (item and block names, Jade/WTHIT). Only misses pay.
- Names: a legacy item that overrides `getItemStackDisplayName` is named by it; otherwise its name is the translatable
  `<unlocalized>.name`. A modern block's `getName()` (Jade without a pick item) is the legacy `getLocalizedName` when the block
  overrides it, else its lang key.

## Sounds

- World sounds (`World.playSoundEffect`, `playSoundAtEntity`, ...) become modern level sounds; client sounds (`SoundHandler.playSound` with
  `PositionedSoundRecord`s or a mod's own `ISound`/`ITickableSound`) become sound instances that keep the legacy object's volume, pitch,
  position, repeat and attenuation, and stop when the mod stops them. Sounds naming a file instead of an event (DragonAPI's
  `custom_path:Reika/.../x.ogg`) are played from that file (`LegacySoundFiles`).
- **Volume sliders:** 1.7.10 took a sound's category from its sounds.json event (`"category": "block"`); the loader keeps it as
  `legacy_category` (the modern format has none) and the sound plays under the matching `SoundSource` (block, hostile, neutral,
  player, ambient, weather, record, music, master). Events without one play under the entity's own slider (`Entity.playSound`,
  `playSoundAtEntity`), as blocks (other world sounds) or master (client sounds).
- **Names:** `modid:name` is the mod's event. A name without a domain was minecraft's in 1.7.10: one a mod declares in its own
  `assets/minecraft/sounds.json` plays that event, one in the mod's own sounds.json plays the mod's, and the 1.7.10 vanilla names
  (`mob.zombie.say`, `game.hostile.die`, `random.pop`...) are translated to their 1.9+ events (`SoundBridge`). Only names 1.7.10 itself
  declared are translated, each to its exact event: an unknown `mob.<mob>.<x>` is not guessed to a modern mob's ambient or hurt sound.
- **Block sounds:** a block's `stepSound` becomes the modern sound type of its name (stone, wood, glass ...); a mod's own volume or pitch is
  kept (a type made with that volume and pitch around the same events), so a block made silent with volume 0 stays silent to walk on, as in
  1.7.10 and Beta. A mod's subclass naming its own sounds plays those.
- **Mob sounds:** a legacy mob's idle, hurt and death sounds are its `getLivingSound`/`getHurtSound`/`getDeathSound`, and a mob that
  overrides `playLivingSound` plays its idle sounds through it. (OreSpawn's beaver sounding like its frog is the mod's own choice: both
  use `orespawn:scorpion_hit` as their hurt sound.)
- **Fall-off with distance** (`LegacyAttenuation`): 1.7.10's sound library computed a linear source's gain itself, `1 - distance / range`
  with range 16 blocks times the volume when that is above 1 (a volume above 1 only reaches further, the gain is capped at 1). The modern
  engine leaves the fall-off to OpenAL, which does not attenuate stereo files, and most mods of that time ship stereo files (111 of
  ChromatiCraft's 147): their hums and pulses played at full volume however far away. Legacy positioned sounds (client sounds, and world
  sounds of a legacy mod's namespace) therefore play without OpenAL attenuation and with the 1.7.10 gain recomputed every tick from the
  camera distance; loops out of range start silent and fade in.

## Vanilla texture and model renames (1.12.2)

Mod models and blockstates name vanilla textures the 1.12 way (`blocks/planks_oak`, `items/dye_powder_blue`). The loader's
`resource/VanillaTextureRenames` maps them to 1.21.1 (`block/oak_planks`, `item/lapis_lazuli`) from
`loader/src/main/resources/legacyconnector/resource/vanilla-texture-renames.tsv` (about 420 rows, block and item names kept apart); the runtime
`VanillaTextures1122` reads a copy that `build.gradle` puts into the mod jar. The table comes from the MIT-licensed Retromod project (see
`THIRD_PARTY_NOTICES.md`) and every row is checked against the 1.21.1 client jar: the new texture exists and the old one is gone. Vanilla model
parents that were renamed live in `LegacyResourceConverter.MODEL_RENAMES`. Ore dictionary names map to common tags in `OreDictBridge` (`SPECIAL`
for exact names, prefixes such as `ingot` for the rest).

## Energy per version

Every legacy energy system is exposed as NeoForge's `Capabilities.EnergyStorage` (blocks and items) by default, in both directions: a legacy producer can feed a modern
consumer (the capability's `extractEnergy` calls the tile) and a modern producer can feed a legacy machine (its `receiveEnergy`). Modern block entities that offer
the capability are also visible to legacy code (1.7.10: `ModernCapabilityTile` is an `IEnergyHandler`; 1.12.2: a tile entity answering `CapabilityEnergy.ENERGY` and implementing
`IEnergyReceiver`/`IEnergyProvider`), so legacy generators and cables push into them. Rates are in [Configuration](Configuration.md).

| API | Versions | Adapter | Rate |
|---|---|---|---|
| CoFH RF `IEnergyReceiver` / `IEnergyProvider` / `IEnergyHandler` tiles, `IEnergyContainerItem` items, `EnergyStorage`, `TileEnergyHandler`, `ItemEnergyContainer` | 1.7.10 | `EnergyBridge` | 1 RF = 1 FE |
| CoFH RF monolithic `IEnergyHandler` (`canInterface`) | 1.6.4, 1.5.2, 1.4.7 (late builds) | forwarded to the 1.7.10 shim; a bridge method adds `canConnectEnergy` | 1 RF = 1 FE |
| Redstone Flux `cofh.redstoneflux.api` (`IEnergyReceiver`, `IEnergyProvider`, `IEnergyHandler`, `IEnergyConnection`, `IEnergyStorage`, `IEnergyContainerItem`) and `.impl` / `.util` helpers | 1.12.2 | `EnergyBridge1122` (tiles and items) | 1 RF = 1 FE |
| Forge Energy `CapabilityEnergy.ENERGY` on tiles and items | 1.12.2 | `BuiltinAdapters.energy1122`, `ItemCapabilities1122` (entities are not bridged) | 1:1 |
| IC2 EU `IEnergySink` / `IEnergySource` tiles, `IElectricItem` items | 1.7.10 only | `ForeignEnergy1710` (reflection) | `energy.fePerEu` = 4 |
| BuildCraft MJ `IPowerReceptor` (`PowerHandler` 4.x, `IPowerProvider` 3.x) | 1.7.10 only | `ForeignEnergy1710` (receive only) | `energy.fePerMj` = 10 |

## JEI 1.12 → JEI recipe categories

1.12.2 mods integrated with JEI 4 directly (`mezz.jei.api`). Those packages share their names with the modern JEI's but not their
shapes, so references to `mezz.jei` in legacy jars are relocated into the 1.12.2 shim (bridge `jei1122`,
`bridges.jei1122.enabled=false` switches it off); a JEI 1.12.2 jar itself is not loaded. The runtime (`compat/jei/Jei1122Bridge`, a
modern `@JeiPlugin`) finds the legacy plugins by their `@JEIPlugin` annotation and calls them in JEI 4's order: `registerItemSubtypes`,
`registerIngredients`, `registerCategories`, then `register(IModRegistry)` (already while the modern JEI registers its categories,
because it asks for catalysts before recipes), and `onRuntimeAvailable`.

- Each legacy `IRecipeCategory` becomes a modern category `<getModName()>:<uid>` of its background's size. Drawing runs as legacy
  GUI drawing: the background at the recipe origin, the category's `drawExtras`, the wrapper's `drawInfo`, as JEI 4 did. Tooltips
  come from the category's and the wrapper's `getTooltipStrings`.
- Recipes come from `addRecipes`; objects that are not wrappers go through the factory registered with `handleRecipes`.
- `setRecipe` lays out its slots on a stand-in `IRecipeLayout`: item slots (an 18-pixel frame, the item one pixel in), fluid slots
  (size, capacity, overlay), `set(IIngredients)` (inputs into the input slots and outputs into the output slots, in slot order),
  slot backgrounds, tooltip callbacks and `setShapeless`. They become modern slots. `ICustomCraftingRecipeWrapper` lays out its own slots.
- `IGuiHelper` is JEI 4's: texture drawables with padding and masks, animated drawables, tick timers, the crafting grid helper,
  item icons. `IStackHelper`, `IIngredientRegistry` (all items, fuels) and `IIngredientBlacklist` (hidden at runtime) are backed by
  the game's registries.
- `addRecipeCatalyst` becomes a modern catalyst (also for the vanilla categories), `addRecipeClickArea` a clickable area of the
  mod's GUI, `IAdvancedGuiHandler.getGuiExtraAreas` an extra area JEI's overlay avoids, and `addIngredientInfo` an information page.
- JEI 3 style plugins work too: `addRecipeCategories`, `addRecipeHandlers` (`IRecipeHandler`: recipe class, category, wrapper) and `addRecipes(Collection)`
  (resolved through the handlers once the plugins have registered), `IRecipeRegistry.addRecipe/removeRecipe/getRecipeWrapper`, `IItemListOverlay`,
  `IItemBlacklist`, `BlankModPlugin`. Slots with their own inset (`IGuiIngredientGroup.init(..., renderer, x, y, w, h, insetX, insetY)`) and
  `IGuiHelper.createDrawable(texture, u, v, w, h, textureWidth, textureHeight)` are supported.
- Recipes a plugin adds to the vanilla categories become modern ones: anvil and brewing (`IVanillaRecipeFactory`), crafting (shaped when the wrapper is
  an `IShapedCraftingRecipeWrapper`, else shapeless; `ShapedRecipesWrapper`, `ShapedOreRecipeWrapper` and `ShapelessRecipeWrapper` are provided for plugins that
  build on them) and smelting (one input, one output). The modern recipe lists the items of the slots (the 1.12 subtypes are items of their own).
- A mod's own ingredient type (`IModIngredientRegistration.register`, under both package names JEI 4 used) becomes a modern JEI ingredient type whose helper and
  renderer call the legacy ones (unique id, name, mod, tooltip, drawing); its slots in `IGuiIngredientGroup` are modern slots of that type at the size the plugin gave.
- Ghost ingredient handlers are modern ghost handlers of the legacy container screens; `IRecipeRegistryPlugin` is a modern recipe manager plugin for the bridged categories.
- Recipe transfer (the plus button): a slot-range registration, a legacy `IRecipeTransferInfo` and JEI's `BasicRecipeTransferHandler`
  run on the modern JEI's basic transfer over the legacy menu's slots; a plugin's own `IRecipeTransferHandler` runs against the
  legacy layout rebuilt from the shown recipe (`IRecipeTransferHandlerHelper` errors become the modern ones; the universal handler is recorded only).
- Not bridged: other vanilla categories (fuel, brewing from a wrapper that is not the factory's), tag-style subtype handling (the layer gives every
  legacy item its own subtype interpreter), universal transfer handlers (recorded), and JEI internals beyond a few tiny ones (`ListMultiMap`, `Translator`,
  `ErrorUtil`, `Log`, `RecipeClickableArea`, `StackHelper`, `BasicRecipeTransfer*`, the crafting wrappers).

Example: Techguns registers 11 categories (ammo press, metal press, chemistry lab, fabricator, camo bench, charging station,
reaction chamber, ore drill, blast furnace, grinder, upgrade bench), each with its machine as catalyst and its GUI's click areas.

## Add-ons of one version on a mod of another

An add-on made for 1.12.2 can run on the 1.7.10 build of its mod (and the other way round) when every member it calls is there in some shape
(`loader: transform/CrossVersionFit`). The mod then counts as loaded for the add-on's version. The pieces:

- **Linked calls** (`CrossVersionCalls`, `core/crossversion/CrossCalls`): arguments and results are converted through the modern object behind them.
- **Folded shapes** (`CrossShape`, `CrossFold`): a `BlockPos` is `x, y, z`, a block state is a block and its metadata, a hand or side the older version
  lacks is dropped or filled in.
- **Fills** (`src/main/resources/legacyconnector/cross-fills.tsv`): classes and members the newer API added, written on top of the older one under a
  `compat/` package. The table applies only when the pack holds the older build.
- **Type checks and casts** see through the views; an object of the other version handed to this version's game types is converted on its way in.
- **Reflection** (`Class.forName("...")` with a constant name): constructors and methods are also found under the caller's parameter types. A lookup
  the check cannot prove keeps the mod absent for that version.

`checkLegacyMod` with all the jars reports the result ("these count as loaded", "do not see ... its API differs").

## Old vanilla language keys

`enchantment.digging`, `potion.moveSpeed.postfix`, `commands.generic.num.invalid` and about 2000 more vanilla keys of 1.7.10 and 1.12.2 are gone in
1.21.1. `legacy/vanilla-lang-keys.tsv` (written by `tools/gen_vanilla_lang_keys.py`) maps each to the modern key with the same text, so names follow the
player's language; keys without one have a short text of this project. It is asked last: a mod's own text wins. Usage lines of old vanilla commands and
the Twitch screens are left out.
