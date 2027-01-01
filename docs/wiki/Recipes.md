# Changing legacy recipes

Back to [Home](Home.md); see also [Bridges](Bridges.md).

Legacy recipes are ordinary modern recipes in a data pack (`legacyconnector_legacy_recipes`) placed below world data packs, so
they are changed like any mod's recipes:

- **Data packs:** each recipe has a stable id, `<mod>:<kind>/<output item>` (`<kind>` is `shaped`, `shapeless`, `smelting` or
  `custom`; the output's namespace is added for another mod's item, `_2`, `_3`, ... for more recipes of one output), e.g.
  `ic2:shaped/macerator` or `legacytest:shaped/minecraft/diamond`. 1.12.2 recipes keep their registry name
  (`<mod>:<name>_code`); 1.12.2 smelting is `legacyconnector:smelting_1122/<output item>`. A file at the same path in a world
  data pack replaces the recipe; `{"neoforge:conditions":[{"type":"neoforge:false"}]}` removes it.
- **1.12.2 ingredients:** ore names become tags, a list of ore names, items and stacks with NBT keeps every part (a plain list, or
  `neoforge:compound` when a part has NBT), and an ingredient class of the mod's own is asked itself (`legacyconnector:legacy_ingredient`, which
  names the legacy recipe and slot; its `stacks` are only what recipe viewers show). A stack with
  NBT (`minecraft:item_nbt`) is asked the same way: item, metadata and exactly that tag.
- **KubeJS:** `event.remove({id: 'ic2:shaped/macerator'})`, `event.remove({mod: 'ic2'})`, `event.replaceInput(...)` and so on
  work as for modern mods.
- **MineTweaker 3 (1.7.10):** the legacy jar loads and runs its `scripts/*.zs` against the legacy recipe lists;
  `recipes.addShaped/addShapeless/remove` and `furnace.addRecipe/remove` become modern recipes. MineTweaker runs its scripts when
  the server starts (after data packs loaded), so the data packs are reloaded once when a script changed the recipes;
  `/minetweaker reload` is picked up the same way within a few seconds. For 1.12.2, recipes removed from the legacy recipe
  registry or smelting list are left out the same way (tested in a client with CraftTweaker 4.1.20 for
  1.12.2: a crafting and a smelting recipe of the game removed, one added).
- **Vanilla crafting recipes a 1.12.2 mod replaces or removes:** when `RegistryEvent.Register<IRecipe>` runs, the recipe registry holds the
  game's recipes under their 1.12.2 names, and the recipe files of all mods are loaded already, as in Forge for 1.12.2. A recipe registered
  under a `minecraft:` name takes the place of the game's (a data pack addresses it at the modern recipe's id), and a removed one is disabled
  as described below. Mods that look for the game's recipes standing in the way of theirs therefore find them (`GameRecipes1122`; names in
  `game-recipes.tsv`). The firework entry stands for the three firework recipes of today; banner
  patterns are in it too, but the crafting table no longer makes them (the loom does).
- **Ore dictionary forms (1.7.10 and older):** as Forge did when it loaded, the vanilla recipes that use planks, sticks, stone, cobblestone, metals, gems, glass or dyes are
  `ShapedOreRecipe`/`ShapelessOreRecipe` at the end of the list, except those whose output Forge left out (stone bricks, stairs, glass panes, cookies, ...; not the stone slabs;
  `VanillaOreForms1710`). A mod for an older release gets the list as its own Forge had made it: 1.6.4 replaced sticks, planks, stone, cobblestone and dyes, 1.5.2 and
  1.4.7 sticks, planks and dyes, 1.3.2 and 1.2.5 nothing. A recipe removed from one of these lists leaves them all. The private fields `CraftingManager.recipes` and `FurnaceRecipes.smeltingList`/`experienceList` hold vanilla's recipes too; they are read when a mod first asks.
- **Classes of the crafting recipes (1.8.9 to 1.12.2):** Forge's `ShapedOreRecipe`/`ShapelessOreRecipe` are no subclasses of the game's `ShapedRecipes`/`ShapelessRecipes`,
  as in every Forge: mods go through the game's class only (nine equal inputs make a storage block) and would take the ore recipes too. `GameRegistry.addShapedRecipe`,
  `CraftingManager.addRecipe` and recipe files of the type `minecraft:crafting_shaped` make the game's class, `forge:ore_shaped` Forge's. The layer itself reads all four through
  `ListedGrid1122` (`OreRecipeClasses1122Test`).
- **Recipes removed while a world runs (1.7.10, 1.12.2):** a legacy crafting grid or furnace no longer finds the recipe at once. The game's own crafting table and furnace, the clients and
  JEI follow when the data packs are loaded again for it, which happens within seconds.
- **Vanilla crafting recipes a legacy mod removes (1.7.10 and older):** `CraftingManager.getRecipeList()` holds the vanilla crafting
  recipes as views. A mod that removes one (TConstruct 1.6.4 takes out the sticky piston recipe and adds its own) takes it out of the
  game: the generated pack overrides that recipe's file with `{"neoforge:conditions":[{"type":"neoforge:false"}]}`, and a removal
  after the data packs loaded reloads them, as for MineTweaker (`VanillaRecipes1710.remove`; checked in a client by the scenario
  `tconstruct164-removed-recipe`). Vanilla smelting removed from `FurnaceRecipes.getSmeltingList()` works the same way: every vanilla
  cooking recipe (furnace, blast furnace, smoker, campfire, the variants of the one legacy furnace) whose ingredient takes a removed
  input is overridden by a copy that takes only the inputs that remain, or disabled when none remain (`VanillaSmeltingRemovals`;
  client scenario `minetweaker1710-furnace-remove`). A vanilla smelting result a mod changes in place (it writes another result for the
  vanilla key) is cut out the same way, and each cooking recipe that took the input gets a copy of its own type that makes the mod's
  result (`data/legacyconnector/recipe/vanilla_changed/...`); a removal followed by an added recipe needs nothing more, as the added one
  is a translated legacy recipe (scenario `minetweaker1710-furnace-change`: iron ore smelts to gold, sand to a diamond).
- **The recipe list of 1.7.10 and older, and of 1.8.9 to 1.11.2, is one live list:** a mod may keep it, register recipes another way and read or change the
  kept one. An entry keeps its index, and the recipe added last is the last. In 1.7.10 the views of recipes a world brings (data packs, modern mods) follow
  after the recipes there were before; in 1.8.9 to 1.11.2 one entry in front stands for all of the game's own recipes. A walk that registers a recipe ends in a
  `ConcurrentModificationException`, as in the old game. 1.12.2 has a registry with names instead of the list.

Scripts written for KubeJS of 1.14 to 1.20.1 run unedited, see [KubeJS scripts](KubeJS-Scripts.md).

KubeJS needs nothing else: what it (or a data pack) does to a legacy recipe also applies to the legacy crafting and smelting
lookups that mod crafting tables, autocrafters and furnaces use (`CraftingManager.findMatchingRecipe`,
`FurnaceRecipes.getSmeltingResult`): a removed recipe no longer crafts there, a changed one crafts as changed. Not yet:
`replaceInput` on custom legacy recipe classes (`legacyconnector:legacy_recipe`, and 1.12.2's custom recipes: the legacy class
matches its own inputs, so there is nothing to rewrite; remove the recipe and add a new one), and machine recipes kept in a mod's
own API (IC2 macerator, Thermal pulverizer), which are not modern recipes. Input filters (`event.remove({input: ...})`, recipe
viewers' uses lookups) do see a custom legacy recipe's inputs: the recipe lists them from the legacy class (Forge's ore recipes,
vanilla's shaped and shapeless lists, or a mod class's own input arrays and lists; not its output fields).

## Vanilla recipes take legacy ore items (1.7.10)

Forge 1.7.10 turned vanilla's crafting recipes into ore recipes at start-up (`OreDictionary.initVanillaEntries`): a recipe that asked
for sticks, planks, stone, cobblestone, iron or gold ingots, diamonds, emeralds, redstone, glowstone, slime balls, glass or a dye took
any item registered under `stickWood`, `plankWood`, `ingotIron`, `dyeBlue` and so on. Mods leaned on that: Extrabiomes XL's dyes
were only usable through it. The layer does the same for the vanilla recipes in the generated pack (`VanillaOreRecipes1710`): an
ingredient naming one of those items also accepts every legacy item a mod registered under its ore name; results and the vanilla
items themselves are unchanged, and Forge's excluded outputs (lapis block, cookie, stone bricks and slabs, stone stairs, walls,
wooden stairs, glass panes) keep their vanilla recipes. The four material dyes (ink sac, cocoa beans, lapis, bone meal) count as
`dyeBlack`, `dyeBrown`, `dyeBlue`, `dyeWhite`. Logged at start-up ("Legacy ore items ... join N vanilla recipe(s)"). Test:
client scenario `ebxl674-door-gate-dye` (a mod's black, blue and brown dye make wool).

## The same thing from different mods

Packs used the ore dictionary to make two mods' copies of one thing interchangeable. With `oreDictionary.sameThings = true` the layer does that by itself for things that
carry no progression: a legacy mod's plant or flower, sapling, leaves, log, planks, food or seed and another mod's (or vanilla's) of
the same kind with the same English name ("Bamboo Shoot", "bamboo shoot" and "Bamboo-Shoot" are one name) share an item tag, and a
block tag for their blocks, `legacyconnector:same/<kind>/<name>` (e.g. `legacyconnector:same/food/tomato`). Every legacy recipe of
the generated pack that asks for one of them by item takes the tag, so any of them works; results are never changed.

- Never joined: tools, armor, weapons and anything damageable or unstackable, blocks with a block entity (machines), ores, metals,
  gems and other materials (those already share their ore dictionary tags), and items of one mod only.
- Names that do not tell a species apart ("Leaves", "Seeds", "Berry", "Mushroom", ...) join nothing: two mods' "Leaves" are
  different trees.
- A group needs at least one legacy item; modern mods' own recipes are not changed (they name their own items or tags).
- Each version tells the kind of its items from its legacy classes (`SameThings1710`, `SameThings1122`: `BlockSapling`,
  `BlockLeaves`, `BlockLog`, `BlockBush`, `ItemFood`, `ItemSeeds`/`IPlantable`); modern items from their modern classes. Code:
  `core/recipe/SameThings`. The groups are logged at start-up ("Same thing from different mods, ...").
- Switch: `oreDictionary.sameThings` (off by default; not tested in a game client) in [Configuration](Configuration.md).

## Two recipes with the same grid

A mod for 1.7.10 may add what Minecraft added later (four prismarine shards make its own prismarine), or two mods of different versions use one grid for different things. The game
takes the first recipe that matches, in the order of a hash map, so one of the two items could not be crafted, and which one was chance. After each data pack load the layer
(`core/recipe/SameGridRecipes`, `EqualGrids`) compares every shaped and shapeless crafting recipe of a legacy mod with all others and fixes the order:

1. vanilla's recipes for items 1.7.10 had, which stood in front of the mods' in its recipe list, and every recipe with an ingredient 1.7.10 did not have (a mod's "any planks" recipe must not
   take the slab of a newer wood)
2. mods of 1.7.10 and older, in the order of the old recipe list with shaped recipes first (Forge's `RecipeSorter`)
3. vanilla's recipes for items 1.12.2 had, then mods of 1.8.9 to 1.12.2 in the order they registered
4. everything else (newer vanilla recipes, modern mods)

An addon can put legacy recipes behind all of vanilla's with `LegacyRecipes.vanillaFirst`; between two old mods, and between an old and a modern mod, the order stays as above.

The recipe that goes second loses nothing when it also takes other ingredients or its item has another recipe. Otherwise the layer adds an exchange, `legacyconnector:same_grid/<mod>/<item>`:
the item the grid makes becomes the other one, in the ratio of the two recipes. There is no exchange when its own grid is taken, or when other crafting recipes would turn it into items from
nothing. Two mods of one version that already clashed in the old game keep their old order without an exchange; the log only counts those. Each other pair is one line in the log ("Same crafting grid: ..."); a line with
"NO recipe" names an item that cannot be crafted.

- Which of today's items the old versions had: `legacyconnector/old-items.tsv`, written by `tools/gen_old_items.py`.
- Not compared: recipes whose matching is a mod's own code, special recipes, and machines. The check against items from nothing looks at crafting recipes only.
- Forge's sorter also put a mod's recipe classes in an order the mod could register; the layer does not.
- Crafting tables of legacy mods that ask `CraftingManager` follow the same order.
- Switch: `recipes.sameGrid` (on) in [Configuration](Configuration.md).

## Legacy ZenScript through KubeJS

With KubeJS installed (KubeJS 2101 for NeoForge 1.21.1, with Rhino and Architectury) the MineTweaker 3 and CraftTweaker 4 scripts of
`legacy-scripts/1.7.10/` and `legacy-scripts/1.12.2/` run as programs instead of being read as recipe data
([Bridges](Bridges.md), "Legacy pack scripts as data"). Loops, functions, `zenClass` classes, `static`/`global` values, string and
number operations and `mods.*` add-on handlers then work as they did in the original mod. KubeJS stays optional: without it, or with
`scripts.kubejs=false` ([Configuration](Configuration.md)), the data path reads the files as before, and the files are never applied twice.

How it runs:

- On every server script load (start-up and `/reload`) each `.zs` file is translated to JavaScript (`compat/kubejs/zen/ZenTranslator`)
  into `.legacyconnector/kubejs/<version>/<path>.js` and loaded as a KubeJS server script (`compat/kubejs/LegacyZenPlugin`). A file's
  translation problems are logged once per change of the file (`LegacyConnector/ZenScript`, with file and line); a statement the
  translation cannot express is logged when it runs and does nothing.
- The files run in CraftTweaker's order: higher `#priority` first, then 1.7.10 before 1.12.2, then by path. `#modloaded a b` skips a
  file unless every mod is loaded (legacy mod ids count). `#loader`: only CraftTweaker's recipe-time loader exists here, so files for
  other loaders (`contenttweaker`, `preinit`, ...) are skipped and listed in the log; `#norun` files are skipped.
- What the scripts ask for is applied through KubeJS's own events, so it combines with the pack's KubeJS scripts: recipes through the
  recipe event (ids `legacyconnector:scripts/<version>/<file>/<name>`), removals by output, input (furnace), recipe id or mod
  (`removeShaped`/`removeShapeless` remove recipes of that shape only and, given ingredients, only those whose ingredients match as
  CraftTweaker 4 compared them: a shaped grid of the same width and height cell by cell, a shapeless list of the same length, or at most the
  recipe's with the wildcard flag; a recipe ingredient counts as its first item, a tag as the tag's first item; `remove(x, true)` removes
  only recipes whose result is exactly `x`, as CraftTweaker's `matchesExact`: both decoded as stacks, the same item and the same
  components, the count aside), ore
  dictionary edits through the item tag event (an ore name is its item tag, as on the data path), and `furnace.setFuel` through the
  furnace fuel data map (an ore entry with no items yet through its tag's entry). `game.setLocalization(key, text)` and
  `setLocalization(lang, key, text)` become entries of KubeJS's generated client language files, which sit above the mods' own resources:
  the first for the language in use (a language change reloads them), the second for that language only, as CraftTweaker wrote the loaded
  language table; a 1.12/1.7 vanilla key 1.21.1 renamed is written under its modern key too. Item names resolve as on the data path (the script's version names first, then modern ids).
- Values keep their legacy behaviour: items with `*`, `|`, `withTag`, `anyDamage`, `marked`, `displayName`, `definition`, `ores` and
  the other `IItemStack` members, ore entries, liquids, `IData` maps. Integer arithmetic stays integral (`7 / 2` is 3), a float
  literal or `as float` value stays floating (`7.0 / 2` is 3.5).
- `mods.*` handlers are the add-ons' own classes: those registered with `MineTweakerAPI.registerClass`/`CraftTweakerAPI.registerClass`
  or annotated `@ZenClass` in the legacy annotation tables. Arguments are converted to the legacy API's types (`IItemStack`,
  `IIngredient`, `IOreDictEntry`, `ILiquidStack`, arrays, int/float by parameter). 1.7.10 actions that can be undone are undone before
  the next run (`/reload`), as MineTweaker did; CraftTweaker 4 actions have no undo, so 1.12.2 handler calls run on the first load only.
- Parts with a native 1.21.1 form use it (all in `core/scripts`, registered by the layer, so they work without KubeJS types):
  - Data tags (`withTag`, `onlyWithTag`, `withDisplayName`, `withLore`) go through the layer's legacy-NBT conversion (`ScriptStacks`; 1.12.2:
    `Stacks1122.toModern`). A result gets the converted components; an ingredient becomes a `neoforge:components` ingredient (not strict)
    for names, lore and enchantments, and a `legacyconnector:script` ingredient whose `nbt` the stack's custom data must contain, as
    CraftTweaker matched a tag.
  - Liquids as ingredients (`<liquid:oil> * 1000`) are `legacyconnector:script` ingredients with `fluid` and `amount`: any container holding
    that much of the fluid (buckets, tanks, cells); recipe viewers show the fluid's bucket. Milk without NeoForge's milk fluid is the milk
    bucket. The container's own crafting remainder applies.
  - Transformers become remainder rules of `legacyconnector:script_shaped`/`script_shapeless` (vanilla recipes plus a `remainders` list,
    `ScriptCraftingRecipe`): `reuse` and `giveBack()` keep the stack, `noReturn` leaves nothing, `giveBack(x)` and `transformReplace(x)`
    leave `x`, `transformDamage(n)` damages the stack by `n` (gone at its maximum). Conditions `onlyDamaged`, `onlyDamageAtLeast/AtMost/Between`
    are `min_damage`/`max_damage` on the script ingredient.
  - Item properties (`maxStackSize`, `maxDamage`, `displayName`, `setDisplayName`) are startup changes in CraftTweaker too: the translated
    files are also loaded as KubeJS startup scripts, and when NeoForge builds the items' default components (`ModifyDefaultComponentsEvent`)
    they run once quietly (no add-on calls, no log) and `ScriptItemProperties` sets `max_stack_size`, `max_damage` (with `damage` 0) and
    `item_name`, plus the legacy item's own field. A damageable item keeps a stack size of 1.
  - Tooltips (`addTooltip`, `addShiftTooltip`, `removeTooltip`, `clearTooltip`): the server sends the table (each entry with its stacks as an
    ingredient, so a tag-specific tooltip shows on those stacks only) to every player at each data pack sync on the layer's payload;
    the client applies it in the item tooltip event (`ScriptTooltips`, `core/client/ScriptTooltipsClient`).
  - `vanilla.seeds.removeSeed/addSeed` and `vanilla.loot.removeChestLoot/addChestLoot` become `legacyconnector:script_loot` global loot
    modifiers (generated data) on the grass tables and on the table a chest category became. An added seed drops with 1.7.10's odds
    (1 in 8, then its share of the seed weights against wheat's 10); an added chest item uses the chest bridge's estimate (the chest's
    rolls times its share of an assumed vanilla weight of 100).
  - `<entity:x>` drops (`clearDrops`, `removeDrop`, `addDrop`, `addPlayerOnlyDrop`) apply in the living-drops event, as CraftTweaker did,
    so they hold for legacy mods' entities too (`ScriptEntityDrops`).
  - Script functions stay script functions. The translated script already runs as JavaScript, so the run keeps each function it is handed
    under a key (`<version>/<file>#<n>`, the n-th function of that file) and the native hook calls it later through `ScriptFunctions`
    (runtime: `compat/kubejs/ZenFunctions`, which hands the function the stacks as the script's version saw them and turns its result back
    into a modern stack). Recipe functions (`IRecipeFunction`) run in the recipe's `assemble` with the marked inputs (`marks`: mark to
    pattern or ingredient index; a mirrored grid is read mirrored) and recipe actions once per craft in `ItemCraftedEvent`; `transform` and
    `transformNew` are remainder rules of kind `function`; `only` and `condition` are `conditions` of the `legacyconnector:script`
    ingredient; drop functions run in the living-drops event after the other drop changes, each result at the entity's position plus half
    a block. Tooltip functions (`addAdvancedTooltip`, `addShiftTooltip` with functions) are entries of the tooltip table whose text is the
    key: the client calls them from its own startup run of the same script files (CraftTweaker ran them on the client too), at low priority
    after the plain lines. A side that did not run the scripts, or a function that fails (logged once), answers as if there were no
    function: the recipe's own result, the slot's own remainder, a matching ingredient, no line, no drop. The entity, damage source,
    world and random a function sees follow CraftTweaker's getters (`ZLive`).
  - `<enchantment:x>` has the legacy numeric `id`, `==`, and `makeEnchantment(level).makeTag()` (a legacy `ench` tag, converted on use);
    `for entry in oreDict` walks the ore dictionary; `ILiquidStack.withTag` keeps the tag.
- Block hardness (`<item>.hardness = x`) and fluid temperature, density and viscosity (`<liquid:x>.definition.temperature = t`) of blocks
  and fluids the layer hosts are set on the legacy objects, as CraftTweaker set them on the live block and fluid
  (`core/scripts/ScriptLegacyProperties`, at the startup pass on both sides and at each server run): legacy mod code reads them as before,
  the legacy fluid types answer temperature, density and viscosity from the legacy fluid, and a block whose hardness a script set takes its
  dig speed from the legacy hardness (the modern state keeps the destroy time it was built with).
- A liquid's tooltip changes (`<liquid:x>.addTooltip(...)`) apply to every container holding at least that much of it, as CraftTweaker
  matched a liquid against the hovered stack's contained fluid.
- What stays a loss is counted and logged once per run ("parts a modern recipe cannot hold"), with members nothing answered: `onlyStack`,
  the hardness of vanilla and native mods' blocks and the temperature, density and viscosity of their fluids (built into the block state and
  fluid type, and no NeoForge event changes them) and other block and fluid properties (resistance, light, luminosity, gaseous).

When the original CraftTweaker 4 compiler runs the 1.12.2 folder (see "CraftTweaker 4 scripts and LootTweaker" above), that folder is
left to it; the 1.7.10 folder still runs through KubeJS. With CraftTweaker 21 installed and no original compiler, `CraftTweakerAPI.apply`
keeps delegating to CraftTweaker 21 as before.
