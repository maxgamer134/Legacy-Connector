# Legacy Connector documentation

Legacy Connector runs unmodified legacy Forge mods (1.4.x, 1.5.x, 1.6.x, 1.7.x, 1.12.x, 1.20.1 and Beta 1.7.3; 1.2.x is alpha; see [Versions in between](In-Between-Versions.md)) on NeoForge 1.21.1 by translating them at load time. This is the
technical documentation; the [README](../../README.md) has installation and the status overview, and the
[compatibility site](https://kylebeep.github.io/Legacy-Connector/) lists how each mod works.

## Pages

| Page | What |
|---|---|
| [Architecture](Architecture.md) | Loader, shim, synthesized API, runtime; the legacy loader behaviour that is reproduced |
| [Coremods](Coremods.md) | Legacy coremods that patch Minecraft itself: how their hooks are recorded and replayed, what works, what cannot, how to add a place |
| [Cache and Redistribution](Cache-and-Redistribution.md) | What the translation cache contains, the provenance watermark, why translated jars are not loaded from mods/ |
| [Bridges](Bridges.md) | Outdated dependencies replaced by modern mods, and every engine bridge with its state |
| [Library candidates](Library-Candidates.md) | Modern libraries that could replace hand-rolled code |
| [Behaviour changes](Behaviour-Changes.md) | What changed in behaviour and data between the versions old mods were written for and 1.21.1, and what the layer does about each |
| [World generation](World-Generation.md) | Biomes, world types, structures, fluids and input |
| [Versions in between](In-Between-Versions.md) | Mods for releases such as 1.12.1, 1.16.4 or 1.19.4: what happens with them and how well they fit |
| [Original worlds](Original-Worlds.md) | Converting a world saved by 1.7.10 to 1.12.2 Forge |
| [Save format](Save-Format.md) | The number of what Legacy Connector itself saves in a world, and how older and newer worlds are treated |
| [Mod dimensions](Mod-Dimensions.md) | Dimensions registered by legacy mods, runtime dimensions, mixed 1.7.10/1.12.2 packs |
| [Name mappings](Name-Mappings.md) | Readable names for numbered dimensions, biomes and unreadable block/item ids; the resolved table |
| [Entities](Entities.md) | Entity hosts, AI, attributes, renderers and models |
| [Rendering](Rendering.md) | Textures, block models, tile entity renderers, item renderers |
| [Resource packs](Resource-Packs.md) | Which namespace, folders and blockstate names a resource pack for a legacy mod uses |
| [Minecraft 1.20.2 to 1.20.6](Legacy-1.20.2-to-1.20.6-Estimate.md) | Forge and NeoForge mods made only for these releases (alpha) |
| [Fabric 1.20.1](Fabric-1.20.1.md) | Fabric mods of 1.20.1, translated for Sinytra Connector (on by default; about 30 mods start in automatic tests, nobody has played with them yet) |
| [Fabric 1.19.2](Fabric-1.19.2-Estimate.md) | The same for Fabric mods of 1.19.2: design and first tables (on by default, few mods tried) |
| [Fabric 1.18.2](Fabric-1.18.2.md) | The same for Fabric mods of 1.18.2 (on by default; a first small set loads on a test server) |
| [Fabric 1.16.5](Fabric-1.16.5.md) | The same for Fabric mods of 1.16.5 (on by default; a first set of six mods loads on a test server and in a test client) |
| [Create and Sable](Create-and-Sable.md) | Legacy blocks on Create contraptions and Aeronautics/Sable ships |
| [Recipes](Recipes.md) | Changing legacy recipes with data packs, KubeJS and MineTweaker |
| [KubeJS scripts](KubeJS-Scripts.md) | Scripts of 1.14 to 1.20.1 packs on KubeJS for 1.21.1, unedited |
| [Configuration](Configuration.md) | `config/legacyconnector.properties` |
| [Diagnostic switches](Diagnostic-Switches.md) | Every `-Dlegacyconnector.*` system property: type, default, what it does (generated from the code) |
| [Diagnostics](Diagnostics.md) | Runtime ledgers (swallowed failures, stub and miss census, world generation and render audits), the in-game probe, the triage script |
| [Performance](Performance.md) | Measured memory, frame rate and startup cost |
| [Diagnostics](Diagnostics.md) | What the report files, the bug report bundle and the offline probe tell you: the translation-time audit (overrides the layer never calls, fields nobody updates, stubs, reflection misses), how to read it, how to extend it |
| [Troubleshooting](Troubleshooting.md) | Start-up failures (Mixin modules, file names, missing dependencies), join failures such as "length wider than 21-bit", measuring join payload sizes |
| [Compatibility and status](Compatibility-and-Status.md) | Status per legacy version, known issues, reading the report |
| [Development](Development.md) | Building, testing, project layout |
| [Mixin audit](Mixin-Audit.md) | Every mixin of the layer checked against the performance mods (Sodium, FerriteCore, ModernFix, C2ME...): rules for new mixins |
| [Gameplay test log](Gameplay-Test-Log.md) | What has been exercised in a real client, per version |
| [Addon API](Addon-API.md) | Writing addons for legacy mods |
| [Version estimates and plans](Version-Estimates-and-Plans.md) | Index of the per-version estimates, corpus measurements, the version roadmap, host upgrade notes and planning pages |
