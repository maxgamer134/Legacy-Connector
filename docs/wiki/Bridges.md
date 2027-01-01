# Bridges

Library bridges and engine bridges. Back to [Home](Home.md); see also [Architecture](Architecture.md).

## Outdated dependencies

Libraries that were never updated are replaced by their modern equivalent instead of being loaded, when that mod is
installed (the same idea as Connector Extras bridging Trinkets to Curios). A bridge named for one version below serves
that version only (1.7.10 includes 1.2.5 to 1.7.2, 1.12.2 includes 1.8.9 to 1.11.2). A build of the library for another
version is not skipped for it: a 1.12.2 build of a mod you also have natively serves its 1.12.2 add-ons as an API library.
The Avaritia bridge has only the extreme crafting classes, its material items and storage block; with the 1.12.2 Avaritia jar installed it steps aside when an
add-on needs others:

| Legacy library | Modern replacement | Status |
|---|---|---|
| Baubles 1.0 (`baubles.api`) | [Curios](https://www.curseforge.com/minecraft/mc-mods/curios) | Baubles is skipped; `IBauble` items become curios in the ring/necklace/belt slots; `BaublesApi.getBaubles` reads the Curios slots. Slots that mods add through Baubles Expanded (`BaubleExpandedSlots`) become Curios slots. The four of Baubles are there from the start (amulet, two rings, belt), those mods ask for follow in their order: `cape` is `back`, `gauntlet` is `hands`, any other kind gets a slot of its own name. When bauble mods of 1.7.10 and 1.12.2 want a different number of places in a slot, the larger one counts. A pack that switches on `manualSlotSelection` in `config/Baubles.cfg` has exactly the slots of its list; the stack limits per slot and the kinds allowed in the universal slot are read from there as well. Baubles with an enchantment of its `soulBoundEnchantments` list stay on a player who dies. The others drop in Baubles' turn of the old death event (1.7.10 and 1.12.2): a mod that is asked before Baubles finds them worn, one that is asked after it finds them among the drops. An item in a slot that is no longer there comes back to the player's inventory. The file is never written, and the settings of Baubles' own screen do nothing. A bauble is called when it is put on or taken off, on the server and on the clients (1.12.2: the wearer's); a player who comes in wearing it does not put it on again, it hears Baubles Expanded's `onPlayerLoad` (1.12.2: nothing, as in Baubles). |
| NotEnoughItems (`codechicken.nei`) | [JEI](https://www.curseforge.com/minecraft/mc-mods/jei) | NEI is skipped; mods' `NEI*Config` plugins run; the input and tooltip handlers they register run in every window with slots; each legacy recipe handler becomes a JEI category drawn by the handler itself ([details](#nei--jei-recipe-categories)); NEI-hidden items are hidden in JEI. NEI always came with CodeChickenLib, so without a 1.7.10 CodeChickenLib jar its API (`codechicken.lib`: `GuiDraw`, `Rectangle4i`, ...) is bridged too (a modern CodeChickenLib in the pack does not count); the transfer areas handlers put on machine GUIs (`getRecipeTransferRectGuis`, `API.setGuiOffset`) work on the machine's screen: left click or the recipe key opens the recipes, right click or the usage key the uses, and a lookup by recipe id opens the viewer at that category. Slot click handlers (`GuiContainerManager.addSlotClickHandler`) run around the screen's own click. NEI's search field and item list (`LayoutManager.searchField`, `ItemPanel`, `ItemInfo.hiddenItems`) are the viewer's: text is read and set there, and `hiddenItems` hides in JEI and EMI as soon as it changes. NEI's options have no screen, but `API.addOption`, `Option`, `DataDumper` and `NEIClientConfig` work on NEI's own `config/NEI/client.cfg`. NEI's panel hooks (`INEIGuiHandler`, `INEIGuiAdapter`, `API.registerNEIGuiHandler`, layout styles, search providers, item subsets) are accepted and ignored, as JEI lays out its own panel. The 1.12.2 build of NEI (mod id `nei`) is skipped beside JEI too. Subtypes an item listed when it registered but no longer lists once the world loaded (its variants were rebuilt from config or another mod's state) are hidden from the recipe viewers too, unless the item still names that subtype. |
| CodeChickenLib (`codechicken.lib`, 1.7.10) | none (built in) | Without a legacy CodeChickenLib jar the 1.7.10 shim's own implementation answers: `lib.asm`, the render pipeline with its models and light matrix, `lib.vec`, world and chunk extensions, packets and handshakes (ForgeMultipart and the mods on it use all of them). A real jar in the pack is loaded instead. 1.6.4 mods get that version's render types (`IUVTransformation`, `IVertexModifier`), handler signatures and `LangUtil` on top of it. Pictures computed each tick (`TextureFX`) show their first state only. CodeChickenCore is not covered: mods that need it declare it and are reported. For 1.12.2 there is no such implementation: a mod built on the library is told to add its jar. |
| JEI 4 (`mezz.jei.api`, 1.12.2 only) | [JEI](https://www.curseforge.com/minecraft/mc-mods/jei) | A JEI 1.12.2 jar is skipped; `@JEIPlugin` plugins run on the modern JEI and each legacy category becomes a modern one drawn by the category itself ([details](#jei-112--jei-recipe-categories)). |
| Waila / HWYLA (`mcp.mobius.waila`) | [Jade](https://www.curseforge.com/minecraft/mc-mods/jade) | Waila is skipped; legacy head/body/tail/stack providers show their lines in Jade and NBT providers sync server data to the client ([per version](#waila-and-nei-per-legacy-version)). |
| Forestry 4.x (`forestry.api`, 1.7.10) | [Forestry Community Edition](https://modrinth.com/mod/forestry-community-edition) 3.0.0-alpha9 | Forestry 4 is skipped; addons such as Gendustry and Magic Bees run as Forestry CE addons ([details](#forestry-4--forestry-ce)). |
| CraftTweaker 4 (1.12.2) | CraftTweaker for NeoForge 1.21.1 | Native `/ct` runs subcommands and completions registered through `CTChatCommand.registerCommand`. The bridge also supports item-stack conversions, ore ingredients and validated actions. |
| Better Questing 3 quest state (1.12.2) | FTB Quests and FTB Teams on 1.21.1 | Addons can resolve migrated quest IDs, read prerequisites, and query or change their player’s team progress and reward claims. See [Migrated quest state](#migrated-quest-state). |
| Fluidlogged API (`git.jbredwards.fluidlogged_api`, 1.12.2 only) | 1.21 waterlogging and `FluidState` (built in) | Always on: the Fluidlogged jar and its coremod are not loaded; mods' calls (`FluidloggedUtils`, `FluidState`, `IFluidloggable`, the events) read and write the block's waterlogged state, and fluids flow and render through the 1.21 path. Water sources only; a block needs a waterlogged state (legacy blocks that implement `IFluidloggable` get one); 1.21.1 doors cannot be waterlogged; legacy world generation does not waterlog. Hook replay: `tools/dev/agent-tasks/coremod-sites-1122.md`, round 7. |
| Patchouli 1.12 (`vazkii.patchouli.api`, 1.12.2 only) | [Patchouli](https://modrinth.com/mod/patchouli) | The legacy Patchouli is skipped; legacy mods' books are shown by the modern one ([details](#patchouli-books)). |
| Iron's Spells 'n Spellbooks 1.20.1 (`irons_spellbooks`, with Iron's Lib) | [Iron's Spells 'n Spellbooks](https://modrinth.com/mod/irons-spells-n-spellbooks) for NeoForge 1.21.1 | With the 1.21.1 build installed, 1.20.1 add-ons run on it and a 1.20.1 copy of the mod is skipped; without it the 1.20.1 mod is translated as usual ([details](#irons-spells-1201-add-ons)). |
| L_Ender's Cataclysm 1.20.1 (`cataclysm`) | [L_Ender's Cataclysm](https://modrinth.com/mod/l_enders-cataclysm) for NeoForge 1.21.1 | With the 1.21.1 build installed, 1.20.1 add-ons run on it and a 1.20.1 copy of the mod is skipped; its dropped `LazyTagLookup` has a stand-in. Without it the 1.20.1 mod is translated as usual. |
| CoFH RF API (`cofh.api.energy` 1.6.4/1.7.10, shaded by most tech mods; Redstone Flux `cofh.redstoneflux` 1.12.2, a separate mod) | NeoForge Energy capability (built in) | Always on: RF tiles and items expose `IEnergyStorage` (1 RF = 1 FE), so modern cables and machines connect. The API is re-implemented in the shim of each version, so the Redstone Flux library jar is not loaded either (`bridges.cofhEnergy.enabled=false` loads it). See [Energy per version](#energy-per-version). |
| MixinBooter 1.12.2 (`zone.rong.mixinbooter`) | NeoForge’s Mixin runtime | The shim exposes early and late loader interfaces, the configuration context and the hijacker API. Legacy Connector selects mixin resources during translation. MixinBooter’s dynamic queue and hijacking callbacks are not executed by that selector. |
| GTNH Mixins API (`com.gtnewhorizon.gtnhmixins`: `IEarlyMixinLoader`, `ILateMixinLoader`, `LateMixin`, the `IMixins`/`ITransformers` catalogues and their builders; 90+ GTNH mods implement it) | none (the library is an engine mod, never loaded) | Always on (`bridges.gtnhmixins.enabled=false` leaves the references unresolved): the API lives in the 1.7.10 shim so the mods link and load; of the mixins such a catalogue names the layer applies the accessor and invoker interfaces, and the interfaces its mixins add to Minecraft's own classes with the methods behind them; their changes to the game's code and to other mods' classes are not applied, and the jar's report names those on Minecraft's classes. Each coremod is still asked for its early mixins before the mods load, as the library did: mods read their config files in that call. |
| Tinkers' Construct add-ons (1.12.2) | [Modern Foundry](https://www.curseforge.com/minecraft/mc-mods/modern-foundry), [Neo Tinkers'](https://www.curseforge.com/minecraft/mc-mods/neotinkers) or [Tinkers' Classic](#1122-tinkers-add-ons-on-tinkers-classic) | Add-ons' Tinkers API calls (`TinkerFluids`, materials, the client render API) are bound to the installed mod's equivalents; the original Tinkers API classes come from the 1.12.2 Tinkers' Construct jar in `mods/1.12.2/api/`. If that jar is found anywhere in `mods` while Modern Foundry or Neo Tinkers' is installed, it is not loaded as a mod: Legacy Connector moves it to `mods/1.12.2/api/` (kept if a copy is already there) and maps the `tconstruct` id to `modernfoundry` (`mods.alias.tconstruct` overrides it) ([setup](#original-1122-apis-alongside-a-native-replacement)). What add-ons register in the old Tinkers registries is written as data for the installed mod (`compat/tinkers/FoundryTinkers1122`, toggle `bridges.tconstruct1122.enabled`, one summary line in the log): materials (definition, head/handle/grip/binding stats, bow stats as limb, bowstring materials), their traits as native modifiers of the same name and level, material items (`material` recipes), `material_fluid`/`material_melting` for castable materials, melting, table and basin casting (ingot, nugget, block, ore and dust shapes of every `MaterialIntegration` and `registerOredictMeltingCasting` call, as common tags guarded by `tag_filled`), alloys, smeltery fuels and entity melting. A material, alloy or fluid the installed mod already has keeps the native one. Not mapped: tool types built on the old `ToolCore` (they stay 1.12.2 items without a tool station recipe; a tool whose parts are the old mod's own content is not built at all, PlusTiC's laser gun), the drying rack, part melting and part casting (the native mod handles parts by material), and traits with no native modifier of that name (see the optional stand-in below). Without that jar add-ons are told that Tinkers' Construct is not there, and a startup warning names the mods whose recipes are missing (`warnings.optionalMods`). What a casting makes keeps its tag. |
| MixinBooter API (1.12.2: `zone.rong.mixinbooter`) | **NeoForge's Mixin** | Coremods that enqueue mixins through MixinBooter run on the mixin engine NeoForge already has; the MixinBooter jar is not loaded |
| CraftTweaker 1.12 API (`crafttweaker.api`) | **CraftTweaker** (native) | Legacy add-on commands run in the native command tree; legacy ingredients and item stacks convert to native ones, and legacy actions go through native CraftTweaker |
| Thaumcraft 6 API (1.12.2) | **Thaumaturge** | TC6 addons link against a local TC6 API backed by the native mod (aspects, recipes, ancient stone and tile stairs) |
| Better Questing quests (1.7.10, 1.12.2) | **FTB Quests / FTB Teams** | Automatic with FTB Quests installed: the legacy jar is not loaded and `config/betterquesting/DefaultQuests.json` is converted at server start ([details](#better-questing-automatic-conversion)). The offline tools in `tools/compat/betterquesting` remain the reference and import saved progress |
| Hardcore Questing Mode quests (1.7.10) | **FTB Quests** | Automatic with FTB Quests installed: the legacy jar is not loaded and `config/hqm/quests.hqm` is converted at server start ([details](#hardcore-questing-mode-automatic-conversion)) |
| Avaritiaddons extreme crafting (1.12.2) | **Re:Avaritia** | Extreme crafting recipes and content map to the native mod's; recipes a mod adds to the 9x9 table become recipes of the native table |
| MineTweaker 3 API (1.7.10, `minetweaker.*`) | **CraftTweaker** (native) | The MineTweaker 3 jar is not loaded while CraftTweaker is installed; add-ons' actions run through native CraftTweaker, ingredients and stacks convert, add-on commands appear under `/ct`. ZenScript is not run: native scripts use CraftTweaker's own language |
| Thaumcraft 4 API (1.7.10, `thaumcraft.api`) | **Thaumaturge** | Optional provider mod (`examples/thaumaturge-tc4-api`) that takes the API and Thaumcraft 4's own classes from your Thaumcraft 4 jar in `mods/1.7.10/api/` (library mode: none of its content runs): add-on arcane, crucible and infusion recipes and item aspects become Thaumaturge recipes and aspect data, TC4 essentia tiles connect to Thaumaturge's essentia transport, wand vis maps to Thaumaturge wands, `ConfigItems`/`ConfigBlocks` stacks stand for Thaumaturge items from a role table; infusion enchantment recipes are not bridged (Thaumaturge has no counterpart). Server-tested only, not in a client |
| Tinkers' Construct 1.7.10 add-on registrations (materials, smeltery, casting, alloys, fuels, part items) | **Modern Foundry** or **Neo Tinkers'** | The old mod is not run; what its add-ons register is written as data for the installed mod (details in the 1.7.10 table below) |
| Player API 1.7.10 (`api.player`) | built into the layer | The `PlayerAPI` jar (a coremod that patches the player classes) is not loaded, and is not needed. Add-ons register `ServerPlayerBase` / `ClientPlayerBase` classes; tick, movement, damage, jump and similar methods run in the API's order around the game's code, `writeEntityToNBT`/`readEntityFromNBT` keep their part of the player's data, `onDeath`/`onKillEntity` are told after the game decided (an override cannot keep the player alive). Other methods of the API (GUI opening, item dropping, ...) and Render Player API are not hosted |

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
| MineTweaker 3 (`minetweaker.*`, mod id `MineTweaker3`) | CraftTweaker | `MineTweakerAPI.apply(IUndoableAction)` goes through CraftTweaker's action pipeline (outside a script run it applies directly, as the 1.12.2 bridge does); `IIngredient`, `IItemStack`, `IOreDictEntry`, `ILiquidStack`, `IngredientAny/Or/Stack`, `WeightedItemStack`, `MineTweakerMC` conversions in both directions; `MineTweakerAPI.server.addCommand/addMineTweakerCommand` and `MineTweakerImplementationAPI.addMineTweakerCommand` attach add-on commands as children of `/ct` (never replacing a native child); `registerClass`, `registerBracketHandler` and `registerRemover` are accepted and logged. Handlers given to `onReloadEvent` and `onPostReload` run before and after each run of the scripts (CraftTweaker's with every `/reload`; without it, the translated ones on KubeJS). The MineTweaker3 jar is skipped while CraftTweaker is installed. Toggle `bridges.minetweaker1710.enabled`. Code: shim `legacyconnector/v1_7_10/minetweaker`, runtime `compat/minetweaker/MineTweakerHost1710`, loader entries in `CompatLibraryBridges`. | ZenScript is not executed: MineTweaker 3 scripts (`recipes.addShaped`, `mods.*` bindings of ModTweaker2) are not translated to CraftTweaker 21's language, so those add-ons' script bindings do nothing; NBT `IData` accessors, `IBlock`, world and recipe-manager APIs are absent. Not run in a game. |
| Thaumcraft 4 (`thaumcraft.api`) | Thaumaturge | Provider mod `examples/thaumaturge-tc4-api` (standalone build; no Thaumcraft class is in its jar: `META-INF/legacyconnector/legacy-classes.txt` lists `thaumcraft/api/**`, `common/**`, `client/**`, `codechicken/**` and the loader takes them from your own Thaumcraft 4 jar in `mods/1.7.10/api/`, `LegacyApiDonors`; the classes load as code, Thaumcraft's own mod never runs). `getObjectAspects`/`generateTags` answer what add-ons registered with `registerObjectTag` first, then Thaumaturge's item aspect index (an add-on that reads its own registrations back, as Thaumic Energistics does for AE2 items, would otherwise search for minutes: its postInit went from 297 s to 0.15 s); warp maps to `WarpHelper`; research keys resolve through `Tc4ResearchKeys` and the six TC4 categories exist (`Tc4Research`), research an add-on registered itself counts as known; wand vis is taken from Thaumaturge wands (`WandAccess`); `hasDiscoveredAspect` is always true. `ConfigItems`/`ConfigBlocks` are filled with unregistered stand-ins (the original class of that name where it builds without arguments, so add-ons' casts such as `ItemWandCasting` or `ItemJarNode` work); `thaumcraft4-roles.tsv` lets 49 of them stand for Thaumaturge items per damage value (`LegacyItems.legacyItemOf`/`setBlockItem`), and recipes that use the ones that keep their own class (`itemResource`) are translated through the same table. Data pack content written from what add-ons registered: arcane workbench (shaped, shapeless), crucible and infusion altar recipes in Thaumaturge's recipe types (research gating is not written; arcane vis is the sum of the primal costs, no crystals), and item aspects into the `base_aspects` data map. TC4 aspects map by tag to Thaumaturge's (`compat/thaumcraft/Tc4Aspects`). Tiles implementing `IEssentiaTransport` get Thaumaturge's essentia transport capability. It stands down when a real Thaumcraft 4 is in the pack. Toggle `bridges.thaumcraft1710.enabled`. | Server-tested only (headless server, no client): Automagy, Forbidden Magic, Thaumic Exploration, Thaumic Horizons, Thaumic Tinkerer and Thaumic Energistics (with Applied Energistics 2) load and reach postInit with the bridge; add-on recipes: arcane 155/23, infusion 107/31, crucible 96/0 (written/skipped). Not bridged: infusion enchantment recipes (Thaumaturge has no infusion enchantments), `registerEntityTag`, infusion recipes with an NBT output, research gating of recipes and add-on book entries, wand caps, rods and foci of add-ons (Thaumaturge's foci are components of one focus item), golem cores and upgrades, wisp essence, crystal cluster blocks, `generateVisEffect`, the crafting-grid helper. Recipes whose inputs have no Thaumaturge item are skipped and listed by field name in the log (`Thaumcraft 4 skipped recipe input`). No client run. |
| Tinkers' Construct 1.7.10 | [Modern Foundry](https://www.curseforge.com/minecraft/mc-mods/modern-foundry) or [Neo Tinkers'](https://www.curseforge.com/minecraft/mc-mods/neotinkers) | The old mod is not run: no blocks, items or recipes of its own. Its classes stay available to add-ons, and the materials, melting, casting, alloys, fuels and material items that add-ons register through them are written as data for the installed mod. Content holders add-ons read (`TinkerSmeltery.moltenIronFluid`, `TinkerTools.toolRod`, the smeltery controller, the crafting stations, ...) hold the installed mod's objects before the add-ons' preInit (`compat/tinkers/TinkersStatics1710`, generic filler `LibraryStatics1710`); a molten fluid the installed mod lacks (tin, ardite, aluminum brass, ...) is the 1.7.10 fluid of that name, registered as the original did, and the smeltery's named fluid types (`FluidType.getFluidType("Iron")`) are registered for them. Holders with no single counterpart (`searedBlock`, `metalPattern` part casts, the `ToolCore` tools) stay null, so add-on code that needs them still fails (Mariculture's Titanium tool parts stop its Tinkers plugin in postInit). `bridges.tconstruct1710.enabled=false` turns the data export off. |

### 1.12.2 Tinkers' Construct add-ons on Tinkers' Construct 1.7.10

With the original 1.7.10 Tinkers' Construct in the pack, the 1.12.2 Tinkers' Construct and Mantle jars go to `mods/1.12.2/api/` as class libraries, and what 1.12.2 add-ons register in that API reaches the 1.7.10 mod (`compat/tinkers/Tinkers1122On1710`). Nothing here applies when the 1.12.2 Tinkers' Construct runs as a mod of its own, or with Modern Foundry or Neo Tinkers'. With one of those two, add-ons are told that the original's tools, materials, modifiers, smeltery and fluids modules run, because their materials, traits, modifiers and smeltery recipes are written as data for the native mod. Recipes that use the original's ingot, nugget or gem cast take the native casts of the same shape. A material the native mod already has under the same name is not added again. Add-ons that ask `TinkerRegistry.getMelting` what an item melts into (Ender IO makes its casting recipes from the answer) get the original's fluids and amounts: `compat/tinkers/MeltingTable1122` fills that table where the original did, before the postInit of the first mod loaded after Tinkers, from the same metals, stones and game items, every add-on's `MaterialIntegration`, and the items crafted from them. These entries only answer add-ons, the installed Tinkers keeps its own melting recipes. Tool types of an add-on have no equivalent there: they stay registered, but no tool station builds them and they are not listed in the creative tabs. Tested in a client with Modern Foundry; not run with Neo Tinkers'.

- **Materials.** 1.7.10's numbers are the ones that count. One formula (`TinkersStats1710`) maps every 1.12.2 material: durability and harvest level stay, mining speed is multiplied by 100, attack is halved, and the durability a 1.12.2 handle or binding adds becomes a share of the 1.7.10 handle modifier (200 durability = 1.0). A material 1.12.2 only casts is only cast here too. A material both have (PlusTiC's alumite) keeps 1.7.10's numbers, items and castings and gets the add-on's traits on top.
- **Traits.** A 1.7.10 tool of such a material runs the material's original trait code (`Traits1122On1710`). The trait gets the real tool as a live 1.12.2 stack: its `Stats` are a view of the 1.7.10 `InfiTool` numbers, and changes to durability, damage, `Broken` and the stats go back into `InfiTool`. Each hook has one source, so it runs once: tick, critical hit, knockback and after a block break through Tinkers' own `ActiveToolMod`; damage, before and after a hit and damage to the tool through calls the loader adds to its `AbilityHelper`; mining speed, before a block break, drops, blocking and being hurt through the original `TraitEvents`. The names are in the tooltip. A repair at the station is told to the traits after it is worked out and before the damage is taken off, with the amount. A tool gets its trait list when it is first seen, so tools from chests, commands and old worlds work; tools of 1.7.10's own materials are not touched.
- **Arrows, bolts and thrown weapons.** A 1.7.10 projectile with a 1.12.2 projectile trait shows the trait the original 1.12.2 projectile class over the same entity, with its ammunition and bow in it (`Projectiles1122On1710`). Launch, flight, damage and hit are told where 1.12.2 tells them; the 1.7.10 entity flies and hits by its own code, also when a trait steers it (Endspeed). An add-on material makes bow limbs when it has 1.12.2 bow numbers (its draw speed and range are factors on 1.7.10's wooden bow: 18 ticks, speed 3) and arrow heads when 1.12.2 lets it. 1.12.2 has no weight or fragility for a head, so these fly and break like 1.7.10's iron ones.
- **Modifiers.** An add-on's modifiers work at the 1.7.10 Tool Station and Tool Forge with the add-on's own items (`Modifiers1122On1710`): its own `matches`, `canApply` and `apply` decide, it uses the tool's 1.7.10 modifier slots, and 1.7.10's modifiers keep working on the same tool. The modifiers 1.12.2 Tinkers' Construct itself brings are not offered on 1.7.10 tools, which have their own kinds. The picture a modifier puts on a tool is drawn on the 1.7.10 tool of the same kind, in the layers after its own effects (`Overlays1122On1710`); the original model loader says which picture belongs to which tool, and nothing is written on the tool. Tools 1.12.2 does not have (dagger, cutlass) show none, and neither does a modifier with a separate picture per material.
- **Tools.** An add-on's tools are made at the 1.7.10 Tool Station, or only at the Tool Forge when the add-on registered them there (`Tools1122On1710`). The tool stays the add-on's own item with its own code; the station recognises the parts in any slot order, turns their materials into 1.12.2 ones and calls the tool's `buildItem`. 1.7.10's own tools are asked first. Repairing, changing a part, modifiers and names go through the original `ToolBuilder` in the original station's order and use up what it uses up. Each tool has a button in the station's screen.
- **Materials of those tools.** Every 1.7.10 tool material has a 1.12.2 one with 1.7.10's numbers, by the same formula backwards (`Materials1122On1710`), so an add-on's tool is on the same scale as the 1.7.10 tools; the tool's own multipliers apply on top. A material 1.12.2 Tinkers' Construct also has keeps the traits the original gives it on an add-on's tool. The 1.12.2 modifiers on such a tool take the 1.7.10 items of the same use (moss, necrotic bone, silky jewel, obsidian plate).
- **Parts of a kind 1.7.10 does not have.** Each gets a pattern (Stencil Table, Part Builder) and a cast (`OwnParts1122On1710`), at the add-on's cost. A material makes it the way it makes a 1.7.10 tool rod: cut in the Part Builder or cast. Materials only such a part uses follow the 1.12.2 material's own flags.
- **Mods that ask whether Tinkers' Construct is loaded.** `Loader.isModLoaded("tconstruct")` is no in general, because the 1.12.2 mod's blocks and items do not exist. A 1.12.2 mod gets a yes when its Tinkers code works with what is described here (loader `transform/compat/TinkersLoaded1122`), decided from its classes: every Tinkers class and member it names is in the 1.12.2 jar, it reads no static field only the running mod fills, it builds nothing on the 1.12.2 stations, and it calls the material registry or the helpers that read a tool. Only that mod's own calls are answered so; one report line per asking mod gives the answer and the reason. The ingot, nugget and gem casts such mods read stand for the 1.7.10 casts of those shapes. A fluid registered with an ore name is melted from and cast into its ingot, nugget and block, as 1.12.2 does; 1.7.10 has no plate or gear cast. A script mod that asks through another mod's code (CraftTweaker's `@ModOnly`) still gets the no, so ModTweaker's Tinkers scripts do nothing.
- **Not covered.** A part 1.7.10 has none for and the add-on brings no item for (the 1.12.2 kama head). A tool with more parts than the station has slots (three, four at the forge); the log names it. The 1.12.2 width and height expanders have no 1.7.10 item. The 1.12.2 crafting events (`TinkerCraftingEvent`) are not posted, since the 1.7.10 station works out its result without a player.

### 1.12.2 Tinkers add-ons on Tinkers' Classic

[Tinkers' Classic](https://www.curseforge.com/minecraft/mc-mods/tinkersclassic) is a third target of the same bridge. As with Modern Foundry, the 1.12.2 Tinkers' Construct jar (or [Tinkers' Antique](https://www.curseforge.com/minecraft/mc-mods/tinkers-antique), which keeps the id `tconstruct`) is not run and only serves its classes to the add-ons. When several could take the registrations, the order is: Modern Foundry, Neo Tinkers', a Tinkers' Construct 1.7.10 or older in the pack, Tinkers' Classic.

Classic has no data pack for materials or smeltery recipes, so after the 1.12.2 postInits the registrations go into Classic's own classes (`compat/tinkers/ClassicTinkers1122`, switch `bridges.tconstruct1122.enabled`). Built against Tinkers' Classic 0.5.2. Not run in a game.

- **Materials** with their tool, bow, bowstring, arrow shaft and fletching stats (same numbers, nothing is rescaled) and the items that make their parts. A material Classic already has keeps Classic's numbers.
- **Traits** Classic has under the same name are Classic's. The others run the add-on's own code on hitting, damage, mining speed, block breaking, tool damage and the inventory tick (the 1.12.2 column of the table below; no stand-in mod is needed).
- **Modifiers.** The add-on's items apply Classic's modifier of the same name, or a new modifier that runs the add-on's code. What a 1.12.2 modifier writes into the tool's stats when it is applied is not carried.
- **Smeltery.** Metals (melting, ingot, block and part casting), other melting and casting recipes, alloys and fuels.
- **Not mapped:** the add-on's own tool types (listed in no creative tab), melting of mobs (Classic has no hook), drying rack recipes, and JEI entries for the add-on's melting and casting beyond what Classic lists for a metal.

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
left as they are and the log names the clash. Jars a library bridge replaces are left to the bridge, and `mods.nativeApi.exclude = id, id` keeps a jar running as a mod. A jar that registers
nothing itself (no blockstate or item model file, no use of Forge's registry event or `GameRegistry`: a pure code library such as CodeChickenLib) and that another 1.12.2 mod requires runs beside the native
build as `<id>_legacy`, because its add-ons need what its own startup sets up (its blockstate loader, sprite lists). The 1.12.2 Tinkers' Construct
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
- `TFConfig.dimension.dimensionID` is the 1.12 id of the native dimension in the world being played, set again for each world and server;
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
   it is a 1.20.1 library of `libraries.tsv` whose native build is API compatible (Architectury, Curios, GeckoLib, Patchouli, Iron's Spells, Cloth Config, Resourceful Lib,
   Jade, ...): the legacy jar is skipped and its dependents link against the native build. Report: `native bridge: replaced by <id>`.
   **Automatic fallback for code-only libraries.** Whether a bridged library is *code only* is decided from the 1.20.1 jar (`LibraryState1201`): no use of
   `DeferredRegister`/`RegisterEvent`/`NewRegistryEvent`/`RegistryBuilder` or Architectury's registries, no network channels, no capabilities and no mixin config
   with mixin classes (a mixin patches vanilla, so two copies would both patch it; a config is recognised by its content, any name: `x.mixin.json`, `mixins.x.json`). The `libraries.tsv` flags `codeOnly` / `stateful` (4th column, next to `sideBySide`)
   override a wrong guess. When a code-only library's native build is installed, its 1.20.1 copy is in the pack and a mod that depends on it has references the native
   build does not have (`LibraryApiCheck1201`: class gone after the table renames, or method not declared on the native class or its supertypes, no call/member row
   for it, nor a JDK supertype's method such as `ordinal()`; fields and Forge-named descriptors are not judged), the planner runs the 1.20.1 copy as a unit (step 2) instead of leaving the references unresolved,
   and says so in the report line of the library (`side-by-side: ... Cloth Config API is code only (...) and the installed native build lacks references of x.jar (n, e.g. ...)`).
   A copy of an older generation (1.16.5 to 1.19.2) next to the native build runs side by side for the mods of its version whether it is code only or not
   (PlayerAnimator 0.4.0 for 1.16.5 beside PlayerAnimator 2.x). Such a copy runs without its mixins (the native build patches the game), so a
   1.16.5 mod that asks whether the library is installed is told yes for the copy only when the copy's player mixin is on the player class; today it
   is not, and the mod runs its "library missing" path (no animations). Mods of 1.17.1 to 1.19.2 get the same answer for their version's copy.
   A mod whose library copy is not in the pack gets the note `installing the 1.20.1 copy of the library lets this mod load` (in place of the 1.21.1 build unless the library is code only); judged for it are classes of the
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
3. **Skipped** with a report line (switch off, `exclude`, no packages to isolate, or the older rule "another file holds the same mod for a newer Minecraft or in a newer version" within one hosted version: a 1.16.5 and a 1.19.2 copy of a library are both hosted as 1.20.1, and the 1.19.2 copy is kept).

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
both hosted in full and the isolated older copy is of the 1.7.10 family (1.2.5 to 1.7.10) or a 1.12.2 mod, that copy registers its content under its unit id
(Tinkers' Construct 1.7.10 next to 1.12.2: `tconstruct_l1710:...`, the 1.12.2 copy keeps `tconstruct:...`; Blood Magic 1.12.2 next to 1.20.1:
`bloodmagic_l1122:...`, the 1.20.1 copy keeps `bloodmagic:...`). Both copies registered the same names before, and the second registration of each was
dropped. A command, data pack or script that says a plain name only the older copy has finds the older copy's entry (`core/PlainNames`, aliases in the
registries); a name both have is the newer copy's. Legacy lookups by name (`GameRegistry.findItem("TConstruct", ...)`) are unchanged. Report line: `side-by-side: ... its content registered as <id>_l1710:...`.
A mod that is alone keeps its plain names. For the two groups:
  - *1.7.10 family:* no asset files are named after registry ids, so nothing else moves.
  - *1.12.2:* blockstates, models, textures, lang files, recipes, loot tables and advancements are named after the id, so `UnitNamespaces1122` moves the copy's
    `assets/<id>` and `data/<id>` folders to the unit id and rewrites the names in the files the game reads. The mod's own code keeps seeing `<id>:...`:
    `UnitIds1122` translates where a legacy name meets the modern game (registries, resources, packs), and `ResourceCompat` finds the moved files for `getResource`.
  - *Worlds of both groups:* a world made while the older copy was alone keeps its blocks, items, entities, effects, statistics and advancements: `core/UnitWorlds` notes in
    `data/legacyconnector_units.dat` whose names the plain ones were and changes them to the unit id, players at the start and each chunk when it loads.
    Before a player's file, statistics or advancements are changed they are copied, with `level.dat`, to `legacyconnector_backups/<date>` in the world (only the files that
    change). Dimension folders and saved data get a new name in one step each and are not copied; taking the newer copy out gives them the old name back. A start that ended
    half way is continued, or taken back, by the next one. If the copies cannot be made (no space), the players' files stay as they are, with one line in the log: players then
    get the names as they join, and the next start tries again. Statistics and advancements are not renamed until then.
    With C2ME 0.3.0's option `ioSystem.gcFreeChunkSerializer` (off by default, gone in 0.4.0) chunks are marked as well (`C2meRawChunkUnitWorldsMixin`).
  - *Saved data:* both copies may name a file alike (`BloodMagic-SoulNetworks.dat`). `core/SavedDataFiles` keeps the legacy one as `legacy_<name>.dat`, and moves a file
    the legacy mod wrote before the newer copy came to that name, so the newer copy does not read it as its own.

Older versions (1.4.7 to 1.12.2) already relocate packages shared
with modern mods or another version through `CrossVersionPackages`; the unit adds the id isolation there. Per-library overrides: `experimental.sideBySideLibraries.include`/`.exclude`.
Implementation: `loader/.../SideBySide.java` (plan, relocation), `SideBySidePlanner.java` (decision), `Forge1201Transformer` (1.20.1 application).

## Known limit: one copy of a class that several mods ship

When several mods of one legacy version ship the same package unrelocated, the game loads one copy of each class (`SplitPackageResolver`: one copy serves a
whole library). A mod built against another copy can then miss members. Forge has the same limit: its single class loader also loads one copy for all mods
(1.7.10 takes jars by file name), so this is not counted as a loss, although the mod that misses out need not be the same one there. Checked for Backhand and The Offhand Mod
on 1.7.10, which both ship `MysteriumPatchesFixesO` with different fields: Backhand's copy is the one loaded on Forge and here, and The Offhand Mod misses
its own fields. A static check of the full test sets on 2026-12-22 compared our choice with filling a library's absent classes from the next best copy.
Missing members, ours against that: 1.7.10 (696 jars) 16 against 25, 1.12.2 (706 jars) 34 (Resourcify) against 12 (Favorita), 1.8.9 (596 jars) 10
(Safra, Modifier Keybinds, Pets Mod) against 0. Neither choice is right for every mod, so ours stays. The counts cover only classes the two choices serve differently,
and nothing was run in a game for them.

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
  for that version, as before, and the log names one missing member. The same holds for a class in the other mod's own package that no installed
  jar has (Guide-API 1.7.10's `EntryUniText`, gone in 1.12.2). A method the translation takes out because its signature names a class that
  exists nowhere (a handler for an event the other mod dropped) does not count (`transform/StrippedAhead`). A rewritten API needs an adapter in `compat/` that feeds the
  other version's registry (Tinkers' Construct 1.12.2 add-ons on 1.7.10 Tinkers is one, see `compat/tinkers/Tinkers1122On1710`). The
  result is cached in `.legacyconnector/cache/cross-version-fit.txt` and reaches the runtime as `legacyconnector.crossVersionMods`.
- **Mods that ask FML for another mod.** The above is for mods that ask a shim's own loader (1.12.2 and older). Mods translated in place (1.13 to
  1.20.1) and native mods ask FML, which knows a mod by its id alone: the 1.12.2 release of a mod answered a 1.20.1 mod that was written with
  the 1.20.1 one, and the asker went on to use classes that are nowhere. The loader (`AskedMods`) now looks, once the mod files are
  sorted, at the classes such a mod names in a package named after a mod that is hosted here for another version family. If one of them is in no
  installed file, that mod is absent for this asker: `ModList.isLoaded`, `getModContainerById` and `getModFileById`, in the `LoadingModList`
  too (mixin plugins), directly, through a library's `isModLoaded(String)` or from the asker's mixin. Every other mod still sees it, also one that
  asks through a helper of the asker, and so do the layer and its addons. The log names
  asker, mod and the first missing class. An asker that names no class of the mod, has all it names, or requires the mod hears yes as before; a
  native release is not judged, and neither are members that changed in a class of the same name. Results are cached in
  `.legacyconnector/cache/asked-mods.txt`. Switch: `legacyconnector.askedMods=false`.
- **Optional interfaces of a mod hosted in another version.** An `@Optional.Interface` stays on a class when only another version's jar holds
  the interface (it was removed as absent). The class gets the interface's methods in that version's shape, which call its own: RFTools
  1.7.10's machines answer 1.12.2 Ender IO's `IRedstoneConnectable` (a position and a facing for three coordinates and a direction). Class
  files older than Java 7 reach the conversion through the same kind of generated helper as their calls. A method the class has no
  counterpart for answers nothing (false, 0, null). In the other direction, a tile another version's code gets from its world is a view, and a
  check for an interface sees the hosted mod's own tile behind it (1.7.10 RFTools' power monitor on a 1.12.2 capacitor bank).
- **A dependency installed only for another version.** A required dependency that only another version's jar provides, whose API there
  does not link for the dependent (EnderIO 1.12.2 given only EnderCore 1.7.10), is a missing dependency: NeoForge's missing-dependency
  screen names it with the folder to put the right build in (`LegacyDependencies.otherVersionOnly`, run once the fit is known). Before, the
  dependent failed while constructing on the library's missing classes, which read as a layer defect.
- **Declared version bridges (mods reached by data only).** Some add-ons reach another mod only by data: `isModLoaded`, `findItem` with
  that mod's own old names and metadata, the ore dictionary, IMC messages in its old formats. No code of theirs links to its classes, so the fit
  leaves it absent, and plain presence of the mod in another version flips nothing. A bridge declared under `compat/`
  (`core.crossversion.VersionBridges`: old names and metas and the hosted items they became) makes the hosted release answer them while it runs
  and the add-ons' own release is not installed: the mod counts as loaded for their version, its old names are items and blocks from their
  preInit on (`VersionBridges1710`, bound to the hosted items once that version's registry events ran), the ore dictionary already answers
  across versions, and old message formats go through `CrossImc.registerTranslator`. The bridge also gives the old release's name and version,
  and the add-ons' mod list (`Loader.getIndexedModList`) holds that entry while the bridge is active, so a version check reads the release the
  add-on was written for. A target may also be a modern id (`=enderio:hootch_bucket`), for a filled bucket or a block without an item. When the
  hosted release takes a metadata value but lists no subtype for it (tin powder in a pack without tin), the stack is the hosted item's first
  variant with the hosted meta on it, as that version's own stacks are, and reads back as the old name and meta.
  Add-ons that do link to the mod's old classes are served by rows of `cross-fills.tsv`, which `include`s the table a bridge keeps in its own
  folder (`legacyconnector/compat/enderio/cross-fills.tsv`): `class` rows name the class that took an old one's place, `members` rows a method
  whose shape changed too much to convert, and `static` rows the old main class's item and block fields, whose reads answer the bridged item of
  that name. None of these rows applies when a jar of the add-ons' own version holds the class. EnderIO 1.7.10 over a hosted EnderIO 1.12.2 is one
  (`compat/enderio/EnderIO1710On1122`): 1.7.10 Simply Jetpacks' Dark Soularium alloy and flight control unit soul binding reach the 1.12.2
  alloy smelter and soul binder, and JEI. Flaxbeard's Steam Power reads `EnderIO.itemAlloy` and `itemMaterial`, RFTools the capacitor bank's
  stored power (`IPowerStorage`), and BuildCraft Compat the item conduit's connections. `recipe:alloysmelter`, `recipe:sagmill`, `recipe:vat`, `recipe:enchanter`, `recipe:slicensplice`
  (XML) and `recipe:soulbinder` (NBT) are rewritten as 1.12.2 recipe XML and sent as `recipe:xml`, which 1.12.2 EnderIO's own loader reads.
  They go under the sender's id marked `(1.7.10)`: 1.12.2 EnderIO groups IMC recipes by sender and refuses a duplicate name inside a group,
  and a mod present in both releases (EnderCore) sends its own 1.12.2 recipe for the same enchantment.
  An enchanter recipe is named the way EnderIO names its own (`Enchanter: <enchantment>`), so it replaces the recipe for that enchantment as
  1.7.10's merge did. It names the 1.12.2 enchantment with the same translation key (vanilla's keep their numeric ids) and costs what 1.12.2
  charges for that enchantment (`costMultiplier="1"`, the value EnderIO gave all of its own recipes when 1.12.2 dropped the cost per level).
  The powered spawner's blacklist and cost multipliers go into 1.12.2 EnderIO's entity data registry right after its IMC handler has read
  its spawner file (`CrossImc.afterImc`); a cost replaces the value on that entity's entry and keeps its other settings, as 1.7.10's cost map
  did. The soul vial blacklist goes as 1.12.2's own `soulVial:blacklist:add` with the entity's registry name; entity names are those the
  sender gave (Blood Magic 1.7.10 sends its demons' bare names, which never matched their registered names in 1.7.10 either). Fuels,
  coolants, the painter lists and the other keys 1.12.2 still reads go through unchanged. Not carried over (logged): disabled recipe groups,
  a slice'n'splice recipe with an empty slot (1.12.2's reads exactly six inputs), and an enchantment that has no 1.12.2 counterpart of the
  same name. A deliberate difference from 1.7.10: 1.7.10 EnderIO passed its message key instead of the XML to the slice'n'splice parser, so
  `recipe:slicensplice` added nothing there. 1.12.2 EnderIO reads the XML properly, so the message is translated as the sender meant it. ME and OpenComputers conduit names bind only when those modules load, as in 1.7.10.
  Both platforms post the IMC event to every mod, with or without messages, as FML does (1.12.2 EnderIO reads its recipe files there).
- **Another version's coremods.** A coremod's hooks into a mod that the pack runs in another version's release go into that release
  (`transform/ForeignCoremods`, called from the locator's coremod patcher). For example, Incorporeal (1.12.2) hooks its corporea inhibitor
  and inventory wrap into the hosted 1.7.10 Botania. FML ran every transformer on every class, so this matches what the coremod expects. A
  class gets another version's transformers only when that version's jars hold no class of that name and their code links to the class's jar,
  and never Minecraft's, Forge's or the layer's own classes. The target method can differ between releases, so each call a transformer adds
  is checked against what the method holds in the slots its arguments come from. Where a slot holds another type than the hook takes, a
  `cross-fills.tsv` `adapt` row converts it: 1.7.10's `IInventory` becomes 1.12.2's `InvWithLocation` (a fill over the 1.7.10 inventory
  that converts back when 1.7.10 code takes it). When nothing can tell, or the types differ without an adapter, the class stays as it was
  and the log says why. Classes compiled for Java 6 call the hook through a static helper of the class, not `invokedynamic`.
  The hook's own code then works on the other release's objects. A game method or field of the hook's version that the object lacks (the
  1.7.10 spark's `getPosition()` and `world`) is called on that version's view of it (`CrossCalls.viewMethod`, `viewField`; phantom
  fields through their `mcc$get$` accessor). A list whose generic type names a mod's own type and no game type (`List<ICorporeaSpark>`)
  passes as it is: the hook removes entries from the caller's live list. A check for an interface that one of the add-on's hybrid classes
  implements (`instanceof ICustomWrappedInventory` on a tile its world handed out as a view) sees through views, as checks for the class do.
- **What a client is told about a 1.12.2 tile entity** is what 1.12.2 told it: a block update sends the tile's `getUpdatePacket` and nothing when that is null
  (the default); a chunk being sent carries its `getUpdateTag`, by default id, position and `ForgeData`. A mod whose machine sends nothing itself shows its
  contents only in its own window, as in the original. 1.8.9 had no update tag: the `getDescriptionPacket` of a 1.8.9 mod's tiles follows the chunk
  (`v1_8_9/bridge/TileDescriptions189`).
- **Tiles built on another version's tile.** A 1.12.2 tile entity whose superclass is a 1.7.10 mod's tile lives in the 1.7.10 world, where
  mods find inventories by `instanceof IInventory`. If it answers 1.12.2's item handler capability, it also gets 1.7.10's `IInventory`
  over that capability (`CrossVersionCalls`, `v1_12_2/bridge/HybridInventory1122`), unless a class above it already is one. Incorporeal's red
  string liar becomes a corporea inventory this way. A 1.12.2 override with the very descriptor of the 1.7.10 method whose generic
  signature holds 1.12.2 game types (`List<ItemStack> countItems(CorporeaRequest)`) is renamed to `mcc$own$<name>`. A method under the
  original name adapts its list to 1.7.10 stacks for the 1.7.10 caller.
- **Blocks built on another version's block.** A 1.12.2 block whose superclass is a 1.7.10 mod's block stores the 1.7.10 block's metadata.
  Its 1.12.2 states are those the parent's 1.12.2 release defined, registered per parent class with the mapping that release's
  `getStateFromMeta`/`getMetaFromState` made (`v1_12_2/bridge/HybridStates1122`, e.g. Botania's red string `facing`); a parent with none
  has the one plain state. Known limit: a block that defines its own states (`createBlockState`, `getStateFromMeta`, `getMetaFromState`)
  below such a parent keeps the parent's states. None is known: in a scan of 3341 1.12.2 block classes that define their own states
  (the local corpus, December 2026), only two extend a class that a 1.7.10 jar also has (OpenBlocks on OpenModsLib's `OpenBlock`, EnderIO
  on EnderCore's `BlockEnder`), and both add-ons require their library's 1.12.2 release (see "A dependency installed only for another
  version" above), so neither becomes a hybrid.
  Such a block registers under its add-on's name when the add-on's registry event takes it. One that no registry takes (an add-on that
  swaps a parent mod's `ModBlocks` field in preInit, as Botania Tweaks does for the terra plate, crate, pylon and fluxfield) registers
  after the 1.12.2 block event under the name its parent asked for, in the place of the block registered there, when a static field of the
  class that made that block (Botania's `ModBlocks`) holds it now. 1.12.2 Botania registered whatever those fields held in its own registry
  event; 1.7.10 Botania registered its blocks in preInit, before the add-on swapped them (`Hybrid.Host.registerUnclaimed`). A hybrid only
  its add-on holds (ExtraBotany's creative-tab flower) stays unregistered, as in 1.12.2.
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
- **Fields by position** (1.20.1 and the other in-place versions: see [Legacy 1.14.4](Legacy-1.14.4.md), slice 14). Some mods take a game class's field by its index, through FML's `ReflectionHelper` index methods or straight from
  `getDeclaredFields()[n]` (Speedster Heroes reads `EntityLivingBase` field 49, `isJumping`). The shim declares its fields in another order, so
  both answer from `legacyconnector/v<version>/field-order.txt` (`LegacyFieldOrder`, written by `tools/gen_field_order.py`). For 1.12.2 and
  1.7.10 the table holds the order of Forge's patched classes, rebuilt from the vanilla jar and Forge's binary class patches; only names and type
  kinds are stored. A field of the table the shim lacks keeps its slot as a stand-in of its kind that holds its value per object (the
  coremod field stand-ins, `CoremodFields.standIn`), so later indices stay right; the shim's own extra fields come last. 1.6.4 and older
  mods, which run on the 1.7.10 shim, get Forge 1.6.4's order from a 1.6.4 table built the same way (keyed by the 1.7.10 class names
  through the forward layer's class renames; Thermal Expansion 1.5.2 reads `FurnaceRecipes` field 3, Forge's `metaSmeltingList`); for a
  class that table lacks, the 1.7.10 order without the fields 1.7 added to most classes (`logger`, `__OBFID`). 1.5.2 and 1.4.7 mods
  count their own version's fields: 1.6 rewrote classes such as `StringTranslate`, whose field 1 was the `translateTable` RedPower's
  `Config` reads. Their tables come from the 1.5.2 / 1.4.7 client with Forge's patched classes laid over it (its universal zip holds them
  whole), named through the loader's `legacy/<version>/notch.txt`; a class those tables lack answers as for a 1.6.4 mod. 1.2.5 mods (hosted
  as 1.4.7 ones) get Forge 1.2.5's table (its client zip over the 1.2.5 client, named through the 1.2.5 -> 1.4.7 join table): 1.3 to 1.4.7
  rewrote `InventoryPlayer` (field 4, the cursor stack), `Minecraft` (field 1, the static instance 1.2.5's
  `ModLoader.getMinecraftInstance` read), `RenderEngine`, `RenderGlobal` and `EntityLiving` (field 78, `jumpTicks`). The run time tells a
  1.2.5 mod's frames from 1.4.7 ones (`Ids.sourceVersionOnStack`); the shim declares the fields those reads name (`theMinecraft`, the
  phantoms `InventoryPlayer.itemStack` and `EntityLivingBase.jumpTicks`). Methods keep the JVM's order, which never matched the source order.
- **Fields by their old names (1.6.4 and older).** A mod of 1.6.4 or older that asks for a game field by name (`getDeclaredField`, its own
  version's MCP name, SRG id or notch name) on a class or field 1.7.10 renamed gets the 1.7.10 field through the same forward tables the loader
  renames its bytecode with (`NotchNames.forwardField`; methods the same way, `forwardMethods`, each candidate tried with the given parameter types; the runtime carries copies of the tables under `legacyconnector/forward-names/`):
  Smart Moving 14.6 reads `NetServerHandler.ticksForFloatKick` ("f"), 1.7.10's `NetHandlerPlayServer.floatingTickCount`. 1.6.4's
  `NetworkListenThread` (`server.getNetworkThread()`, gone in 1.7.10) is a live view of the players' legacy connection handlers: a mod that
  swaps a player's handler for its own subclass (`connections.set(i, handler)`) makes it that player's `playerNetServerHandler`. When
  that subclass overrides `handleFlying` or `handlePlace`, the host's movement and use / place packets go to the override as 1.6.4 packets, and
  its `super` call runs the host's own handling of the same packet (`HandlerOverrides164`): Smart Moving 14.6 turns its movement hunger
  batch on and off around it and lifts the eye height of an item used while crawling. The other client packets the host handles on the server
  thread go the same way (`HandlerOverrides164.Method`): digging, held slot, arm swing, entity action, entity use / attack, respawn, window
  close, enchanting, abilities and riding input, each built as the 1.6.4 packet a 1.6.4 client would have sent. Not dispatched: chat,
  keep-alive and sign text (the host handles them on the network thread; 1.6.4 ran every handler method on the server thread), custom
  payloads (ModLoader's and Forge's channels have their own path), and modern packets with no 1.6.4 shape (off-hand actions, interact-at,
  window clicks, creative slots).
- **Coremods of 1.6.4 and older on the 1.7.10 shim.** Their mods run on the 1.7.10 shim classes, so a coremod's changes to Minecraft's classes
  are changes to those: the loader finds the shim class under the host's prefix when the version has none of its own (`CoremodInPlaceSwaps.shimClass`),
  and the run time reads the version's swap list as 1.7.10's (`ClassSwaps.host`), so Player API 1.6.4's in-place swaps reach the modern player.
  Code a coremod added at the end of a constructor runs with the arguments in that constructor's own shape (the tail passes its descriptor to
  `mcc$takeLegacyConstructorArgs`; 1.6.4's `EntityPlayerMP` takes the player's name where 1.7.10 takes a profile). A public method a coremod added
  to a Minecraft class together with an interface links from every jar of the set, not only from the jar whose mixin adds it
  (`CoremodAdditionMixins.addedThroughInterface`: Smart Moving 1.6.4 calls Player API's `getMcField` on the player class itself).
- **ModLoader custom payloads (1.6.4 and older).** A channel registered with `ModLoader.registerPacketChannel` reaches
  `serverCustomPayload(handler, packet)` on the server (the sender's own connection handler) and `clientCustomPayload(handler, packet)` on the
  client, as FML's ModLoader did; the base class passes both on to `receiveCustomPacket`, so mods that only override that keep working.
- **ModLoader world-load tick (1.3 to 1.6.4).** FML's ModLoader ran the client in-game hooks after a world loaded, before the player's first
  tick; a mod may set up there what its first packet needs. The hooks run when the client player joins a world or is recreated (respawn,
  dimension change), before it ticks (`ClientWorldLoadTick164`); 1.2.5 mods are left out (ModLoader 1.2.5 had no such tick).
- **Food exhaustion and movement statistics** are player swap slots (`EXHAUSTION`, `MOVEMENT_STAT`): a player class that overrides
  `addExhaustion`/`addMovementStat` (a swapped class, or Player API's in-place swap) gets the modern player's `causeFoodExhaustion` and
  `checkMovementStatistics`.
- **Repeated stack traces.** Legacy mods often catch an error in code that runs every tick and call `printStackTrace()` (a tile
  entity's update loop), which floods the log when the error repeats. The loader sends those calls to `ThrowableCompat`, which prints the
  same trace (exception class and top frames) in full three times, then one line at 10, 100, 1000... repeats with the count.
- **Sign text from structure generators (1.7.10).** Generators write `signText` straight after placing a sign and never mark it changed
  (the sign was the tile entity itself on 1.7.10). Sign views handed out during a generation step are written back to their modern signs
  when the outermost step ends; a sign without a level yet gets the text on the block entity alone.
- **Mod fences (1.7.10).** `BlockFence` has 1.7.10's fence shape for mods' fences that extend it: a post with a bar to each connected
  side, collision 1.5 blocks high, not opaque, render type 11, and connections to fence gates. Vanilla fences keep the modern shape.
- **Baubles' slot array.** `InventoryBaubles.stackList` mirrors the Curios slots when the inventory is made (one per player: `PlayerHandler`
  answers the same object until the player object changes); entries a mod replaces go to their slots on `markDirty` or `syncSlotToClients`.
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
- **What old mods keep in `level.dat` (1.7.10, 1.12.2; `core/WorldNotes`).** Game rules added by mods, 1.12.2's `WorldInfo.setDimensionData` (one table for all
  worlds; the tag handed over is the one that is saved), and the dimension numbers used so far (`getNextFreeDimId` never gives one twice) are saved in `level.dat`
  under `legacyconnector_world`; a world last saved by the old version is read from Forge's own places. A coremod whose container is a `WorldAccessContainer` has its
  compound beside `Data` under its mod id, as in Forge; `readData` runs before the first world is made and not for a new world. If it fails to write, its last data
  stays. 1.12.2's `WorldProvider.onWorldSave` is asked for every dimension but the overworld before the overworld is saved. `getChunkSaveLocation` (both versions) is the folder the mod's provider names
  (`getSaveFolder`, `DIM7`) for a mod dimension that is new, so mods find there what they wrote; a small `legacyconnector-dimension.txt` in it names the dimension. The game's own files
  (chunks, entities, saved data) stay in `dimensions/<mod>/<name>`, where the old region file classes and the deletion of a dimension by its folder are led. A dimension that already had files
  keeps that folder as the answer, as do the Nether and the End (`DIM-1`, `DIM1`); no file is moved. In a 1.7.10 world,
  files a mod wrote through it from another dimension with an earlier build are still in the world's folder, where the mod no longer looks: move them to `DIM-1`, `DIM1` or `dimensions/<mod>/<name>` by hand.
- **"Optimize World" keeps what mods and the layer have in `level.dat` (all versions; `core/UnreadWorld`).** The game writes that file anew without opening the
  world. The old names, aliases, numbers, game rules, dimension data and coremod data, and every other part the game does not know, are taken from the file as it was;
  what is missing is asked about at the next opening.
- **Renamed content of saved worlds (`core/MissingContent`, `MissingMappings1201`).** What a mod renamed is an alias saved in `level.dat`. When a later version of the
  mod renames it again, the first name leads to the newest one. An alias whose target is gone is kept, and works again when the mod is back; so are the aliases of
  mods that are not installed at the moment and parts a later build wrote. A damaged list is used as far as it can be read and stays in the file beside the new one
  (`legacyconnector_names_unreadable`).
- **Deepslate ores of saved worlds (`core/TwinNames`; 1.7.10, 1.12.2, 1.16.5).** The deepslate forms the layer gives old ores follow the ore through every new name
  it gets, as block and as item: one of a new id rule, of a renamed subtype, or of the mod itself. They are listed in `level.dat` beside the version's names
  (`twins`); one that is not made any more reads as the plain ore, and one whose ore is gone is asked about with it.
- **Mods' own game rules (1.7.10, 1.12.2; `core/commands/OldGameRules`).** `/gamerule` shows, sets and offers the rules mods add. A 1.12.2 mod that runs the command with a
  new name makes the rule, as 1.12.2's command did; a player who types a name nobody knows gets the game's error. 1.12.2 mods hear of a changed rule by `GameRuleChangeEvent`.
  1.7.10: rules a mod creates with `addGameRule` are shared by every dimension of the server, as they were. A mod's rule named after a vanilla one (`<prefix>_doWeatherCycle`, ...) also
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
| 1.13.2 to 1.16.5 | `@WailaPlugin` / `IWailaPlugin.register(IRegistrar)` (the API HWYLA 1.10 and Jade 2 share): head, body, tail and item providers of blocks and entities, entity overrides, data providers, options (in Jade's settings), tooltip renderers, `WailaTooltipEvent`, `WailaRenderEvent`. The mods link to the layer's copy of the API (`compat/hwyla`, rows in `forward/1.16.5/lib-classes.tsv`); block decorators are not drawn. 1.17 and 1.18 mods use another API under the same names (Jade 3 to 5, and WTHIT): not bridged | not bridged | native Curios |

Block decorators of 1.7.10 and 1.12.2 mods draw in the world as Waila had them do, and their tooltip renderers draw in Jade's tooltip. Lines with Waila's column marks are laid out in columns that run through head, body and tail (1.7.10). Multipart (FMP) providers are accepted and ignored.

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
| Villagers | `VillagerRegistry` ids, skins, trade handlers, village creation handlers | `<mod>:<name>` professions as a modern mod registers them (`witchery:apothecary`, "Apothecary"): the name is the skin file the mod's code sets for the number, else the field that holds the number, else `villager_<id>` (`core/entity/OldVillagerNames`); the ids of older builds (`minecraft:villager_<id>`) stay aliases, so saved villagers keep their job, trades, clothes layer; some new unemployed villagers take a legacy profession; legacy village buildings are elements of the vanilla village house pools with their 1.7.10 share (see [World generation](World-Generation.md)) |
| Villagers (1.8.9 to 1.12.2) | `VillagerProfession` registry entries, 1.8's numbered professions, careers, `chooseForgeProfession`/`chooseProfession` of village pieces | modern professions under the same id with the mod's villager and zombie skins (`core/entity/LegacyProfessions`, shared with 1.7.10), named after the first career; the trades of all careers of a profession are one list. Not run in a game yet |
| GUIs and containers | `GuiHandler`, `Container` | menus and screens |
| Networking | FML `SimpleNetworkWrapper` / channels, tile update packets | NeoForge payloads; tile updates ride the block entity data packet (a mod's own `S35PacketUpdateTileEntity` subclass with its own wire format, such as a sync of only the changed fields, goes as its class and bytes and is rebuilt for the tile's `onDataPacket`) |
| Commands | `ICommand`, server command manager | Brigadier; arguments suggest what the command's `addTabCompletionOptions` (1.12.2: `getTabCompletions`) returns |
| Dimension physics | `WorldProvider` gravity, fall damage and sound attenuation (Galacticraft's `IGalacticraftWorldProvider`) | gravity attribute, fall damage multiplier, client sound volume per dimension |
| Chest loot | `ChestGenHooks.addItem` for dungeon, mineshaft, pyramid, stronghold, village and bonus chests | an extra pool on the matching vanilla chest loot table, with the draws and odds of the old game's list; chests that legacy structures fill from one of these categories get the matching modern loot table instead, so the pack's loot (and modern mods' loot modifiers) applies |
| Blocks and potions of the game a 1.7.10 mod extends | leaves, crops, ores, chests, cakes, doors, tall plants, spawners and `ItemPotion` answer as 1.7.10's classes did for whatever the mod does not say itself (sapling chance, seeds, Fortune, chest window, contents and comparator, two-block plants, drinking and throwing); the game's own blocks keep today's rules |
| Fishing loot | `FishingHooks` fish, junk and treasure entries (MineFactoryReloaded's junk) | a global loot modifier swaps a catch of the same category for a mod entry with its 1.7.10 weight share |
| Brewing | `Item.getPotionEffect` ingredients, `PotionHelper` potion values and requirements | one brewing recipe running 1.7.10's potion values: mod ingredients and mod-effect potions brew as in 1.7.10 (redstone, glowstone, gunpowder apply), vanilla potions stay vanilla, water breathing (pufferfish) is back |
| Biomes, world types, mod dimensions | `BiomeGenBase`, `GenLayer`, `WorldProvider` | data-driven biomes placed by climate (TerraBlender regions, or Legacy Connector's own placement without it), legacy world types as their own biome source, `legacyconnector:dim_<id>` |
| World generation | `IWorldGenerator`, decorators | one placed feature per legacy generator (`<mod>:legacy_worldgen/<generator>`) and one per generator for the layer below y=0 (`<mod>:legacy_worldgen_deep/<generator>`), added by biome modifiers |
| Events | Forge/FML event buses | NeoForge event bus |
| Sounds, potions, creative tabs | `SoundHandler`, `Potion`, `CreativeTabs` | sound events ([details](#sounds)), effects, tabs |
| Stats and achievements | `StatList`, `AchievementList`, `StatBase.addStat` | general stats count in their modern counterparts, mod stats become custom stats named after their legacy key (OpenBlocks' bricks dropped); the stat file reads them back |
| Translations | `.lang` files, `LanguageRegistry`, `StatCollector`/`StringTranslate`/`I18n`, vanilla 1.7.10 keys (`tile.stone.name`) | converted `lang/<code>.json` files, a generated lang file, and legacy keys resolved on a miss of the modern language ([translations](#translations)) |
| Coremods that patch mods | `IClassTransformer` plugins | applied to mod classes before translation |
| Java 8 → 21 | reflection hacks, removed JDK classes | `ReflectionCompat`, `ResourceCompat`, JDK stand-ins |
| API drift between mods | a library method whose return type changed | relinked to the installed signature |

**Metadata of air (1.7.10 and older).** Every position of a chunk section had four bits of metadata, air included, and mods left marks there (which way the
plant beside that air grows). Air a legacy mod gives a metadata other than 0 is the block `legacyconnector:air_with_metadata`, which is air to the game and
`Blocks.air` with that metadata to legacy code. As in 1.7.10 the mark needs another block in the same 16-block section, and a generator's block and
metadata arrays (`new Chunk(world, blocks, metadata, x, z)`) never carry one.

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
- **Running** (`TopServer1122`): Jade asks the server for data when the player looks at any block or entity; the server wraps
  player, world and state as legacy objects and runs, in TOP's order, the config providers, the display overrides, the block's own
  `IProbeInfoAccessor`/`IProbeInfoEntityAccessor`, then the providers. Sneaking gives `ProbeMode.EXTENDED`. A provider that throws leaves TOP's line "Error: <its id>" and is named once in the log.
  A display override that answers true replaces the standard part only: Jade's name and mod lines go, the providers still add theirs. What a config provider
  turns off (energy, tank, harvest level, ...) is sent along and Jade's own line for it is left out (`LegacyJadeTop1122.linesOf`).
- **Wire format** (`TopNode`): the tree (text, item, item label, progress bar, icon, entity, custom element, vertical/horizontal layouts) is saved into Jade's server data
  (capped at 96 nodes). The client (`compat/jade/LegacyJadeTop1122`, `TopElements1122`) puts each part of the box into Jade's tooltip with TOP's sizes, spacing, alignment and
  borders (`compat/top/TopLayout1122`), resolves `{=x=}` style classes in TOP's colors and `{*key*}` translations.
- `DefaultProbeInfoProvider` is a no-op (Jade shows names, harvest info and tanks itself).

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
| Hive frames (`IHiveFrame`) | taken by the frame slots of Forestry CE's apiary, with the frame's own modifier and wear; frames built against Forestry 3.x, which were the modifier themselves, too |
| Apiarist armour (`IArmorApiarist`, helper) | Forestry CE's bee protection capability on legacy armour; the helper counts modern apiarist armour too |
| Tabs `tabApiculture`, ... | Forestry CE's creative tabs |
| Forestry 4 item names (`findItem("Forestry", ...)`, `Forestry:sturdyMachine` in recipes) | the Forestry CE items; a name with subtypes (`beeCombs`, `craftingMaterial`, `pollen`, ...) is one legacy item whose metas are the CE items in Forestry 4's order; subtypes CE dropped (pulsating dust, charged/omega drops) read as the first CE item of the name |
| Forestry 4 internals addons extend (`IApiary`, `IApiaryInventory`, `ApiaryBeeListener`, `BeeGenome.getSpecies`, `ItemInventory`, `ContainerItemInventory`, `GuiForestry`) | exact-class re-implementations in the shim (Magic Bees' magic apiary and effect ring); item inventories keep Forestry 4's NBT layout, `GuiForestry` draws only the background (no ledgers) |
| Forestry 4 internals mods with their own bees use (`AlleleHelper`, `EnumAllele`, the fields of `AlleleEffect`, `Fluids`) | the same names over the bridge's allele registry and fluids; mods that also subclass Forestry's genetics (`Bee`, `Genome`, `BeeMutation`, `IBeeDefinition`) still need the original Forestry |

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
With KubeJS installed the two ZenScript folders run as programs instead, handlers and loops included: see
[Recipes](Recipes.md#legacy-zenscript-through-kubejs).

Mods' own recipe files need no translation: Reika's custom recipe files (DragonAPI) and NTM's JSON recipe configs are read by the mods
themselves, and their item lookups by name (`GameRegistry.findItem`/`makeItemStack`, `Item.itemRegistry`, all `ItemBridge.byName`) fall through to modern items as well.

## CraftTweaker 4 scripts and LootTweaker

Legacy recipe callbacks can exchange items through `CraftTweakerMC.getItemStack` and `getIItemStack`. A Java
adapter can pass a CraftTweaker 21 stack's `getInternal()` to the shim's `CraftTweakerMC.fromModern` and wrap
`CraftTweakerMC.toModern(legacyStack)` with native `IItemStack.of`. This preserves native components when a
legacy add-on changes stack count or damage. Ore entries retain their dictionary name and can expose their item alternatives.

Add-ons can also ask an ingredient or stack what CraftTweaker 4 answered: `matches`, `matchesExact`, `contains`, the script form
(`toCommandString`), alternatives (`a | b`), marks, conditions, `transformNew`, names and lore, enchantments, liquids. A changed stack size, durability or
hardness reaches the game only while mods load. An ingredient handed to a recipe (`CraftTweakerMC.getIngredient`) asks the script's object, conditions
included. The members that take script data (`IData`), CraftTweaker's own block, player, world or entity types are not there; an add-on built on
those needs the original compiler (below). Also missing: `CraftTweakerMC.getIIngredient(Object)`, `getIIngredients(List)`, `getExamples`, `mergeIngredients`,
`getIItemStackWildcard`, `getIItemStackList`, `getIItemStacks(Collection)`, `getILiquidDefinition(Fluid)`, `getWeightedItemStackList`,
`getOreDictEntryFromArray`, and `IItemStack.getDefinition`, `removeTag` and `canEditBlocks`: a mod that calls one gets nothing back.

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
to avoid applying it twice. With the bridge on (the default) the original jar does not run beside the native one. A pack running only the original mod continues to use its usual script directory.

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

## Iron's Spells 1.20.1 add-ons

With the NeoForge 1.21.1 build of Iron's Spells 'n Spellbooks installed, 1.20.1 add-ons are linked to it (compared for 3.16.5 on both sides). Without that build
nothing here applies: the 1.20.1 jar and its add-ons are translated together. With both copies present the 1.21.1 one runs, and the log names the jar left out.

* **Registry fields.** `RegistryObject` constants of any bridged library that are a `DeferredHolder`, `Supplier` or `Holder` in its 1.21.1 build are found by
  comparing with the installed jar (`LibraryRegistryFields1201`), not by table rows.
* **Items.** Staffs, magic swords, spell books, curios, upgrade orbs and armour keep the damage, speed, spell slots and attributes the add-on's constructor gave
  them; they become 1.21.1 attribute components or armour materials (`compat/ironsspells/IronsSpellsCompat`). The attribute ids are derived from the 1.20.1 UUIDs.
* **Dropped classes** (`MagicSummon`, `OwnerGetter`, `SimpleAttributeCurio`, `SimpleAttributeSpellBook`, `IronsExtendedArmorMaterial`, `UpgradeOrbTypeData`,
  `Messages`, `PacketDistributor`, ...) have stand-ins in the same package.
* **Item data.** The keys the 1.20.1 mod wrote to a stack's tag (spell container, upgrades, affinity, casting implement, upgrade orb type, ink bottle type,
  furled map, clothing variant, and the older `ISB_Spells`) are the 1.21.1 components, both ways (`compat/ModTagKeys1201`). The same table
  (`legacyconnector/compat/mod-data-1201.tsv`) converts recipes, loot functions and registry files in add-ons' data packs. Spell configs and Curios slot files have the
  same format in both versions. A spell filter of a loot function that names a spell school no installed mod has is left out, as the 1.20.1 mod did, so the
  rest of the chest's loot stays (`migrate/LootRegistryRefs`).
* **Items that wrote their tag into every new stack** (`IBackwardsCompatDefaultNbtItem`, the add-ons' lore books) are asked once while default components are
  set, and what they wrote becomes the item's default components; `pages`, `title` and `author` become the book component the 1.21.1 reader shows
  (`compat/ironsspells/DefaultNbtItem`). Not checked in a game yet.
* **Dropped items.** Arcane salvage and arcane debris are not registered by the 1.21.1 build. When an installed 1.20.1 add-on names one in its data or code, the
  layer registers it under its old id with its 1.20.1 properties (`compat/ironsspells/DroppedItems1201`, loader `compat/DroppedLibraryItems1201`), and the log
  names the item and the add-ons. Without such an add-on nothing is added, and an item the installed build registers itself wins. The layer adds no recipe or
  loot for them; debris is an item only (it was a block). Server and clients need the same add-ons, as for any item.

Not covered: the still older keys `ISBUpgrades`, `ISBEnhance` and `furledMapData`; loot and advancement predicates that test these keys in item NBT; a 1.20.1 world's
own stacks with `ISB_Spells`; add-ons' mixins into code the 1.21.1 build changed (each such hook is left out and named in the log).

## Beds of 1.7.10 and 1.12.2 mods

A mod's bed answers Forge's `isBed`, `getBedDirection`, `setBedOccupied` and `getBedSpawnPosition`; its modern block passes NeoForge's questions on. Its direction is in the metadata, not in a
block state property, and the game does three things only for a bed with that property. `core/HostedBeds` does them for the others: the rules of lying down (night, distance, monsters; a mod's
`PlayerSleepInBedEvent` handler runs after them and may decide otherwise), the respawn point when the sleeper gets up (a mod that wakes somebody says so itself: `setSpawn`), and the place beside the bed. 1.12.2's
`SleepingTimeCheckEvent` is asked when lying down, in any bed, and in every tick of sleep: a hammock may allow the day or refuse the night. Vanilla's beds and beds
with the property stay the game's. Checked by unit tests; a night in such a bed was not played.

## Curative items of 1.12.2 effects

`Potion.getCurativeItems` and `PotionEffect.setCurativeItems` become NeoForge's effect cures (`Cures1122`): the milk bucket is the milk cure, any other item a cure named
`legacyconnector:item/<id>`, as on the 1.7.10 shim, and an empty list means that not even milk ends the effect. `curePotionEffects(stack)` looks for the stack's cure.

## 1.7.10 fluids in the world

A 1.7.10 fluid block stays a legacy block in the world (its modern fluid exists for tanks, stacks and buckets), so the engine's fluid physics
do not see it. 1.7.10 went by the material: a block of the water material was water to everything that asked, whatever mod made it. One place answers
that now (`MaterialWater1710`, called where the game looks for fluids: `Entity.updateFluidHeightAndDoFluidPushing` and `updateFluidOnEyes`), by the old rules:
the box without its lowest and highest 0.4 for being in water (`handleWaterMovement`), the share of the block that is filled for the eyes
(`isInsideOfMaterial`). So `isInWater` and the eyes are true there for everyone who asks: mobs swim up, air runs out, fire goes out, a fall ends softly, the
splash is heard, digging is slow, water hurts whom it hurts, and a path starts at the surface. Oil of the water material counts, as it did;
other liquid materials do not, and lava has its own answer (below). Primed TNT, falling blocks and carts never looked for water and still do not. Items and orbs are in no water by their own word:
its flow takes them along, and that is all: their fire burns on. The boat of a 1.12.2 mod floats on it by 1.12.2's own rules (`EntityBoat.getBoatStatus`).

What moves an entity in it stays the old motion, once: the block's own flow (`velocityToAddToEntity`, 0.014 a tick); for a living thing
`MaterialWater1710.travel` in place of the game's water (a push of 0.02, for mobs 0.04, 0.8 of the motion, a fall of 0.02, 0.3 up at a free edge; no lying
down to swim, no diving by sneaking); 0.8 for arrows, thrown things and fireballs; items and orbs sink as in air; boats and fishing hooks are lifted by
`LegacyBlockCore.thingInWater` and the game's own lift is left out (`BoatWater1710.moves`, `FishingHookModsWater1710Mixin`). Fish bite on it, in the water of
1.12.2 mods too. What a liquid does to a boat and a hook comes after all blocks they are in have acted on them, as in `moveEntity`
(`LiquidLast`), so a thick oil that pulls things down does so at the old pace. A mod's own entity that is not alive looks for a mod's water itself at the start
of its tick (`ModWater1710`). Not water to: mobs that choose where to spawn or swim to by the block, sponges, and the modern game's fish looking for a way.

**Lava of 1.7.10 and 1.12.2 mods** (`core/MaterialLava`, told to the game in the same place). A block of the lava material is lava to everyone who asks
`isInLava`: the box without 0.1 at its sides and 0.4 at its ends in any such block, surface or not. Whoever is in it burns, falls half as far, swims up, and
moves by the old motion (`MaterialWater1710.travel`: a push of 0.02, 0.5 of the motion, a fall of 0.02, 0.3 up at a free edge); its flow carries nobody.
A dropped item is not carried but thrown up when it comes into another cell and at every 25th tick (`LavaHop`), an orb every tick. No path leads through it
(`PathType.LAVA`), and nothing spawns in a 1.7.10 mod's liquid. Primed TNT, falling blocks and carts never asked. A block that holds the game's own fluid or a
modern mod's is left to the game.

**Water of 1.12.2 mods** holds a fluid of the modern game, with a fluid type of its own. `FluidBridge1122.takeOut` takes these out of what the game found
around an entity: of the water material they are the game's water (`isInWater`: arrows and thrown things slow down, water animals breathe, fire goes out, the
splash is heard), of any other they push, float, slow and drown nobody, as the material said. The push is 0.014 whatever the viscosity. The eyes keep the
fluid's own type, which the fog goes by, and count as in water. Items fall in it; orbs and carts are pushed and no more.

With the eyes in a mod's own fluid the fog is the old game's: exponential, thick in the water material (thinner with Respiration or water breathing) and
nearly opaque in the lava material, in the colour of `updateFogColor` (1.7.10: the material's, 1.12.2: the block's `getFogColor`), darkened by the light at
the viewer, the depth and a boss (`FluidFog1710`, `Fluids1122`, `OldFogColor`). The game's own water and lava keep the fog of 1.21.1.

## Waterlogging of legacy blocks

1.7.10 had no waterlogging. A legacy block whose vanilla base class waterlogs in 1.21 (stairs, half slabs, fences, walls, panes and bars,
ladders, trapdoors, signs, chests, ender chests, leaves; `LegacyWaterlogging.waterloggable`) gets a waterloggable host
(`LegacyWaterloggedBlockAdapter`, `LegacyWaterloggedEntityBlockAdapter`: the vanilla `waterlogged` property, buckets and flowing water
through `SimpleWaterloggedBlock`). Legacy tracks waterlog through their rail host (1.7.10 and 1.12.2, `gen_block_hosts.py`). Every other
legacy block keeps a plain host without that property; the next section says which of them flowing water washes away. Legacy writes (`World.setBlock`, `setBlockMetadataWithNotify`) set the
property from the water source at the position, so a metadata change keeps the water and a generator's stairs in the sea are waterlogged,
as modern structures place them. Blockstate files key variants by `meta` only, which matches the waterlogged states too.

## What flowing water and lava wash away (1.7.10, 1.12.2)

The old games asked the block's material alone (`blocksMovement`, and never into a portal or the liquid's own material). 1.21.1 goes by the collision box and
gives many blocks an answer of their own: candles, lanterns and chains stay. For a legacy block on a plain host (`FluidProof`) the first of these that
answers counts:

1. the block tags `legacyconnector:stays_in_flowing_liquid` and `legacyconnector:washed_away_by_liquid`, both empty, for packs;
2. a material that keeps the liquid out: the block stays;
3. a block of a kind today's game has does as that one does, which is asked of the game itself (`WaterKinds`). The kind is told by the registered name, then
   the class name (`water-kinds.tsv`: words, today's block), then by the vanilla class the block extends if its material is that class's. A name that tells two
   kinds (a candle in a flower pot) tells none, and a block whose mod answers `getMaterial` or `blocksMovement` itself has no name here;
4. every other block is washed away, as in the original.

A block that is washed away gives its drops while its tile entity is still there, then its `breakBlock` runs, as in the original. Nothing happens when a world
loads; it happens when water beside the block flows or gets a block update. A mod's own fluid (`BlockFluidBase`) asks the material alone, as Forge's did.

Two more questions the old games asked the material: the last one about a block on a mob's path (`getBlocksMovement`, `isPassable`; `isPathfindable` here), and
what a teleport lands on and rain stops at (`blocksMotion`, set when the block registers).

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
- **Built in code:** `new Advancement.Builder(parent, display, rewards, criteria, requirements)` and builders read with `AdvancementManager.GSON` are
  written back as the 1.12 JSON their parts stand for (`BuiltAdvancements1122`) and converted like the jar files. Criteria of vanilla triggers keep
  their conditions (the instance classes and the predicates `EntityPredicate`, `LocationPredicate`, `DistancePredicate`, `MobEffectsPredicate`,
  `DamagePredicate`, `ItemPredicate` keep the 1.12 JSON their constructors or deserializers were given). A criterion of a mod's own trigger carries a
  reference to the instance the mod built, and the mod's trigger gets that instance when the player's advancements start listening. A mod's own
  `DisplayInfo` subclass stays the display of the legacy view of the advancement.
- **Coremod hooks** (Triumph's BNBGamingCore and similar script mods): "advancements about to be built" gets the builders by id at the start of
  1.21's `ServerAdvancementManager.apply` (views of the files about to load; what a hook removes is left out, what it adds or replaces is converted),
  "advancement file read" gets each file (the 1.12 file of a mod's advancement), and an event the hook answers is posted on the legacy bus
  (canceled: the file is left out; its JSON replaces the file). Criterion granted, criterion completed, visibility, list built and functions
  reloaded were already replayed. "Advancement display read" (the client reading a display in `Advancement.Builder.readFrom`): 1.21 sends its own
  display, so where a hook is listed the server also sends each display a mod built, written by the mod's own `DisplayInfo.write`, when a player
  joins and after each reload; the client reads each through the hook (else 1.12's `DisplayInfo.read`) and the legacy view returns it
  (`AdvancementDisplays1122`). The readers of the vanilla triggers keep the conditions they read: a unit test reads all 1093 criteria of the 1.12.2
  client jar's advancement files (`LC_MC1122_JAR`) and checks each comes back unchanged. "Advancement done" (`AdvancementProgress.isDone`, first
  thing, both sides) lets a hook decide completion, e.g. requirements with negated `!criterion` names. A requirement name a code-built builder gives
  without a criterion becomes a criterion that is never met, so 1.21 accepts the requirements and the hook still sees the name. (BNBGamingCore's own
  transformer looks for `isDone` by its MCP name, which a production 1.12.2 game does not have, so its hook never applied there either and Triumph's
  negated requirements behave as in 1.12: vanilla completion.)
- A mod's subclass of a vanilla instance with its own test (Triumph's `InventoryChangeTriggerExtended`, `PlacedBlockTriggerInstanceExtended`,
  `EnterBlockTriggerInstanceExtended`) keeps its instance where the shim's trigger keeps legacy listeners: inventory_changed, placed_block and
  enter_block (`LegacyListeners1122`; the modern triggers' firing asks them, `LegacyCriterionListeners1122Mixin`, `LegacyEnterBlockListeners1122Mixin`).
  The shim instances have 1.12's `test` methods again. A subclass of any other vanilla trigger's instance is decided by the modern trigger on the
  vanilla conditions (logged). `InventoryChangeTrigger.listeners` and `Listeners.listeners` are a read-only snapshot of the legacy listeners.
- A coremod that replaces `PlayerAdvancements.shouldBeVisible` (BNBGamingCore) is applied to the shim class in place (`CoremodInPlaceSwaps`), so it
  is no hook site: the modern visibility check then asks the legacy view's `shouldBeVisible`, which runs the coremod's body.
- `Item.getByNameOrId`, `Item.REGISTRY` and object holders find the blocks and items of today's mods by name too: the object a stack of the item holds.
- The recipe registry (`CraftingManager.REGISTRY`, `ForgeRegistries.RECIPES`) finds the game's own recipes by name, as 1.12 held vanilla's
  (`GameRecipe1122`: name, result, ingredients, grid size; crafting stays the game's). A vanilla 1.12 recipe named after an item 1.21 renamed
  (`speckled_melon`) is the recipe of the modern item, here and in converted `recipe_unlocked` conditions. The recipes are those of the current
  reload (`ReloadRecipes`), so advancements built in the same reload find them. `PlayerAdvancements.progress`, `visible`, `visibilityChanged` (adding marks the advancement's tree for a
  visibility update) and `shouldBeVisible`, and `AdvancementProgress.criteria`/`requirements`, are views of the modern player's.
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

Earned achievements are kept in the player's persistent data under `PlayerPersisted`, the part the game copies to the respawned player, so
they survive death as the 1.7.10 to 1.12.2 statistics did. A record from before 2026-12-21 (at the top level, lost at the next death) moves
there the first time it is read.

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

Every recipe handler in NEI's public lists (`GuiCraftingRecipe.craftinghandlers`, `GuiUsageRecipe.usagehandlers`; `API.registerRecipeHandler` and
`registerUsageHandler` add to them) becomes one category of the recipe viewer, also one that implements `ICraftingHandler` or `IUsageHandler` itself. The
lists are followed while the game runs: a handler a mod takes out is hidden in JEI, and EMI reloads its recipes. A handler added after JEI has started shows
after JEI's next start. NEI's own handlers (crafting, furnace, brewing, fuel, fireworks) are in the lists for mods that look for them and get no category; the
shaped and shapeless one list no recipes. `openRecipeGui` answers false when nothing has a recipe. A JEI category is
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

### Recipes that differ by one item

Old mods had no recipe for "this item, with something added", so they registered one per item (the same upgrade for every pair of boots of
every mod) or per material (the same upgrade from any of several ingots), and a page for each. Such recipes share one page (`compat/nei/RecipeGroups`), whose slot steps through what differs, the result with it; the rest of the page is
drawn from the recipe shown at the moment. Only the pages change: every recipe stays registered and is crafted as before, and looking up one of the items
finds the page and shows that item's recipe.

Only upgrades are looked at: recipes whose result is an item that went in (its subtype too). They share a page when the handler, the kind of recipe and the
numbers and texts it keeps, the place of every slot and its content are the same except for one thing:

- the upgraded item: the result is that item in each, and what the recipe adds to its data is the same for all; or
- one material, in all the slots it fills: the result is exactly the same in all. Materials that give different results keep their own pages.

Three or more must agree; two stay two pages. A repeat of the same recipe, an item hidden from recipe viewers and everything in doubt keep their own page. The rule reads the recipes'
content and knows no mod.

- **Name:** the smallest item tag that holds all the items, if they are at least a quarter of it (`minecraft:foot_armor`: "Boots"). With all of its items the
  slot is that tag; with fewer the tooltip says how many, and only items that have a recipe are shown.
- **EMI** (`compat/emi/GroupSlot`): the item and the result look like EMI's tag slots (mark in the corner, all items in the tooltip). EMI does not tell a page
  what was looked up; an optional mixin (`EmiLookupMixin`) does, so the page stays on that item. Without it the page steps through all.
- **JEI:** the two slots are focus-linked, so a looked-up item is shown with its own result.
- **EMI's support for JEI plugins** ignores that link; both slots are the same length and step by one clock.

`recipes.groupPages = false` gives every recipe its own page. JEI pages of 1.12.2 mods' own JEI plugins are the mod's layout and are not grouped.

Later NEI builds: mods read NEI's version to see what it can do, so the stand-in reports `2.7.8-GTNH` and has what that build added and mods use. An overlay
handler's `transferRecipe` moves the ingredients of a number of crafts (JEI's transfer button calls it through `overlayRecipe`; `canFillCraftingGrid` false only
shows the recipe as ghost items). `ItemList` has the item filters (`EverythingItemFilter`, `AnyMultiItemFilter`, ...). Machines and tab items sent as messages
(`registerCatalystInfo`, `registerHandlerInfo`) or put in `GuiRecipeTab.handlerMap` are the category's catalysts and icon. GTNHLib's `RenderTooltipEvent` is posted for every item tooltip
(`compat/gtnhlib`): moving, colours, font, cancelling and a handler's own drawing work. Its JSON block models are drawn by its own block renderer: while the layer
lets a legacy renderer draw a block on a chunk thread, that thread is in the `TessellatorManager`'s local mode (`MeshTessellator`); anywhere else a wrong thread still gets
its exception. A 1.7.10 or older jar's `models/` and `blockstates/` files are renamed for today's game (`minecraft:blocks/x` to `minecraft:block/x`); the mod's own reader gets the
original, kept under `legacyconnector_raw/` where the two differ. Not carried over: models for the game's own blocks. Not carried over: bookmark pulling (`registerBookmarkContainerHandler`
is kept, the recipe viewers have no such button), NEI's own recipe page (its tabs, sizes and extra buttons) and `NEIRegisterHandlerInfosEvent`.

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
Transfer button: `compat/jei/NeiTransfer` asks the handler a mod registered with `API.registerGuiOverlayHandler(gui, handler, id)` for the open GUI
and the recipe's overlay id, for the bridged categories and for JEI's crafting recipes (id `crafting`, laid out as NEI's page had them). It runs the mod's own
`overlayRecipe`; `DefaultOverlayHandler` moves the ingredients by slot clicks (`FastTransferManager`), one craft, or as many as fit with shift. The button is hidden
where no handler is registered. Not done: NEI's ghost items for a GUI that only has `registerGuiOverlay` (a position and no handler).

**EMI without JEI** (`compat/emi`): the same handlers become EMI categories, with the same transfer (`EmiFill`, shared code in `compat/nei/OverlayFill`), the
handlers' own mouse and key input on a page (`PageInputWidget`), hidden items (`EmiList`, also when a mod hides one while playing), further search names
(`API.setAliases`) and the lookup of the item or fluid under the mouse in a mod's window. With JEI installed too, EMI shows JEI's categories and this plugin stands back.
Recipe plugins of 1.12.2 mods: see [JEI 1.12 → EMI alone](#jei-112--emi-alone).

`-PneiDump` on `runServerSubTest` logs each handler's recipe count, fluid recipes, catalysts and the crafting stations ("NEI DUMP").

## Creative listing of 1.4.7 to 1.6.4 mods

A 1.4.7 to 1.6.4 block or item has a creative tab only when the mod called `setCreativeTab`. RedPower 2's world blocks (ores, rubber
wood, leaves, sapling) set none and list their stacks through the Forge hook `Block.addCreativeItems(ArrayList)` (or `getSubBlocks`),
which NEI and the search list read; no tab did. The modern creative screen and JEI only show what a tab lists, so those items existed but
could not be found. Rule (`CreativeTabBridge.registerUnlistedTabs`): for mods of source version 1.4.7, 1.5.2 or 1.6.4, an item with
no tab whose block or item class (the mod's own, below the shim base) declares `addCreativeItems`, `getSubBlocks` or `getSubItems` joins
a tab `legacyconnector:unlisted_<mod>` named after its mod, with exactly the stacks that listing returns. Items without such a listing
(multiblock parents, technical blocks) stay hidden, as in the original, unless a crafting recipe makes them: then the tab shows the stacks the
recipes make (Decoratives' 16 carpets for 1.3.2, one block with the colour in the metadata). An item whose own `addCreativeItems` adds nothing stays out.
A metadata value without a modern item of its own is given with `/legacyconnector give <item> <metadata> [count]` or as
`<item>[legacyconnector:legacy_meta=<metadata>]` in vanilla commands. The mod's own `addCreativeItems` is called directly when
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
entity list or a language file their own loader reads), so it is registered under its number first. (A 1.7.10 block or item that registers itself
inside its own name setter has no name at that moment; it is asked as if it had the one it is registered under, so its subtypes are named in the first start.) Once every mod has loaded, and again
when a world starts (the client's languages are loaded then), the layer asks every numbered subtype for its name and keeps the answers in
`config/legacyconnector/learned-names.txt` (`core/LearnedNames`, English only): from the next start on those subtypes have their names, the number
an alias. Names a mod built from an error ("Invalid item: java.lang...Exception") are never used. Every subtype name is kept in that file (a cache, read
before asking the mod), so an id stays the same on every start, even one where the mod cannot name the subtype. When the mod does name it, and
differently from the cached name (a later build of the layer names it from the mod's own key where an earlier one used a stand-in's), the new
name wins as on a fresh install; the cached one stays in the file's fourth column as a former name and becomes an alias of the new id at every
start (`NameMappings.aliasRenamedSubtypes`), so stacks saved under it load. A former id that two renamed subtypes both had, or that other
content holds now, cannot be aliased and is logged as lost. A name in the file belongs to its subtype: another subtype that calls itself the
same (every tool part of a material does) never takes it, whatever is registered first. Where files of earlier builds give one name to several
subtypes, it stays with the one that had it on the last start (`names.txt`), the others keep the ids they had then. 1.12.2 subtypes are named
the same way (`ItemBridge1122.subtypeId`, English name from the generated translations). A 1.12.2 block item's subtypes are taken in the order of their
metadata, not of the mod's list; without a metadata 0 the lowest one has the block's own id, and the name and number it had before lead there
(`NameMappings.plainSubtype`). Two unregistered 1.6.4 blocks or items with the same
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
  subclass never gets null. Vanilla entities keep their modern renderers until a mod registers one for their class
  (`registerEntityRenderingHandler(EntityCow.class, ...)`): then every cow is drawn by the mod's (`VanillaOverrides1710`), with
  the class walk of 1.7.10 (a mooshroom had an entry of its own). Registering one of 1.7.10's own renderers changes nothing. The
  name and the lead of an entity a 1.7.10 renderer draws are that renderer's steps (`canRenderName`, `func_96449_a`,
  `func_110827_b`), so a mod can hide or replace them.
- **Resource packs:** a pack the player chose is a `FileResourcePack` when it came from a zip and a `FolderResourcePack` when
  it came from a folder (built-in and server packs are a plain `AbstractResourcePack`), all served from the modern pack with
  1.7.10 paths mapped; the same holds for 1.12.2's repository.
- **Old-format user resource packs:** a pack in `resourcepacks/` whose `pack.mcmeta` says `pack_format` 1-3 (1.6-1.12, no
  `supported_formats` or overlays) is served through `core/pack/LegacyFormatPacks` (hooked into the game's folder pack source,
  `FolderPackDetectorLegacyFormatMixin`) instead of the game's own zip/folder reader. Its files under `assets/` are presented
  under lower-cased, sanitized names (the loader's rule for mod jars), so 1.7-1.10 names with capitals are no longer skipped
  ("Invalid path") and a sounds.json naming them no longer fails whole; its sounds.json is converted like a jar's (event and
  sound names lower-cased, `category` kept as `legacy_category`, and for `pack_format` 1 a sound without a namespace is the
  file's own namespace's, as before 1.9). The pack keeps its id and selection; packs of a newer format are untouched. Tested with
  an unmodified 1.7.10 music pack (all its record events resolve to its files and decode, sound muted); textures in old folder
  names (`textures/blocks/`) and `.lang` files of such packs are not converted yet. `-Dlegacyconnector.noLegacyPackAdapter=true` turns it off.
- **Block queries:** a vanilla block whose shim class does not answer a query itself answers it from the modern block at the
  position, the way 1.7.10's own class did: collision boxes (every box of the shape: fences, stairs, the end portal frame;
  none for air, liquids, fire), outline and bounds (ray traces and selection of doors, cake, cocoa), passability
  (`getBlocksMovement`: open doors, water but not lava), power source, comparator output, placement and survival
  (`canPlaceBlockAt`, `canBlockStay`) and piston mobility. Drops come from the modern loot table (`getDrops`), and the
  1.7.10 drop methods of the vanilla classes (glowstone dust, melon slices, gravel's flint, no drop for fire or packed ice)
  answer vanilla's values too. `tools/dev/scan_vanilla_overrides.py .` lists the queries 1.7.10's vanilla classes override
  that neither the shim class nor this rule answers. Left: redstone ore's and tripwire's entity callbacks (the modern blocks run
  them natively for every entity) and the cake's item-render bounds (the cake item is a flat icon).
- **Where plants may stand (1.7.10, 1.12.2):** the game's own bushes, crops, reeds, cactus, cocoa, vines, snow, fire and torches answer a mod that asks (`canPlaceBlockAt`,
  `canBlockStay`, `canPlaceBlockOn` or `canSustainBush`) by the old game's rule, not by today's soils (a 1.7.10 dead bush: sand and clay, not grass; test `GroundRulesTest`,
  answers of the original classes). One difference to the original: a plant of the game that a mod ticks itself falls only where today's game would not let it stand either,
  so a growth accelerator does not break a flower on moss.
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

## Stack sizes, windows and players of 1.7.10 and 1.12.2 mods

- **Stacks over 64:** a mod's item may ask for more than 64 per stack, up to 99. 1.12.2 took any number in `setMaxStackSize`; the modern game
  stores the number in the `max_stack_size` component, whose own range ends at 99, and it neither saves nor sends a larger stack. A larger number
  is therefore cut to 99.
- **Windows a mod's own player opens:** a mod can make a player object of its own (a machine that acts as a player) and override
  `displayGui`, `displayGUIChest`, `openEditSign` and their kin. The game's blocks and entities ask that object, not only the modern player behind it.
- **Clicks in 1.7.10 windows:** a click in a hosted container runs 1.7.10's `Container.slotClick`, so a mod's slots are asked (`canTakeStack`,
  `isItemValid`, `getSlotStackLimit`, `decrStackSize`, `putStack`, `onPickupFromSlot`) as often and in the order the original asked. Bundles and
  NeoForge's `ItemStackedOnOtherEvent` answer before it. Containers of 1.4.7 and older mods, and those of 1.12.2 mods, keep the
  modern click. One difference is on purpose: a shift-click that changes no slot ends, where 1.7.10 went on for ever.
- **Tooltip and empty slots of 1.7.10 windows:** a GUI with a `renderToolTip` of its own is asked at the end of `GuiContainer.drawScreen`, before the
  mod's `super` call returns. The picture of an empty slot goes through the GUI's `drawTexturedModelRectFromIcon` when it has its own.
- **Replaced key bindings (1.7.10, 1.12.2):** a mod may put its own `KeyBinding` into a field of `GameSettings`; the game then acts on that object. When
  the game's own binding is put back, it takes the state of the real key at once, so nothing stays held.
- **Locked slots:** a coremod's question at the start of `Container.slotClick` or `EntityPlayer.dropItem(boolean)` is asked for every window, the
  player's inventory included, and for the drop key (`CoremodSitesClicks`).

- **A used-up stack** answers as air for 1.11.2 and 1.12.2 mods (`getItem`, `getRarity`, `hasTagCompound` and more), as Minecraft did from 1.11 on. Older mods get
  the item it was ([1.10.2](Legacy-1.10.2.md)).
- **`splitStack` of more than there is (1.7.10), a deliberate difference:** the original answers a stack of the asked size and leaves a negative one, so items
  come from nothing. Here it gives what there is.
- **Statistics per block and item (1.7.10):** `StatList.mineBlockStatArray`, `objectUseStats`, `objectCraftStats` and `objectBreakStats` are filled by number
  after the mods have loaded, and again when a world changes the numbers. They count in the modern statistics of the same block or item. Every item has a
  "crafted" figure (the original made one for what a recipe makes), because recipes are read later here.

## Enchantments in a stack's NBT

The modern ids of the mods' enchantments: [Name mappings](Name-Mappings.md#enchantments).

Up to 1.12.2 a stack's enchantments are lists of `{id, lvl}` in its NBT (`ench` on an item, `StoredEnchantments` in an enchanted book). In
the host they are the components `enchantments` and `stored_enchantments`, and those are the only truth for what both
sides know: the tag a mod reads shows the component's current entries, and a key the mod wrote becomes the component again.

- A write changes only what the mod changed. Writing another key (a charge, a counter) leaves alone what the game did to the enchantments since the mod
  took the tag, for example a level or Mending added by an anvil. Taking the list away, or the whole tag, takes the enchantments away.
- What the old version cannot name (Mending before 1.9, a modern mod's enchantment) is not in the numeric list and survives every write.
- What the host has no place for stays in the custom data and is shown to the mod: an id nobody registered, a level above 255 (the component gets 255).
- The enchantment registry exists only with a world or a connection. A list written earlier waits in the custom data and becomes the component the next
  time the stack is used in a world. The registry is that of the side the code runs on, so this also works on a client of a remote server.
- A stack saved by an earlier version whose list is still in the custom data is read as such a waiting list. If the game had taken the enchantments off
  the item since then (a grindstone), they come back: the list was never cleared, and mods kept seeing it.

Code: `core/EnchantmentLists` (shared rules for numeric ids), `v1_7_10/bridge/EnchantmentTags` (1.4.7 to 1.7.10, and 1.2.5), `v1_12_2/bridge/StoredEnchantments1122`
(1.8.9 to 1.12.2). Server round (a mod's book, anvils, Mending, another key, save and reload):
`tools/dev/server-scripts/scenarios/enchantments-round.js`.

## Other item data in a stack's NBT

The other keys the old versions gave a meaning follow the same rules: the component is the truth, the tag shows it, a write changes only the keys the mod
changed, and taking a key or the tag away brings back what the item has by itself.

| Key | Component |
| --- | --- |
| `display.Name`, `display.Lore`, `display.color` | `custom_name`, `lore`, `dyed_color` |
| `title`, `author`, `generation`, `pages` (signed book) | `written_book_content` |
| `pages` (book and quill) | `writable_book_content` |
| `RepairCost`, `Unbreakable` | `repair_cost`, `unbreakable` |
| `AttributeModifiers` | `attribute_modifiers`, in every slot, as 1.7.10 knew no slots; a weapon keeps its attack speed, which 1.7.10 has no name for |
| `CustomPotionEffects` | the custom effects of `potion_contents`. In 1.7.10 they were all the potion did, so the contents name no potion of their own (the game would add its effect); the stack's damage is kept beside them (`legacy_meta`) and gives the liquid's colour, the first effect gives the name (`Brewing1710.customEffects`). Brewing and `setItemDamage` change the damage only, the tag stays (`Brewing1710.withValue`) |
| `SkullOwner` (a name or a profile) | `profile` |
| `Fireworks`, `Explosion` | `fireworks`, `firework_explosion` |

1.8.9 to 1.12.2 also have these:

| Key | Component |
| --- | --- |
| `display.LocName` | `item_name` |
| `AttributeModifiers` with `Slot` | `attribute_modifiers`, for that slot; the list replaces all of the item's own |
| `Potion`, `CustomPotionColor`, `CustomPotionEffects` | `potion_contents` |
| `HideFlags` | the tooltip flag of each component, and `hide_additional_tooltip`; a bit written before there is anything to hide is kept for it |
| `CanDestroy`, `CanPlaceOn` | `can_break`, `can_place_on`; one old block name is all the blocks it became |
| `BlockEntityTag.Items` of vanilla's containers | `container`; a mod's block reads its tag itself |
| `BlockEntityTag.Patterns`, `BlockEntityTag.Base` (shield) | `banner_patterns`, `base_color` |
| `BlockEntityTag.LootTable`, `LootTableSeed`, `Lock` of vanilla's containers | `container_loot`, `lock` |
| the rest of `BlockEntityTag`, of vanilla's blocks | `block_entity_data`: `v1_12_2/bridge/PlacedData1122` converts what changed its form (sign lines, spawner mobs, beacon effects) both ways; the game's own save upgrade is asked only for rare keys such as owners, because its first run is slow and its tables stay in memory |
| `EntityTag` of spawn eggs and armour stands | the egg of that entity, changed where it lies, and `entity_data` for the rest or for an entity without an egg |
| `Decorations`, `display.MapColor` | `map_decorations`, `map_color`; an icon 1.12.2 did not have stays on the map |
| `map_scale_direction`, `map_is_scaling` (up to 1.8.9, and 1.7.10) | `map_post_processing` |

- Text is shown with 1.7.10's colour codes. What they cannot say (a font, a hover text) stays on the item until a mod writes that key.
- What the host has no place for stays in the custom data and is shown to the mod: a modifier's name, a modifier of an attribute the host does not have, an
  effect id nobody registered, a player name longer than the game can save, a mod's own keys inside `Fireworks`. It is shown as long as the component
  still says what the mod wrote; once the game has changed that, the tag shows the game's value.
- An unbreakable tool keeps the damage it had, and takes none.
- 1.12.2: a shulker box saved by version 0.6.3 or earlier holds a mark of the layer beside an item the old game did not have. It goes when the box is read, so
  the box lies with today's equal ones. Limit: a mark inside custom data a mod gave the box goes only when the box was written once more, so until then a
  storage may keep the two apart. Nothing in the box is lost.

Code: `core/itemdata` (`TagPart` holds the rules for one key, `PlainItemData` the keys), `v1_7_10/bridge/ItemTags1710` and
`v1_12_2/bridge/ItemTags1122` (the lists of the versions). The game ignores a container's `CustomName` in `BlockEntityTag`: it takes the
name of the item. Enchantments a mod gave a recipe result while it loaded become real when the game copies the stack (`EnchantmentLists.copied`). Server
round (write, the anvil renames, another key, save and reload, remove): `tools/dev/server-scripts/scenarios/item-data-round.js`.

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

**Vanilla blocks replaced in 1.7.10 (and older).** A mod's block written over a vanilla name or id in the registry (an End overhaul's dragon egg), or handed to
`GameRegistry.addSubstitutionAlias` (with FML's checks and its two exceptions), runs in the world's vanilla block: `VanillaSwap1710` forwards the hooks the mod's
class declares (placing, breaking, ticks, neighbours, clicks, touching, walking, falling, block events, harvest and drops) from the game's call sites;
hardness, explosion resistance and light its constructor set are written into the vanilla block (`core/SwappedNumbers`), the hooks run from
(`mixin/VanillaSwap*`), and a call the mod passes on to `super` runs vanilla's part of the same call. Hooks the class does not declare stay vanilla's. One limit:
a mod that only writes the `Blocks` constant changes lookups, not the world, as in 1.7.10.
A replacement with a tile entity of its own class has it in the vanilla block, whether or not that block has a block entity today (`core/SwappedTiles`: the block
makes, ticks and compares by the host of the mod's tile entity; the other blocks of the kind stay the game's). The hooks the old game's class had for its tile
entity (open it, drop what is in it, name it) then run too, and a furnace of a world from before the mod keeps its contents (`core/GameTileData`). A 1.7.10
replacement that draws itself (render type -1 or a block handler: a door mod's doors) also has the outline, collision boxes and look of the mod's; doors saved
without a tile entity get one when their chunk loads. Limits: such a block blocks light as the game's does, and when the mod or the layer is
taken out of a pack, what its tile entities held is gone, as in the old game. In 1.12.2 a mod's flower pot keeps a block of its own, since a filled pot is a block for each plant today; a plant
the game's empty pot does not take is offered to the mod's, which then stands there (`core/HandedPot`). The comparator value such a mod gives to the game's own plants is missing. A substituted item answers lookups; its code does not run in the vanilla
item (`VanillaSwap1710Test`). When a second mod replaces the same block, its object takes the first one's place. Placed by a player, a replacement
hears `onBlockAdded` before `onBlockPlacedBy` (and, without a tile entity, once more after it, as Forge replayed it; `core/PlacedAdds` holds the rule for all blocks of 1.7.10 to 1.12.2 mods: 1.8.9 to 1.12.2 add a block with a tile entity in the write and any other one after the use); in an explosion one that says its own drops is asked with the chance 1 / size, both as in 1.7.10. Two
small differences stay: `setBlock` with the same block and another metadata does not call the breaking and adding hooks (it looks like
`setBlockMetadata`; mods' own blocks have the same), and harvesting a replacement without harvest code of its own costs the game's present 0.005
exhaustion, one with it 1.7.10's 0.025. 1.12.2's (`VanillaSwap1122`) run the same way: `removedByPlayer`, `harvestBlock`, the drops (`getDrops` and what its default asks,
`dropBlockAsItemWithChance`) and `getExplosionResistance` included, `onBlockHarvested` from within `removedByPlayer` as Forge had it. In both, either form of
`getExplosionResistance` (by the exploding entity, or with place and explosion) decides per explosion, for a mod's own blocks too.

**Swaps of the numeric-id versions (1.2.5 to 1.6.4).** These mods replaced a block through `Block.blocksList`: they cleared the id
(`blocksList[id] = null`) and constructed their own block on it (Timber's logs, ChiselRetro's carvable stone; an offline scan of the 1.2.5 to 1.6.4
corpora found only this form in mods), more rarely they stored a block object there. The id table (`Ids`) sees the first at the replacement's id
claim and the second when it compares `blocksList` with itself (`Ids.reconcileBlocks`, after postInit), and reports both to `BlockSwaps164`. A replaced block or item
  still answers the number it had (`Block.wood.blockID` was a field), so a mod can compare the world with it. The
replacement takes the replaced block's place when its mod registers it (`BlockBridge.register` then registers no block of its own) or, if it is
never registered, after postInit: a vanilla block lends it its name, id and world reads (`adoptVanilla`), another mod's block its hosts
(`adoptModBlock`, as above). A block constructed on an id that is taken without being cleared is no replacement (1.6.4 threw; here it moves to a
free id and the conflict is logged) (`NumericIdBlockSwapTest`).

**Block numbers by id (1.0 to 1.6.4).** Before 1.7 a block's light opacity, light value and three flags were static arrays by block id (`Block.lightOpacity`,
`lightValue`, `opaqueCubeLookup`, `canBlockGrass`, `useNeighborBrightness`), which mods read and wrote directly. Here the block's own field counts, and the arrays
(`v1_6_4 BlockTables`, one set per id space, made when a mod first asks) show it. The loader's `NumberTables` makes the array stores of a method that reads one of
them a call, which hands the value to the block with that id; the block's setters and the id claims write into the arrays, so a read stays a plain array read. A
store in a block's constructor goes to that block even when it got another id than it asked for. What a mod writes before it makes the block stays for the light value
and `useNeighborBrightness`, which the original constructor left alone. Once the game has loaded, a light value written outside the server's thread counts for
that thread only: mods set it, draw and put it back, and chunks are drawn by several threads here. Not covered: an array handed to another method and written there, and a
light opacity written while a world runs (the game keeps it per block state).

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
vanilla item replaced on its id stays `VanillaReplacements`' case (its recipes make the replacement, and a right click with the game's own item runs the replacement: `ReplacedItemUse`, for the click the stack in the hand is the mod's, and a bow once drawn stays it) (`ItemSwapRebindTest`, `NumericIdItemSwapTest`, `ReplacedItemUseTest`).

**Beta 1.7.3.** ModLoader mods replace a block the same two ways through `Block.BLOCKS`. Mods load before the bridge registers anything
(`BridgeB173.registerAll` runs after `ModsLoaded()`), so the block that holds an id then is the one that becomes the modern block and the replaced
one is left out (`BridgeB173.holdsItsId`, `BlockSwapB173Test`); a replaced vanilla block stays the vanilla modern block, mods' reads of the id
answer the replacement, and the hooks the mod's class has (ticks, clicks, steps, touch, neighbours, placing, removal, breaking, drops) run in place of the
vanilla ones (`VanillaSwapB173`; its look, light, hardness and explosion resistance stay vanilla). Constructing on a taken id throws, as in Beta. A replacement made after registration (in game) is not followed; no mod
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

## Commands old mods run from code

A quest reward, a machine or a "lucky" block runs a line through the old command manager (`getCommandManager().executeCommand(sender, line)`). The commands of
the mods themselves are found there as before. Every other name (`summon`, `give`, `time`, `say`, a command of a modern mod) goes to the game's own dispatcher with
the sender's world, position, permission and messages; until 2026-12-23 such a line did nothing. The line is first put into the present form
(`core/commands/OldCommandLine`, the names by `OldCommands1710` / `OldCommands1122`): entity names and data tags of `summon` (`Riding` becomes
`Passengers`), damage and tags of `give`, metadata or `property=value` and sign text of `setblock`/`fill`, effect, game mode and difficulty numbers, `xp`,
seconds of `weather`, the old `execute ... detect` and selector arguments. A line in the present form passes unchanged. Lines of 1.12.2 function files take the
same way.

A command line a client mod sends for the player (an item list's `/give` in cheat mode) goes to the server as a command. 1.7.10 and 1.12.2 lines for the game's
commands are translated the same way first (`ClientNetwork1710.chat`, `ChatLines1122.send`; what the player typed into a legacy chat screen is not, nor is any line the server's
command tree takes as it stands, `OldCommandLine.sent`). For 1.13.2 to
1.20.1 the item tag of `give` becomes components (`GiveLines1201`), also where the mod calls `ClientPacketListener.sendCommand` itself.

The game's own commands are found in the old managers' maps (`getCommands().get("give")`), as objects of their old classes (`CommandGive`, `CommandTime`, ...).
These are views (`mcc$addView`): the modern dispatcher keeps its commands, nothing is registered a second time. Calling a view's `execute`/`processCommand` runs
the translated line as the sender, without asking for a permission (the old command manager asked, not the command). 1.21.1 no longer has `testfor`,
`testforblock(s)`, `blockdata`, `entitydata`, `stats`, `achievement` and `netstat`; the sender gets the modern parser's message.

Not translated: what a player types, text in a command block, the data tag `setblock` gives a mod's own block. Look-ups by name of 1.13.2 to 1.20.1 mods
(`getDispatcher().getRoot().getChild("give")`) reach the game's own dispatcher and need nothing, but `replaceitem`, `locatebiome` and `placefeature` are gone there.

For 1.14.4 to 1.20.1 the lines are in the class files: `CommandLines1201Pass` runs the constants of a method that runs a command through the converter of function files
(`FunctionConverter1201`): item tags, particle options, stacks and effects in entity data. Lines put together at run time keep what the converter does not see whole.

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

## Enchantable items (1.13.2 to 1.20.1)

Up to 1.20.1 an enchantment asked an item's class whether it goes on it; 1.21.1 reads the item tags `#minecraft:enchantable/*`, which those mods do not fill. `EnchantableItems1201`
writes the items of hosted mods of these versions into the tags by the category that took them: armour by its slot, swords, axes, digging tools, bows, crossbows, tridents, rods,
and everything that wears out (Unbreaking, Mending). The tags are in the lowest data pack, so a data pack can take an item out again with `remove`.

An item with a `canApplyAtEnchantingTable` of its own is asked in the anvil as well, as Forge did; the damage enchantments on axes, Thorns on armour and Unbreaking on everything
that wears out were never asked. `enchant_randomly` in loot tables reads the tags alone. Items of 1.7.10 and 1.12.2 have tags of their own (`Data1710`, `ToolTags1122`).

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

Area tools (1.12.2, `v1_12_2/bridge/StartBreak1122`): the client asks the held item's `onBlockStartBreak` before it removes a
block, as `PlayerControllerMP` did. Area tools (CoFH's drills, saws, hammers and excavators) break their other blocks there on the
client and send a start-digging packet for each. 1.12 sent those after the client's stop packet for the target block; the modern
client sends its stop packet after it has removed the block, so the packets legacy code sends during that call wait and go out right
after it. Sent first, they moved the server's dig position away from the target, the target's stop broke nothing, and the other
blocks came back on the client (#311; scenario `thermal1122-tools-survival`).

Legacy digging packets of every version carry the client's latest block prediction sequence (`core/ClientPrediction`; no legacy
version had sequences), and 1.7.10's `NetHandlerPlayServer.processPlayerDigging` hands digging to the player's game mode without
touching the acknowledgement. The server sets its block-change acknowledgement to the sequence of each digging packet it handles, so a
legacy packet with 0 right after a predicted break reset it: the client never saw that break acknowledged and ignored the server's later
changes at those blocks (a block put back stayed invisible; scenario `thermal1122-tools`, creative).
1.7.10's `C07PacketPlayerDigging`, sent by legacy client code with `addToSendQueue`, reaches the server as the modern player action (it
was not sent at all before; scenario `dig1710-legacy-packet`).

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
  A modern mod that reads the translation key instead of the name gets the lang key the mod's code took the name from, or, for a name put
  together in code, a modern key (`item.<mod>.<path>`) translated by asking that code (`core/CodeNames`). Something the mod never named, which
  1.7.10 showed as a raw key, reads as words there ("tile.LiquidEnder.name": "Liquid Ender"); the mod's own lookups still find no text.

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
  Identical one-shots of one client tick are one louder play, as they summed in 1.7.10; a play that was stopped in between is not merged into, so
  a mod that stops and restarts its sound within a tick is heard (on the click and again on the server's message, #705).
- **A stop is final** (`ChannelStoppedBeforeStartMixin`, every version): 1.21.1 takes a channel at once and starts it when the file is decoded; a stop
  in between did nothing and the sound played on with nobody left to stop it (a television clicked through its channels played several at once, #705).
  Such a channel is stopped again right after it is started.
- **OpenAL while mods load** (`compat/jdk/OpenAlCompat`, 1.0 to 1.12.2): mods load before the sound engine starts now, and one OpenAL call without a context breaks LWJGL 3's
  OpenAL for the whole session, the game's own included (IndustrialCraft 2 of 1.0 and 1.1 counts the card's sources; the client never got into a world). The loader puts
  `OpenAlCompat.ready()` before every call of a legacy mod to `AL10`, `AL11` and the extensions. Until the engine starts it opens a context on the real device, so the mod gets the true
  answers; the context ends with the mod's `AL.destroy()` or when the engine starts (`SoundLibraryStartMixin`), and what the mod made in it ends with it. Without a sound device the call
  throws `IllegalStateException` and breaks nothing. Beta 1.7.3 has a silent OpenAL of its own ([Beta](Legacy-b1.7.3.md)).

## Vanilla texture and model renames (1.12.2)

Mod models and blockstates name vanilla textures the 1.12 way (`blocks/planks_oak`, `items/dye_powder_blue`). The loader's
`resource/VanillaTextureRenames` maps them to 1.21.1 (`block/oak_planks`, `item/lapis_lazuli`) from
`loader/src/main/resources/legacyconnector/resource/vanilla-texture-renames.tsv` (about 420 rows, block and item names kept apart); the runtime
`VanillaTextures1122` reads a copy that `build.gradle` puts into the mod jar. The table comes from the MIT-licensed Retromod project (see
`THIRD_PARTY_NOTICES.md`) and every row is checked against the 1.21.1 client jar: the new texture exists and the old one is gone. Vanilla model
parents that were renamed live in `LegacyResourceConverter.MODEL_RENAMES` (also the names both versions have for different things: `item/melon` was
the slice). Every other vanilla model of 1.8.9 to 1.20.1 that 1.21.1 lacks under its name (1024) gets a file under the old name:
`vanilla-model-names.tsv` in the same folder, made by `tools/compat/vanilla_model_names.py` from the game's own model lists, says which parent and textures.
`VanillaModelShims` writes the ones a jar's blockstates and models name (in-place versions too: `DataConverter1201`) and builds the shapes 1.21.1 has no model
for (1.8's one model per set of connections: fences, panes, bars, fire, redstone, tripwire); `Assets1122` writes the table's rows into the generated pack for names
made in code (1.8.9 to 1.12.2), except the connection shapes. Ore dictionary names map to common tags in `OreDictBridge` (`SPECIAL`
for exact names, prefixes such as `ingot` for the rest).

`tools/compat/vanilla_texture_names.py` compares the texture list of every client from 1.6.4 to 1.20.1 with 1.21.1's and fails on a name that no table maps,
no class composes and `vanilla-textures-left.txt` does not list. Besides the renames, pictures that changed their layout are put together again:
`LegacySplitSheets` (GUI sheets, the villagers with one picture per profession) and `LegacyChestSheets`, because 1.15 turned the chest model over: on today's
picture front and back have changed places and every side is upside down. The double chests are served under their old names; the single ones exist under the same name
in the new layout, so 1.12.2 and older are sent to `textures/entity/legacy_chest/` by `TextureLocations` (a 1.14.4 mod gets today's picture under that name).

Sounds: 1.7.10 and older names go through `SoundBridge`, 1.8 names through `SoundNames189`. A 1.9 to 1.12.2 mod that names a vanilla sound event 1.13 renamed
(`entity.endermen.teleport`) gets today's event (`Vanilla1122.soundId`), and a game sound shown to a mod has its 1.12 name (`legacySoundId`). Vanilla sound files that
moved (`music/game/hal1`) are served under the old name for every version (`LegacySoundFileNames`, `vanilla-sound-files.tsv`, checked by
`tools/compat/vanilla_sound_files.py` against the content hashes of Mojang's asset indexes).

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
`bridges.jei1122.enabled=false` switches it off); a JEI 1.12.2 jar itself is not loaded. The runtime (`compat/jei/Jei1122Host`, shown
by the modern `@JeiPlugin` `Jei1122Bridge`, or by [EMI alone](#jei-112--emi-alone)) finds the legacy plugins by their `@JEIPlugin` annotation and calls them in JEI 4's order: `registerItemSubtypes`,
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
- Ghost ingredient handlers are modern ghost handlers of the legacy container screens; `IRecipeRegistryPlugin` is a modern recipe manager plugin for the bridged categories and JEI's own crafting, smelting, brewing and anvil pages.
- Recipe transfer (the plus button): a slot-range registration, a legacy `IRecipeTransferInfo` and JEI's `BasicRecipeTransferHandler`
  run on the modern JEI's basic transfer over the legacy menu's slots; a plugin's own `IRecipeTransferHandler` runs against the
  legacy layout rebuilt from the shown recipe (`IRecipeTransferHandlerHelper` errors become the modern ones, missing slots marked). As in JEI 4 a registration is for that very container class, the last one
  counts, one for the category comes before `addUniversalRecipeTransferHandler`, and all of it applies to the crafting table, furnace, brewing and anvil pages too
  (a mod's crafting terminal): there the handler gets the shown recipe as JEI 4 numbered it (0 the result, 1 to 9 the grid). The pages of modern mods get no old handler.
- `IRecipeRegistry` answers as in JEI 4 (`compat/jei/Jei1122Recipes`, the same for JEI and EMI). A recipe object has one wrapper, so `getRecipeWrapper` returns what
  `hideRecipe` needs. Lookups go by JEI 4's unique ids, subtypes included, through an index of each category (`RecipeIndex`); a machine leads to every recipe of its
  category; `IRecipeRegistryPlugin`s are asked with the focus. `getRecipeCatalysts`, `getCraftingItems`, `addSmeltingRecipe` and the recipe factories are there.
- JEI 4's own categories (`minecraft.crafting`, `.fuel`, `.smelting`, `.brewing`, `.anvil`, `jei.information`) exist for plugins with the recipes as wrappers
  (`compat/jei/VanillaPages`), made when a plugin first asks. The player sees the viewer's own pages. Hiding such a wrapper hides the viewer's recipe with the same id,
  or without a known id the one with the same stacks.
- A plugin's own transfer handler that sends JEI 4's packet (`JustEnoughItems.getProxy().sendPacketToServer(new PacketRecipeTransfer(...))`,
  after matching the recipe with `Internal.getStackHelper().getMatchingItems` over a `GuiItemStackGroup` it built) gets JEI 4's server side
  from the layer (`v1_12_2/bridge/RecipeTransfer1122`, over the layer's own payload channel): the grid is cleared into the inventory and filled
  with one set, or with as many whole sets as the items and stack sizes allow; a partial set only when the plugin allows it; what no slot takes
  goes back to the player or is dropped. The server checks every slot against the player's open container and takes items only from the slots
  the packet names and the player may take from.
- Global GUI handlers (`addGlobalGuiHandlers`: areas JEI keeps clear on every screen, the ingredient under the mouse on a mod's own screen for
  the show-recipe and show-uses keys) and screen handlers (`addGuiScreenHandler`: where a legacy screen's GUI sits) are modern ones
  (`compat/jei/Jei1122Screens`); a screen handler for a container screen replaces JEI's own placement for that screen only.
- The runtime also answers `getBookmarkOverlay().getIngredientUnderMouse()`, `IIngredientFilter.getFilteredIngredients()` (items and fluids
  the list shows), `IIngredientListOverlay.hasKeyboardFocus()` and `IRecipeRegistry.getRecipeCategory(uid)`; JEI 4's `KeyBindings` fields are
  the modern JEI's own key mappings of the same names, so a rebinding applies to both.
- Adding a bookmark through JEI 4's internals (`Internal.getInputHandler()`'s `bookmarkList.add(ingredient)`, FTB Library's bookmark key on its
  own screens) runs the modern JEI's own bookmark action: the layer offers the ingredient at the mouse through a one-shot global GUI handler
  and posts a key press of JEI's bookmark key, so JEI adds it the way its key does (false when the key is unbound or bound to a mouse button).
  On a container screen a container handler's ingredient under the mouse comes first, as for JEI's own key.
- Every layout a category gets is JEI 4's `RecipeLayout` (`getPosX`/`getPosY`, the recipe's place on the screen; EnderIO keeps it for its 3D
  block scenes). A category that read the position is laid out again when the recipe is drawn somewhere else. `IRecipeRegistry.createRecipeLayoutDrawable`
  (a recipe a mod draws on its own screen) is the modern JEI's layout drawable of the bridged category, with `setPosition`, `draw`,
  `isMouseOver` and `getIngredientUnderMouse`.
- JEI 4's vanilla plugin classes plugins build on: `FluidStackRenderer` (handed to a fluid slot it gives the capacity; drawn by a mod, the fluid
  fills the area from the bottom), `ItemStackRenderer`, `RecipeTransferErrorTooltip`, and `BrewingRecipeWrapper` and `SmeltingRecipe`, which become
  modern brewing and smelting recipes at registration or through `IRecipeRegistry.addRecipe` (removing one hides it). `Constants.RECIPE_GUI_VANILLA`
  is the layer's own drawing of JEI 4's sheet pieces at the same places (the furnace flame at 82,114 and the arrow at 82,128); JEI's art is not copied.
- Not bridged: recipes a plugin adds to the fuel page (its other plugins find them, the viewer shows its own), brewing from a wrapper class of the plugin's own, tag-style subtype
  handling (the layer gives every legacy item its own subtype interpreter), and JEI internals beyond the ones above (`ListMultiMap`, `Translator`, `ErrorUtil`, `Log`, `RecipeClickableArea`,
  `BasicRecipeTransfer*`, the crafting wrappers).

Example: Techguns registers 11 categories (ammo press, metal press, chemistry lab, fabricator, camo bench, charging station,
reaction chamber, ore drill, blast furnace, grinder, upgrade bench), each with its machine as catalyst and its GUI's click areas.

### JEI 1.12 → EMI alone

With a modern JEI beside EMI, EMI shows JEI's categories by itself. With EMI and no JEI, `compat/emi/Emi1122Plugin` runs the plugins, also when Too Many
Recipe Viewers emulates JEI on EMI (it skips the recipes, catalysts and screens of a JEI plugin whose mod has an EMI plugin, as this one has; `Jei1122Bridge`
then does nothing). Both work over the same `Jei1122Host`: categories with their background, foreground, tooltips and
slots, workstations, information pages, recipes for the crafting table, furnace, anvil and brewing stand, the mods' own ingredient types, hidden and added
ingredients, the fill button, click areas, areas EMI keeps clear, ingredients under the mouse in a mod's own window, and ingredients dragged into one.

- Slots with several entries change once a second by one clock, so that linked slots stay in step; a page opened for one ingredient shows only its entries.
- EMI has no way to change its recipes or its list between two reloads. What a mod hides or adds while the game runs shows after a reload of EMI, which the
  layer asks for half a second after the last change; the plugins are not asked again for it.
- `IRecipeRegistryPlugin`: EMI asks no plugin about a single ingredient. The recipes a plugin lists for a whole category are there, those it only makes for an
  asked ingredient are not.
- EMI's repair pages choose their damage at random, so a plugin that hides one of JEI 4's repair recipes finds none to hide.
- EMI has no edit mode: `Config.isEditModeEnabled` stays false.

### Item groups in EMI (Reliable EMI)

Reliable EMI folds a group of items into one entry of EMI's list; its groups are JSON files of a resource pack. With EMI and Reliable EMI installed, the
layer adds such a pack for the groups the old side names, when EMI builds its list (`compat/emi/ItemGroupsPack`):

- `config/NEI/collapsibleitems.cfg` in the format of the later NEI versions: one filter per line, `; {"unlocalizedName": ...}` before a line names its group, `#`
  starts a comment. The filters follow NEI's parser (`ItemStackFilterParser`): it cuts a line at every `|`, also inside an `r/.../` pattern. A filter that
  cannot be used, or that asks for a place a list does not have, costs only its own group.
- groups a 1.7.10 mod registers through `codechicken.nei.CollapsibleItems`.

The layer finds no groups by itself: without these, EMI's list shows every item, as JEI's does. An addon can find more (`LegacyItemGroups`, see
[Addon API](Addon-API.md)); Legacy Connector Extras does, as `item_groups`.

Reliable EMI matches items by id and not by their data, so all stacks of one item go into the same group. A player can turn each group off in Reliable EMI's
settings. Without Reliable EMI nothing of this is added. JEI has no such groups.

## Add-ons of one version on a mod of another

An add-on made for 1.12.2 can run on the 1.7.10 build of its mod (and the other way round) when every member it calls is there in some shape
(`loader: transform/CrossVersionFit`). The mod then counts as loaded for the add-on's version. The pieces:

- **Linked calls** (`CrossVersionCalls`, `core/crossversion/CrossCalls`): arguments and results are converted through the modern object behind them.
- **Folded shapes** (`CrossShape`, `CrossFold`): a `BlockPos` is `x, y, z`, a block state is a block and its metadata, a hand or side the older version
  lacks is dropped or filled in.
- **Fills** (`src/main/resources/legacyconnector/cross-fills.tsv`): classes and members the newer API added, written on top of the older one under a
  `compat/` package. The table applies only when the pack holds the older build.
- **Assets** of the newer build that the add-on's models name: textures the older build has under another name are listed in
  `cross-textures.tsv` (camel-case renames are derived; an optional `crop=x0,y0,x1,y1` column, fractions of the old image, cuts a texture the
  newer build took out of an older model sheet: 1.12.2 Botania's 32x32 `model/tiny_potato` is the box corner of 1.7.10's 128x64 `model/tinyPotato`,
  which BotaniaTweaks' compressed potatoes draw), and shared parent models the older build lacks (1.7.10 mods have no json models) are
  stand-ins of the same shape under `src/main/resources/legacyconnector/cross-models/<namespace>/` (Botania 1.12.2's `block/shapes/three_high_bottom_top`,
  the parent of two Incorporeal blocks). They are used only when no hosted jar has the model.
  The other way round, an add-on's object hosted by the older parent registers its 1.7.10 icon the parent's way (1.7.10 Botania names a
  flower's icon after the subtile, `botania:sunbless`); when no file backs that icon and the add-on's jar has a blockstate of that name
  (`assets/botania/blockstates/sunbless.json`), the block atlas uses the texture it names (`botania:blocks/flower_gen_sunbless`,
  `LegacySprites.otherVersionSprite`). 1.7.10 jars ship no blockstates, so this only answers across versions.
- **Type checks and casts** see through the views; an object of the other version handed to this version's game types is converted on its way in.
- **Super constructors** of the other version's class whose shape the older class lacks: with a fill's `superInit`, its no-argument constructor
  runs, then the fill. Without one, the only constructor of as many parameters is used if each parameter that differs is a game type of both
  versions, converted at run time. 1.12.2's `RelicLexiconEntry(name, category, advancement id)`, which ExtraBotany's dream entries extend, is
  1.7.10's `RLexiconEntry(name, category, achievement)`. The kind `achievement` (`CrossVersion1710`, `Achievements1710.ofAdvancement`)
  makes an advancement id an unregistered achievement that counts as unlocked when the player has that advancement, so the entry shows when
  1.12.2 showed it. Its icon is the advancement's.
- **Dispenser behaviours**: 1.7.10's `dispenseBehaviorRegistry` answers the modern dispenser's behaviour for an item no 1.7.10 code
  registered (vanilla's bucket, a 1.12.2 add-on's item), as 1.7.10 answered its own, so 1.7.10 code that wraps the existing behaviour wraps
  the real one (`DispenserBridge.modernOf`).
- **Reflection** (`Class.forName("...")` with a constant name): constructors and methods are also found under the caller's parameter types. A lookup
  the check cannot prove keeps the mod absent for that version.

`checkLegacyMod` with all the jars reports the result ("these count as loaded", "do not see ... its API differs").

## Old vanilla language keys

`enchantment.digging`, `potion.moveSpeed.postfix`, `commands.generic.num.invalid` and about 2000 more vanilla keys of 1.7.10 and 1.12.2 are gone in
1.21.1. `legacy/vanilla-lang-keys.tsv` (written by `tools/gen_vanilla_lang_keys.py`) maps each to the modern key with the same text, so names follow the
player's language; keys without one have a short text of this project. It is asked last: a mod's own text wins. Usage lines of old vanilla commands and
the Twitch screens are left out.

## Back-port mods with their copies off (1.7.10)

`mods.disableBackportCopies` (Et Futurum Requiem) switches off what the mod copies from Minecraft 1.21.1 (`compat/backport`, tables in
`legacyconnector/compat/backport/`). What other mods hand to the copies goes to the game's own content:

- **Ores:** a deepslate form in the mod's `DeepslateOreRegistry` is placed when a legacy generator puts that ore over deepslate or below y=0, before
  the layer's own deepslate form.
- **Smoker and blast furnace:** entries of the mod's two lists, and other mods' furnace recipes its rule takes (foods; ores, ingots, nuggets), become
  `minecraft:smoking` and `minecraft:blasting` recipes. Scripts that change the lists later are followed by a reload.
- **Composter:** the mod's list becomes the data map `neoforge:compostables`. The game's own chances stand unless a script changed them.
- **Bees:** flowers of the mod's list and of all 1.7.10 mods are in `minecraft:flowers`; crops and stems of 1.7.10 mods grow under the game's bee.
- **Later versions of the mod:** the switches were compared for 2.6.2 and 2.7.12. A switch the table does not know (`blocksitems.cfg`, `entities.cfg`) is off
  when it is named after a block, item or mob of 1.21.1 (`BackportSwitches.copied`, `names.txt`); the log names each. One in another file stays on.
- **Creative tabs:** a copy that stays registered because the mod's own content needs it is the game's item, so the mod's tabs leave it out, as they do the
  rockets and the spawner the mod lists because 1.7.10's own tabs lacked them.
- **Own content on a copy's switch:** with Biomes O' Plenty or Witchery the switches of stripped logs, fences, doors, signs, boats and so on also add the
  mod's forms of those woods, and the barrel's adds the cooper's mallet and, with Iron Chest, metal barrels. There the loader leaves the switch on
  (`backport-own.tsv`) and the mod's copies stand for the game's blocks. Mallet and barrel upgrade work on the game's barrel (`BackportBarrels`).
- The thirteen blocks 1.12.2 made of its class `Block` itself (gold block, cobblestone, end stone...) have one state without a property (`Vanilla1122.PLAIN`), so a state's text is the
  bare name (`minecraft:gold_block`), as mods save it and packs write it. Forge Multipart's parts saved with an
  earlier text (`minecraft:glass[meta=0]`, up to 0.6.3 that of most vanilla blocks) are read on as the state of that metadata (`MultipartSaves1122`). The same holds for
  states mods keep through `NBTUtil` (painted blocks, facades), in structure templates, and for mods that ask the block's container for each saved property by its name (Chisels & Bits): `EarlierMeta1122`.
  A part whose material no mod knows looks like the first material, as in the old mod, but keeps its name through saves (1.7.10 and 1.12.2, `MultipartUnknownMaterials`).
- **Server and client** compare the key while connecting; when it differs the player reads which key it is and the server's value.

Limits:

- Ores a mod writes straight into chunk storage (`ExtendedBlockStorage`) keep their stone form, as without the back-port mod.
- An item list entry with more than 100 percent in the composter counts as 100: the game adds one layer at a time.
- The mod's blast furnace also took clay balls and netherrack (their results are called ingots); the game's does not.
- Beside another mod's boats the mod's own ones are made with a wooden shovel, as with its setting `replaceOldBoats` off: with it on, the mod would turn
  every boat of the game into its own.
- With the mod's Mending off, its option to mend what is worn in bauble slots does nothing, and horses' deaths are no longer told to their owner (the
  game does it for its tamed animals only).
- A script that removes an entry from the mod's composter list does not take it from the game's.
- The recipe viewer still shows the mod's dye recipe for shulker boxes with the mod's own plain box; crafting gives the game's.

## Share tags (what a client is told about a stack)

Forge let an item decide what of a stack's data a client gets. 1.21.1 sends the stack's components and has no such methods, so the layer asks a hosted
item's own override where the network form of a stack is written (`ItemStack.OPTIONAL_STREAM_CODEC`, which every packet with a stack uses: slots,
containers, entity data, equipment, recipes). The vanilla codec has no hook, so it is a mixin (`ItemStackShareTag1122Mixin`). Only items whose class
declares the method are asked; every other stack costs one class lookup.

A stack a mod writes into a message of its own (`PacketBuffer`, 1.7.10's `ByteBufUtils`) has the original's bytes first, so a mod that reads them by hand
finds what it expects. What the old form cannot hold follows in our form, and both readers understand both (`SentStacks1710`, `SentStacks1122`).

| Mods | Asked | Where |
| --- | --- | --- |
| 1.13.2 to 1.20.1 | `getShareTag(stack)` on the server, `readShareTag(stack, tag)` on the client | `ShareTags1201` |
| 1.8.9 to 1.12.2 | `getNBTShareTag(stack)` / `readNBTShareTag(stack, nbt)` (and the boolean `getShareTag()`) | `ShareTags1122` |
| 1.7.10 and older | `getShareTag()` false: no tag | `ShareTags1710` |

For 1.13.2 to 1.20.1:

- Server to client only. The server's stack is not touched: the item is asked about a copy, and a copy takes its answer.
- `ForgeCaps` (the stack's capability data) is left out for these items, as Forge never sent it: what a client may see of it is what the item put into its tag.
- A creative client sends its stacks back with what it has. As on 1.20.1, data the item keeps off clients is gone from a stack a creative player moves.
- A change the share tag shows but no component records is still sent: stacks are compared with their providers' saved data (`Caps1201.sameStack`).
- A method that throws is reported (a few times) and the stack is sent as it is.
- A single-player connection does not encode packets, so nothing happens there (as on 1.20.1).
