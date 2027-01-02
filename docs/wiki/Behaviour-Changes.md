# Behaviour changes between game versions

What Minecraft changed in behaviour and data between the versions old mods were written for and 1.21.1, where a mod's code still links and then does something
else. Renamed classes and methods are not here (the link probe finds those). Open entries, ranked and with a proposed fix, are in
`tools/dev/agent-tasks/behaviour-changes-open.tsv`.

Marks: **handled** (the layer gives mod content the old behaviour, or translates it), **native** (the running game's behaviour is wanted: vanilla content,
world generation, or a rule of this project), **open**. "Old side" is the last version with the old rule: every hosted version up to it relied on that rule.
Vanilla's own rules are never turned back for the whole game.

Code paths: `core/` and `v1_*/` are under `src/main/java/org/kylebeep/legacyconnector/`, `shim 1710/` and `shim 1122/` are `src/main/java/legacyconnector/v1_7_10/` and `v1_12_2/`.

"Sure" is **traced** when the code was followed to the callers that make the mark take effect on the lanes it concerns, **read only** when that was not done,
**no code** for a "native" mark where the layer has nothing to follow: the running game's rule applies on every lane, and it was not checked whether a
particular mod's content relies on the old one.

The "no code" rows were then held against the classes of the test mods where reliance would leave a trace there. One did (the sneak click before 1.4.6, now
handled). The others concern what players build (farms, water streams, spawn chunks) or the game's own content, which no mod class shows.

Read on minecraft.wiki: the "Changes" sections of the 1.8 to 1.21.1 releases and of the point releases (1.2.2 to 1.21), and the pages from Beta 1.8 to
1.7.10. Their "Additions" and "Fixes" were read in full for 1.9, 1.11, 1.13, 1.14, 1.16, 1.17, 1.19.4, 1.20.2, 1.20.5 and 1.5 to 1.7.10 (leaving out
lines about sounds, textures, menus and translations) and filtered by keywords for the rest.
Also the NeoForge porting primers 1.14 to 1.21.1, the NeoForge release posts 20.2 to
21.0 and the Fabric release posts 1.14 to 1.21, searched for sentences about events, sides and defaults (not read in full). Forge's own documentation has no
porting notes that were used.

## 1.8 to 1.12.2

### 1.8 ([source](https://minecraft.wiki/w/Java_Edition_1.8)), old side 1.7.10

| Change (old, new) | Who depends | Mark | Where | Sure |
|---|---|---|---|---|
| Torch written with metadata 0 chose a face; now it is a standing torch | structure generators | handled | `core/LegacyTorchSupport.java:16` | traced |
| Villager trades: random list per profession, then careers with tiers | village and trade mods | handled (mods' trade handlers and old trading window) | `core/OldTradingWindow.java:7`, `core/OldTradeCosts.java:20` | traced |
| Anvil and enchanting costs; enchanting takes lapis | mods that automate or replace the anvil | handled (anvil start cost); vanilla tables native | `core/AnvilCosts.java:8` | traced |
| Block metadata and item models moved to block states and JSON | every 1.7.10 mod | handled | `core/flatten/VanillaFlattening.java:320` | traced |

### 1.9 ([source](https://minecraft.wiki/w/Java_Edition_1.9)), old side 1.8.9

| Change (old, new) | Who depends | Mark | Where | Sure |
|---|---|---|---|---|
| Hit at any rate; now attack cooldown, and swords lose blocking | every weapon mod up to 1.8.9 | handled (`items.modernCombat` picks; old combat is the opt-in) | `core/LegacyConfig.java:185` | traced |
| One hand; now an off hand, and a click is tried with both | every block or item with a right click | handled: block clicks take the main hand only, a shield beside a sword takes the click, and a 1.7.10 family item used from the off hand finds itself in the selected slot while its code runs; a window it asks for then is not opened | `v1_7_10/adapter/LegacyBlockCore.java:1201`, `core/OffHandUse.java` | traced |
| Explosion damage (impact² + impact) x 8 x size + 1; now x 7 | mod explosives and exploding mobs up to 1.8.9 | handled for explosions an old mod makes | `core/OldExplosions.java` | traced |
| 10 ticks of hurt cooldown, knockback numbers | PvP and mob mods | handled for mod content | `core/HurtCooldown.java:7`, `core/LegacyKnockback.java:15` | traced |
| Armour reduced 4% per point (cap 25); now the toughness formula (cap 30 points) | armour mods up to 1.8.9 | handled for 1.7.10 and 1.8.9 plain armour (`combat.legacyArmor`); a set with an `ISpecialArmor` piece uses that interface's own shares | `core/LegacyConfig.java:178`, `v1_12_2/bridge/ArmorBridge1122.java` | traced |
| Sharpness +1.25 per level, Protection by random roll; now new formulas | mod weapons and armour | native for vanilla items and enchantments; mod enchantments keep their own numbers | `mixin/EnchantmentHelperLegacyDamageMixin.java` | traced |
| Potions told apart by damage value; now an item tag | mods reading or making potions by damage value | handled for reading and making through the shim's potion item | `shim 1710/net/minecraft/item/ItemPotion.java:169` | traced |
| Brewing stands need blaze powder as fuel | machines that fill a vanilla brewing stand | handled: what a mod from before 1.9 puts in brews without fuel (`brewing.legacyMachines`) | `core/FreeBrew.java` | traced |
| Projectiles take over the shooter's motion | ranged weapon mods | native | none | no code |
| Pack size of biome spawn entries counts in the ticking spawner | mod mobs | handled | `core/SpawnPacks.java:16` | traced |
| Sound names renamed | every mod playing vanilla sounds | handled | `core/NewerSounds.java:9`, `v1_7_10/bridge/SoundBridge.java` | traced |
| Loot tables replace chest content lists | structure mods | handled (native extension point) | [World generation](World-Generation.md) | traced |
| Damaged boots/tools: shears and others lose durability on more blocks | none known | native | none | no code |

### 1.10 and 1.11 ([1.10](https://minecraft.wiki/w/Java_Edition_1.10), [1.11](https://minecraft.wiki/w/Java_Edition_1.11)), old side 1.9.4 and 1.10.2

| Change (old, new) | Who depends | Mark | Where | Sure |
|---|---|---|---|---|
| An empty slot is null; 1.11 has an empty stack | every 1.10.2-and-older mod | handled | `loader/.../transform/Forward1102.java`, `v1_10_2/bridge/Redirects1102.java` | traced |
| Entities named `SavedName`; 1.11 uses `namespace:id` | mods that spawn or save by name | handled | `core/LegacyEntitySizes.java:38`, `v1_12_2/bridge/GameNamed1122.java` | traced |
| Entity cramming limit 24 | mob farm mods | native | none | no code |

### 1.12 ([source](https://minecraft.wiki/w/Java_Edition_1.12)), old side 1.11.2

| Change (old, new) | Who depends | Mark | Where | Sure |
|---|---|---|---|---|
| Achievements, then advancements | mods with achievement trees | handled | [Bridges](Bridges.md) | traced |
| Custom game rules can be added by mods (removed in 1.13) | many 1.7.10 and 1.12.2 mods | handled | `shim 1710/net/minecraft/world/GameRules.java:162` | traced |
| Recipe book; recipes unlock | recipe mods | native | none | no code |

## 1.13 to 1.16

### 1.13 ([source](https://minecraft.wiki/w/Java_Edition_1.13)), old side 1.12.2

| Change (old, new) | Who depends | Mark | Where | Sure |
|---|---|---|---|---|
| Numeric ids and metadata; now flattened ids and states | every mod up to 1.12.2 | handled | `core/flatten/VanillaFlattening.java:320` | traced |
| Water is a block of its own; now blocks can be waterlogged | legacy stairs, slabs, fences and the like | handled: 1.7.10 and older blocks get waterlogging where vanilla has it; 1.8.9 to 1.12.2 blocks (other than rails) stay as in their own games, which had none | [Bridges](Bridges.md), "Waterlogging of legacy blocks" | traced |
| Liquids wash a block away by its material; now by shape and per-block answers | small mod blocks | handled | `core/WaterKinds.java:28`, `core/LavaOnOldWater.java:19` | traced |
| Leaves decay away from `log` blocks (distance 4); now the `logs` tag, distance 6 | mod trees and vanilla leaves beside mod logs | handled (mod logs join `minecraft:logs`) | `v1_7_10/bridge/BlockTagMirror.java:30`, `v1_12_2/bridge/ToolTags1122.java` | traced |
| Neighbour updates and tick order differ | redstone and transport mods | handled for the cases found | `core/NeighbourUpdates.java:22`, `core/LegacyTickTurns.java:14` | traced |
| Breath filled up at once on land; now bit by bit | mods that store their own air value | handled | `core/LandBreath.java` | traced |
| Items sink in water; now they float | item transport built of water | native | none | no code |
| Undead mobs float; now sink, and zombies turn into drowned | mod mobs | native | none | no code |
| Command syntax rewritten | mods that run commands from code or command blocks | handled | `core/CommandAnswers.java:21`, [Bridges](Bridges.md), "Commands old mods run from code" | traced |
| Unknown game rules are refused | mods with own rules | handled | `shim 1122/net/minecraft/world/GameRules.java` | traced |
| Wither and dragon asked a block's class and `canEntityDestroy`; now block tags | mod blocks the bosses must not break | handled | `v1_7_10/adapter/LegacyBlockCore.java:2908` | traced |
| Potion ids and spawn egg damage; now separate items | mods and saves with numbers | handled | `core/flatten/VanillaFlattening.java:538` | traced |
| Tool class decides mining speed by tags; legacy materials | tools on mod blocks and mod tools on vanilla blocks | handled | `v1_12_2/bridge/ToolTags1122.java:203`, [Bridges](Bridges.md), "Mining tags" | traced |

### 1.14 ([source](https://minecraft.wiki/w/Java_Edition_1.14)), old side 1.13.2

| Change (old, new) | Who depends | Mark | Where | Sure |
|---|---|---|---|---|
| Villages are doors; now beds and job blocks. Professions changed | village mods | handled (`villagers.jobSites`, `villages.legacyBuildings`); mods that ask for door villages get them | `core/LegacyConfig.java`, `shim 1122/net/minecraft/village/VillageCollection.java` | traced |
| Block drops are code; now loot tables | mods changing vanilla drops | handled (harvest events) | `core/OldOreDrops.java:15` | traced |
| No composter; now plants, seeds and food can be composted | nobody: a mod from before 1.14 could not put its items into one | nothing to do (a mod of 1.14.4 or later that adds compost chances keeps them) | `v1_16_5/migrate/DataMaps1165.java` | traced |
| Light engine rewritten, light updates are late | mods that read light right after writing a block | handled for the cases found | `core/LightViews.java` | read only |
| Vanilla recipes list items, not ore dictionary names | modpacks relying on mod ores in vanilla recipes | handled (1.7.10); 1.12.2 mods register tags | [Recipes](Recipes.md), "Vanilla recipes take legacy ore items" | traced |
| Sneaking height 1.65; now 1.5 | none known | native | none | no code |

### 1.15 ([source](https://minecraft.wiki/w/Java_Edition_1.15)), old side 1.14.4

| Change (old, new) | Who depends | Mark | Where | Sure |
|---|---|---|---|---|
| Biomes per column (one byte); now per 4x4x4 cell | biome changing tools and worldgen | handled (legacy arrays are mapped) | `shim 1710/net/minecraft/world/chunk/Chunk.java:744` | traced |
| TNT always drops its blocks; now optional | none known | native | none | no code |

### 1.16 ([source](https://minecraft.wiki/w/Java_Edition_1.16), [1.16.2](https://minecraft.wiki/w/Java_Edition_1.16.2)), old side 1.15.2

| Change (old, new) | Who depends | Mark | Where | Sure |
|---|---|---|---|---|
| UUIDs as two longs (`UUIDMost`/`UUIDLeast`); now four ints | mods reading entity NBT | handled (the shims' views of vanilla pets write `OwnerUUID`; so does a tag a 1.13.2 to 1.15.2 mod has an entity save) | `shim 1122/net/minecraft/entity/Entity.java:1429`, `v1_7_10/bridge/VanillaMobViews.java:63`, `v1_15_2/migrate/EntityMembers1152.java` | traced |
| Attribute ids renamed | mods naming attributes in NBT or by string | handled | `core/OldModifierIds.java:18` | traced |
| Attribute modifiers are saved by a flag; now permanent or transient | 1.14.4 and 1.15.2 mods | handled | `v1_15_2/migrate/Modifiers1152.java` | traced |
| Damage tags (`setDamageBypassesArmor`, ...) | mods with own damage sources | handled | `shim 1122/net/minecraft/util/DamageSource.java:253` | traced |
| Tool needed to drop is decided by material; now per block tag | mod tools and blocks | handled | `v1_12_2/bridge/ToolTags1122.java:203` | traced |
| Beds set spawn only at night; now any time | mod beds | handled | `core/HostedBeds.java:24` | traced |
| Fishing treasure needs open water | fish farm mods | native | none | no code |
| Chat component JSON gained fields and forms | mods building chat JSON | handled (the shims read the old form themselves) | `shim 1122/net/minecraft/util/text/ITextComponent.java` | traced |
| Lava is slower to enter, pushes entities | mods with lava | native | `core/LavaHop.java` | traced |

## 1.17 to 1.21.1

### 1.17 ([source](https://minecraft.wiki/w/Java_Edition_1.17)), old side 1.16.5

| Change (old, new) | Who depends | Mark | Where | Sure |
|---|---|---|---|---|
| Experience orbs merge only as entities; now one orb stands for a `count` of equal orbs | magnets and XP collectors that read an orb's value and remove it | fixed (1.7.10 and 1.12.2 families, and 1.13.2 to 1.16.5 in place) | `core/MergedOrbs.java` | traced |
| Iron and gold ore drop themselves (copper did not exist); now raw metal | the mods' crushers, pulverizers and drop-changing tools | handled: ore dictionary of 1.12.2 and older (`oreDictionary.rawOresAsOres`), the ore inputs of 1.13.2 to 1.16.5 recipe files (same switch; Create, Immersive Engineering, Mekanism, Thermal and Tinkers 1.16.5 have such recipes), loot modifiers and drop lists. Not covered: a 1.13.2 to 1.16.5 machine that tests the ore tag in code, or a recipe that names the ore block itself. Left as it is: a mod that calls a block's drops itself gets raw metal, which is what it should drop | `core/OldOreDrops.java`, `v1_16_5/migrate/RawOreIngredients1165.java` | traced |
| Water cauldron is one block with a level; now `water_cauldron` | machines filling or draining cauldrons | handled | `core/flatten/VanillaFlattening.java`, `shim 1122/net/minecraft/block/BlockCauldron.java` | traced |
| Rails wash away in water; now waterloggable | legacy tracks | handled | [Bridges](Bridges.md), "Mods' tracks" | traced |
| OpenGL fixed function removed (core profile) | every rendering mod | handled | [Rendering](Rendering.md) | traced |

### 1.18 ([source](https://minecraft.wiki/w/Java_Edition_1.18)), old side 1.17.1

| Change (old, new) | Who depends | Mark | Where | Sure |
|---|---|---|---|---|
| World from 0 to 255; now -64 to 319, ores spread over it | ore generating mods | handled (`deepLayer.mode`) | [World generation](World-Generation.md), "The deep layer" | traced |
| Monsters spawn up to block light 7; now at 0 in the overworld | mod mobs with their own light check | native (follows the running game, as does the vanilla light test mods call) | `shim 1710/net/minecraft/entity/monster/EntityMob.java:128` | traced |
| Monster cap per loaded area; now per player | mob farms | native | none | no code |
| Water and lava lakes differ | world generators | native | [World generation](World-Generation.md) | no code |

### 1.19 to 1.19.4 ([1.19](https://minecraft.wiki/w/Java_Edition_1.19), [1.19.3](https://minecraft.wiki/w/Java_Edition_1.19.3), [1.19.4](https://minecraft.wiki/w/Java_Edition_1.19.4))

| Change (old, new) | Who depends | Mark | Where | Sure |
|---|---|---|---|---|
| A new spawner holds a pig; now it is empty | structure generators that place spawners | handled | `core/PlacedSpawner.java` | traced |
| Creative tabs are fields on items; now registry entries (1.19.3) | every item mod | handled | [Bridges](Bridges.md), "Creative listing" | traced |
| Only listed texture folders are stitched (1.19.3) | mods with textures in own folders | handled | [Rendering](Rendering.md) | traced |
| Damage source flags; now data-driven damage types (1.19.4) | mods asking `isUnblockable`, `isDamageAbsolute` and the like about vanilla damage | handled | `shim 1710/net/minecraft/util/DamageSource.java`, `shim 1122/net/minecraft/util/DamageSource.java:253` | traced |
| Effects that never end now last `-1` ticks (1.19.4) | mods that renew their effect when little is left | fixed (1.7.10 and 1.12.2 families, and 1.13.2 to 1.19.2 in place) | `core/EndlessEffects.java` | traced |

### 1.20 to 1.20.4 ([1.20](https://minecraft.wiki/w/Java_Edition_1.20), [1.20.2](https://minecraft.wiki/w/Java_Edition_1.20.2), [1.20.3](https://minecraft.wiki/w/Java_Edition_1.20.3))

| Change (old, new) | Who depends | Mark | Where | Sure |
|---|---|---|---|---|
| Signs have one side; now two | mods reading sign text | native (old code sees the front) | `shim 1710`, `TileEntitySign` | traced |
| GUI sheets split into sprites, some pictures gone (1.20.2) | every mod GUI drawing from vanilla sheets | handled | [Rendering](Rendering.md), "Vanilla GUI pictures 1.20.2 removed" | traced |
| Effect ids are numbers in NBT; now names (1.20.2) | mods writing effect NBT | handled for old formats the shims write | `shim 1122/net/minecraft/entity/EntityLivingBase.java` | traced |
| `minecraft:grass` is now `short_grass` (1.20.3) | mods naming it by string | handled | `core/flatten/VanillaFlattening.java` | traced |

1.20.4 has no "Changes" section.

### 1.20.5 to 1.21.1 ([1.20.5](https://minecraft.wiki/w/Java_Edition_1.20.5), [1.21](https://minecraft.wiki/w/Java_Edition_1.21), [1.21.1](https://minecraft.wiki/w/Java_Edition_1.21.1))

| Change (old, new) | Who depends | Mark | Where | Sure |
|---|---|---|---|---|
| Item NBT; now data components | every mod with item data | handled | `core/OldStackTags.java:21`, [Bridges](Bridges.md), "Other item data in a stack's NBT" | traced |
| An item could have durability and stack; now one of the two | few mod items | closed: 1.21.1 refuses an item with both, and without durability the item would not wear. The layer keeps durability, so two unused copies take a slot each, and a recipe that made several gives one | `v1_7_10/bridge/ItemBridge.java`, `v1_12_2/bridge/ItemBridge1122.java` | traced |
| Stack limit up to 64 assumed; now a component up to 99 | mods asking for bigger stacks | handled (cut to 99) | [Bridges](Bridges.md), "Stack sizes" | traced |
| Spawn chunks radius 10; now 2 | machines that relied on spawn chunks | native (a game rule now) | none | no code |
| Map marker sheet removed | mods drawing map icons | handled | `v1_12_2/client/MapIcons1122.java:17`, `v1_20_1/client/MapIcons1201.java:22` | traced |
| Menu dirt background removed | old screens | handled | [Rendering](Rendering.md), "Backgrounds of old screens and lists" | traced |
| Enchantments are code; now data (1.21) | every mod with enchantments | handled | [Entities](Entities.md), "Mod enchantments in a fight" | traced |
| Data pack folders are singular (1.21) | every mod with data files | handled | `core/pack/OldModPacks.java:21` | traced |
| Attribute modifiers by UUID; now by name (1.21) | mods with equipment modifiers | handled | `core/OldModifierIds.java:18` | traced |
| Explosion damage was a whole number (to 1.20.6) | mods with explosives | handled | `core/OldExplosions.java:12` | traced |

## Point releases

Of 1.8.1 to 1.20.6 few point releases change a rule that a mod's code relies on; the rest is covered by the release rows above.

| Change (old, new) | Who depends | Mark | Where | Sure |
|---|---|---|---|---|
| 1.9.1 added armour toughness to the armour formula | see the 1.9 armour row | handled for 1.7.10 | `core/LegacyConfig.java:178` | traced |
| Enchantment levels above 255 are no longer stored as such (1.17.1, components in 1.20.5) | mods with very high levels | handled (kept in the stack's custom data) | `core/EnchantmentLists.java:29` | traced |
| 1.15.2 keeps an effect that a stronger one overwrites and brings it back | mods that cut an effect short by adding a stronger one | native | none | no code |
| 1.14.3 made the four protection enchantments exclusive again | none known | native | none | no code |
| 1.2.2 to 1.7.9 point releases, 1.16.3 to 1.16.5, 1.19.1, 1.19.2, 1.20.1, 1.20.4, 1.20.6 | nothing found | native | none | no code |

## Mod loader behaviour (Forge, NeoForge, Fabric)

Sources: [primers](https://github.com/neoforged/.github/tree/main/primers), [NeoForge news](https://neoforged.net/news/), [Fabric blog](https://fabricmc.net/blog/).

| Change (old, new) | Who depends | Mark | Where | Sure |
|---|---|---|---|---|
| Biomes are changed in `BiomeLoadingEvent` (1.16 to 1.18); then biome modifiers | 1.16.5 to 1.18 world generation mods | handled | `v1_16_5/world/Biomes1165.java` | traced |
| Block entities tick through an interface; 1.17 asks the block for a ticker per side | 1.16.5 and older tile entities | handled | `loader/.../BlockEntity1165Pass.java` | traced |
| `LivingHurtEvent` and `LivingAttackEvent`; NeoForge 20.5+ has one incoming damage event | NeoForge and Forge combat mods | handled (both map to it) | `forward/changed-1.21/mc-classes.tsv:7` | traced |
| Events are cancelled with an annotation and have a result; NeoForge 20.2 changed both | every event mod of Forge | handled | `v1_20_1/Forge1201Events.java` | traced |
| Item data is saved because it is NBT; 1.20.5 components are saved only with a codec | mods with item data | handled (old data stays NBT) | `core/OldStackTags.java:21` | traced |

## Beta 1.8 to 1.7.10

Old side: the lanes before the named version (Beta 1.7.3, 1.2.5, 1.4.7, 1.5.2, 1.6.4). Each of those versions' own rules reach the game through the mod's code;
what is listed is what the running game does differently around it. Sources: [Beta 1.8](https://minecraft.wiki/w/Java_Edition_Beta_1.8),
[1.0](https://minecraft.wiki/w/Java_Edition_1.0.0), [1.2.1](https://minecraft.wiki/w/Java_Edition_1.2.1), [1.3.1](https://minecraft.wiki/w/Java_Edition_1.3.1),
[1.4.2](https://minecraft.wiki/w/Java_Edition_1.4.2), [1.5](https://minecraft.wiki/w/Java_Edition_1.5), [1.6.1](https://minecraft.wiki/w/Java_Edition_1.6.1),
[1.7.2](https://minecraft.wiki/w/Java_Edition_1.7.2).

| Change (old, new) | Who depends | Mark | Where | Sure |
|---|---|---|---|---|
| Food healed at once; Beta 1.8 added hunger | Beta 1.7.3 food mods | handled (the mod's own food code heals) | `vb1_7_3/PlasticCraftBlocksSelfTestB173.java:81` | traced |
| Food did not stack before Beta 1.8 | Beta 1.7.3 food mods | handled (the item's own maximum) | `vb1_7_3/BridgeB173.java:213` | traced |
| Experience, sprinting, sword blocking, bow charging (Beta 1.8) | mods from before | native (the running game's player) | none | no code |
| World height 128; 1.2 made it 256 and 1.18 added the space below 0 | generators | handled for 1.7.10 shim lanes (deep layer). Beta mods' ores: closed, they generate at the mod's own heights and amounts as in Beta (and take today's rock kinds for stone); that the added depth holds none of them takes nothing away | `core/worldgen/OreSpread.java`, `vb1_7_3/BlocksB173.java` | traced |
| Single player was one world; 1.3 split client and server | mods of 1.2.5 and older | handled for 1.2.5 | `v1_7_10/adapter/ItemCallbacks.java` | traced |
| Hoppers and comparators (1.5) reach every inventory | old mods' containers | native by project rule (containers are exposed) | none | traced |
| Sneaking with an item in hand still used the block (before 1.4.6) | 1.2.5 and older machines that read the sneak key in their right click (17 jars of 91 tested; none of 86 Beta jars) | handled for those blocks; other blocks keep today's rule | `core/SneakUse.java` | traced |
| Biome temperature falls with height (1.7.2) | mod biomes' snow | native | none | no code |
