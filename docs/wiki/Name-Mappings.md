# Name mappings

Legacy mods identify much of their content by numbers (dimension 100, biome 40) or by names nobody can read (CandyCraft's blocks `B12`,
`I40`). The layer gives such content a readable name under its mod's namespace through one shared mechanism, `core/NameMappings`: the
same lookup, the same config format and the same tools for every kind. Nobody has to know or guess a number: the layer writes the table
it resolved to a file on every start, and the shipped lists are made from what the mods actually register in a running game.

## Lookup

For one piece of content, the first of these that names it wins:

1. the user's entry in `config/legacyconnector.properties` (the kind's key below; comma separated `modid:legacy:name` entries);
2. the shipped list of the kind (`legacyconnector/names/<kind>.tsv`, and the mod-specific lists in `legacyconnector/names/compat/`);
3. for a block or item whose id is a number (see [Own names](#own-names)): its own English name;
4. nothing: the name the layer derives from the mod's own data, as before (a biome's name, a block's registry name; for a dimension
   the name of its provider class, see [Mod dimensions](Mod-Dimensions.md#dimension-names), else `legacyconnector:dim/<id>`).

`modid` matches the legacy mod's declared id or its NeoForge id (case ignored), so two mods that use the same number never collide. `legacy`
is the legacy key of the kind (below). In the config value, `default` stands for the shipped lists (the default value), `none` turns the
kind's names off (every piece keeps its derived name); a later entry for the same mod and key replaces an earlier one:
`biomes.names = default, candycraftmod:40:candy_hills`.

| Kind | Config key | List | Legacy key | Name becomes |
| --- | --- | --- | --- | --- |
| Dimensions (1.7.10 and the versions on its shim) | `dimensions.names` | `dimension.tsv` | the dimension id | the level `<mod>:<name>` |
| Biomes (1.7.10, 1.12.2) | `biomes.names` | `biome.tsv` | the biome id, or its name (a biome a mod keeps out of the global list and numbers per dimension) | the biome `<mod>:<name>` |
| Blocks and items (1.7.10 and the versions on its shim) | `blocks.names` | `block-item.tsv` | the id path the layer derived (`b12`; a subtype `b12_3`) | the block and its item `<mod>:<name>` |
| Enchantments (1.12.2 and older) | `enchantments.names` | none shipped | the id path the layer gave before (`molecule.asparticacid.coated`) | the enchantment `<mod>:<name>`; without an entry see [Enchantments](#enchantments) |
| Effects of legacy potions (1.7.10 and the versions on its shim) | `effects.names` | `effect.tsv` | the potion id | the effect `<mod>:<name>`; without an entry the potion's own name key gives it (`potion.frozenSolid` -> `rotarycraft:frozen_solid`), else `<mod>:legacy_potion_<id>` |

A block and its item block share one name. A subtype (an item's damage variant, a flattened block subtype, `<base>_<n>`) takes its own
entry when the list has one (`b3_1` -> `dark_marshmallow_planks`), else follows its base's name (`marshmallow_planks_2`).

## Own names

A block or item whose derived id is a number with at most a short prefix (`b12`, `x2`, `xx102_0`, `item42`), also after the mod's own
name (`rivalrebelsblock7`), and that no config entry or list names, takes its own name: its English name from the mod's `en_US` lang
file (or a name the mod registered in code before the block), else its name key (`tile.rivalrebels.tsarBomba`). So
`rivalrebels:rivalrebelsblock7` becomes `rivalrebels:tsar_bomba` for every mod with numbered ids, without a list. Readable ids are never
touched. Rules:

- the name becomes a path: formatting codes and apostrophes dropped, words joined with `_`, at most 64 characters; a name that is
  missing, `null` or itself a number leaves the derived id;
- a name key that ends in `.name` already (`tile.thermalexpansion.cache.basic.name`) is looked up as it is, and without an English name of
  its own gives its last two parts (`cache_basic`); such ids were `name`, `name_2`, ... before and stay aliases;
- two pieces with the same name: the later one (registration order, the same on client and server) gets `_2`, `_3`, ...;
- subtypes (an item's damage values, flattened block subtypes) of such content take the English name of their damage value when it
  differs from the base's (`b9_1` -> `light_pink_sweet_grass`), else `<base>_<n>`; subtypes of readable content keep `<base>_<n>`;
- content whose own registry name an earlier own name already took moves to the next free suffix (logged as a warning);
- names a mod adds in code only after registering the block are too late for its id (the name key is used);
- `blocks.names = none` turns own names off as well.

## Translation-key prefixes

Many legacy mods registered content under its translation key (`GameRegistry.registerItem(item, item.getUnlocalizedName())`), which
gave modern ids such as `mod:item.copper_wire` or `mod:tile.marble`. Legacy Minecraft never showed those names; as modern ids the prefix
only clutters `/give`, F3+H and JEI. So a derived id whose path starts with `item.` or `tile.` loses that prefix (`mod:copper_wire`), for
blocks, their item blocks and items, subtypes (`mod:copper_wire_3`) and numeric-id mods alike (all versions on the 1.7.10 shim). Rules:

- only the modern id changes: the legacy name (`GameRegistry.findItem`, `findUniqueIdentifierFor`, the ore dictionary, IMC, NEI
  data) keeps the prefix, as the mod wrote it;
- the prefixed id stays an alias of the new one (block and item), so worlds saved with the prefixed ids keep their blocks and items;
- a list or config entry for the derived id still wins; the config key is still the prefixed name;
- when the unprefixed id is already taken (a mod registers both `item.gear` and `gear`), the later one keeps its prefix (logged once);
- `names.txt` lists each renamed id with the source `prefix`;
- `-Dlegacyconnector.keepIdPrefixes=true` (test switch, Gradle `-PkeepIdPrefixes=true`) keeps the prefixes, to make a world the old way.

The table lists them with source `name`. As with list names, the derived id stays an alias.

## Enchantments

A 1.7.10 enchantment has a number and a translation key, no id. Its id used to be that key in lower case (`minechem:molecule.asparticacid.coated`); now it
is a name like any other enchantment's (`minechem:aspartic_acid_coated`). The first of these that is free gives it (`core/EnchantmentIds`):

1. the entry in `enchantments.names`;
2. the English name in the `en_US` file of the mod's own jar (`enchantment.chroma.weaponaoe` = "Area Strike" -> `chromaticraft:area_strike`). A key with no entry whose
   beginning has one takes that and its own last word (`molecule.asparticAcid` = "Aspartic Acid" + `coated`). A name with a placeholder (`%s`) does not count,
   nor one the file gives to two things of the same category;
3. where the name is shared, the last word of the key (`wizard:magic_sword` and `wizard:magic_bow`, both called "Imbuement");
4. the words of the key, without `enchantment` and the mod's name in front (`enchant.cofh.holding` -> `cofhcore:holding`);
5. for an enchantment without a key, its class name;
6. the id it had before.

If two enchantments of a mod come to the same id, neither gets it and both go on to their next one. No enchantment gets an id that another one had before. So the
ids do not depend on the player's language, the load order, or names a mod adds in code.

A 1.12.2 mod gives its enchantments ids itself, and these stay (`enderio:witherarrow`). Only an id with a dot in it, a translation key used as registry name, is
named as above (`astralsorcery:enchantment.as.nightvision` -> `astralsorcery:night_vision`).

The former id, and the other ids an enchantment could have had, lead to it: saved items, `/enchant`, tags and other data that name enchantments. These aliases are added
when a world's registries have been loaded, on the client also after a server has sent its own; autocomplete shows only the id itself. `enchantments.names = none` keeps the former
ids. The names players see do not change. Two limits: a data pack file that a registry reads while it is being loaded itself (an enchantment provider) needs the new id, and a data
pack that replaces a generated file must use the new file name (`data/<mod>/enchantment/<name>.json`, `data/<mod>/tags/item/enchantable/<name>.json`).
An enchantment belongs to the mod whose main class is nearest by package; of several, to the one in its own jar. Earlier builds took the first that the
game listed, another one in the next start (`thermalexpansion:cofh_holding` or `cofhcore:holding`): those ids lead to it too.

## Old names stay valid

Every renamed id keeps the id the layer derived before as an alias in its registry (blocks and items when they register, biomes each
time the server loads its registries, before any level reads a chunk; a named dimension keeps no key alias, only its old
save folder, see [Mod dimensions](Mod-Dimensions.md)). Saved chunks, inventories, recipes and commands that use the old
id resolve to the new one, so a list can grow without breaking existing worlds. Client and server need the same setting.

## The resolved table

On every server start the layer writes `config/legacyconnector/names.txt` (overwritten each time; edits there do nothing): every legacy
dimension and biome of the pack and every renamed block or item, one section per kind, with its mod, its legacy id or key, the id it
resolved to and where the name came from (`config`: your entry, `list`: a shipped list, `name`: the content's own name (an effect's potion name key, a numbered block's English name), `derived`: no entry, the layer's own name).

```
[dimension] 2
mod   legacy  id                 source
lotr  100     lotr:middle_earth  list
lotr  101     lotr:utumno        list
```

Look a name up there instead of guessing a number. Two more places take names:

- **Commands.** A legacy mod's command that takes a dimension number takes the dimension's id too: an argument that is a legacy
  dimension's level key (`lotr:middle_earth`, `legacyconnector:dim/100`, or `minecraft:overworld` / `the_nether` / `the_end`) reaches the
  command as its number. Vanilla commands (`/execute in`, the dimension suggestions) use the level keys anyway.
- **Log lines.** The layer's lines about a 1.7.10 mod dimension name it by its level key with the number after it
  (`Dimension lotr:middle_earth (100) failed to populate chunk ...`).

## The shipped lists

The lists live with the loader's other data tables (`loader/src/main/resources/legacyconnector/names/`) and are copied into the runtime
jar. Each is a tab-separated file, `modid<TAB>legacy<TAB>name`, sorted by mod and then key (numbers numerically); `#` lines are comments.
`tools/dev/check_name_lists.py` (part of `./gradlew check`) keeps them sorted, without a mod and key twice or a mod with one name twice
(across a kind's shared and compat lists), with valid resource paths and numeric dimension keys, and with every compat list indexed.

Entries come from what the mods register in a running game, never from guesswork: a dimension's id is the one its mod registered with its
default config. To add the content of a pack or of a new mod jar (with its dependencies):

```
./gradlew runServerSubTest -PsubTestDir=<run dir> -PselfTests=false -PserverTickScriptFrom=40 \
    -PserverTickScript=$PWD/tools/dev/server-scripts/scenarios/dump-names.js [-PsysProps=names.mods=<modid,...>]
python tools/dev/names_add.py <run dir>/logs/latest.log [--kinds dimension,biome] [--mods <modid,...>]
```

`dump-names.js` prints every legacy dimension, biome, block and item as `NAMES` lines; `names_add.py` adds what the lists do not have yet,
with the name the layer uses now (so adding an entry changes nothing until someone edits the name; an unnamed dimension gets its
provider's display name). Review the names, then commit.

### Mod-specific lists

A mod whose own names are unreadable gets a list of its own under `compat/` (`<modid>-<kind>.tsv`, named in `compat/index.txt`): data
only, labelled by mod, and removed by deleting the file and its index line. `names_add.py --compat <modid> --kinds block-item --from
display` drafts one from the English display names of the mod's blocks and items; the draft is then fixed by hand.

| List | Content |
| --- | --- |
| `compat/candycraftmod-block-item.tsv` | CandyCraft's numbered blocks and items (`B12`, `I40`, ...) |
| `compat/rivalrebels-block-item.tsv` | Rival Rebels' numbered blocks, items and armor (`rivalrebelsblock7`, ...): it names them in code after registration and ships no language file, so own names cannot reach them |

## Modern versions' ids

Modern add-ons and data name a mod's content by its modern version's ids (a Twilight Forest add-on asks for
`twilightforest:steeleaf_ingot`, a Dungeons Delight recipe for `aether:zanite_gemstone`). `core/ModernNames` gives the legacy items those
ids as registry aliases, once every legacy mod has registered its content (before the `REGISTERED` phase). Only ids nothing registered are
added; the legacy ids stay.

- Every item of a shim-hosted legacy mod gets an alias from its English name in its own namespace (`Raw Meef` -> `<mod>:raw_meef`), the way
  modern mods name their content. A block item's block gets the same alias. Two items of one mod with the same English name get none.
- A table per modern mod id (`legacyconnector/modern-names/<id>.tsv`, listed in `index.txt`) covers the rest, one row per line, tab
  separated: `from` names the namespaces of the legacy mods that serve the modern id (Aether Legacy runs as `aether_legacy`; their English
  names are then aliased in the modern namespace too); `item <modern path> <English name | alternative>` maps a modern id whose path is not
  the legacy English name (`steeleaf_ingot` <- `Steeleaf`); `tag <path> <modern path | ...>` makes an item tag of the modern version
  (`twilightforest:fiery_vial`) from those ids, in the generated data pack. Shipped: `twilightforest.tsv`, `aether.tsv`.
- A modern mod id a table serves in the pack counts as loaded for `neoforge:mod_loaded` data conditions (`ModLoadedConditionLegacyMixin`),
  so its add-ons' integration recipes load; other shim-hosted ids still do not count (their add-ons' data names ids only the modern
  version has). A row a table misses only costs that one recipe (logged as an unknown item).

The log line `Modern names: N alias(es) for M legacy mod namespace(s), serving [...]` shows the result.

## Coverage

| Kind | Covered | Notes |
| --- | --- | --- |
| Dimensions | yes | numbers in every legacy version on the 1.7.10 shim; shipped entries only from a mod's registration with its default config |
| Biomes | yes | 1.7.10 ids and unlisted biomes by name; 1.12.2 by id or registry path |
| Blocks and items | yes (1.7.10 shim) | numbered ids take their own English names ([Own names](#own-names)); lists for mods whose English names are poor ids; readable registry names are kept |
| Effects of legacy potions | yes (1.7.10 shim) | named after the potion's own name key without a list entry (no shipped list: potion ids depend on the pack, and the name key already gives a readable id); `<mod>:legacy_potion_<id>` for a potion with no name or a vanilla key, and as the alias of every other |
| Enchantments | yes | 1.12.2 and older, see [Enchantments](#enchantments); mods for 1.13 and later register their own ids, which stay |
| Entities | no | registered under the mod's own entity names (`registerModEntity`), already readable |
| Villager professions | yes | a number (`2435`) becomes `<mod>:<name>` after the skin the mod's code sets for it (`witchery:apothecary`); older builds' ids stay aliases; `villagers.jobSites` still takes the number |
| 1.12.2 blocks, items, entities | no | 1.12.2 mods register with resource locations of their own |
