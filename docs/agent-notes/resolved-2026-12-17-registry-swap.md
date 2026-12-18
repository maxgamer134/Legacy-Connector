# Resolved: a mod block replaced by a subclass instance through the registry tables (1.7.10)

**Status (2026-12-18): resolved.** First pass on 2026-12-17: the three tables became live views, and a swap by an instance of the original's class
rebound the cores (mutable flags). Redesign on 2026-12-18:

- `LegacyBlockCore` keeps its legacy block plus a `Binding`, an immutable object holding everything read from the legacy class (the ~30 override
  flags and the shapes cached from them). A rebind builds a new `Binding` from the replacement and publishes it in one write, so a reader never
  sees a mix of two classes. Per-call reads stay field reads.
- A registry of cores per legacy block (`BY_LEGACY`: base, flattened members, deepslate twin) replaces the scan over every adapter.
- Swaps are detected on every table write: the id map's two tables, the inverse BiMap (`forcePut`), `putObject` over an existing name, and now
  `addObject` over an existing name or id (it was dropped before).
- `BlockBridge.adoptModBlock` adopts any replacement that did not register a modern block of its own, subclass or not. It repoints the name, id,
  modern-wrapper, per-state and lookup-slot tables and the item (`ItemBridge.adoptBlock`; `ItemBlock.blockInstance` is no longer final), writes
  the replacement's late properties, and after freeze rebuilds the state caches. A swap in postInit works. One log line per swap names the block,
  both classes and the swapping mod; what the host's kind cannot follow (tile entities on a plain host, rail or not, material) is logged as a warning.

Tested: `RegistrySwapRebindTest` (each table path, flags read again, item block repointed, members and twin following, a non-subclass swap, a
second swap, the replacement's bounds, render type, hardness, tick and activation) and `RegistrySwapTablesTest`; a dedicated server with the
fixture add-on `LegacyTestSwap` (in `testmods`, swaps `LegacyTest:machine` in postInit through the raw tables, the item block field and the static
field): 9 of 9 checks pass, including the replacement's tile entity made by the modern block and a placement through the original object.
Not tested in a game client. The Thaumcraft 4 + Gadomancy pair was server-tested with the first pass only (its jars are not on this machine).
Kept below: the analysis that led to it.

## What the add-on does

In preInit it replaces another mod's registered block with an instance of a subclass, by editing the 1.7.10 registry internals:

- `ObjectIntIdentityMap.field_148749_a` (`IdentityHashMap`, object to id): put the new block under the old id, then remove the old block;
- `ObjectIntIdentityMap.field_148748_b` (`List`, id to object): set the old id to the new block;
- `RegistryNamespaced.field_148758_b` (the inverse view of `registryObjects`, object to name, a `BiMap`): `forcePut(newBlock, oldName)`;
- the item block's block field and the other mod's static field (`ConfigBlocks.blockAiry`) now point at the new block.

## What happens now

The shim has neither `ObjectIntIdentityMap` field nor `field_148758_b`: the synthesized getter answers null, and the add-on's own try/catch prints the NullPointerException
and moves on. The swap is skipped, so the other mod's original block stays in charge. Everything else loads. The add-on's extra node types are lost.

## Why it is not fixed yet

Adding the three tables is easy (live views like `RegistryNamespaced.LiveMap`, with writes going to `REPLACED_BY`). It is not enough on its own, and doing only that makes
things worse: the static field then holds a block with no modern block of its own, so the other mod's world generation places a block the layer cannot map.

A correct fix has to make the modern block run the replacement:

1. `LegacyBlockCore.legacy` is final, and about 30 final flags (`customHarvest`, `ownRaycast`, `dynamicBounds`, ...) are computed from the legacy class in the constructor.
   They would need recomputing from the replacement's class (or the swap is allowed only when the replacement overrides nothing the original does not).
2. Every core holding the original has to switch: the base, flattened members and deepslate twins (keep a registry of cores per legacy block).
3. `BlockBridge`: `NAMES`, `BY_NAME`, `IDS`, `BY_ID`, `MODERN_WRAPPERS`, `PER_STATE_BLOCKS`, the perf slot cache (as `adoptVanilla` does), plus `replacement.mcc$modern`.
4. The item block keeps its modern item and points at the replacement.

Only for a replacement that is an instance of the original's class; any other swap stays as it is now.

Not tested in a game client: everything above comes from the server log and the add-on's bytecode.
