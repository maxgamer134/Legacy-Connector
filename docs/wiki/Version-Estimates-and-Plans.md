# Version estimates and plans

Estimates, corpus measurements and planning pages per legacy version and host version. Back to [Home](Home.md).

| Page | What |
|---|---|
| [1.20.2 to 1.20.6](Legacy-1.20.2-to-1.20.6-Estimate.md) | Forge and NeoForge mods of the releases after 1.20.1: measured delta, design, what does not work yet |
| [Legacy 1.20.1 estimate](Legacy-1.20.1-Estimate.md) | Effort, approach options and risks for supporting 1.20.1 Forge (and Sinytra) mods |
| [Fabric 1.20.1 estimate](Fabric-1.20.1-Estimate.md) | Which Fabric mods of 1.20.1 to 1.16.5 no other build covers, and what they need of Fabric API, libraries and Minecraft |
| [Fabric 1.19.2 design and state](Fabric-1.19.2-Estimate.md) | How a Fabric 1.19.2 mod takes the 1.19.2 stage and the Fabric 1.20.1 lane, names, Fabric API differences, offline results |
| [Fabric 1.18.2 design and state](Fabric-1.18.2.md) | What a Fabric 1.18.2 mod adds to that, the measured Fabric API delta, libraries |
| [Fabric 1.16.5 design and state](Fabric-1.16.5.md) | The same for Fabric 1.16.5: what its mods use of the old Fabric API, what stays open and for how many mods |
| [Legacy 1.20.1 ATM 9 run](Legacy-1.20.1-ATM9-Run.md) | Offline link probe of the 506-jar All the Mods 9 pack (2026-11-07): counts, top blockers, abandoned versus native |
| [Legacy 1.20.1 ATM 9 targets](Legacy-1.20.1-ATM9-Targets.md) | The pack's mods without an official NeoForge 1.21.1 build, by exact version, with what they need |
| [Legacy 1.20.1 failure classes](Legacy-1.20.1-Failure-Classes.md) | Why the 231 failing ATM 9 jars fail: native builds, soft links, dependency APIs, a fairer rating, next tasks |
| [Legacy 1.20.1 preflight analyzer](Legacy-1.20.1-Preflight-Analyzer.md) | Offline preflight analyzer for Forge 1.20.1 jars: what is tested, what still needs a real jar, what is not its job; the diary of November 2026 |
| [Legacy 1.20.1 client events](Legacy-1.20.1-Client-Events.md) | Every Forge 47 client event against NeoForge 1.21.1: mapping, member changes, open items |
| [Legacy 1.20.1 fork porting notes](Legacy-1.20.1-Fork-Porting-Notes.md) | A contributor's independent 1.20.1 pipeline notes: scoped adapters, verifiers, pilot results |
| [Legacy 1.20.1 corpus](Legacy-1.20.1-Corpus.md) | Measured gap report of 140 real Forge 1.20.1 jars (72 abandoned content mods): ranked unresolved symbols, mixins, cheap/medium/heavy, order of work |
| [Legacy 1.19.2](Legacy-1.19.2.md) | 1.19.2 mods (alpha, started): recognition, forward stage C on the 1.20.1 pipeline, the stage 1 tables, link numbers on ATM 8 |
| [Legacy 1.19.2 estimate](Legacy-1.19.2-Estimate.md) | Scoping (2026-11-16): 451 Forge 1.19.2 jars through the 1.20.1 pipeline, what is rename and what is new API, staged plan and effort |
| [Legacy 1.18.2](Legacy-1.18.2.md) | 1.18.2 mods (alpha, started): recognition, forward stage B on the 1.19.2 and 1.20.1 pipeline, the adapters, link numbers and server runs on ATM 7 |
| [Legacy 1.18.2 estimate](Legacy-1.18.2-Estimate.md) | Scoping (2026-11-24): 446 Forge 1.18.2 jars through the 1.20.1 pipeline, the 1.18.2 to 1.19.2 delta by symbol, the Forge 40 to 43 API break, staged plan and effort |
| [Legacy 1.16.5 estimate](Legacy-1.16.5-Estimate.md) | Scoping (2026-11-24): 442 Forge 1.16.5 jars brought to Mojang names and walked along 1.16.5 to 1.20.1, Java 8 / old mixin / coremod issues, staged plan and effort |
| [Version roadmap](Version-Roadmap.md) | Which versions come when, and why |
| [Host 1.21.4 estimate](Host-1.21.4-Estimate.md) | Measured symbol diff of the runtime against NeoForge 21.4 / 21.5 / 21.8 / 21.11: counts per subsystem, worst symbols, effort |
| [Host version upgrades](Host-Version-Upgrades.md) | Preparing for NeoForge/Minecraft 1.21.2+ hosts: where the layer touches the host, what changed, effort per area, isolation steps done |
| [Code health review](Code-Health-Review.md) | What is sound, what to refactor, and the four designs to replace (2026-11-22) |
| [Work plan](Work-Plan.md) | How the work is organised: defect classes, automated verification, generic features, who does what |
| [Plan for 1.19.2, 1.18.2, 1.16.5](Legacy-1.16-1.19-Plan.md) | Where each supported version stands, and the staged design for the next three Forge versions |
| [Legacy 1.6.4 estimate](Legacy-1.6.4-Estimate.md) | Effort and approach for a 1.6.4 layer on top of the 1.7.10 shim |
| [Legacy 1.6.4 corpus](Legacy-1.6.4-Corpus.md) | Measured API usage of 43 real 1.6.4 mods (numeric ids, old packets, renamed classes) |
| [Legacy b1.7.3](Legacy-b1.7.3.md) | Beta 1.7.3 ModLoader / Forge 1.0 mods: status, how jars are deobfuscated and linked, plan |
| [Legacy 1.11.2 estimate](Legacy-1.11.2-Estimate.md) | Mapping and API delta of 1.11.2 against the 1.12.2 shim, jar recognition, effort and risks |
| [Legacy 1.10.2](Legacy-1.10.2.md) | 1.10.2 mods (alpha): the empty-stack rule, the held-stack hooks, the tables on top of 1.11.2, results, limits |
| [Legacy 1.11.2](Legacy-1.11.2.md) | 1.11.2 mods (alpha): how they are hosted, what the forward layer translates, test results, limits, what 1.10.2 adds |
| [Legacy 1.2.5](Legacy-1.2.5.md) | 1.2.5 ModLoader / early Forge mods (alpha): mappings (Calamus + Feather), host layer decision, stages, server test results |
| [Legacy 1.2.5 corpus](Legacy-1.2.5-Corpus.md) | Measured API usage of 91 real 1.2.5 archives (obfuscated names, ModLoader, ModLoaderMP, Forge 3.x) |
| [Legacy 1.4.7 estimate](Legacy-1.4.7-Estimate.md) | Effort and approach for a 1.4.7 layer (obfuscated names, ModLoader, sprite sheets) over the 1.5.2/1.6.4 layers |
| [Legacy 1.4.7 corpus](Legacy-1.4.7-Corpus.md) | Measured API usage of 65 real 1.4.7 mods (notch names, sprite sheets, ModLoader, numeric ids) |
| [Legacy 1.5.2 estimate](Legacy-1.5.2-Estimate.md) | Effort and measured state of a 1.5.2 layer (a delta over the 1.6.4 one) |
| [Legacy 1.5.2 corpus](Legacy-1.5.2-Corpus.md) | Measured API usage of 67 real 1.5.2 mod files (EntityLiving split, string textures, zips) |
