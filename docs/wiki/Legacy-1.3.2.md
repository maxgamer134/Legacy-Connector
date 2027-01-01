# Legacy 1.3.2: status and results

Minecraft 1.3.2 (ModLoader and Forge 4.x / FML) mods, **alpha, on by default (`versions.minecraft132=false` turns it off)**, started 2026-12-21. Back to [Home](Home.md). Plan and deltas: [Legacy 1.3.2 estimate](Legacy-1.3.2-Estimate.md). Model: [Legacy 1.2.5](Legacy-1.2.5.md).
Results: the offline link probe, headless server runs of 33 archives, and a client scenario for IndustrialCraft 2 and BuildCraft (`ic2132-macerator`).

## Design (as built)

- **A source version, no shim of its own.** `LegacyVersion.V1_3_2` (also the addon API's `LegacyVersion.V1_3_2`, which behaves like 1.4.7 and 1.2.5); the jar is renamed to 1.4.7's obfuscation by `transform/Notch125To147` (the class of the 1.2.5 layer, with the table of its version) and is a 1.4.7 jar from there on: `jar.version` stays `V1_4_7`, `jar.sourceVersion` is `V1_3_2`. Same forward tables as 1.2.5 (`1.6.4`, `1.5.2`, `1.4.7`).
- **Names.** `:loader:genMappings125` (the 1.2.5 task, now with a second set of inputs) joins Ornithe Calamus `1.3.2` + Feather `1.3.2+build.31` (CC0, SHA-256 pinned in `gradle/pinned-downloads.tsv`) with 1.4.7 on Feather names, exactly like 1.2.5, and writes `legacyconnector/mappings/1.3.2/notch-to-147.tsv` next to the 1.2.5 table (build-local, never committed). 1.3.2 is ONE merged mapping (no `-client`/`-server`), so the table has client rows only and is used for client and server jars. The curated files of `mappings/1.2.5/` (reviewed pairs, aliases) apply to both. The same switches carry it: `-Pmappings125` (strict developer flag) and every `bundleJar`/`installBundle` (lenient, so the nightly and releases carry it); no new Gradle flag.
- **Join quality** (`join-report.txt`): 1256 of 1268 classes and 9078 of 9221 members joined (98%), 34 override-signature bridge rows. For comparison 1.2.5 client: 1011 of 1032 classes, 6969 of 7384 members.
- **Detection** (`Mc132Jars`, asked in `LegacyJarInspector` before the 1.2.5 and 1.4.7 paths): folder `mods/1.3.2/`; else the share of the jar's references to obfuscated members that resolve in the 1.3.2 table (the table is the fingerprint: no committed derived data) at least 60% and 15 points ahead of the 1.2.5, 1.4.7, 1.5.2 and 1.6.4 shares; for a jar with too few references or a partial fit, a declared Minecraft 1.3 / 1.3.2 (mcmod.info, `@Mod(acceptedMinecraftVersions)`) or `1.3.2` in the file name when no other release fits better. A Forge/ModLoader/ModLoaderMP distribution zip is reported and skipped like for 1.2.5. A build made without the Ornithe download has no 1.3.2 table and claims nothing (1.3.2 jars are then taken for whatever the old chooser says).
- **Toggle** `versions.minecraft132` (default true) or `-Dlegacyconnector.mc132`; off: jars are reported "support is switched off", never hosted. It is on by default like the other alphas: a 1.3.2 jar was never loadable before, a wrong guess costs one report line, and the join covers 98% of the game's members. The risk that remains is hosted-but-inert mods (the 1.2.5 note applies: "expect a mod that loads and then does little").
- **Not copied from 1.2.5 on purpose:** `SingleWorldRemote` and `Mc125Host` (1.3 merged client and server, so `isRemote` is right), `Mc125Builds` (one build, not two). 1.3.1 has its own obfuscation and its own table, see Limits.

- Block bounds: up to 1.3.2 a block was drawn, hit and outlined by its one set of bounds. `transform/DrawnBounds132` copies them into `RenderBlocks` before each draw of a 1.3.2 or older jar, and `LegacyBlockCore.settleBounds` keeps what the renderer leaves as the block's shape.
- Tiles by number (`overrideBlockTexture`) belong to the drawn block's sheet; an index past 255 that ModLoader did not hand out starts over (`SpriteSheets147.drawnTile`).

## Offline link probe (2026-12-21, `tools/compat/probe.py test-mods-132 --mc 1.3.2`, 43 MCArchive files)

26 link (no unresolved reference), 1 unresolved, 17 not legacy mods (libraries and distributions: Forge 1.3.2 universal/src/javadoc, ModLoader, ModLoaderMP client and server, `fmllibs`, NEI plugins, GuiAPI, MOAPI, AudioMod, SinglePlayerCommands, Tropicraft v4.0a: no mod class the layer can host, most of them jar mods that replace game classes). "Links" is weak evidence (see the 1.2.5 note): the join leaves a few game members as empty placeholders.

| Mod (file) | Result | Placeholder members |
|---|---|---|
| IndustrialCraft 2 1.106 | links | 6 |
| BuildCraft A 3.2.0pre9 | links | 3 |
| Thermal Expansion 1.0.7 | links | 1 |
| Twilight Forest 1.11.11 | links | 81 |
| Mystcraft 0.9.2.00 | links | 3 |
| Biomes O' Plenty | links | 32 |
| MineFactory Reloaded 1.5.4 | links | 0 |
| Logistics Pipes 0.5.1.pre12 | links | 14 |
| Smart Moving 9.17 (client, server) | links | 20 / 2 |
| Elemental Creepers 2.5 (forge, client sp/mp, server) | links | 1 |
| Advanced Solar Panels, Advanced Machines, Rei's Minimap, Inventory Tweaks, Portal Gun, More Pistons, Timber, TooManyItems, Friends, pfaeffs mod, glowstone seeds | link | 0-4 |
| Not Enough Items 1.4.0.5 | unresolved (8 references; a coremod) | 328 |

The 8 unresolved references of NEI 1.4.0.5 were read as members of the game's `argo` JSON library (`ChainedFunctor`, `JsonNodeDoesNotMatchChainedJsonNodeSelectorException`) and as `GuiOptionButton` fields (the jar has no copy of argo, as this page said before); the rest of NEI is the 1.7.10 NEI shim (328 placeholder members). NEI is bridged to JEI by policy, so this is not worked on: with JEI or EMI installed the jar is replaced by the bridge (its coremod container is called `mod_NotEnoughItems`, which was not recognised until 2026-12-30).

## Server run

One headless server run (2026-12-21, before the merge of master; `run-subtest/mods/1.3.2/`: IndustrialCraft 2 1.106, BuildCraft A 3.2.0pre9 (six modules), Elemental Creepers 2.5 forge, Biomes O' Plenty, Twilight Forest 1.11.11; `-PautostopTicks=700 -Pmappings125`):

- All jars were recognised as 1.3.2 and renamed ("names rewritten to 1.4.7's in N class(es)": BuildCraft 483 classes with 3 unresolved game references, IC2 399 with 5, Twilight Forest 321 with 13, Elemental Creepers 25 with 1, Biomes O' Plenty 154 with 0).
- 10 legacy mods were discovered (BuildCraft is six), **8 loaded, 2 failed in preInit**: BuildCraft|Energy ("Oil Still id must be Oil Moving id + 1": the mod checks the ids its config hands out; the id allocation of the layer does not keep the pair adjacent, a default-id question not looked at yet) and IC2 ("IndustrialCraft 2 Error: Minecraft Forge is not properly installed": IC2's own Forge version check does not see the Forge 4 API it expects).
- Content: 9 mods, 505 items, 60 blocks, 51 entity types, 13 spawn eggs. Block self test 120 placed, 119 still there, 0 with problems; tooltip self test 518 items, 0 failing; world generation self test ran 169 chunks with BuildCraft blocks generated; dimension self test 1 of 1 (Twilight Forest). Entity self test: 39 alive, 8 removed, 3 failed, 1 not spawned of 51 types (Twilight Forest's Hydra fails in its constructor).
- The two failures are fixed (BuildCraft's oil has its pair of numbers, IC2 loads); see the next section. The suite `tools/dev/verify.sh mc132` holds the three mods without the failures above (2026-12-22: 0 failed mods, 78 of 78 blocks fine, 39 entities alive, 1 failed).

### 33 archives (2026-12-27, suites `mc132tech` and `mc132content`, on GitHub's runner)

| Suite | archives | mods failed | blocks placed / fine | items |
|---|---|---|---|---|
| `mc132tech` (IC2, BuildCraft, Thermal Expansion, MineFactory Reloaded, Logistics Pipes, Forestry, Advanced Machines, Advanced Solar Panels, ComputerCraft, MiscPeripherals, the six Immibis mods) | 15 | 0 | 200 / 195 | 1062 |
| `mc132content` (Mystcraft, Factorization, EnderStorage, Dragon Mounts, Portal Gun, Craftable Creatures, Biomes O' Plenty, Elemental Creepers, CraftTweaker, ...) | 18 | 0 | 94 / 89 | 269 |

The blocks that are not "fine" removed themselves (Mystcraft's unstable block, a portal, Factorization's light in the air, a beam, a disk drive without its tile). What stopped mods before, all of it the layer's:

- Forge 4 had `event/entity/UseHoeEvent` and `client/SkyProvider`; both are the later `player/UseHoeEvent` and `IRenderHandler` (IC2, Twilight Forest, Mystcraft).
- `Configuration` had public maps: `categories` (general, block and item always there) and `generalProperties`, `blockProperties`, `itemProperties`. They are live views, and a plain map a mod puts in becomes a category (Logistics Pipes, the Immibis mods).
- An override whose signature changed got the new letter with its old signature, which 1.4.7 may use for something else (an item's colour became its icon; Forestry's overlay items were no valid class). It keeps a name of its own now, and only the bridge has the new letter. This holds for 1.0 to 1.3.2.
- A jar with a coremod was not asked whether it is 1.3.2 and was hosted as 1.6.4 (CodeChickenCore, EnderStorage).
- `Block.updateMetadataOnPlaced` of 1.3 with the place of the click was never called.
- `Thread.currentThread() instanceof ThreadMinecraftServer`, how IC2 asks whether it is on the server's side, was never true: its machines had no facing and opened no window. It is a question for the effective side now (1.3 to 1.6.4, `v1_6_4/bridge/ServerThreads`).
- `Thread.target`, which Java 19 moved, is found by reflection (Logistics Pipes with ComputerCraft).

The client scenario `ic2132-macerator` plays IC2 with BuildCraft: a generator burns coal, the cable carries the energy, the macerator turns iron ore into two dust, both windows open and take clicks, both
machines face the player, and BuildCraft's oil flows on a floor.

What does not load of the 43 archives on MCArchive has no mod in it: ModLoader, ModLoaderMP, GuiAPI, MOAPI, AudioMod, SinglePlayerCommands, TooManyItems, Forge's own files and libraries, or a jar mod that replaces game classes. Not Enough Items is bridged to JEI by policy.

## Recogniser check

`Mc132CorpusDetectionTest` (`-Pmappings125`, archives in `test-mods-mcarchive/<version>/`): every one of the 37 MCArchive 1.3.2 jars that has enough references is taken as 1.3.2; none of 42 1.2.5 jars and none of 40 1.4.7 jars is (the 1.5.2 and 1.6.4 folders were not available, those tests skip). The rule needs at least 60% of a jar's references to obfuscated game members to resolve in the 1.3.2 table AND a lead of 15 points over the 1.2.5, 1.4.7, 1.5.2 and 1.6.4 shares. The nearest wrong matches score high on 1.3.2 alone (84% for AudioMod 1.2.5, 93% for DivineRPG 1.3.0.4 which is a 1.4.7 jar), because the obfuscation shares many short names; they are rejected by the lead rule since they score about as high or higher in their own version. Jars with too few references (under 15) are taken only with the folder `mods/1.3.2/`, a declared 1.3 / 1.3.2 or `1.3.2` in the file name.

## Limits and next steps

- Sprite sheets go through the 1.4.7 path.
- 1.3.1 has letters of its own (12% of the members agree with 1.3.2's) and is read with a table of its own (`:loader:genMappings131`, same sources) and hosted as 1.3.2: the names decide, a jar with too few goes by its folder (`mods/1.3.1/`), and the report says "Minecraft 1.3.1". 1.3 was a pre-release name and is not covered.
- Base-class edits (jar mods) are dropped and reported, as for 1.2.5; mods that are only base-class edits cannot be hosted.
- The probe results are not yet in `docs/data/mods.json` (dry run); the weekly `probe.yml` step for 1.2.5 can take a second step for 1.3.2 with `tools/compat/fetch_mcarchive_mods.py 1.3.2`.
