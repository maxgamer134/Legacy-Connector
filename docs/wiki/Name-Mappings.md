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
- two pieces with the same name: the later one (registration order, the same on client and server) gets `_2`, `_3`, ...;
- subtypes (an item's damage values, flattened block subtypes) of such content take the English name of their damage value when it
  differs from the base's (`b9_1` -> `light_pink_sweet_grass`), else `<base>_<n>`; subtypes of readable content keep `<base>_<n>`;
- content whose own registry name an earlier own name already took moves to the next free suffix (logged as a warning);
- names a mod adds in code only after registering the block are too late for its id (the name key is used);
- `blocks.names = none` turns own names off as well.

The table lists them with source `name`. As with list names, the derived id stays an alias.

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

## One mod in two versions

A pack can run the same mod in two legacy versions (a 1.7.10 jar and a 1.12.2 jar of Electroblob's Wizardry, ids `wizardry` and
`ebwizardry`). `core/VersionTwins` treats the same item of both as one, right after the modern names:

- Mods are the same when their main class or their mod id is (relocation prefixes and a side-by-side copy's `_l1710` suffix aside).
  Neither decides alone: unrelated mods share ids (the legacy Enchiridion and the modern one), so the content check below must pass too.
  Two versions in one registry namespace cannot be told apart and are not paired.
- Their items are paired by English name, and only when the two versions really hold the same content: at least 5 matching names and at
  least 30 % of the smaller mod's items. A name two items of one mod share pairs nothing. The log names every pair and every mod pair
  turned down.
- The newer version's item is the one shown: the older one is hidden from JEI and EMI, data pack recipes of both versions make the shown
  item and take either (`RecipeBridge`, `RecipeBridge1122`), and its tooltip names both versions
  (oldest version first: `Electroblob's Wizardry 1.7.10 & Electroblob's Wizardry 1.12.2`). Both items stay registered, so worlds and each mod's own code
  (its machines check their own items) keep working; creative tabs still list both.
- Names a mod changed between versions (TC4's Arcane Worktable is TC6's Arcane Workbench) are listed in
  `src/main/resources/legacyconnector/version-twins.tsv` (mod id, older name, newer name) and pair like equal names.
- Paired blocks without a block entity count as each other: each version's code reads the other version's block as its own one
  (`BlockBridge.legacyBlock`/`legacyMeta`, `StatesBridge1122.legacyBlock`/`toLegacy`), so a structure built of both versions' bricks is
  whole for either version's controller. The block states come from what the two block items place. Blocks with a block entity keep
  their own identity: the other version's code would get a tile entity of a class it does not know.

## Coverage

| Kind | Covered | Notes |
| --- | --- | --- |
| Dimensions | yes | numbers in every legacy version on the 1.7.10 shim; shipped entries only from a mod's registration with its default config |
| Biomes | yes | 1.7.10 ids and unlisted biomes by name; 1.12.2 by id or registry path |
| Blocks and items | yes (1.7.10 shim) | numbered ids take their own English names ([Own names](#own-names)); lists for mods whose English names are poor ids; readable registry names are kept |
| Effects of legacy potions | yes (1.7.10 shim) | named after the potion's own name key without a list entry (no shipped list: potion ids depend on the pack, and the name key already gives a readable id); `<mod>:legacy_potion_<id>` for a potion with no name or a vanilla key, and as the alias of every other |
| Enchantments | no | 1.7.10 mod enchantments stay legacy data (numbered in item NBT as in 1.7.10) and are no modern registry entries, so there is no id to name |
| Entities | no | registered under the mod's own entity names (`registerModEntity`), already readable |
| Villager professions | no | `minecraft:villager_<id>` is seen only in `villagers.jobSites`; the trade screen already shows a name taken from the villager's skin, and a readable path in the `minecraft` namespace could collide with a vanilla profession |
| 1.12.2 blocks, items, entities | no | 1.12.2 mods register with resource locations of their own |
