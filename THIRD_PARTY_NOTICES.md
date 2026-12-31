# Third-party notices

Legacy Connector is released under the MIT License (`LICENSE`). Some data tables are taken from other MIT-licensed projects. Mod jars and
Minecraft assets are never included.

## Retromod

[Retromod](https://github.com/Bownlux/Retromod), MIT License, Copyright (c) 2026 Bownlux.

| Our file | Taken from | Changes |
|---|---|---|
| `loader/src/main/resources/legacyconnector/resource/vanilla-texture-renames.tsv` | `src/main/resources/retromod/flattening-texture-renames.tsv` | Every row re-checked against the 1.21.1 client jar; `quartz_block_lines` points at `quartz_pillar` (the source's later rename does not exist in 1.21.1); extra rows of our own appended |
| `LegacyResourceConverter.MODEL_RENAMES` (glazed terracotta, redstone dust, fire and wall torch parents) | `model-parent-renames.tsv` | Targets re-checked against the 1.21.1 client jar |
| `OreDictBridge.SPECIAL` (vanilla ore dictionary names such as `chest`, `fenceWood`, `dye`, `gravel`) | `forge-ore-dictionary.tsv` | Only names that map to a tag; every `c:` tag re-checked in NeoForge 21.1 and every `minecraft:` tag in vanilla 1.21.1 |
| `loader/src/main/resources/legacyconnector/resource/vanilla-texture-paths.tsv` (read by `TextureLocations`) | `LegacyTexturePathMappings.java` and `texture-migrations.tsv` | Only rows that apply up to 1.21.1; every row re-checked against the 1.21.1 client jar |
| `loader/.../resource/ItemComponents1201.java`, `Snbt1201.java` (read by `DataConverter1201`) | `resources/ItemStackComponents.java`, `ItemStackDataMigrator.java`, `LegacyItemNbt.java` | Item NBT to data components: the split of an item's keys by owner (Minecraft's or the mod's), the banner pattern table, the attribute modifier mapping and the HideFlags mapping, reduced to the 1.21.1 target and re-checked against the 1.21.1 jars (attribute ids, banner patterns, component names); entity target and loot function rules of `ItemStackDataMigrator`; the SNBT parser and writer are our own code |
| `loader/.../transform/Subscribers1201.java` list of abstract events (`neoforge-abstract-events.tsv`), `loader/.../tools/EventTables1201Tool.java` | `scripts/NeoForgeEventTable.java`, `neoforge-abstract-events.tsv` | Only the idea of writing the abstract event list from the NeoForge jars; the generator is our own code and its output is read from our NeoForge 21.1.258 jars, not copied |
| `loader/src/main/resources/legacyconnector/forward/1.20.1/forge-c-tag-pairs.tsv`, `tools/dev/gen_c_tag_pairs.py` | `forge-convention-tags.tsv` (cross-check only) | Derived from the `#forge:` entries of NeoForge's own `data/c/tags` in the 1.21.1 jars; no row copied |
| `loader/.../transform/mixin1201/ParamAlignment.java`, `HandlerResigner.java`, `InjectionRepair.java` (mixin target proof and handler re-signing of the Forge 1.20.1 translation) | `src/main/java/com/retromod/mixin/AutomaticMixinTranslator.java`, `MixinHandlerResignature.java`, `MixinLocalSlotRepair.java` | Algorithms ported, not pasted: unique ordered-subsequence parameter addition, same-name unique target, handler slot and parameter-annotation shifting, `@Local` survival rules. Re-written against our member index (`mc-members.index.gz`, class tree `mc-hierarchy.tsv.gz`) instead of theirs; none of their mapping or selector-rename tables is used; per-injection removal, report lines, refmap hints and static/instance checks are our own |

Portions of the files above are adapted from Retromod; the licence text of Retromod is:

```
MIT License

Copyright (c) 2026 Bownlux

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## Sinytra Connector

[Sinytra Connector](https://github.com/Sinytra/Connector), MIT License, Copyright (c) Sinytra.

| Our file | Taken from | Changes |
|---|---|---|
| `SideOnlyStripper` (removal of lambda bodies orphaned by side stripping) | `patch/EnvironmentStripperTransformer.java#getMethodLambdas` | Only the idea (collect `lambda$` handles of removed methods); the code is our own, with a fixed point over nested lambdas and a reachability check against the remaining methods |


## RetroMod

[RetroMod](https://github.com/Bownlux/RetroMod) 1.3.1, MIT License, Copyright (c) 2026 Bownlux 

| Our file | Taken from | Changes |
|---|---|---|
| `loader/src/main/resources/legacyconnector/forward/1.20.1/forge-event-renames.tsv`, `forge-fml-renames.tsv` | `retromod/forge-event-renames.json`, `forge-fml-renames.json` | Converted to TSV; every target re-checked against NeoForge 21.1.235 and FML 4.0.45; `RegisterClientReloadListenersEvent` corrected (21.1 has not renamed it yet) |

## TerraBlender

[TerraBlender](https://github.com/Glitchfiend/TerraBlender) 1.21.1-4.1.0.8, GNU Lesser General Public License v3.0, Copyright (c) Glitchfiend.

Not bundled: an optional mod. When it is installed, its public API (`terrablender.api.Regions`) places legacy mod biomes in the overworld. Source and license text: the project page above.

## Mekanism

[Mekanism](https://github.com/mekanism/Mekanism) 10.4, MIT License, Copyright (c) 2017-2024 Aidan C. Brady.

| Our file | Taken from | Changes |
|---|---|---|
| `src/main/java/org/kylebeep/legacyconnector/compat/mekanism/FloatingLong.java` | `mekanism/api/math/FloatingLong.java` | The arithmetic of the 1.20.1 build's energy number, which the 1.21.1 build no longer has, rewritten method by method with the same results |

The licence is the MIT License as printed above, with the copyright line given here.

## Netty (HTTP codec)

[Netty](https://netty.io/) `io.netty:netty-codec-http` 4.1.97.Final, Apache License 2.0, Copyright The Netty Project.

Bundled unmodified as a plain resource of the distributable jar (`META-INF/legacyconnector/libs/`; its manifest names the license,
https://www.apache.org/licenses/LICENSE-2.0; source and the project's NOTICE: https://github.com/netty/netty/tree/netty-4.1.97.Final). Minecraft 1.12.2 to 1.16.5 shipped netty-all, whose HTTP codec mods use; 1.21.1 ships the
other netty modules at the same version without it. The loader hands it to the game only when a legacy mod references `io.netty.handler.codec.http`
and neither the game nor another jar of the pack provides those packages.

## JAXB (javax.xml.bind)

[Jakarta XML Binding](https://github.com/jakartaee/jaxb-api) `jakarta.xml.bind:jakarta.xml.bind-api` 2.3.3 and
[Eclipse Implementation of JAXB](https://github.com/eclipse-ee4j/jaxb-ri) `org.glassfish.jaxb:jaxb-runtime` 2.3.9, `org.glassfish.jaxb:txw2` 2.3.9,
`com.sun.istack:istack-commons-runtime` 3.0.12, Eclipse Distribution License v1.0 (BSD 3-Clause), Copyright (c) Oracle and/or its affiliates.

Bundled as plain resources of the distributable jar (`META-INF/legacyconnector/libs/`, with their `META-INF/LICENSE.md` and `NOTICE.md`). Java 8 had
these classes, Java 11 removed them. The loader hands them to the game, without their module declarations, only when a legacy mod binds XML with
`javax.xml.bind` and neither the game nor another jar of the pack provides those packages.

## Typesafe Config

[Typesafe Config](https://github.com/lightbend/config) `com.typesafe:config` 1.2.1, Apache License 2.0, Copyright (C) 2011-2012 Typesafe Inc.

Bundled unmodified as a plain resource of the distributable jar (`META-INF/legacyconnector/libs/`; license:
https://www.apache.org/licenses/LICENSE-2.0; source: https://github.com/lightbend/config/tree/v1.2.1). Forge 1.12.2 put it on the game class path;
the loader hands it to the game only when a legacy mod uses `com.typesafe.config` (or Akka needs it) and the pack does not already provide it.

## Akka (actor)

[Akka](https://github.com/akka/akka) `com.typesafe.akka:akka-actor_2.11` 2.3.3, Apache License 2.0, Copyright (C) 2009-2014 Typesafe Inc.

Bundled unmodified as a plain resource of the distributable jar (`META-INF/legacyconnector/libs/`; license:
https://www.apache.org/licenses/LICENSE-2.0; source: https://github.com/akka/akka/tree/v2.3.3). Forge 1.12.2 put it on the game class path next
to Scala 2.11; it is loaded with the Scala group, only when a legacy mod uses Scala or `akka` and the pack has no other Scala.

## Apache Commons Codec

[Apache Commons Codec](https://commons.apache.org/proper/commons-codec/) `commons-codec:commons-codec` 1.16.0, Apache License 2.0,
Copyright 2002-2023 The Apache Software Foundation. This product includes software developed at The Apache Software Foundation
(https://www.apache.org/).

Bundled unmodified as a plain resource of the distributable jar (`META-INF/legacyconnector/libs/`, with the library's own `META-INF/LICENSE.txt`
and `META-INF/NOTICE.txt`). Minecraft 1.7.10 / 1.12.2 servers shipped it; the 1.21.1 dedicated server does not, so the loader hands this copy to the
game only where the game and the pack lack `org.apache.commons.codec` and a legacy mod uses it.
