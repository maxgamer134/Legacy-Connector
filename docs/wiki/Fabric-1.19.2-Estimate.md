# Fabric mods of Minecraft 1.19.2: design and state

[Home](Home.md) | [Fabric 1.20.1](Fabric-1.20.1.md) | [Which Fabric mods no other build covers](Fabric-1.20.1-Estimate.md) | [Forge 1.19.2](Legacy-1.19.2.md)

State (2026-12-23): **groundwork, one server start so far; on by default since 2027-01-01 (`versions.fabric1192=false` turns it off)** ([below](#in-a-game)). 13 small popular mods were translated offline; what they
call of Minecraft, Fabric API and the layer is listed below. A Fabric 1.19.2 mod takes the way of a [Fabric 1.20.1](Fabric-1.20.1.md) mod with more steps in
front, so everything that page says (Sinytra Connector and Forgified Fabric API have to be installed, the jar stays in Mojang names, a mod that ends the
start is left out) holds here too.

## What it is worth

Of the 2,000 most downloaded Fabric projects with a 1.19.2 file, 166 have no build this layer or the game itself could take instead; 21 of their content mods
and libraries have 1.19.2 as their newest version, the others also have a 1.20.1 build, which is the better source: fewer steps, and the lane that is
tested. So the lane is for the few that stopped at 1.19.2, and a step towards 1.18.2 and 1.16.5. When both builds of a mod are installed, the one for the newer
Minecraft is taken.

## Which jars

- `fabric.mod.json`, `depends.minecraft`: a range that admits 1.19.2, 1.19.1 or 1.19 and not 1.21.1. 1.19.3 and 1.19.4 are other games (creative tabs,
  registries and sounds changed in 1.19.3) and are not taken.
- An open range (`>=1.19`) admits 1.21.1 and is Connector's own business, unless the player puts the jar into `mods/fabric-1.19.2/`. Of the 13 test mods 7 say
  `>=1.19` or older, so for this version the folder matters more than for 1.20.1.
- A jar that several versions admit goes to the newest one switched on (`FabricSource`, newest first).

## The way of a jar

`FabricLane` -> `FabricTranslator`, as for 1.20.1. `FabricSource` holds what differs by version: names, folder, switch, first stage.

1. **Names.** Intermediary 1.19.2 -> Mojang 1.19.2, made at build time by `:loader:genFabricNames1192` from FabricMC's intermediary (CC0) and Mojang's `client.txt`,
   packed into the loader, never committed: 6,846 classes, 62,597 members, none without a name. Refmaps, mixin strings and access wideners are read with the
   same table.
2. **Stages** `fabric-1.19.2 -> 1.19.2 -> fabric-1.20.1 -> 1.20.1` (`ForwardStage.chainFrom`): after each Minecraft stage a Fabric chain continues with the Fabric stage
   of that version. The passes and data converters that ask for the 1.19.2 stage (atlases, smithing, advancements, damage sources, text) apply by themselves.
3. **Hand-over** to Connector, unchanged.

### Why the names are 1.19.2's and not chained

The tables of the 1.19.2 stage were written for Forge jars. A Forge jar's SRG ids are read as **1.20.1's** names where the id still exists, so for those members the
tables have no row for the 1.19.2 name. Reading intermediary ids the same way would be wrong: intermediary keeps ids differently from MCPConfig. Compared over
the 60,560 members both name:

| Names for a Fabric jar | Members the stage's rows would miss or misread |
|---|---|
| 1.19.2 names (chosen) | 53, most of them private to Realms or already in the member table |
| 1.20.1 names where the id exists | 1,368 |

The 15 that matter (`Entity.isOnGround`, `outOfWorld`, `wasKilled`, `Fox.getFoxType`, `LocalPlayer.portalTime`...) are in `forward/fabric-1.19.2/mc-members.tsv`.
An older version needs the same comparison before its first mod is judged.

### Forge-only rows

- Rows for Forge classes and members are keyed by `net/minecraftforge` names, which no Fabric jar has: nothing to switch off.
- Rows for Minecraft point to helpers of the Forge lane. Those a Fabric mod reaches must not need a Forge mod container or event bus: creative tabs, materials,
  sprites and the built-in registries hang on Legacy Connector's own bus or on mixins, which also run for Fabric mods. The namespace of a tab made with
  `new CreativeModeTab(...)` is the mod being constructed; if there is none while Connector starts Fabric mods, the tab is registered as
  `legacyconnector:<label>` (to be seen in a game).
- Passes that add Forge behaviour (capabilities attached to block entities, NBT interface) also run, as they do for 1.20.1. They only make the mod's block
  entities visible to Forge mods of the layer.

## Fabric API

What Fabric API 0.77.0+1.19.2 had, 1.21.1's lacks and the 1.20.1 rows do not cover (`tools/compat/fabric_api_delta.py --mc 1.19.2`); half of it is data
generation, which never runs in the game.

| 1.19.2 | Now | State |
|---|---|---|
| `FabricItemGroupBuilder`, `FabricItemSettings.group` | `LegacyItemGroupBuilder`, the 1.19.2 creative tab of the Forge lane, registered with the given id | done |
| `FabricBlockSettings.of(Material...)`, `FabricMaterialBuilder` | the material's properties are set on the block settings | done |
| `ClientSpriteRegistryCallback` | asked when an atlas reads its sprite list | done; a mod's own `Sprite` object is replaced by its texture |
| `HudRenderCallback`, `ScreenEvents.BeforeRender/AfterRender` with a `MatrixStack` | the matrices of the `GuiGraphics` | done |
| `ScreenRegistry`, `Screens.getItemRenderer`, `SignTypeRegistry` | vanilla's | done |
| `DynamicRegistrySetupCallback` with the registries | the view's registries | done |
| biome modifications by object (`addBuiltInFeature`, `hasBuiltInFeature`...), `setPrecipitation`, `setAmbientSound` | by the key the object was registered with | done |
| `Storage.exactView(transaction, resource)` | without the transaction | done |
| `VillagerPlantableRegistry`, `DependentSprite` | | open, no user seen |
| networking, resource conditions, loot, models, transfer | the rows of 1.20.1 | shared |

"Done" means: the row and the helper exist and compile, the rows are tested offline. Loot API v1, command API v1 and networking v0, which Fabric API had deprecated and
1.21.1's dropped, have rows for all three versions ([1.18.2 page](Fabric-1.18.2.md#fabric-api)).

The rows are in `forward/fabric-1.19.2/`, the helpers in `org.kylebeep.legacyconnector.fabric.v1_19_2`.

## Offline measure

13 mods from Modrinth (at most 3 MB each; `test-mods-fabric1192/`, never committed): all 13 are translated, 11 of them have no missing reference to Minecraft, NeoForge or Fabric API.
All 460 classes and members of the layer the 13 call exist. The other two miss one symbol each: Cultural Delights its own invoker for tree decorator types,
whose target changed, EMI Trades a method EMI adds to `ItemStack` (EMI was not in the set). Before the rows of this stage 15 symbols were missing.

```
./gradlew translateFabric -PfabricJars=mc=1.19.2,<a.jar>,<b.jar> -PfabricOut=<folder>
```

Jars before `mc=` are read as 1.20.1's. "Links" says that every symbol exists, not that the mod works. Mixins are not counted: an injection without a place is
taken out with a note.

## In a game

`tools/dev/verify.sh fabric1192-a` (five of these mods, jars pinned in `tools/dev/verify/jars/fabric1192-a.json`). First run (2026-12-23): the server starts and reaches
the self test, four of the five load, all 845 mixins apply. Ecologics failed: its accessor for the music disc class was dropped, because the layer hosts that class
with a stand-in, and the mod still called the accessor. The callers of a dropped accessor now reach the class themselves; not run again yet.

On a client: scenario `fabric1192-blocks-a` (the same mods), not run yet.

## Next

1. The first start in a game; the block, item and tab lists of the self test.
2. Fabric Language Kotlin, Cloth Config, Trinkets and Farmer's Delight are used in their 1.21.1 builds. The test mods need no
   rows for Cloth Config, Trinkets and Kotlin ([comparison](Fabric-1.18.2.md#libraries)); Farmer's Delight was not compared.
3. 1.18.2 has the same three pieces now: [Fabric 1.18.2](Fabric-1.18.2.md).
4. 1.16.5 too: [Fabric 1.16.5](Fabric-1.16.5.md).
