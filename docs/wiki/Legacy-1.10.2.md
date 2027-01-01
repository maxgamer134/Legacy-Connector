# Legacy 1.10.2 (Forge 12.18.x): status, translation and results

Minecraft 1.10.2 support, pulled forward by the maintainer on 2026-12-13 (order 1.11.2, 1.10.2, 1.9.4, 1.8.9) and started on 2026-12-21. Back to [Home](Home.md).
Design of the step before: [Legacy 1.11.2](Legacy-1.11.2.md). Status: **alpha, on by default (`versions.minecraft1102=false` turns it off)**. Offline link checks and headless
server runs only; nothing on this page was played in a game client.

## What it is

Not a new shim. A 1.10.2 jar is a **source version** (`LegacyVersion.V1_10_2`, `LegacyJar.sourceVersion`) like 1.11.2: it is translated and hosted as a 1.12.2 jar (`LegacyJar.version`
stays `V1_12_2`, same shim, same platform), with the 1.10.2 names, signatures, calls and the empty-stack rule applied first. 1.10.2 is "1.11.2 plus a little more": every 1.11.2 table
applies to a 1.10.2 jar too (`LegacyVersion.forwardTableIds()` is `1.11.2` then `1.10.2`, later rows win), and the 1.10.2 tables hold what 1.11 changed under it.

Recognition (`Mc1102Jars`, asked before `Mc1112Jars`): the folder `mods/1.10.2/`, a declared version (`mcmod.info` `mcversion`, `@Mod(acceptedMinecraftVersions)`; a range that also names 1.11
or 1.12 is left to those versions), or class evidence when nothing is declared (an override with the 1.10 shape of `Item.onItemUse`, `Item.onItemRightClick` or `Block.onBlockActivated`,
which still take the held stack, and no 1.11/1.12-only name such as `NonNullList`). Before that, a jar that declares nothing is told by the SRG ids it uses, as for 1.9.4
(`SrgIdVersion1122`, [Legacy 1.9.4](Legacy-1.9.4.md)).

## The empty-stack rule

1.10.2 has no `ItemStack.EMPTY`. An empty slot, an absent held item, "nothing left over" and the end of a `transferStackInSlot` loop are all `null`; a stack whose size reaches 0 is
removed by the code that notices. 1.11 made every stack non-null and added `isEmpty()`. A jar written for the first convention cannot run on a shim that follows the second,
and the other way round: a shim that returns `EMPTY` where the mod tests `== null` takes the mod's "there is something" branch and then decrements the shared constant.

The rule chosen: **inside a 1.10.2 mod, empty is null. Inside the shim, empty is `EMPTY`. The loader converts at every crossing** (`transform/Forward1102`, helpers
`v1_10_2/bridge/Redirects1102`):

| Crossing | Conversion |
|---|---|
| a call into the shim that returns `ItemStack` | `out`: null stays null, `EMPTY` and a zero-size stack become null |
| a call between the mod's own methods that returns `ItemStack` | `own`: only `EMPTY` becomes null. A stack of size 0 the mod made keeps its item, as up to 1.10.2 (Storage Drawers keeps one as the kind of thing a drawer holds) |
| `getItem`, `copy`, `splitStack`, `isItemEqual`, `areItemsEqual`, `areItemStackTagsEqual`, `areItemStacksEqual`, `OreDictionary.getOreIDs` | call redirects that answer for a stack of size 0 by its item, as up to 1.10.2 |
| the other questions to a stack (`getMetadata`, `hasTagCompound`, `getDisplayName` and more) | the same: a used-up stack still answers as the item it was. 1.11 and 1.12.2 mods get air |
| a call into the shim that returns an `Item` | `noAir`: the air item becomes null (1.11 added it) |
| a call that returns `ActionResult` | `outResult`: the same for the stack the result carries |
| the `ItemStack` arguments of a call into the shim (the owner is a shim class, or the first class up the hierarchy that declares the method is) | `in`: null becomes `EMPTY`. Calls between the mod's own classes pass the values as they are |
| a method of the mod that overrides a shim method (found through the hierarchy, bridges included) | parameters of type `ItemStack`: `out` on entry (a method of an item: `asked`, which keeps size 0); result of type `ItemStack`: `in` before every return; result of type `ActionResult`: `inResult` |
| reads and writes of shim fields typed `ItemStack` | `out` after a read, `in` before a write |
| `ItemStack.stackSize` (public in 1.10, private in 1.11) | `forward/1.10.2/member-manual.tsv`: helpers; a read gives the size that was written, also of a stack without an item |
| `ItemStack.loadItemStackFromNBT(tag)` (a constructor since 1.11) | call redirect, null for an invalid or empty stack |
| `Container.getInventory()` (a plain list in 1.10) | a new list of the slots' stacks, null for empty slots |
| `IInventory.isEmpty()` (new in 1.11) | a default method on the shim's interface, over `getSizeInventory`/`getStackInSlot` |
| `InventoryPlayer.mainInventory`, `armorInventory`, `offHandInventory`, `ItemStackHandler.stacks` (`ItemStack[]` in 1.10) | read as an array snapshot with null for empty slots; an element assigned in the method that read the array reaches the slot (loader `SlotArrayWrites`) |

Not converted, so listed as limits: stacks inside arrays, lists and maps the shim hands out (`getDrops`, `Container.inventoryItemStacks`, `IRecipe.getRemainingItems` aside), a write to one of the
snapshot arrays above that was kept in a field or passed to another method, `invokedynamic` call sites, and a mod's own arrays and fields, which are the mod's domain and keep whatever the mod stores.
A stack that is non-null and empty inside a mod (size 0, item set) is seen by the shim as empty, except by the methods named above and by the renderers
(`net/minecraft/client/renderer`, which draw its item), and comes back as null from any other shim call.

## What the forward layer translates

| Table / class | What it does |
|---|---|
| the 1.11.2 tables | everything on the [1.11.2 page](Legacy-1.11.2.md) applies to 1.10.2 jars (registration calls, recipes in code, renamed classes, tooltip and sub-item signatures, achievements, `canFit`, registry-entry members) |
| `McpMappings.forVersion(V1_10_2)` | chains `mcp_stable:29-1.10.2` under the 1.11.2 and 1.12.2 names (`mcp_1_10_2` in `gradle.properties`; extracted at build time, never committed) |
| `forward/1.10.2/bridge-methods.tsv` | `Item.onItemUse`, `Item.onItemRightClick` and `Block.onBlockActivated` without the held stack (1.11 reads it from the player: the bridge passes the stack in the hand, null when empty), `getSubItems`/`getSubBlocks` over `List`, `Block.addCollisionBoxToList` without the actual-state flag |
| `forward/1.10.2/call-redirects.tsv` | `ItemStack.loadItemStackFromNBT`, super calls of the `List` forms of `getSubItems`/`getSubBlocks` |
| `forward/1.10.2/member-manual.tsv` | `ItemStack.stackSize`, `InventoryPlayer` arrays |
| `transform/Forward1102` | the empty-stack rule above |

Added 2026-12-22 (offline checks only), also for 1.9.x: `IBlockState.getCollisionBoundingBox(World, ..)`, `neighborChanged` and `addCollisionBoxToList` in their old shape, arrays in `ItemStackHelper` and
`ItemStackHandler`, `FluidUtil` answering stacks and booleans (its item handler works on the stack itself), `CreativeTabs.getIconItemDamage`, and the kinds of vanilla mobs (`setSkeletonType`, `setZombieType`,
`setElder`, `setType` of a horse exchange the mob for the entity 1.11 made of that kind, `core/EntityKinds`).

## Testing

Jars in `run-subtest/mods/1.10.2/` (test jars: `test-mods-1102/`, gitignored), suite `tools/dev/verify.sh mc1102`, offline probe `tools/compat/probe.py <dir> --mc 1.10.2`,
download `tools/compat/fetch_probe_mods.py 1.10.2 <dir>`.

## Results

Offline probe, 2026-12-21 (121 jars from Modrinth, 8 of them dependencies; `probe.py test-mods-1102 --mc 1.10.2`):

| Result | Jars |
| --- | --- |
| links (every reference resolves) | 98 |
| missing dependency | 5 |
| not legacy (native or other version) | 7 |
| obsolete (engine / performance mods) | 7 |

No jar has an unresolved reference. 61 of the 98 still call a stubbed shim member (the same 1.12.2 shim stubs 1.12.2 and 1.11.2 mods meet); the worklist is the `stubbed` list of each record.
Round 1 listed 615 distinct stubbed members, round 2 (after the held-stack hooks, `neighborChanged`/`getMapColor`, status messages, shapeless `getInput`, sub compounds, tooltip flag,
remaining items, biome types) 590. The rest of the 1.10.2 / 1.9.4 shared deltas (`GameRegistry.registerBlock/registerItem`, `registerModEntity` without a registry name,
`EntityList` maps, `notifyNeighborsOfStateChange`, `Entity.move`, spawner `setEntityName`) live in `forward/1.9-1.10/` (worker V9).

### Server run (headless, suite `mc1102`, 2026-12-21)

11 jars (Mekanism, MekanismGenerators, CodeChickenLib/Core, BiomesOPlenty, Botania, Bookshelf, BrandonsCore, MysticalAgriculture, StorageDrawers, EnderStorage): 492 blocks, 1582 items,
block self test 984 placed / 972 stayed / 0 with problems, item placement 831 of 832, no crash report, no verify error.
Not loaded: Mekanism (needs mcmultipart) and StorageDrawers (needs Chameleon), both dependencies are not in the corpus; MekanismGenerators stops in init because Mekanism is missing.
Botania stops in init (its lexicon reads the output of a recipe built from a block with no item): `GameRegistry.registerBlock` has no row yet, the shared `forward/1.9-1.10/` rows of the 1.9.4 worker add it.
The first run found one defect of this layer, fixed: a mod's `block.getSubBlocks(item, tab, list)` call with a plain `List` failed verification (call-redirect to a NonNullList adapter).

Not tested in a game client.

Second run (with MCMultiPart 1.4.0 and Chameleon 2.3.0 added, skeleton/zombie type calls mapped): 532 blocks, 1979 items, block self test 1064 placed / 1051 stayed / 0 problems, item placement 1040 of 1041; Mekanism, MekanismGenerators and StorageDrawers load; only Botania stops (init, waiting for the shared `registerBlock` row). Probe: 101 links, 3 missing-dependency, 0 unresolved, 834 stub uses.

### Known gaps

- Skeleton, zombie and guardian types: the getters read the entity class (`SkeletonType`/`ZombieType` enums in the shim); the setters do nothing (an entity cannot change its class), `SkeletonType.getByOrdinal` is not covered.
- Banner patterns, `EntityList` spawner logic, `getEntityIdFromItem`.
- `Block.addCollisionBoxToList` 6-arg to 7-arg is confirmed: 15 of the corpus jars override the 6-arg form.
