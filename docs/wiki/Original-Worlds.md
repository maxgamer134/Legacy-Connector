# Worlds saved by the original game

A world written by 1.7.10 to 1.12.2 Forge opens with its mods' blocks, items, block entities (chests, machines) and entities in place when the same
mods are installed. Code: `core/original`.

## What a player can rely on

For worlds of **1.7.10** and **1.12.2** Forge, checked against worlds saved by the original server. Worlds of 1.7.2 and of 1.8.9, 1.9.4,
1.10.2 and 1.11.2 go the same way; they were checked with small worlds only (a few mod blocks, chests and their items).

**Converted a 1.8.9 to 1.12.2 world with an earlier nightly?** Those builds turned mods' blocks and items with variants (colors, ore types, facing) into the first variant. The game says so when you open such a world. Unpack the zip made before the conversion and open that copy with the current build; what you built or changed since is not in it.

**Comes over**, for the mods installed here:

- blocks with their metadata, also with numbers above 255 and, with an ID extender, above 4095 (metadata above 15 is not);
- chests, machines and other block entities with their data;
- items in containers, frames, dropped items and on mobs, and in each player's inventory, armour and ender chest (every player's own file, also of
  players who were offline, and the single player in `level.dat`);
- the mods' creatures and other entities, with their data (checked for one kind per version so far);
- what creatures held and wore. Builds before this one put what a creature of a 1.7.10 or 1.8 world held on its feet, and its armour in its
  hands; a creature such a build has saved stays so (convert the backup zip anew to get it right);
- the Nether and the End;
- the dimensions of installed mods that register the same number as then (copy the configs), and the players standing in them;
- the biomes of installed mods (in 1.7.10 worlds by the same number, copy the configs).

The numbers are read from the world itself, so it does not matter that a server used other ID settings than this computer.

**Does not come over:**

- dimensions of mods that are not installed or that now have another number (their folders stay on disk, unused);
- biomes of mods that are missing, or (1.7.10, which saved no names) have another number now: their places get one of the game's biomes;
- block updates that were still waiting;
- what mods kept about players in files of their own (such as some research);
- a mod's plant in one of the game's flower pots;
- items that a mod keeps in its own data and that belong to a mod that is not installed.

Maps and the game's own saved data are upgraded by the game; this has not been checked here. Land that nobody has visited is made by today's game
with the world's seed and the mods' generators, so its edges need not fit the old land. Below the old bedrock (y 0) today's game adds the
new deep underground, ores of the mods included.
The mods' generators leave finished chunks beside new land alone. Minecraft's own ore veins (also dirt, gravel, granite) can reach a few blocks from a
new chunk into the old one beside it and replace stone there: the game does that in every world that is continued, with or without mods.

**ID extenders:** the chunks of NotEnoughIDs and EndlessIDs (1.7.10) and of JustEnoughIDs and RoughlyEnoughIDs (1.12.2) are read, and such a
world opens like any other (NotEnoughIDs, EndlessIDs and RoughlyEnoughIDs are tested with worlds of the original server running them; JustEnoughIDs
saves the same format as RoughlyEnoughIDs).

**Cannot be opened at all:** a world that stores its blocks in any other way; it stays closed and untouched. Worlds of 1.6.4 and older open without their mods' content.

**The original world** is not left as it was: before anything is written the whole world folder is saved as a zip file beside it (about as much free
disk space as the world takes; if that fails, the world stays closed), and then the world itself is converted. Conversion happens chunk by chunk as
they are loaded, so a large world takes no longer to open than the backup does. To keep playing it in the old game, use the zip file or a copy.

**A world converted with an earlier build:** convert it again from the backup zip. A machine that has not changed since then gets its
contents back by itself; everything else, like the copied looks of covers, returns only that way. What is in a machine now is never replaced.

**A mod that is missing at the first opening:** the question names it. Its blocks and entities are set aside and come back when the mod is
installed later (blocks only where nothing has been built since); its items stay where they are as placeholders ("Item of a missing mod") and turn
into the mod's items then.

**Worlds of 1.13 to 1.20.4 with mods** can be opened as well; Minecraft upgrades them itself. You are asked first, and the whole world is saved as a zip file. The mods' creatures stay, and so do the names, enchantments and other data of items in frames, chests and machines (checked with worlds of 1.16.5 and 1.20.1). What mods keep in an item's capabilities (the contents of a backpack, energy), an item's fluid and the attribute modifiers mods gave a creature or player are read too (unit tests with the game's own upgrade; not yet seen in a game). Items of a mod that is no longer installed are lost, as in the original game. If you opened such a world with a build older than this one, what it lost does not come back by itself: use a copy made before.

## Which worlds

- A `level.dat` with FML's table and no `DataVersion`, or one up to 1343 (1.12.2). `core/OriginalWorld` puts such a world to the player before
  anything is written ([Configuration](Configuration.md), "Worlds with missing mods"), and a backup is made on a yes. Other worlds pay one null check.
- **1.6.4 and older cannot be converted**: their `level.dat` lists item numbers by mod without the blocks' or items' names.
  They open as the game upgrades them: mods' content is missing, and what a creature held arrives on its feet (the game's own upgrade; only
  converted worlds are put right).
- A world already opened by an earlier version of the layer has lost FML's table and been rewritten; only its backup can still be converted.

## Id tables

1.7.10 keeps `FML.ItemData` (name behind `\u0001` for a block, `\u0002` for an item, and its number), 1.8.9 to 1.12.2
`FML.Registries."minecraft:blocks"` and `"minecraft:items"` (Forge's `FMLContainer`). The game drops `FML` with its first write of `level.dat`, so the
table is written back under `legacyconnector_original` and stays for as long as the world does: a chunk may be read for the first time years later.

A mod's own data names blocks and items by number (an inventory in a 1.7.10 block entity, a list of ids, the block a cover or a mixed block shows), and
1.12.2 saved enchantments and potion effects that way too. The layer keeps old numbers per world anyway (`core/numbers`), so an original world starts with
the numbers of its table, and such data reads as it was written. 1.7.10 gave mods' blocks every number its own did not use, from 165 on. A 1.12.2 world
that an earlier build of the layer has opened keeps the numbers it got then.

A block whose number the table of a 1.7.10 world does not list, and that 1.7.10 itself did not have, was air there. It is noted like a block of a missing
mod (`unlisted:<number>`) and its place is left empty: the game's upgrade would make a block of it that came after 1.7.10 (188 is a fence).

## Chunks

The game's upgrade knows no mod number: above 255 it gives air, and a lower one (1.7.10 mods often have them) is read as the vanilla block that got
the number after 1.7.10. So `ChunkStorage.upgradeChunkTag` is wrapped. Out of a copy of the old chunk come the mod blocks, the block entities at their
places and the mods' entities (a stack of riders with one of them in it is taken apart); the mods' stacks in the rest (the game's chests, dropped items, frames, what mobs carry) are wrapped in a stand-in the
upgrade carries along. The game upgrades what is left, then:

- the hosted block states (name and metadata, through the version's `OriginalLane`) go into the upgraded sections;
- each block entity goes to the host block entity of its block, the old NBT unchanged inside it, so the mod's own `readFromNBT` reads it;
- each mod entity goes to the host of its old name (`Mekanism.Robit`; `modid:name` from 1.11), the old NBT unchanged with the UUID in its new form, so
  the mod's own `readEntityFromNBT` reads it;
- the stand-ins become hosted stacks, read by the version's shim as the old game read them. What a mod's stack holds in its own tag is left as it is.

Two things the game's own upgrade would lose are repaired before it runs (`OriginalRepairs`): the plant in a 1.7.10 flower pot (saved as a number where
the upgrade reads a name), and the text of a 1.8 to 1.12.2 sign that has a line saved as `null`.

There is no rewrite pass: a chunk is converted when it is read and reaches the disk when the game saves it. A dedicated server's or the client's
"Optimize world" cannot convert such a world and fails on it.

## Mods' dimensions

The old `DIM<n>` folder (or the one the mod's provider names) is not moved: the hosted dimension reads and writes it where it is
(`core/original/OriginalDimensions`). The match is by number, as FML saved no names. A player file or `level.dat` player in such a dimension is put back
there. A dimension the game already made chunks for under `dimensions/` keeps those. Dimensions a mod creates while the game is played (Mystcraft ages
and the like) are read only when the mod registers them again under their old numbers. Tested with the Aether of 1.7.10 and 1.12.2.

## Mods' biomes

The old chunk's biome numbers are matched to the installed mods' biomes (1.12.2 by the name the world saved, 1.7.10 by the number) and written over what
the game's upgrade made, in cells of 4x4 columns over the whole height (`core/original/OriginalBiomes`).

## Players

`playerdata` and `level.dat`'s player: mod stacks are wrapped when the file is read, before the game's upgrade, and hosted when the player is loaded
(inventory, armour, ender chest).

What mods saved on the player itself (1.7.10 extended properties, 1.12.2 capabilities, the `ForgeData` keys) is handed to the hosted mods as it was saved
(`core/original/OriginalPlayers`; tested with the Aether). What a mod keeps in files of its own stays in the world folder and is only read if the mod
asks for that file under the same name.

## Baubles' slots

The layer bridges Baubles to Curios. At the player's first login what was worn is put into the Curios slot that stands for the old one, or into the
inventory when that slot is taken or missing, or Curios is not installed (`core/original/OriginalSlots`; 1.7.10 `playerdata/<name>.baub`, tested with
Botania's rings). A stack no installed mod has, or with no room, is kept with the player and tried again at the next login. The old file stays.

## What the question names

Before the player agrees, the question lists the mods that are not installed and what a conversion leaves out, as far as `level.dat` and file names
tell (`core/OriginalWorld.losses`; no chunk is read): mod dimensions (`DIM<n>` folders with regions; named whether or not a mod will read them), mod biomes (1.8 and later list the biomes; an
older world does not, so it is always named there), waiting block updates of mods (always named), what mods saved on players (when the world has a
player), and mods' world data (`data/*.dat` files that are not the game's).

## What has nothing here

Written, as it was, to `legacyconnector/original-kept/<namespace>/<dimension>/c.<x>.<z>.nbt` in the world folder: blocks of mods that are not installed
(position, name, metadata), block entities and entities that could not be converted (their whole old NBT), stacks without an item, and the whole chunk
when its conversion failed.

**Installing the missing mod later** gives a chunk back its kept blocks, with their block entities, where the place is still air, and its kept
entities (`core/original/OriginalKept`). That happens as the chunk is read; once it has loaded it is saved and the entries move to `restored` in the
kept file, so they come back once. A block whose place has been built on stays in the file.

**Items** stay in the world: a stack with no item here is a `legacyconnector:original_item` holding the whole old stack (`MissingModItem`), wherever
it is moved. It becomes the mod's item when the player, entity or chunk that holds it is loaded with the mod installed.

For a world as if the mod had been there from the start, restore the backup, install the mod and open the world again.

A few chunks are looked into before the question (`OriginalWorld.unreadable`): a section whose blocks `OriginalSections` cannot read refuses the
world.

## Checked against the original game

The client scenarios `original-server-forge1710` and `-forge1122` let the real Forge server make the world (`tools/dev/verify/original_world.py`:
official installer, pinned mod jars, commands typed into its console; specs in `tools/dev/verify/original/`), then open it here and compare the hosted
block entities' own NBT with what the original server saved. A server saves no player, so the scenario writes that into `level.dat` itself.

`original-terrain-forge1710` and `-forge1122` do the same with normal terrain: 784 columns around the spawn are compared (height, top block, biome,
sky light, heightmap), the game's blocks that keep their state in metadata or a tile entity are checked (stairs, door, bed, rail, wire, sign, skull,
flower pot, torch, banner, water, lava), and chunks are generated beyond the saved world's edge. No village or other structure is looked for.

`original-items-forge1165` and `-forge1201` check what the item stacks of a 1.16.5 and a 1.20.1 server carried (count, tag, capabilities, fluid) in a
chest, a shulker box, a mob's hands and a mod's machine, and the fluid in a placed barrel, on the first load, after a save, and after the things were
taken out. The player in them has a file that is **assembled, not written by the original server**: the stacks are the bytes that server saved in the
chest, the other keys are written as its game's code writes them (`tools/dev/verify/original_player_file.py`).

`original-player-forge1165` and `-forge1201` check in the same way what mods keep about a player: in the player's capabilities (`ForgeCaps`; the backpack worn
with Traveler's Backpack) and in a file of the mod's own beside the player's (Cyclic's storage and notes, `<uuid>_cyclic.dat`), each with an item that
has contents in its own capabilities and one whose name has changed since. These two files are assembled too; in the 1.16.5 world a zombie wears a
backpack that the original server saved itself.

### Items and tile entities, key by key

`original-nbt-forge1710` and `-forge1122` let the original server put tool, energy, book, head and custom-tag stacks into a chest and set mods' tiles,
then compare the **whole NBT** of every one with what stands here (`tools/dev/verify/original/nbtdiff.js`), and again after the world was saved and read
once more. Mods: Tinkers' Construct, Mekanism, BuildCraft, Actually Additions, ForgeMultipart, EnderStorage, and on 1.12.2 IC2 and Forestry.

| Kind | 1.7.10 | 1.12.2 |
|---|---|---|
| Item NBT: tool tags, stored energy, own tags of every type, enchantments, book, name and lore, head | equal | equal |
| Tiles: fluid tank, energy cube, machine with items | equal | equal |
| Inventories in mods' tiles (tool station, grinder, bin), spawner, EnderStorage chest | equal | equal |
| Multipart | not compared | equal |
| Engines | not compared | equal |

Allowed differences, each counted apart: the layer's note of which present item stands for a stack and the present game's data carried with it; a
player head's name resolved to its profile; the `generation` and `resolved` defaults of a written book; a tick counter that runs while the world is
open; a tile that writes its own `id` in another spelling, or leaves it to its host, when saved again (it reads back after a reload).

Not covered: capabilities of items and tiles (`ForgeCaps`), IC2 machines on 1.7.10, multiparts and engines on 1.7.10 (a command places no tile for
them), mods that are not on Modrinth, and numbers inside NBT that only mean something once a mod resolves them.

### World data and entities

Files a mod keeps itself (per-player files in `playerdata/`, folders in the world's folder or a dimension's) are used where they lie: a mod dimension's
folder is `DIM<n>` for the mod as well as for the game. Chunk loaders' tickets (`forcedchunks.dat` of each dimension) go to their mods' loading
callbacks at the first start with the mod, once, so loaders go on working without being placed again. The tickets of a mod that is not installed stay in that
file, and the file as it was is kept as `forcedchunks.dat.original`.

The world is opened where it lies, so what mods keep in folders and files of their own in it stays there. What a mod saved for the whole world in the game's way
(`data/<name>.dat`: networks, teams, quests) is read, and so are the game's counters mods number their own data files with (`idcounts.dat`); not checked
mod by mod. A world converted with an earlier build lost that data: the mods started empty and the first save replaced the files. The zip file made
before the conversion still holds them. `data/<name>.dat` with a name the layer spells
another way (a space, or a name a modern mod shares) is copied to that spelling once (not seen in a game). `original-data-forge1710` checks Blood Magic's soul network and the map counter the same way. `original-data-forge1122` checks Immersive Engineering's mineral veins (that kind of data) before and after a save, and compared Ender
Storage's storage (a file of its own) and the entities an original server saved: minecarts with chests, a donkey with a chest, an armour stand, a
dropped item and a zombie kept their stacks, the items' capabilities and `ForgeData`.

### Biome maps

`original-biomes-forge1710`, `-forge1122`, `-forge189` and `-forge1102` compare the biome layers (`GenLayer`) with what the original server without mods puts into its region files
(`tools/dev/verify/original_biomes.py`): 15 places a version, three seeds, two of them also with large biomes, each 400 by 400 columns. The numbers are
printed to the job's log as well. `OriginalBiomesTest` holds every 25th block of these maps, so a change of a layer that moves a biome fails without a
game. In the game the scenarios compare every third column: all are equal for 1.7.10, 1.8.9 and 1.12.2, and for 1.10.2 all but one mutated birch forest,
which that version's server numbers 156 instead of 155. These layers draw the mods' old biome map and the mod dimensions built on them; the overworld's
terrain is the modern game's.

They need Java 8 and `MINECRAFT_EULA=true`; nothing they make is committed. `original-world-1710` (a world written by the scenario itself) has
passed in a game, as have `original-server-forge1710` and `-forge1122`. The terrain scenarios are not counted here.

## Not converted

| Content | What it would take | How hard |
|---|---|---|
| Scheduled ticks of mod blocks | `TileTicks` entries, same id table. | Easy to medium |
| `WorldSavedData` in `data/` whose mod reads it too early or by another route | The files stay; each mod has to be checked. | Unknown |
| Extended properties (1.7.10), capabilities (1.12.2) of players | Keep the old tags and hand them to the mod on first load. | Hard |
| Mods renaming blocks between the world's version and the installed one | Forge's missing-mappings event with the world's table. | Medium |
