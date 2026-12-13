# Tetra material tuning

Legacy Connector turns other mods' ingots, gems, rocks, hides, scales, fibres, bones and rods into Tetra materials
(`compat/tetra`). Their stats are tuned **by hand**, row by row, in
[`tetra-material-stats.tsv`](../../src/main/resources/legacyconnector/tetra-material-stats.tsv). Formulas only fill in a
material that has no row yet. This page explains the scale the table uses, how a material's cheapest way into the game
sets its tier, and how to tune a new material. The research behind every row is at the end.

The rule: **a material's tier follows the CHEAPEST way to make or get its item, across every mod in the pack.** Read
every recipe and every source of the item (crafting, smelting, machines, alloying, rituals, trades, drops, ore
generation in each dimension). The cheapest of them sets the tier, whatever the material's own mod made of it. If a
second mod in the pack adds a cheaper route (Artifice smelts steel from an iron ingot in a plain furnace), that route
counts.

## What Tetra shows

| On screen | Data field | Meaning |
|---|---|---|
| big centre number, "ttir" (tool tier) | `toolLevel` | the harvest tier a head made of it starts with |
| red hammer (or axe, shears) number under the icon | `requiredTools` | the tier of hammer (axe, shears) the workbench needs to work it |
| durability, integrity, magic capacity, primary/secondary/tertiary, efficiency | same names | see the table below |

Tetra stores both tiers as an **index** into its tier list, `data/tetra/tiers/vanilla.json` (`se.mickelus.tetra.util.TierHelper`):

| index | 0 | 1 | 2 | 3 | 4 | 5 | 6 |
|---|---|---|---|---|---|---|---|
| tier | wood | gold | stone | iron | diamond | netherite | `tetra:maxed_forge_hammer` |

So "ttir 3" is iron and a hammer 4 means a diamond-tier hammer. The material page shows the number red because it
compares it with no hammer at all; in the workbench it is red only when your hammer is below it. Some schematics add
an offset to the material's requirement (`toolOffset` in `data/tetra/schematics`: bow and crossbow staves +2 or +3,
the unbound earthpiercer and stonecutter heads +3, shield bosses, spikes and straps +1), so the same material can ask
for a higher hammer there.

The index comes from Forge's tier ordering (`TierSortingRegistry.getSortedTiers()`, filtered to the tiers Tetra
lists). Forge 1.20.1 sorts gold right after wood. If the ordering is wrong, every number on screen is wrong with it,
whatever the table says.

### What the stats and effects mean (Tetra's own descriptions)

Tetra describes each base stat on its material page (`tetra.holo.craft.materials.stat.*.tooltip`). The table follows
those meanings, not the source mod's numbers alone:

| Stat | Tetra's description, in short | How the table uses it |
|---|---|---|
| primary (Hardness) | hardness or sharpness: how well it holds a hard, sharp edge | rank first, then hard metals and gems a little higher |
| secondary (Density) | density, rigidity or weight: how much force a swing carries | real weight: gold 4.6, copper 4.2, iron 3.8, diamond and netherite 2.9, obsidian 5.5. Heavy metals (platinum, iridium, TAIGA's Superheavy eezo and solarium) 4.8; light ones (titanium, mithril) about 3 |
| tertiary (Flexibility) | flexibility or tensile strength: how fast it springs back when bent | gems and stones 0, gold 1, copper 2.5, iron 3, netherite 3.5; soft or brittle metals (lead, silver, platinum, iridium) about 2 |
| durability, integrity (gain / cost), magic capacity, tool tier and efficiency | as named | by rank (see Ranks); magic capacity higher for precious and magical materials |

**Modifiers** (`improvements`) are Tetra's own, used as Tetra uses them on its materials:

| Modifier | Tetra's description | Tetra puts it on | Table puts it on |
|---|---|---|---|
| Workable | easily worked, honing takes less time | copper, flint | soft metals: lead, silver, electrum |
| Arrested | will not settle over time | diamond, emerald, obsidian, forged mesh (not amethyst) | the generated gems (coralium, azurite, umarite), obsidiorite (an obsidian alloy) and the four obsidian rods |
| Hollow | flat speed increase, 10% less durability | bamboo | Thaumcraft's reed rod (a hollow reed) |

**Effects.** Tetra's material page shows an effect's description from `tetra.stats.<effect>.tooltip_short`. Tetra itself
writes that key only for the effects its own materials carry (stabilizing, unstable, fierySelf, enderReverb), so any other
effect showed the raw key there. Legacy Connector's lang file (`assets/legacyconnector/lang/en_us.json`) now has one for
every effect a generated material can carry. The text follows what each effect does in code (Tetra's effect classes, the
layer's `TetraTraits` and `EnergizedTools`). Levels add up over every part made of the material. What a level means:

| Effect | Level means (from the code) | Table values |
|---|---|---|
| stabilizing | magic capacity bonus (gold 15) | 10-45 |
| crushing | minimum damage of a hit, in health points, whatever the armor | 1-4 (4: solarium) |
| armorPenetration | percent of the target's armor ignored | 30 (mauftrium) |
| stun | level = percent chance, strength = seconds | 8 / 1 |
| janking | level x 0.5 = pull radius in blocks, strength = endermite chance (as Tetra's ender pearl socket) | 2 / 0.01 |
| intuit | experience-to-honing ratio (Tetra's lapis socket: 1) | 1 |
| satiating | food points spared per kill | 1 |
| unbreaking | as the enchantment | 1 (ethaxium) |
| frostbite, irradiated | Slowness or Wither for 2 + level seconds; stronger from level 2 | 1 (nucleum: irradiated 2) |
| smiting | +1.5 damage per level to the undead | 1 |
| vampiric | heals 5% of damage dealt per level, at most a heart per level | 1 |
| regenerating | repairs level points on a quarter of the ticks while held and not swinging | 1 |
| stonebound / jagged | Tinkers' formula: 2 ln(damage taken / 72 + 1) per level | 1 |
| energized | holds Forge Energy, spent instead of durability | 1 (gelid enderium and rod: 2) |

**Source traits.** An effect is given only where the source mod's own trait description matches a Tetra effect. A trait
named like a Tetra effect is not enough. TAIGA's Crushing drops sand and gravel from stone, so it is no Tetra Crushing.
Solarium carries Crushing for its Superheavy trait instead. TAIGA traits and their matches:

| Trait (material) | TAIGA's description | Tetra effect |
|---|---|---|
| Arcane (aurorium, violium) | nighttime is good for the tool health (repairs it) | regenerating |
| Naturebound (yrdeen) | repairs the tool on several blocks | regenerating |
| Reviving (niob) | killed enemies revive like zombies | none (was regenerating by mistake) |
| Analysing (duranite) | fewer drops, more experience | intuit |
| Decay (nucleum) | radioactive, the tool fades over time | irradiated |
| Superheavy (eezo, solarium) | weighs over 9000, digging tires you | density 4.8, heavy texture; solarium also crushing |
| Dense (PlusTiC iridium) | wears slower | durability 3600 (see Reinforced below) |
| Mana (PlusTiC mirion) | repairs with Botania mana | stabilizing (as manasteel and terrasteel) |
| Instable, Blind, Catcher, Congenial, Resonance, Heroic, Slaughtering, Dark, Cursed, Diffuse, Softy, Dissolving, Fragile, Fracture, Curvature, Whirl, Melting, Garishly, Hollow, Souleater, Berserk, Tantrum, Bright, Glimmer, Cascade, Ported, Crumbling, Pulverizing, Alien | explosions, mob catching, AI removal, area mining, teleporting out of caves and so on | none: no Tetra effect does the same. Curvature's teleport was checked against Reverb, but Reverb only angers Endermen |

**Other mods' own texts.** These were read from the 1.7.10 jars: Tinkers' material registry, TF's Tinkers plugin, Thaumcraft research pages, the Botania lexicon, Alfheim's research pages and the Necronomicon.

| Material | What its mod says | Result |
|---|---|---|
| void | Thaumcraft: "all but the most devastating damage soon repairs itself" | regenerating (was stabilizing) |
| electrum | TF's Tinkers electrum: Reinforced I, Stonebound I | stabilizing + stonebound |
| lead | TF's Tinkers lead: Stonebound I | stonebound (unchanged) |
| ardite | Tinkers: Stonebound 2.0 | stonebound 1: Tinkers averages over the parts, Tetra adds the level per part, so 1 on every part of a tool comes close |
| pig iron, thaumium | Tinkers: Tasty, Thaumic (+1 modifier) | satiating; +1 integrity (unchanged) |
| cobalt, alumite, steel, platinum | Tinkers / TF: Reinforced II, 20% less wear | durability toward the top of the rank; no Unbreaking |
| bronze | Tinkers: 550 uses, more than iron's 250 | 300, above iron, R1 |
| manasteel | Botania: "like Iron, albeit somewhat superior in enchantability and durability"; repairs with mana | iron stats, more uses and magic, stabilizing for the mana |
| terrasteel | Botania: on par with a Diamond sword, armor like Diamond | diamond-like (unchanged) |
| elven elementium | Botania: durability "about half of that of diamond" | 1700, the R4 floor; tier and magic by rank |
| elvorium | Alfheim: "as strong as terrasteel" | 3100 / 9 (terrasteel is 2500 / 8; its route stays R5) |
| ethaxium | Necronomicon: "extremely hard", "almost indestructible" | 4000 / 10 and Unbreaking 1, top of R5 |
| abyssalnite | Necronomicon: "stronger than diamonds" | 800 / 6, top of R2: the cheap overworld route keeps it R2 |

**Every older mod's tool material for the same metal.** All 1.7.10 and 1.12.2 jars in the pack were scanned for
`EnumHelper.addToolMaterial` (harvest / uses / speed / damage / enchantability). Magic capacity follows Tetra's own rule,
enchantability x 6 (iron 14 -> 84, diamond 10 -> 60), raised by rank, unless the mod's text says otherwise:

| Material | Older mods' tool material | Row |
|---|---|---|
| thaumium | Thaumcraft 3 / 400 / 7 / 2 / 22; "harder than iron", enchants beyond iron | hardness 5.8, magic 144 |
| void | Thaumcraft 4 / 150 / 8 / 3 / 10, but its text: harder to enchant than thaumium, still better than iron | magic 114 |
| thauminite | Thaumic Bases 3 / 974 / 7 / 2.8 / 15; vis "not that much better" than thaumium | magic 150, stabilizing 20, a step over thaumium |
| shadow | Tainted Magic 3 / 2500 / 17 / 6 / 30 | magic 168 |
| manasteel, elementium, terrasteel | Botania 300 / 720 / 2300 uses, enchantability 20 / 20 / 26 | magic 132 / 150 / 180 |
| abyssalnite, refined coralium, dreadium, ethaxium | AbyssalCraft 1261 / 1800 / 2300 / 2800 uses, enchantability 13 / 14 / 15 / 20 | magic 84 / 96 / 108 / 150 |
| elvorium, mauftrium | Alfheim 2400 / 3000 uses, enchantability 30 / 40 | magic 200 / 240 |
| azurite, umarite, bloodstone | Shadow World 500 / 4000 / 1500 uses, enchantability 25 / 14 / 16 | magic 162 / 90 / 108 |
| meteorite | TAIGA's Tinkers meteorite and Shadow World's METEORITE (5 / 3000 / 20 / 4 / 10, Shadow dimension ore) share the name | R3 either way: the Shadow dimension is R3 too |
| gelid enderium | Redstone Armory: unbreakable while charged, enchantability 15 | magic 90, energized |
| dark steel (new row) | Ender IO 3 / 1561 / 7 / 2 / 25; alloy smelter iron + coal dust + obsidian | R2 top: 6 / 820, magic 156. **Not generated yet**: its ingot is `itemAlloy:6`, a subtype item, so the repair-item match is skipped and the name match fails, the same gap as Botania's elementium. The row waits for the generic fix (accept a material that has a row) |

Other older-mod tool materials, and why they have no row: Ganys End endium (131 uses) and Gamandium (200) are under
the 250-use floor. Reinforced endium, CandyCraft PEZ and Honey, Electroblob's MAGICAL, Forbidden Magic's Bloodsucker,
Magic Cookies and Ichor are single tools or items with no ingot to match. Twilight Forest 1.12.2's ironwood, steeleaf,
knightmetal and fiery come with Tetranomicon's own `twilightforest_*` materials, which this table does not reach. They
apply as Tetranomicon tuned them for modern Twilight Forest (see "Found in passing").

**Reinforced and Unbreaking.** Tinkers' Reinforced takes the best level among a tool's parts and skips 10% of wear per
level. Tinkers' iron is Reinforced I, and Tetra's iron carries no effect, so only level II and up counts. Tetra's
Unbreaking is the enchantment's chance (level 1 skips half the wear), and Tetra adds it once for each part made of the
material. One level on a material would save far more than Reinforced II does, so Reinforced and Dense are shown as
durability instead.

No description was found for Shadow World's bloodstone, LOTR mithril, RotaryCraft HSLA, Artifice steel, Mariculture
titanium, or the hides, scales and rods of Natura, Eternal Frost, CandyCraft, HEE and TF. They keep their route-based
rows. Their effects follow the mob or item they come from: Blizz cold, Blitz lightning, Basalz earth, necrotic bone
(Tinkers' Necrotic modifier steals life).

## Tetra's own scale

Tetra's own materials (6.17.0, `data/tetra/materials`) are the anchors. The columns are the material JSON fields.

| material | prim | sec | tert | dur | int cost / gain | magic | ttir | eff | needs | effects / improvements |
|---|---|---|---|---|---|---|---|---|---|---|
| gold | 3 | 4.6 | 1 | 32 | 2 / 3 | 132 | gold | 12 | hammer wood | stabilizing 15 |
| copper | 4 | 4.2 | 2.5 | 180 | 1 / 5 | 78 | iron | 5 | hammer wood | workable 1 |
| iron | 5 | 3.8 | 3 | 250 | 2 / 5 | 84 | iron | 6 | hammer gold | |
| netherite | 7.24 | 2.9 | 3.5 | 2031 | 2 / 8 | 90 | netherite | 9 | hammer iron | |
| amethyst | 5 | 2.7 | 0 | 850 | 2 / 2 | 72 | iron | 7 | hammer stone | |
| emerald | 5.5 | 2.5 | 0 | 850 | 2 / 2 | 72 | iron | 7 | hammer stone | arrested |
| diamond | 6 | 2.9 | 0 | 1561 | 2 / 2 | 60 | diamond | 8 | hammer stone | arrested |
| stone | 4 | 3 | 0 | 131 | 1 / 4 | 90 | stone | 4 | hammer wood | |
| flint | 5 | 2.3 | 0 | 131 | 1 / 4 | 80 | stone | 5 | hammer gold | workable 1 |
| blackstone | 4.5 | 4.5 | 0 | 500 | 1 / 4 | 90 | iron | 5 | hammer stone | |
| obsidian | 6 | 5.5 | 0 | 580 | 3 / 1 | 90 | diamond | 9 | hammer diamond | arrested |
| bone | 5 | 1.9 | 4.5 | 120 | 1 / 5 | 108 | stone | 4.5 | hammer wood | |
| stick | 2 | 0.5 | 5.5 | 40 | 1 / 3 | 90 | - | - | - | |
| blaze rod | 5 | 0.4 | 1 | 111 | 2 / 7 | 108 | - | - | hammer wood | fierySelf 3/0.1 |
| end rod | 5 | 0.4 | 1 | 142 | 2 / 9 | 102 | - | - | hammer wood | enderReverb 4/0.3 |
| forged beam | 1 | 4.2 | 1 | 950 | 2 / 8 | 84 | - | - | hammer netherite | |
| leather | 3 | 2 | 4.5 | 198 | 1 / 4 | 90 | - | - | cut gold | |
| rabbit hide | 2.5 | 1.5 | 5 | 165 | 1 / 5 | 92 | - | - | cut gold | |
| turtle scute | 3.8 | 1.5 | 3 | 220 | 1 / 4 | 88 | - | - | cut gold | |
| shulker shell | 4.5 | 1.8 | 3.5 | 183 | 1 / 4 | 72 | - | - | cut stone | |
| string | 1 | 0.8 | 3 | 200 | 1 / 3 | 90 | - | - | cut wood | |
| weeping vine | 0.8 | 2.8 | 3 | 320 | 1 / 4 | 110 | - | - | cut gold | |
| phantom membrane | 1.2 | 1.4 | 3 | 1150 | 2 / 6 | 84 | - | - | cut wood | |
| dragon sinew | 1 | 1.5 | 4 | 1150 | 2 / 8 | 84 | - | - | cut stone | |

What the fields do (`se.mickelus.tetra.module.data.MaterialVariantData`): each schematic's `translation` names
attributes and effects per stat, and the material's `primary`, `secondary` and `tertiary` multiply them (a pickaxe
head turns primary into attack damage; what secondary and tertiary drive differs per module, so read the
schematic). `durability`, `magicCapacity`, `integrityGain` (for a part that adds integrity, handles and bindings) and
`integrityCost` (for a part that uses it, heads and blades) multiply the schematic's factors the same way;
`toolLevel` and `toolEfficiency` multiply its `tools` entries. `magicCapacity` is how much enchantment and honing magic
the part holds before it risks destabilising.

What Tetra pays for: hard and rare means high durability and a better tier but **less** magic capacity and integrity
gain (diamond 60 magic, 2 gain); soft and precious means the reverse (gold: 32 durability, 132 magic, `stabilizing`).
Effects are flavour with a cost or a small edge, never a stack: `fierySelf` (sets the wielder on fire now and then)
and `enderReverb` (angers endermen, can teleport the wielder) are **drawbacks** that Tetra puts on blaze and end rods;
`stabilizing` raises and `unstable` lowers the magic capacity of the major modules; `workable` (an improvement) makes
honing quicker; `arrested` (an improvement) stops a module settling, and goes on hard crystals (diamond, emerald,
obsidian).

## How Tetranomicon scales other mods' materials

Tetranomicon 1.6.1 (498 materials for other mods) follows the same shape, and its choices for comparable metals are
the second anchor:

| material | how it is got | ttir | dur | prim | eff | needs | effects |
|---|---|---|---|---|---|---|---|
| ms_tin | overworld ore | stone | 157 | 4.35 | 4.1 | hammer wood | workable |
| ms_bronze | copper + tin alloy | iron | 237 | 4.8 | 5.4 | hammer wood | workable |
| silentgear_bronze | copper + tin alloy | iron | 300 | 5.5 | 6 | hammer gold | |
| embers_lead | overworld ore | iron | 168 | 5 | 6 | hammer gold | heavy texture |
| embers_silver | overworld ore | iron | 202 | 5 | 7.6 | hammer gold | stabilizing 30 |
| ms_steel / ad_astra_steel | iron + coal | iron | 349 / 650 | 5.6 / 6 | 6.2 / 8 | hammer stone | |
| create_brass | copper + zinc, a machine | iron | 462 | 5.5 | 6.5 | hammer gold | |
| twilightforest_ironwood | Twilight Forest, crafted | iron | 512 | 5 | 6.5 | hammer gold | magic 150 |
| ms_cobalt | rarer ore | iron | 481 | 5.45 | 7 | hammer stone | |
| ms_mithril | rare ore | iron | 620 | 5 | 7.4 | hammer stone | stabilizing 20 |
| twilightforest_knightmetal | Twilight Forest, boss area | diamond | 512 | 6 | 8 | hammer stone | armorPenetration 20 |
| create_shadow_steel | late Create chain | diamond | 1365 | 6.2 | 8 | hammer iron | stabilizing 8 |
| ms_titanium | rare ore | iron | 1462 | 6.1 | 7.45 | hammer iron | |
| twilightforest_fiery_metal | Twilight Forest, boss drop | netherite | 1024 | 7 | 9 | hammer stone | fierySelf 3 |
| majruszdifficulty_enderium | End, late | netherite | 2137 | 8 | 10 | hammer iron | |
| silentgear_crimson_steel | Nether, late alloy | netherite | 2400 | 9 | 15 | hammer netherite | workable |

Its outliers (Ice and Fire's dragonsteel at 8000 uses and 24 damage, `deep_dark_regrowth_plasma` at 16384 uses and
Unbreaking 100) copy their own mod's extreme numbers. This table stays below them: its endgame materials reach about three times
netherite's durability and twice its hardness.

## Ranks: cheapest route to tier

Rank every material by the cheapest way to get one unit (one ingot, gem, hide, rod) of it:

| rank | cheapest route | Tetra equivalent | ttir | hammer | durability | primary | efficiency | magic |
|---|---|---|---|---|---|---|---|---|
| R1 | overworld, common; a furnace, a crafting table or a basic alloy of common ores with no loss | competes with iron | iron (stone for soft metals) | wood | 200-380 | 5-5.5 | 5-7 | 72-84 |
| R2 | overworld but uncommon ore, or a basic machine (smeltery, induction smelter, blast furnace), or an early-magic step (Thaumcraft crucible, Botania mana pool), or an emerald a unit | iron up to amethyst | iron | gold | 360-820 | 5.4-6 | 7-8 | 78-150 |
| R3 | the Nether or an early mod dimension, a rare overworld ore (diamond-like), or a mid machine/magic chain | competes with diamond | diamond (iron for weak ones) | stone | 850-1600 (manyullyn 1900) | 6-7 (7.6) | 7-10.5 | 72-126 |
| R4 | a mid-late chain (several machines and a second dimension, a boss-gated area), mid-late magic | rivals netherite, at diamond tier | diamond | stone | 1700-2500 | 7-8 | 9.5-11 | 96-180 |
| R5 | late game: late machine chain on top of R4 materials, late dimension | far past netherite | netherite | iron | 3000-4000 | 9-10 | 11.5-14 | 108-200 |
| R6 | endgame: final dimension, boss-gated, the mod's last material | two to three times netherite | netherite | diamond | 5000-6500 | 12-14 | 15-17 | 150-240 |

The curve is steep on purpose: common and mid materials (R1-R3) trade blows with the vanilla material of the same effort, a little
in front of it, and the ones that are hard to get (R4 and up) pay off clearly. The jump is largest at R5 and R6. The bands above are the
metals'; gems lack flexibility and integrity, stones sit near Tetra's stones until their dimension is boss-gated (dreadstone diamond tier,
Omothol stone netherite tier), and woods follow the same curve from oak (R1 64-150 uses) to Yggdrasil (900 uses, hardness 7, iron tier).

Caps: durability at most 6500, efficiency at most 17, primary at most 14, reached only by R6; `maxed_forge_hammer` never used for a tier
or a requirement. Within a band, place the material by its own character (below).

**What each number really does** (read from Tetra's module files, `data/tetra/modules`), so a better material is better everywhere:

| part | hardness (primary) | density (secondary) | flexibility (tertiary) |
|---|---|---|---|
| sword, pickaxe, knife heads | attack damage, 1 for 1 | machete and short blade: slower swing | - |
| axe, hammer, heavy blade heads | attack damage x0.5-0.8 | more damage (x0.25-1), hammer and heavy blade also slower | - |
| handles, hilts, bindings, fullers | nothing (long handle: reach) | **slower swing** (-0.1, single handle -0.2) | nothing (long handle: reach) |
| bow and crossbow staves | stronger but slower draw | - | stronger **and** faster draw |
| strings | nothing | **slower draw** | - |

So a better hide, scale, string, cloth or rod gets **lower** density, not higher. Their worth is density, durability, integrity and magic only.

Character adjusts **within** the band, never across it:

- **soft, precious** (gold, silver, electrum, platinum-group show-off metals): lower durability, higher magic, higher
  efficiency, `stabilizing`, `workable`, `shiny` texture.
- **hard, heavy** (lead, ardite, manyullyn, dense alloys): higher primary and secondary, lower efficiency, `heavy`
  texture.
- **crystal** (gems): no tertiary, integrity gain 2, `arrested`, `shiny,crude` textures.
- **magical** (thaumium, manasteel, elementium): magic 130-180 (R5-R6 up to 240), `stabilizing`; at most one magic trait.
- **energy tools** (a material whose own mod made unbreakable, flux-charged tools): `energized` only. No unbreaking,
  no ender or fire drawbacks, nothing stacked on it.

Effects: **at most two**, and only ones the material's own mod or its nature gives it. Levels: 1 for a
plain trait (Tetra adds the level of every part made of the material, so a three-part tool has three times it),
Tetra's own numbers for Tetra's own effects (stabilizing 10-20, up to 45 at R6, criticalStrike 10-20/1.5-2, armorPenetration 15-30,
fierySelf 2-3/0.1, enderReverb 4/0.3). Allowed keys: Tetra's (`stabilizing`, `unstable`, `intuit`, `criticalStrike`,
`crushing`, `armorPenetration`, `backstab`, `stun`, `fierySelf`, `enderReverb`, `janking`, `satiating`, `unbreaking`,
`severing`, `skewering`, `bleeding`, `sculkTaint` ...; improvements `workable`, `arrested`, `hollow`) and the layer's
(`frostbite`, `irradiated`, `smiting`, `vampiric`, `jagged`, `stonebound`, `regenerating`, `prosperous`, `energized`;
`TetraTraits`, `EnergizedTools`, `SourceSpecials`).

Requirement: one tier below the material's own `toolLevel`, as Tetra does (iron needs a gold hammer, diamond a stone
hammer, netherite an iron hammer); R1 metals need only a wooden hammer (copper). Hides, scales, fibres and fabrics need `cut`
(shears or a blade), bones and rods `hammer_dig`.

## Tuning a new material, step by step

1. **Find its item(s)**: the ore dictionary name or modern tag the material matches (`ingotX`, `gemX`), and every
   item that carries it in the pack.
2. **List every way to get it.** For each item: ore generation (dimension, biome, height, veins per chunk, the pick
   it needs), crafting and smelting, every machine recipe that outputs it (smeltery alloys, induction smelter,
   blast furnaces, transposers, pulverizer byproducts), magic recipes (crucible, infusion, mana pool, elven trade,
   altars, rituals), mob drops and their mobs' homes, trades, structure loot. Search **all** mods in the pack: a
   second mod's recipe often undercuts the material's own mod (Thermal's induction smelter makes steel from iron
   and coal once any mod registers `ingotSteel`; Artifice smelts it in a furnace).
3. **Price each route**: inputs per unit, the machines and power it needs first, the dimension and the progression
   gates (a boss, a portal key, a research, a better pick).
4. **Take the cheapest route** and give it a rank R1-R6 from the table above.
5. **Pick ttir, hammer and the bands** from the rank.
6. **Place it within the band** by its character (soft/precious, hard/heavy, crystal, magical, energy) and by the
   nearest Tetra or Tetranomicon material of the same kind.
7. **Effects**: zero to two, from the material's own mod (its Tinkers ability, its tool's special power) or its
   nature (silver smites, frost slows); Tetra-style levels; nothing for energy tools but `energized`.
8. **Textures**: metals `metal,default` (`heavy,metal,default` for heavy, `shiny,metal,default` for precious and
   magical); gems `shiny,crude`; stones `grainy,crude,default`; skins `skin,crude,default`; scales
   `scale,skin,crude,default`; fibres and fabrics `crude,default`; bones `bone,crude`; rods `crude,default` (`metal,default` for
   metal and crystal rods, as Tetra's blaze and end rods).
9. **Check it against its neighbours**: a material of a lower rank must not beat one of a higher rank on durability,
   primary or efficiency by more than its character explains.
10. **Write the row** in `tetra-material-stats.tsv` with the cheapest route in the last column, and add its findings
    below.

## Research: every material's routes

How every material listed in `tetra-material-stats.tsv` is made or obtained in the packs it was tuned for: the pack
of `mods/1.7.10` (Tinkers' Construct GTNH, Thermal Foundation/Expansion, Redstone Arsenal, Redstone Armory,
Botania GTNH, Thaumcraft 4, RotaryCraft, ReactorCraft, ChromatiCraft, Mariculture) and a larger pack (adds
AbyssalCraft, Alfheim, Artifice, CandyCraft, Eternal Frost, LOTR, Shadow World, Thaumic Bases, Tainted Magic, Twilight Forest and
others, and the 1.12.2 Tinkers add-ons TAIGA and PlusTiC). Read from the mods' own code (1.7.10 jars; Mana and Artifice and Magichem from their 1.20.1
recipe data). "Own stats" are the material's tool stats in its own mod, harvest / uses / speed / damage /
enchantability (for a Tinkers material: harvest / durability / speed x100 / attack / handle, its abilities). They
are recorded for context and were **not** used for the tier: the cheapest route was.

### Metals

| material | every route found (cheapest first) | gates | own stats | rank |
|---|---|---|---|---|
| bronze | Tinkers smeltery 3 copper + 1 tin -> 4 (`TinkerSmeltery` alloy 48+16 mB -> 64 mB); TE induction smelter 3 copper + 1 tin -> 4; TF shapeless 3 copper dust + 1 tin dust -> 4 bronze dust, smelted (dusts need a pulverizer) | overworld copper (y 40-75 and 48-96) and tin (y 20-55), a smeltery or an RF machine | Tinkers 2 / 550 / 8 / 2 / 1.3, reinforced I | R1 |
| steel | Artifice: smelt an iron ingot (on by default, `ArtificeRecipes.registerSteelRecipes`); TE induction smelter iron (ingot or dust) + 2 coal dust (8000 RF), enabled whenever any mod registers `ingotSteel` (Tinkers does); Tinkers melts chainmail armour (villager trades) into steel | none beyond a furnace (Artifice) or a TE machine | Tinkers 4 / 750 / 10 / 4 / 1.3, reinforced II | R1 (R2 without Artifice) |
| hsla | RotaryCraft blast furnace at 600 C: iron ingot + coal (charcoal, coke) consumed, gunpowder and sand by chance. The furnace is heated by adjacent lava (+600) or fire, no shaft power | lava | RotaryCraft's Tinkers HSLA 2 / 600 / 12 / 3 / 1.2. Not `ingotSteel` unless RotaryCraft's HSLADICT option is on (default off) | R2 |
| lead | TF lead ore (8 veins of 8 per chunk, y 10-35), furnace | iron pick | TF's Tinkers lead 1 / 250 / 9 / 2 / 1.1, Stonebound I | R1 |
| silver | TF silver ore (6 veins of 8, y 5-30), furnace | iron pick | TF's Tinkers silver 2 / 80 / 12 / 3 / 1.3 | R1-R2 |
| nickel | TF nickel ore (3 veins of 4, y 5-20), furnace; 10% byproduct of pulverizing iron ore | iron pick | TF's Tinkers nickel 2 / 750 / 11 / 2 / 1.35, reinforced I | R2 |
| invar | 2 iron + 1 nickel -> 3 (TF dust crafting, TE induction smelter, Tinkers) | nickel | TF's Tinkers invar 2 / 450 / 7 / 2 / 1.4, reinforced I | R2 |
| electrum | 1 gold + 1 silver -> 2 (TF dust crafting, induction smelter, Tinkers) | silver | TF's Tinkers electrum 1 / 90 / 17 / 2 / 1.4, reinforced I, stonebound I | R2 |
| platinum | TF platinum ore: 1 sparse vein of 3 per chunk, y 5-30 (rare as diamond); 10% byproduct of pulverizing nickel ore | iron pick | TF's Tinkers platinum 4 / 1050 / 14 / 5 / 1.5, reinforced II | R3 |
| enderium | TF: 2 tin + 1 silver + 1 platinum dust + a bucket of resonant ender (1000 mB, 4 ender pearls in a magma crucible) -> 4 enderium dust; enderium is on TE's blast list, so the dust becomes an ingot only in an induction smelter with pyrotheum (blaze powder from the Nether) | Nether, platinum, three TE machines | none of its own (the old generator gave it Redstone Armory's gelid tool material by name) | R4 |
| gelid_enderium | Redstone Armory: transposer fills an enderium ingot with 1000 mB cryotheum (blizz powder) | everything enderium needs plus cryotheum | RA_GELID_ENDERIUM 15 / unbreakable / 20 / 10 / 15: flux tools that run on energy | R5 |
| pig_iron | Tinkers smeltery: 144 mB iron + 640 mB emerald (one emerald) + 80 mB blood -> 1 ingot (`PHConstruct` default return 1) | an emerald an ingot | Tinkers 3 / 250 / 6 / 2 / 1.3, Tasty | R2 |
| alumite | Tinkers smeltery: 80 aluminium + 32 iron + 32 obsidian (mB) -> 48 mB: 5 aluminium + 2 iron + 2 obsidian ingots' worth -> 3. Aluminium ore overworld (Tinkers, density 3) or aluminium oreberries; molten obsidian from lava + water in the smeltery | smeltery | Tinkers 4 / 700 / 8 / 3 / 1.3, reinforced II | R2 |
| cobalt | Tinkers Nether ore (density 8), needs a harvest-level-4 pick (`TinkerWorld`: `oreSlag` meta 1 and 2 at level 4, i.e. an alumite or steel Tinkers pick); melts in the smeltery, or in a TE induction smelter with pyrotheum (blast list) | Nether, a level-4 Tinkers pick | Tinkers 4 / 800 / 14 / 3 / 1.75, reinforced II | R3 |
| ardite | as cobalt | as cobalt | Tinkers 4 / 500 / 8 / 3 / 2.0, Stonebound II | R3 |
| manyullyn | Tinkers smeltery 16 cobalt + 16 ardite -> 16 mB: 2 Nether ingots per ingot | as cobalt | Tinkers 5 / 1200 / 9 / 4 / 2.5 | R3-R4 |
| titanium | Mariculture crucible furnace: molten rutile + molten magnesium -> titanium (melting point 1662 C). Rutile comes from ocean-floor limestone veins (1 per 500 limestone) | ocean, crucible furnace and its heat | Mariculture's Tinkers titanium 4 / 650 / 15 / 2 / 1.5, reinforced II | R3 |
| thaumium | Thaumcraft crucible: iron ingot + 4 Praecantatio, research THAUMIUM (`ConfigRecipes`) | crucible, early research | TC thaumium tools 3 / 400 / 7 / 2 / 22; Tinkers thaumium 3 / 400 / 7 / 2 / 1.3, Thaumic | R2 |
| thauminite | Thaumic Bases crucible: 1 thaumium ingot + 1 of each primal + 8 Vitreus + 2 Fabrico -> 8 nuggets (9 nuggets make an ingot) | research TB.Thauminite, right after TB.THAUMIUM | Thaumic Bases 3 / 974 / 7 / 2.8 / 15 | R2 (top) |
| shadow (shadow metal) | Tainted Magic: Thaumcraft crucible, iron ingot + 3 Tenebrae + 7 Metallum + 2 Praecantatio | research SHADOWMETAL, child of the auto-unlocked TAINTEDMAGIC entry | Tainted Magic 3 / 2500 / 17 / 6 / 30 | R2 |
| void (void metal) | Thaumcraft crucible: void seed (seeds + 8 Tenebrae + 8 Vacuos + 2 Alienis) + 8 Metallum | research VOIDMETAL: THAUMIUM and the hidden ELDRITCHMINOR (warp) | Thaumcraft 4 / 150 / 8 / 3 / 10, tools repair themselves | R3 |
| manasteel | Botania mana pool: iron ingot + 3000 mana | a pool and a generating flower | 3 / 300 / 6.2 / 2 / 20; tools repair from mana and pay wear with mana | R2 |
| terrasteel | Botania terrestrial agglomeration plate: manasteel + mana pearl + mana diamond + 500,000 mana; Alfheim's mana infuser takes the same inputs and mana | runic altar (5 runes for the plate) | 4 / 2300 / 9 / 3 / 26, area mining, tree felling, mana beam | R4 |
| elven_elementium | Botania elven trade: 2 manasteel -> 1, through the Alfheim portal (its core needs terrasteel nuggets; 75k mana to open). Alfheim's dimension ore needs a nether star to reach Alfheim first, so it is not cheaper | terrasteel first | 3 / 720 / 6.2 / 2 / 20 plus tool abilities | R4 |
| elvorium | Alfheim mana infuser: elementium + pixie dust + dragonstone + 500k mana | the infuser multiblock | ALFHEIM_ELVORIUM 4 / 2400 / 9.5 / 3 / 30 | R5 |
| mauftrium | Alfheim mana infuser: gaia ingot + Muspelheim and Niflheim power ingots + 1M mana | Gaia Guardian, Flugel, Surtr and Thrym bosses | ALFHEIM_MAUFTRIUM 10 / 3000 / 3 / 8 / 40 | R6 |
| abyssalnite | AbyssalCraft abyssalnite ore in the **overworld** Darklands biomes (`BiomeGenDarklands*`, y 4-31, harvest 2), smelted 1:1; also in the Abyssal Wasteland | iron pick, a Darklands biome | ABYSSALNITE 4 / 1261 / 10 / 4 / 13 | R2 |
| liquified_coralium | the refined coralium ingot: liquified coralium ore smelted 1:1. The ore is Abyssal Wasteland only (8 tries per chunk, y 0-29, harvest 4); liquid coralium also turns neighbouring ores into it, only in the Wasteland | Gateway Key (two rituals, blaze rods), abyssalnite pick | CORALIUM 5 / 1800 / 12 / 5 / 14; the plague comes from an enchantment, not the material | R3 |
| dreadium | dreadshards from Dreadlands mobs and mineshaft chests, 1 shard -> 1 ingot in the Transmutator | Dreadlands: Asorah boss, an Abyssal stronghold item, 10k PE ritual | DREADIUM 6 / 2300 / 14 / 6 / 15 | R4 |
| ethaxium | Transmutator turns End stone into ethaxium, smelted to bricks, 8 bricks + a life crystal (crystallizer) -> 1 ingot; or 4 bricks + an oblivion catalyst | End, Abyssal Wasteland, Dreadlands crystallizer | ETHAXIUM 8 / 2800 / 16 / 8 / 20; its pick mines ethaxium 10x faster | R5 |
| mithril | LOTR mithril ore deep in the Misty Mountains (about 1 vein per 4 chunks, y 0-16), smelts only in a Dwarven Forge (+1 dwarf alignment, or a found forge); mithril ingots in dwarven-mine chests (weight 10). TF's mithril (mana infused) ore never generates and has no other recipe | Middle-earth (a cheap gold ring), Misty Mountains, a forge | LOTR_MITHRIL 4 / 2400 / 9 / 5 / 8 | R4 |

### Gems and stones

| material | every route found | gates | own stats | rank |
|---|---|---|---|---|
| coralium (gem) | AbyssalCraft coralium ore in overworld swamps (3 tries per chunk, veins of 2-3) and oceans below y 40, 1-3 gems per ore | iron pick | the gem has no tool material; coralium tools repair with the refined ingot | R1 |
| azurite | Shadow World ore in the Shadow dimension, drops the gem | a portal of lapis blocks lit with a gold and flint lighter | AZURITE 2 / 500 / 6 / 2.5 / 25 | R3 |
| umarite | Shadow World ore in the Shadow dimension (cave-wall generator, 50 tries per chunk) | as azurite | UMARITE 10 / 4000 / 6.5 / 2.5 / 14 | R3 |
| bloodstone | Shadow World dwarf trades (2 shadow coins) and dwarf-house loot only: its ore generator places azurite ore by mistake (`WorldGenerationHandler:45`) | Shadow dimension, trading | BLOOD 3 / 1500 / 13 / 2.5 / 16 | R3 |

### TAIGA and PlusTiC (1.12.2 Tinkers add-ons)

With Tinkers' Construct 1.12.2 and Mantle in `mods/1.12.2/api/`, the 1.12.2 add-ons register into the 1.7.10 Tinkers
(`Tinkers1122On1710`), so their materials reach Tetra as Tinkers materials. Read from TAIGA 1.12.2-1.3.4 and PlusTiC 8.0.6
(`TAIGA.registerTinkerMaterials`, `Alloys`, `world/WorldGen`, `TAIGAConfiguration` defaults; PlusTiC `ModuleBase`,
`ModuleBotania`). Two facts of this pack set every TAIGA rank:

- TAIGA ores have **no furnace recipe** (`SmeltingRegistry` is empty): a Tinkers smeltery melts them, so even the plainest
  TAIGA ingot is at least R2.
- Their harvest levels 4-7 (TAIGA's duranite / valyrium / vibranium pick tiers) become `needs_diamond_tool` here
  (`ToolTags1122` caps at diamond). TAIGA's own pick-tier progression does not exist in this pack: a diamond pick mines
  every TAIGA ore, so the dimension, the rarity and the alloy steps decide the rank.

The End is ranked above the Nether: reaching it needs a stronghold and eyes of ender (Nether blaze powder).

| material | cheapest route | where the inputs come from | own stats (Tinkers head: uses / speed / attack / level) | rank |
|---|---|---|---|---|
| eezo | eezo ore, smeltery | just above bedrock, y 0-10, 3 tries a chunk, overworld and other dimensions | 50 / 23 / 3.5 / 4 (crafting material) | R2 |
| terrax | smeltery 1 karmesine + 1 ovium + 1 jauxum -> 2 | the three ores replace overworld andesite, diorite and granite (8 tries each) | 444 / 4.77 / 2.9 / 4 | R2 (top) |
| basalt (stone) | basalt block melted and cast | beside overworld lava below y 64, 12 tries | 200 / 3 / 2.5 / 0 | R2 |
| tiberium | tiberium ore (drops crystals), smeltery | Nether, common: 15 tries, y 32-128 | 80 / 3.3 / 4 / 2 | R3 (low) |
| triberium | smeltery 5 tiberium + 1 basalt (or 2 dilithium) -> 1 | Nether + overworld | 223 / 6.2 / 8.35 / 2 | R3 |
| meteorite | meteorite rock, the shell of TAIGA meteors: 1 block crafts into 9 ingots | overworld and other dimensions, rare meteors | 1500 / 1.5 / 1.5 / 3 | R3 (low) |
| obsidiorite (stone) | smeltery 1 meteorite + 1 obsidian -> 1 (the End cubes' shell, 1 block -> 9, comes later) | meteor + obsidian | 1500 / 0.5 / 0.5 / 4 | R3 |
| prometheum | prometheum ore, smeltery | deep Nether, y 0-32, 18 tries of 2-4 | 844 / 4.75 / 6.6 / 5 | R3 |
| ignitz | smeltery 2 ardite + 2 terrax + 1 osram -> 2 | ardite and osram (beside Nether lava, 1 try a chunk) | 350 / 2 / 6.66 / 4 | R3 |
| seismum | smeltery 4 obsidian + 2 triberium + 1 eezo -> 4 | Nether + overworld | 780 / 3.66 / 6.05 / 4 | R3 |
| tritonite | smeltery 3 cobalt + 2 terrax -> 2 | Nether cobalt | 780 / 8 / 3.3 / 4 | R3 |
| valyrium | valyrium ore, smeltery | Nether, rare: 10 tries of 2-4 | 1111 / 5.37 / 4.8 / 6 | R3 |
| duranite | the core of TAIGA meteors, smeltery | overworld, about 1 meteor try a chunk | 1550 / 3.2 / 3.2 / 5; Analysing -> intuit | R3 |
| vibranium | vibranium ore, smeltery | overworld stone y 0-64 in hills, ice, mesa and desert biomes (8 tries), 1 try in 15 chunks anywhere | 1235 / 7.62 / 8.1 / 7 | R3 (top) |
| aurorium | aurorium ore, smeltery | End stone y 32-48, 10 tries of 2-4 | 750 / 3.6 / 3.78 / 4; Arcane | R4 (low) |
| palladium | palladium ore, smeltery | End stone y 48-64, 10 tries of 2-4 | 797 / 4.35 / 6.8 / 5 | R4 (low) |
| lumix | smeltery 1 palladium + 1 terrax -> 1 | End | 666 / 3.84 / 3.92 / 4 | R4 |
| astrium | smeltery 3 terrax + 2 aurorium -> 2 | End | 750 / 8.35 / 5.4 / 4 | R4 |
| fractum | smeltery 3 triberium + 3 obsidian + 1 abyssum -> 2 | abyssum: End, the islands' underside | 538 / 5.71 / 6.93 / 2 | R4 |
| uru | uru ore, the core of obsidiorite cubes, smeltery | End, 1 cube try a chunk | 877 / 2 / 7.2 / 6 | R4 |
| violium | smeltery 3 aurorium + 2 ardite -> 2 | End + Nether | 925 / 3.8 / 3.75 / 4; Arcane | R4 |
| niob | smeltery 3 palladium + 1 duranite + 1 osram -> 3 | End + overworld + Nether | 700 / 4.5 / 4.5 / 4; Reviving (no Tetra match) | R4 |
| proxii | smeltery 3 prometheum + 3 palladium + 1 eezo -> 3 | Nether + End | 625 / 6.8 / 4.21 / 5 | R4 |
| dyonite | smeltery 3 triberium (or 12 tiberium) + 1 fractum + 1 seismum + 1 osram -> 3 | fractum (End) | 900 / 6.45 / 5 / 5 | R4 (top) |
| imperomite | smeltery 3 duranite + 1 prometheum + 1 abyssum -> 2 | overworld + Nether + End | 1350 / 4.65 / 5.9 / 5 | R4 (top) |
| yrdeen | smeltery 3 uru + 3 valyrium + 1 osram (or eezo, or abyssum) -> 3 | End + Nether | 999 / 9.1 / 3 / 4; Naturebound -> regenerating | R4 (top) |
| nucleum | smeltery 3 proxii + 1 abyssum + 1 osram -> 3 (or from imperomite or niob) | an alloy of R4 alloys | 505 / 17.5 / 9.5 / 6; Decay, Mutate -> irradiated | R5 |
| solarium | smeltery 2 valyrium + 2 uru + 1 nucleum -> 2 | nucleum | 1100 / 24 / 7 / 7; Superheavy, Crushing | R5 (top) |
| nihilite | smeltery 1 vibranium + 1 solarium -> 1 | solarium | 400 / 2.8 / 4.5 / 6 | R6 |
| adamant | smeltery 1 vibranium + 1 solarium + 3 iox -> 3; iox: 2 eezo + 2 abyssum + 2 osram + 9 obsidiorite -> 1 | solarium, TAIGA's last metal | 1750 / 6 / 6 / 7 | R6 |
| mirion (PlusTiC) | smeltery, per ingot 1/4 ingot each of terrasteel, manasteel, elementium and cobalt + 250 mB glass | two R4 Botania metals + Nether cobalt | 1919 / 9 / 9 / 5; Mana, Mirabile | R5 (low) |
| iridium (PlusTiC) | bound to `ingotIridium`; **no jar in this pack registers that name** (Alfheim, Minechem and RotaryCraft only read it), so its source is unknown | - | 520 / 6 / 5.8 / 2; Dense, Alien | R5 (assumed, like IC2 iridium) |

TAIGA's own stats run far past Tetra's scale (solarium speed 24, eezo 23, harvest levels up to 7). They were recorded only;
for example vibranium, TAIGA's top ore, is R3 here because nothing gates its overworld ore beyond a diamond pick.

### Hides, scales, fibres, fabrics, bones and rods

The rank in brackets is the research's own scale for these (0 like leather, string, bone or a blaze rod; 1 the
Nether, a mod dimension or a simple machine; 2 mid; 3 late; 4 endgame).

| item | every route found | gates | rank |
|---|---|---|---|
| `natura:imp_leather` | Natura imps always drop 2-6; groups of 8-12, breedable | Nether | R2 (1) |
| `eternalfrost:pelt` | Eternal Frost mobs (Fury Boar and others); no recipe | Freezer dimension (portal: diamond + obsidian) | R2 (1) |
| `eternalfrost:stitched_fur` | rough wool + pelt + 2 string -> 2; rough wool is 4 pelts or a mammoth drop | Freezer dimension | R2 (1) |
| `abyssalcraft:skin` | 8 coralium-plagued flesh + Essence of the Abyssal Wasteland (essence only from 100 drain-staff hits on Wasteland mobs, after a 5000 PE ritual); the Dreadlands and Omothol variants cost more | Abyssal Wasteland | R3 (2) |
| `candycraftmod:cranfish_scale` | Cranfish drop 0-2; 6-8 in Kingslime dungeon chests | Candy dimension (sugar blocks + lava bucket) | R2 (1) |
| `artifice:plaited_string` | 3 string crafted diagonally -> 1 | none | R1 (0) |
| `chromaticraft:nature_fiber` | breaking Flowivy always drops one (overworld mountain biomes); the casting table only uses it | none | R1 (0) |
| `rarm:flux_string` | TE transposer: string + 200 mB destabilized redstone, 6000 RF. **Not obtainable as shipped**: Redstone Armory registers it only if `Loader.isModLoaded("Thermal Expansion")`, and Thermal Expansion's mod id is `ThermalExpansion` | (broken check) | R2 (1-2) if fixed |
| `mna:infused_silk` | Mana and Artifice manaweaving tier 1: wool + string + minor focus | MnA tier 1 | R2 (1) |
| `mna:infused_thread` | manaweaving tier 2: infused silk + vinteum dust | MnA tier 2 | R2 (1-2) |
| `mna:runic_silk` | manaweaving tier 3: infused silk + 2 metal ritual runes | MnA tier 3 | R3 (2) |
| `magichem:chromatic_silk` | MnA manaweaving tier 5: infused bolt (12 infused silk) + stardust + moonshine | MnA tier 5 and a Magichem tier-4 step | R5 (4) |
| `magichem:auroral_silk` | Magichem sublimation tier 5: all 12 dyed chromatic silks + admixtures | endgame | R6 (4+) |
| `tconstruct:necrotic_bone` | wither skeletons, 20/25/33/50% at Looting 0-III, player kills; Tinkers' Necrotic modifier is life steal | Nether fortress | R2 (1) |
| `eternalfrost:mammoth_tusk` | mammoths always drop one (80 HP, groups of 4-11) | Freezer dimension | R2 (1) |
| `thermalfoundation:blizz_rod`, `blitz_rod`, `basalz_rod` | blizzes (cold, snowy biomes), blitzes (plains, sandy), basalzes (mountain, wasteland): 0-1 per player kill, as blaze rods | overworld | R1 (0) |
| `eternalfrost:glace_rod` | an Ice Oven smelts a blaze rod into it. The Glace mob never spawns: no natural spawn, and its dungeon spawners name `eternalfrost.Glace` while it is registered as `Glace` | Nether + Freezer frozen cobble | R2 (1) |
| `redstonearsenal:obsidian_rod` | 2 obsidian dust (pulverizer: 1 obsidian -> 4, or basalz drops) + blaze powder | a TE machine or the Nether | R2 (1) |
| `hardcoreenderexpansion:obsidian_rod` | 2 obsidian fragments, from Ender Guardians (0-3) or Enchanted Island laboratory chests | HEE's End | R3 (2) |
| `redstonearsenal:flux_infused_obsidian_rod` | obsidian rod + 2 flux crystals (a diamond filled with destabilized redstone in a transposer) | TE magma crucible + transposer, 2 diamonds | R3 (2) |
| `rarm:gelid_rod` | flux-infused rod + 2 gelid gems (flux crystal + cryotheum). **Not obtainable as shipped**, same broken check as flux string | (broken check) | R4 (3) if fixed |
| `thaumcraft:reed_rod`, `blazing_rod`, `obsidian_rod`, `icy_rod`, `quartz_rod`, `bone_rod` | infusion: sugar cane, blaze rod, obsidian, ice, nether quartz or bone + 2 shards of its primal + about 24 essentia; the bone core adds 1 warp | research INFUSION (after the alchemy line) | R3 (2) |
| `thaumcraft:silverwood_rod` | infusion: silverwood log (a rare magical tree) + all 7 shards + about 63 essentia | INFUSION | R4 (3) |

**Fabrics** (woven cloth; Tetra's wool category, base wool 1 / 1 / 5 / 200):

| item | every route found | gates | rank |
|---|---|---|---|
| `abyssalcraft:cloth` (Washcloth) | wool + cobweb | none | R1 (0) |
| `tconstruct:silky_cloth` | 8 string around a gold nugget, or a lava crystal (TinkerTools recipe) | none | R1 (0-1) |
| `thaumcraft:enchanted_fabric` (TC4), `thaumcraft:fabric` (TC6) | arcane worktable: spider silk and wool with primal vis (research ENCHFABRIC) | early Thaumcraft | R2 (1) |
| `botania:manaweave_cloth` | string made manaweave thread in a mana pool, woven | a mana pool | R2 (1) |
| `mna:infused_silk`, `mna:runic_silk` | Mana and Artifice manaweaving tiers 1 and 3 | MnA tiers | R2 (1), R3 (2) |
| `abyssalcraft:dreadcloth` | dread fragments (Dreadlands mobs) + string + leather | Dreadlands (Asorah key) | R3 (2) |
| `taintedmagic:crimson_stained_cloth`, `shadow_imbued_cloth` | enchanted fabric + crimson blood / shadow metal | Thaumcraft mid | R3 (2) |
| `thaumicbases:bloody_enchanted_fabric`, `void_cloth` | enchanted fabric + blood / void | Thaumcraft mid | R3 (2), R3 top |
| `witchery:woven_cruor` | Witchery blood-woven cloth (spinning wheel); recipe not read in full | mid Witchery | R3 (2) |
| `magichem:chromatic_silk`, `auroral_silk` | MnA tier 5 / Magichem sublimation tier 5 | late | R5, R6 |
| `thaumictinkerer:ichorcloth` | enchanted fabric + ichor (Kami); its robes are unbreakable | Thaumcraft endgame | R6 |

Not materials: Spellbinding Cloth (Botania, Thaumic Tinkerer: a tool with durability), wand caps, robes, Betweenlands silk bundle (a tea bag).

### Categories

The category column is checked by hand and wins over the generator's name guess (Blood Stone is a gem: its item is a polished gem
dropped by its ore, like azurite and umarite; it was a stone only because of its name). Folders and the category shown follow Tetra:

- rods go in `rod/` with category `misc` ("Rod (Misc)"), as Tetra's stick, blaze rod and end rod;
- fabrics show as `fabric`, as Tetra's wool. Tetra's fabric folder is offered only by the wool belt (`tetra:fabric/wool/`), so ours go in
  `fabric/cloth/`, and `TetraFabricModules` writes every module of the installed Tetra that takes `tetra:fibre/` again with
  `tetra:fabric/cloth/` beside it (strings, bindings, straps, grip loops). Wool is left as Tetra has it.

### Part names

Tetra names a part after its material only where its default (`<material> hilt`, `<material> bowstring`) would read wrong or the
material is special: the hilts of its rods (blaze rod "Blazing hilt", end rod "End rod") and the bowstrings not made of string (hide
"Hide cord", leather "Leather cord", phantom membrane "Twined phantom membrane"); handles, grips, bindings, straps and spikes keep the
default. Ours follow the same rule (`legacyconnector/tetra-variant-names.tsv`, read by `TetraVariantNames`): rod hilts ("Frostbitten
hilt", "Ignis core hilt") and the bowstrings of fibres other than plain string, fabrics and skins ("Dread cord", "Imp-hide cord",
"Abyssal sinew"). The module `material` renames a material whose item id makes a poor name (Thaumcraft 6's enchanted fabric is
`fabric`, AbyssalCraft's washcloth is `cloth`).

Thaumcraft wand cores (`ConfigItems`): capacity 25 for a stick, 50 greatwood, 75 for every elemental core (reed,
blazing, obsidian, icy, quartz, bone), 100 silverwood. Each elemental core refills 1 vis of its own primal every 10
seconds while the wand is under a tenth of its capacity; silverwood and greatwood have no ability. So all six
elemental cores get the same stats here, and silverwood is the best.

### Woods, stones, more gems and hides (every content mod)

A sweep of every content mod in the pack (legacy 1.7.10 and 1.12.2, and the native 1.21.1 mods Tetranomicon does not cover) added:

- **Woods** (91, category `wood`, base Tetra's oak 3 / 1.7 / 6 / 59, axe to work). Tetra's oak takes the whole `minecraft:planks`
  tag, so every mod plank was "Oak" before. Overworld trees stay on the oak scale with each tree's character (willow soft, redwood and
  amaranth dense). Nether and dimension trees sit near Tetra's crimson (150). Magic woods carry more magic capacity: greatwood
  138, silverwood 168 with stabilizing, warpwood and tainted planks unstable. Natura's own wood tool materials rank its Nether woods:
  ghostwood is wood tier, darkwood stone, fusewood iron, and bloodwood harvest 3 with 350 uses (350 here, the best wood below Alfheim's and the Dreadlands').
  Betweenlands weedwood has 120 uses (BL's own: 80). Mods covered: Natura, Witchery, AbyssalCraft, Thaumcraft 4 and 6 (one material for
  both versions' planks), Tainted Magic, Forbidden Magic, Thaumic Bases, Ars Magica 2, Botania, Alfheim, Mariculture, CandyCraft,
  Shadow World, the Betweenlands, LOTR (35 trees) and Undergarden.
- **Stones** (19, Tetra's stone scale: stone 131, blackstone 500), from Botania, AbyssalCraft (darkstone up to Omothol stone),
  the Betweenlands, LOTR (Mordor, Gondor, Rohan rock), Undergarden, Shadow World, Artifice and CandyCraft.
- **Gems without a tool material of their own** (13 + Pastel's): Undergarden utherium (its own tools: 1279 uses, diamond tier) and
  regalium; LOTR ruby, sapphire, topaz and opal; amber (Thaumcraft 4 and 6 and LOTR, one material); Ars Magica 2 blue topaz and
  moonstone; Botania mana diamond and dragonstone; AbyssalCraft shadow gem; Betweenlands valonite (its tools: 2500 uses, harvest 3).
- **Metals** whose tool material is named apart from the ingot now generate from their rows: Thaumcraft void metal (`void`),
  Tainted Magic shadow metal (`shadow`), Botania elementium (`elven_elementium`), and Betweenlands octine (1050 uses, BL's own: 900; iron).
  TAIGA's and PlusTiC's materials come from the 1.12.2 Tinkers registry now (`MetalCatalog.fromTinkers1122`); before, only
  1.7.10 Tinkers was read, so the TAIGA rows above had no material. TAIGA's abyssum, dilithium, iox, jauxum, karmesine, osram and
  ovium are plain ores in TAIGA (no tool stats) and stay out.
- **Hides, scales, bones, fibres**: LOTR gemsbok hide, lion and warg fur, bones and horns; Betweenlands lurker skin, anadia scales,
  slimy bone and angler tooth; Undergarden brute tusk; Gany's Nether silverfish scale; Botania mana string; Witchery golden thread;
  Farmer's Delight straw (fibre, like Tetra's vine) and canvas (fabric).

How the list works (generic, `tetra-extra-materials.tsv`):

- the item column may hold several ids, `,` separated: one material for the same substance from several mods or versions; the first
  id present names it, and its stats row (keyed by the same list) is found by any of them;
- categories `metal`, `gem` and `stone` are listed too, for items not named `x_ingot`/`x_gem` (a crystal, a shard, LOTR's `item.ruby`).
  Keys drop the form words: `item.`/`tile.`, `_planks`, `_crystal`, `_shard`, `_gem`;
- a row is looked up by item id before the material name, so a listed key that equals a metal's name (Shadow World's shadow planks)
  never takes that metal's row;
- **cloaked items** (`compat/tetra/TetraCloaks`): a mod that reveals items with progress through the Databank library cloaks the
  item itself (Pastel: its gemstones read "Black Dye (Cloaked)" until an advancement such as `pastel:create_onyx_shard`). While
  Databank's client check (`ItemHiddenType.isVisibleClient`) says a generated material's item is cloaked, Tetra still lists the
  material, but every name of it (material, prefix, socket, named parts) is drawn as Minecraft's obfuscated text (a wrapper over the
  client language). A workbench preview built with it shows the current item's stats with every value obfuscated
  (`mixin/compat/TetraWorkbenchStatsCloakMixin`), and the magic capacity preview stays the current item's (`TetraMagicCapacityCloakMixin`).
  After the advancement, names and stats show normally. This is generic: any material whose item Databank cloaks, and nothing changes
  without Databank. Pastel's rows: topaz, citrine, onyx and moonstone shards, pure malachite, dragonbone.
  An item that already holds a cloaked material shows its workbench and holosphere stats obfuscated, and every tooltip line under
  its name (attributes, durability, Tetra's stat lines) obfuscated too;
- **own materials** (`MetalCatalog.OWN_MATERIALS`, read from `oredict-isolated-namespaces.txt`, the list OreDictBridge uses: Pastel): such a mod's items never share a material with other mods'.
  The ore dictionary pass leaves them out of shared names (a tag bridge cannot put Pastel's topaz under `gemTopaz`), and the registry and
  listed passes key them by namespace (`pastel_topaz`, `pastel_paltaeria`), so a progress-gated gem is never the same material as
  Middle-earth's topaz or Ars Magica's moonstone;
- **names**: generated names are sentence case like Tetra's own ("Crimson stained cloth", "Dark oak"). Two materials shown under one
  name (three mods' "Obsidian rod", Middle-earth's and Pastel's topaz) are told apart: every one but the first (an unqualified key first)
  gets its mod's name in front ("Redstone Arsenal obsidian rod", "Pastel topaz"). Gem sockets take the final name, renames included;

### Found in passing (not stats)

- Redstone Armory checks `Loader.isModLoaded("Thermal Expansion")` and `"Thermal Foundation"` (with spaces), so its
  flux string, gelid rod, gelid gem and the other recipes behind those checks are never registered. The gelid
  enderium ingot's own recipe is behind the same check.
- Eternal Frost's Glace dungeon spawners name an entity that does not exist.
- Shadow World's bloodstone ore generator places azurite ore.
- TF's mithril (mana infused) ore is not in its ore generation, so TF mithril is unobtainable in survival.
- Twilight Forest 1.12.2 registers `twilightforest:ironwood_ingot`, `knightmetal_ingot`, `fiery_ingot` and `steeleaf_ingot`, so
  Tetranomicon's own `twilightforest_*` materials (condition: mod `twilightforest` loaded) apply with Tetranomicon's numbers;
  this table does not tune materials that another mod ships.

Thaumic Horizons (GTNH build) names `gemExquisite` only through GregTech's ore-dictionary helper; with no GregTech in the
pack it adds no material. ElectriCraft and Solaris register only metals listed above (copper, tin, silver, nickel, mithril).

### Not generated by the current list

A friend's pack log from an older build (which picked extra materials by item name) also had TF, Forbidden Magic,
Witchery-style and Botania extras: `alpha_fur`, `arctic_fur`, `naga_scale`, `icy_fang`, `brew_of_vines`,
`fanciful_thread`, `golden_thread`, `magic_silk`, `tormented_twine`, `void_string`, `impregnated_leather`,
`nullified_leather`, `blood_rod`, `inert_blood_rod`, `infernal_rod`, `profane_rod`, `witchwood_rod`, `eldritch_rod`,
`infinity_rod`, `livingwood_rod`, `dormant_livingwood_rod`, `dreamwood_rod`, `silent_dreamwood_rod`, `rod`. They are not in
`tetra-extra-materials.tsv`, so they get no material and no row here. To add one: research it as above, add its
item to `tetra-extra-materials.tsv` and its row to `tetra-material-stats.tsv`. (Tetranomicon already has
`twilightforest_naga_scale`; it matches only the modern Twilight Forest item.)
