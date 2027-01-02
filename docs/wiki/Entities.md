# Entities

Back to [Home](Home.md); see also [Rendering](Rendering.md).

Each legacy entity class a mod registers (`EntityRegistry.registerModEntity` / `registerGlobalEntityID`) becomes a
modern entity type. As in FML, `registerModEntity` leaves `EntityList`'s name tables alone for a class they already name (a vanilla
class or one registered before), so `getStringFromID` and `stringToIDMapping` stay consistent (spawner lists sorted by entity id). Its instances are run by a host: a vanilla entity (`PathfinderMob` for living ones, an `Enemy`
monster for `IMob`s, a `Projectile` for arrows, throwables, fireballs and every other `IProjectile`, so modern code that looks
for projectiles, such as a shield, finds them; an `ItemEntity` for a mod's subclass of `EntityItem`, so hoppers, magnets and merging find it, while the legacy class ticks it, is picked up and is saved; `LegacyProjectileHost` and `LegacyItemHost` are generated from `LegacyEntityHost`, and 1.12.2's `ItemHost1122` from `EntityHost1122`, by
`tools/dev/gen_projectile_host.py`, checked by `./gradlew check`) that constructs the legacy object and forwards ticking, AI, damage, death and drops, sounds,
interaction, saving and spawn data to it. The legacy base classes (`Entity`, `EntityLivingBase`, `EntityLiving`,
`EntityCreature`, `EntityMob`, `EntityAgeable`, `EntityAnimal`, `EntityTameable`) are real implementations on top of
the host, so `super` calls compose as on 1.7.10: the legacy AI scheduler (`EntityAITasks`) runs the mod's tasks, the
vanilla AI tasks are backed by the equivalent modern goals or, where a goal acts differently (melee reach, how often a mob wanders or leaps, what it runs from), written out as the old version had them, navigation and move/look/jump helpers drive the host's
own, tasks a mod adds to a modern mob's view (`tasks.addTask` on a vanilla creeper in a join event or a coremod hook) run as goals
of that mob (`LegacyTaskGoal`: mutex bits become move/look/jump flags, target tasks the target flag), `DataWatcher` values are synced to clients, legacy attributes map to modern ones (a mod's own reach attribute, any name ending in `reachDistance`, moves the player's 1.21 block interaction range by its difference from 1.7.10's 5 blocks: `ModifiableAttributeInstance`), Forge's
`EntityConstructing` event and `IExtendedEntityProperties` work (also for players), and `addSpawn` entries become
biome modifiers.

An exact vanilla class a mod constructs itself (`new EntityGhast(world)`, `new EntitySnowball(...)`, `new EntityArrow(world, player, 2.0F)`) is
not a legacy entity: it is a view of the real modern entity (`VanillaEntities`, 1.12.2 `VanillaEntities1122`), which the game runs, renders and
saves as vanilla does. Plain arrows that mods' bows, mobs and dispensers shoot are therefore vanilla arrows, under every modern rule (shields,
impact events, other mods' hit checks); the shim forwards their damage and crit flag, the shooter and pickup rule are set when the arrow
spawns, and the knockback strength (which a modern arrow takes only from the bow's enchantments) is applied on hit (`LegacyArrowKnockback`, 1.12.2 too). A view's `shootingEntity` (1.12.2 also `EntityThrowable.thrower`) is the modern owner, read and written, so a mod that upgrades an arrow at `EntityJoinWorldEvent` finds its shooter.
A vanilla or modern mod's arrow handed to 1.7.10 code is an `EntityArrow` there. A mod's own arrow subclass keeps 1.7.10's flight.
A mod's own plain arrow is a vanilla arrow too (`ModArrows1710`): a projectile class of a mod (`IProjectile`, not an `EntityArrow`)
whose registered name, without the prefix all of that mod's entity names share, is just "arrow" (QuiverBow's `projectilechevsky_Arrow`)
spawns as a vanilla arrow, with the shooter (`shootingEntity`), the damage it deals at its launch speed (`damage`), `knockbackStrength`,
fire (`fireDuration` or burning) and pickup (`canBePickedUp`, none when the mod says nothing) taken from the fields 1.7.10's arrow named so.
Its own impact code no longer runs (QuiverBow's arrows broke glass panes); differently named arrows (sabot, explosive) stay the mod's.

On the client, renderers registered with `RenderingRegistry.registerEntityRenderingHandler` draw the entities: the
legacy `Render`/`RenderLiving` code runs inside a render context that maps its OpenGL matrix and state calls onto
the modern pose stack and buffers, legacy models (`ModelBase`, `ModelBiped`, `ModelQuadruped`, ...) emit real
geometry, and `Tessellator`/immediate-mode (`glBegin`) geometry is assembled into quads with the matching modern
render type (textured, translucent or additive). Biped renderers draw worn armour (vanilla layers or a mod's
`getArmorTexture`) as render passes and the held item through the modern item renderer. A player's cloak position (1.7.10 named it only by SRG name: `field_71094_bP`... and their last-tick copies), camera bob (`cameraYaw`) and walked distance (`distanceWalkedModified`), which mods' capes swing by (Fisk's Superheroes), are the modern player's `xCloak`..., `bob` and `walkDist`, as on the 1.12.2 shim.

## Owner of an entity

A legacy entity type is named after the mod whose lifecycle registers it. A registration with no mod running (from a static initializer, another
thread or a late callback) takes the mod the entity class comes from (`LegacyHosts.ownerOf`: same module, or same class loader), so the type
is `<that mod>:<name>` and not `legacyconnector:<name>`. An entity of a class no mod registered is hosted by a shared fallback type
(`legacyconnector:legacy_entity`, `legacy_mob`, `legacy_monster`); Jade's mod line names the legacy mod of its class
(`LegacyConnectorJadeClient`, a tooltip callback over `CORE_MOD_NAME`), its name is the legacy name or class, and it is never a crosshair target
unless its own class declares `canBeCollidedWith`.

An entity's display name is the mod's translation of its legacy key (`entity.<name>.name`). Without one, the registered name or class is made
readable (`NameMappings.readableName`, both versions): a lower-case prefix glued in front of a CamelCase name and a leading `Entity` are dropped,
CamelCase and `_`/`-` are split, each word is capitalised (`projectilechevsky_ProxyThorn` -> Proxy Thorn, `EntityFireBat` -> Fire Bat).

Lists of entity types (viewers, inspectors, `/summon` style pickers) ask for the type's description id (`entity.<namespace>.<path>`) instead, which shows the same text with one
exception: when a mod gives one text to three or more of its types that are not living ("Magic" for every spell projectile, meant for death messages), those types show
the readable name of their id ("Thunderbolt") there. This is decided per language (`LegacyLang.entityLabel`, both versions). The mod's own key, death messages and the entity's own
name keep the mod's text, living mobs always do, and a resource pack that gives the description id another text wins.

## Names without the mod's id

A 1.12.2 mod that registers `new ResourceLocation("EntityB_Bullet")` names its entity `minecraft:entityb_bullet`. A name 1.12.2 itself did not have is the mod's: the
entity becomes `<mod id>:entityb_bullet`, and the old name stays an alias for spawners, `/summon` and original worlds (`GameNamed1122`; potions the same way). A name
1.12.2 did have (`minecraft:zombie`) stays the game's mob. When two mods use the same name, both entities exist and the name leads to the later one; the log says so.

## Hooks only a mod's own override answers

The game asks some questions whose old name no longer exists. A host asks the legacy method instead, but only when the mod's class (or a library class under it)
declares it; otherwise the modern answer stays. `HostForwards1710` and `HostForwards1122` hold them:

| Old method | Asked for |
| --- | --- |
| `canRenderOnFire` | flames drawn on the entity |
| `canRiderInteract` (1.7.10) | whether a rider may hit and use things |
| `getSplashSound` | the sound of falling into water |
| `handleWaterMovement` | whether the entity is in water: by the `inWater` field after the call, as the old game, not by the answer; the mod does its own pushing then |
| `getMaxSafePointTries` / `getMaxFallHeight` | how deep a drop a mob's path takes |
| `allowLeashing`, `collideWithNearbyEntities` (1.7.10) | leads, and pushing the entities around |
| `setRevengeTarget` | who hurt the mob; the mod's call of `super` stores the attacker |

A legacy damage source answers `isDifficultyScaled` itself, whatever modern type stands for it (1.7.10). A 1.12.2 block's `canEntitySpawn` is asked for the ground under a mob that is about to spawn, before mods'
`CheckSpawn` handlers and not while a chunk is generated. These were checked by unit tests, not in a game client.

A 1.12.2 mod's `CheckSpawn` answers for every mob a spawner makes, with the spawner in the event. `ALLOW` also puts a mob where the game's own rules refuse it (`core/SpawnerRules`): while a
mod listens, the refused place is asked about, and without an `ALLOW` nothing spawns. Forge 1.7.10 asked nobody about a spawner's mobs, so no event goes out there.

A mod's entity is told that it fell out of the world (`outOfWorld`, `kill`) below y -64, as in 1.7.10 and 1.12.2, or below the floor of a dimension that goes deeper (`core/OldVoid`). Checked by unit tests, not in a game client.

## Effects of other mobs on the client

A player who starts to see a mob is told its active effects while a mod for 1.19.4 or older is loaded (`core/SeenEffects`): those versions sent them with the
mob, 1.21.1 does not. Effects a watched mob gets or loses later are not told, as in the originals.

## Mod enchantments in a fight

A legacy mod's enchantment is a generated data-driven entry without combat effects; the layer asks the mod's class where 1.21.1 reads an enchantment's data
(mixins on `EnchantmentHelper`: `EnchantmentHelperLegacyDamageMixin`, `EnchantmentHelperLegacyCallbacksMixin`). Vanilla's enchantments keep 1.21.1's effects and are
left out, so nothing counts twice, also not for a mod's subclass of a vanilla enchantment class.

| | 1.4.7 to 1.7.10 | 1.8.9 to 1.12.2 | 1.14.4 to 1.20.1 |
|---|---|---|---|
| Damage of a hit | `calcModifierLiving`, `func_152376_a` | `calcDamageByCreature` | `getDamageBonus` |
| Armour protection | `calcModifierDamage`, capped at 25 and rolled | `calcModifierDamage`, rolled for 1.8.9 mods | `getDamageProtection` |
| After a hit, the hurt side | `func_151367_b` (1.7.x) | `onUserHurt` | `doPostHurt` |
| After a hit, the attacker | `func_151368_a` (1.7.x) | `onEntityDamaged` | `doPostAttack` |

The 1.7.10 and 1.12.2 families go through their own `EnchantmentHelper`, so mods' mixins on it take part. Each equipment piece is asked once per hit; the old
versions asked the main hand a second time when a player attacked. Entities a sweep only grazes get no after-hit call, as before 1.21.

Swords of 1.8.9 to 1.12.2 mods sweep: the game asks an item for NeoForge's `SWORD_SWEEP`, and the layer answers it with 1.12.2's own test, an `ItemSword`
in the main hand (a declared "sword" tool class is not enough, as there). Box (1, 0.25, 1), damage and sound are the current game's. Swords of 1.7.10 and older mods
sweep with `items.modernCombat` (their game had no sweep), and with it off 1.8.9 mods' swords do not sweep either (`OldCombat189`).

### Mobs an old mod knows by an older name

To a 1.7.10 mod a husk is a "Zombie", a stray a "Skeleton" and a cat an "Ozelot", also another mod's subclass of such a mob: `EntityList.getEntityString`
answers the name of the kind, which mods look things up by (Thaumcraft's scans, head drops). When a mod saves the mob into a tag (soul vials, safari nets) its
present id is noted beside it (`SavedKind`, key `LegacyConnectorKind`), and `EntityList.createEntityFromNBT` makes that mob again as long as the tag still
has the same name. A mod that keeps only the name and makes the mob with `createEntityByName` gets the plain one.

### Levels a mod adds to a vanilla enchantment

A mod's "advanced looting" is a mixin on `EnchantmentHelper.getLootingModifier`. The game reads the vanilla enchantment's data instead, so `EnchantmentGetters1122`
adds the difference a hooked getter makes to the modern value: looting (loot tables), knockback, efficiency, fire aspect, lure, luck of the sea, and
`EnchantmentProtection`'s burning time and explosion knockback (these two can only get stronger). A getter nobody hooks is never asked. A hook that lowers fire
aspect does not take vanilla's own fire away.

1.8.9 to 1.11.2 asked the angler for lure and luck of the sea (`getLureModifier`, `getLuckOfSeaModifier`); calls of mods' own fishing hooks reach 1.12's getters
of the rod (`forward/1.11.2/call-redirects.tsv`).

1.14.4 to 1.20.1: hooks on `getMobLooting`, `getSweepingDamageRatio`, `getSneakingSpeedBonus` and `ProtectionEnchantment.getExplosionKnockbackAfterDampener` count
the same way (`EnchantmentQueries1201`), next to `getFireAspect`, `getKnockbackBonus` and `hasAquaAffinity`. Hooks on `getBlockEfficiency`, `getFishingLuckBonus`
and `getFireAfterDampener` are not asked: no mod with one is known.

## Mixins on 1.12.2's living entity

A mod's mixin on `EntityLivingBase` changes the legacy API class, which the game does not call for players and vanilla mobs. `LivingSteps1122` runs these
methods there when (and only when) a mod hooks them: `frostWalk`, `checkTotemDeathProtection` (around the modern totem check) and `damageEntity`. The last one runs
for the armour's share of a hit only: a hook on its `applyArmorCalculations` call changes that share, a cancel at its start means no damage, but code after
that call runs before the health is taken. For players the hook is Forge's `ISpecialArmor.ArmorProperties.applyArmor`, as in 1.12.2. That method also wears
every `ItemArmor` down by a quarter of what the special pieces left of the hit (mods of 1.11 and later; before, a piece paid only for the share it took).

## Mixins on 1.12.2's enchanting table

`ContainerEnchantment` and `GuiEnchantment` have vanilla's methods, local names and call order. The game's enchanting table opens them instead of the modern
menu when (and only when) a mod's mixin gives the container slots or synchronised values of its own (a hook on its constructor, `broadcastData` or
`updateProgressBar`; `EnchantingTable1122`). Hooks on the offers alone keep the modern menu.

## Mods' slimes and magma cubes

A mod's slime (1.7.10, 1.12.2 and the versions hosted on them) moves, squishes, hurts the players it touches and falls apart as in its own version: the shim's
`EntitySlime` and `EntityMagmaCube` hold the old game's code, so a mod's `createInstance`, `canDamagePlayer`, `getJumpDelay`, `getAttackStrength` or
`getSlimeParticle` is asked. The hosts look for overrides in a mod's classes only; `Entity.mcc$answers` names the methods the shim class itself has something
to do in. The game's own slimes, seen through these classes, keep the game's behaviour. Checked by unit tests, not in a game client.

- **Loot.** 1.12.2's classes name the game's own loot tables, which in 1.21.1 ask the size of the game's `Slime` class; `SlimePredicateHostMixin` answers for a
  mod's slime too.
- **Up to 1.10.2** `setSlimeSize(int)` healed the slime: the call becomes `setSlimeSize(size, true)`. 1.8.9's one sound name (`getJumpSound`) answers for the hop
  and the landing. 1.8.9's `makesSoundOnLand` has no counterpart in 1.12.2 and is not asked.

## Light, lava and spawn rules of hosted entities

- **Light.** An entity is drawn with its own `getBrightnessForRender` when the mod's class or the old game's class below it has one (withers, blazes, magma cubes,
  vexes, fireballs, eyes of ender: full light; experience orbs: half of full light more), and with full light while it burns.
- **Lava.** A mod's `handleLavaMovement` (1.7.10) or `isInLava` (1.12.2) decides whether the entity burns, swims and jumps there. 1.7.10's magma cube is never "in lava".
- **Animals** of 1.7.10 spawn on grass in a light above 8, and in 1.12.2 also only where `EntityCreature` allows it. The creatures of a new chunk are not asked in
  1.7.10 (`SpawnerAnimals.performWorldGenSpawning` did not ask either).

## Walking speed of mobs on the old AI (1.6.4 and 1.7.10)
A mob whose class answers `isAIEnabled()` with false and names no speed has `movementSpeed` 0.1, as the original's `applyEntityAttributes`
set it; the attribute's own 0.7 is for the new AI. The old AI puts the attribute's value into `moveForward` every tick, so with 0.7 such a mob
ran seven times as fast. A mob saved with 0.7 by an earlier build gets the 0.1 back when it is loaded. Mods for 1.5.2 and older are not
touched: their `moveSpeed` was 0.7 and drove the old AI as it is.

## Mobs of 1.6.4 and older mods

- **Spawn weights.** 1.7 multiplied the overworld's monster weights by ten (zombie 10 to 100). A monster a 1.0 to 1.6.4 mod adds with its own number gets the same factor
  (`LegacyEntitySpawns.presentWeight`); animals, the Nether and the End kept their numbers.
- **Melee damage.** 1.0 to 1.2.5 had the field `EntityMob.attackStrength`, 1.3.2 to 1.5.2 the method `getAttackStrength(Entity)`. The shim's `EntityMob` asks both before a hit
  and puts the answer into the attack damage attribute; a mob that states neither keeps its attribute.

## Fake players of old mods

NeoForge's `FakePlayer` refuses `startRiding`, `openMenu` and `openHorseInventory`. Forge's of 1.20.1 had none of these methods, so it did what a player does.
The fake players an old mod asks the factory for or makes, and those of its own classes, do so again (`FakePlayers1201`, `FakePlayers1201Mixin`); fake players
of new mods keep NeoForge's answers. The factory hands one player to all who ask with the same level and profile: one an old mod asked for sits and opens
menus for a new mod too.

- A menu opened so is closed when the server's tick is over, and the player has its own inventory menu again. Forge left it open until the player's next
  menu; a mod that uses the menu over several ticks therefore finds it closed.
- The fake players of 1.7.10 and 1.12.2 mods sit, but open no menus: Forge's `openGui` did nothing for them, and they had no connection, without which the
  game's own `displayGui` failed.

## Size of players and mobs

A size or eye height a legacy mod writes on a player or a mob of the game (`setSize`, `width`, `height`, `eyeHeight`) is applied through NeoForge's
`EntityEvent.Size` (`LegacyEntitySizes`); no other mod is needed. The server's size is also written to three attributes every living entity has,
`legacyconnector:hitbox_width`, `legacyconnector:hitbox_height` and `legacyconnector:eye_height` (`SizeAttributes`): factors of the entity's own size, 1 by
default. The game sends them to every client, so a size that only server code sets is seen by all. They are transient modifiers, so nothing is saved.
`/attribute @s legacyconnector:hitbox_height base set 2` works too. They change the box and the eye, not the drawn body: old mods draw that themselves.

- A side's own legacy write wins over the attribute there.
- 1.7.10 sizes are the same in every pose, 1.12.2 sizes follow the pose.
- While a legacy size holds on an entity, other changes to these three attributes have no effect on it.

## Pack size of natural spawning

Up to 1.12.2 the smallest and largest group of a biome's spawn entry (`EntityRegistry.addSpawn(class, weight, min, max, ...)`) counted only for the animals a
new chunk gets. The spawner that runs every tick ignored them: four tries per pack up to 1.8.9, one to four at random from 1.9 to 1.12.2 (read in the
game's own classes of 1.6.4, 1.7.10, 1.8.9, 1.9.4 and 1.12.2). 1.13 is the first version that takes the entry's numbers, as 1.21.1 does. `core/SpawnPacks` gives hosted
mobs of 1.12.2 and older their tries back (`NaturalSpawnerPackSizeMixin`); vanilla's and modern mods' mobs keep the game's rule, and Beta mobs
have a spawner of their own. The rest of the order is the old one: position check event, the mob's own check, `SpecialSpawn`, `onInitialSpawn` with the
pack's data, then the spawn.

## Data mods attach to players and entities

Extended properties (1.7.10), capabilities and extended properties (1.8.9 to 1.12.2) and `ForgeCaps` (1.13.2 to 1.20.1) are saved with the entity.
What a mod's code cannot read or write is kept as it was (`UnreadData`). The data of a mod that is missing for a session is put aside in the entity's
persistent data (`LegacyConnectorAbsent`, `AbsentModData`), goes with a player through death and the End, and is given back when the capability or
property is there again; the old loaders dropped it. A mod is missing when it is not installed, or is installed but failed or was cut short while
loading. A capability entry counts as a missing mod's when nothing is attached under its name and its namespace is such a mod. Extended properties have
no namespaced names: the layer notes which keys each id wrote, so data saved before the layer noted them is not put aside. A copy put aside is dropped
as soon as the property is there and saves (a property registered late, on join or first use, is never read back, as in Forge).

An entity of a 1.7.10 or 1.12.2 mod whose tick fails 200 times in a row on the server is not removed: it stands still for the rest of the session and is tried
again at the next start (`core/StoppedTicks`; one line in the log and in the report with mod, kind and place). Meanwhile no code of the mod runs in its tick: it
does not move, go through portals or update its boss bar. It is saved as ever, can be hit, dies, and despawns by its usual rules. A shot that stands still goes
after 1200 ticks. A block entity that fails stops ticking too and keeps its data. An entity of 1.12.2 whose `entityInit` failed is saved as it was loaded until
it has ticked once without a failure (`UnreadEntityNbt`).

Block entities, chunks and item stacks live on as one object: what they read for a missing mod is written again with the rest. Levels keep every entry.
Not covered: the player hook data of 1.6.4 and older, and whole blocks, items and entities of a missing mod (NeoForge drops unknown registry entries;
for 1.7.10 to 1.15.2 mods the player is asked before the world opens, see `WorldQuestion`).
