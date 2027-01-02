# Issue queue 2026-12-12

Every known open defect on the 96 open issues, grouped into worker queues. Built from each issue's last maintainer "Still open" list plus
the reporter comments after it. Marks: [running] a worker has it, [queued] next free worker, [reporter] waiting on the reporter, [no-fix] judged
not the layer's defect (comment, do not work on). Keep the marks current. Workers: gate and test once per ~10 fixes, not per fix; commit per fix.
Mods needed for testing may be downloaded from any source (owner, 2026-12-12); jars go to `test-mods-issues/<issue>/` in the main checkout.

## A [running] 1.20.1 load crashes
- #483 Tinkers' Construct: client crash, soft-linked `SpriteSources.register(String, Codec)`.
- #479 Prehistoric Fauna: `ExceptionInInitializerError`.
- #519 Alex's Caves 2.0.2 (Forge 1.20.1) with native Citadel does not load (#488, #489 depend on it).

## B [running] 1.20.1 crashes
- #517 / #509 Brutality: world creation crashes, existing worlds ask for safe mode.
- #513 Botania 1.20.1: error during mod loading.
- #486 ShinColle-kai: pathfinding NPE (`ShipAmphibiousNodeEvaluator.level`), invisible GeckoLib models, blurred settings GUI.

## C [running] OreSpawn
- #516 every numbered point of the report (water creature placement, frog flood, ...).

## D [running] 1.12.2 client (headless client A)
- #518 Better Combat Rebirth: sweep sheet, attack-indicator bars, third point of the report.
- #501 Sync: legacy `MouseEvent` for plain mouse movement; held item glass; destruction fragments.
- #470 Botania 1.12.2: pylons missing, Gaia Guardian shader.

## E [running] recipes and ores
- #311 Thermal 1.12.2: Arboreal Extractor not shown for Sap/Resin, Steam should link to the dynamo augment.
- #327 Xycraft 1.4.7: stone and deepslate ore variants look the same (JEI and world).
- #323 Railcraft 1.4.7 / #324 IC2 1.7.10: server-checkable leftovers.

## F [running] client (headless client B)
- #184 / #178 TF2 Stuff Reloaded: only the flamethrower fires, fire too dark, accessories misplaced on heads, MvM, boss names and models, contracts button, Australium.
- #183 Electroblob's Wizardry: spells not shown on the wand in the arcane workbench, some spells draw wrong, wand shrinks when casting, advancements display, Apply button, darkening.
- #151 / #132 Fisk's Superheroes: speedster speed only goes down, flight camera shake, arms clip through suit sleeves, projectiles invisible, mini suits lack models and textures, interface (point 6), pale Iron Man blade, HeroPack textures.

## G [running] Thermal and IC2 behaviour (server)
- #293 Thermal 1.7.10: inventory flicker, Augment screen, state loss. 1.12.2: back-to-front Florbs, dark fluid buckets, furnace smelting after reload.
- #233 IC2 Classic 1.12.2: unticked points of the earlier list, boats sitting low in the water.
- #504 IC2 1.12.2 without BuildCraft fails in the last load step.
- #383 Thermal: Jade not showing items, search bar.
- #342 GTCE: JEI on machines with fluid slots.

## H [running] 1.20.1 leftovers
- #511 Roundabout: Pehkui 3.8.2 fails to start, 20 mixin classes skipped.
- #320 Wither Storm: potion cloud rendering, the fight, Sodium.
- #303 Thermal Dynamics 1.20.1: ghost blocks when breaking ducts, servos and filters.
- #309 GeckoLib ClassCircularityError with JujutsuCraft: confirm fixed or fix.
- #482, #484, #494, #497: only untested; run each on a server and fix what the log shows.

## I [worker finished 2026-12-12: #403, #128 fixes merged; #337, #144 no defect found; #143 open, needs a client] 1.7.10 behaviour
- #143 Ars Magica 2: ender boots client half, "unlocking the secrets of the arcane", compendium text and creation animation.
- #128 Portal Gun 1.7.10: item sounds, portal jank, items duplicating when broken.
- #403 Advanced Lightsabers: one half of the double Sith coffin empty; two-handed pose (mod's coremod hook into ModelBiped not applied).
- #337 AVP: mob AI, facehugger grabbing xenomorphs.
- #144 Thaumcraft: natural spawning of rarer aura node types.
- #245 LOTR: axe throw, juice mug, poison bottle (untested).
- #112 ProjectE: points left open in the last comment.

## J [worker finished 2026-12-12: #323 collision merged; #310, #328 no defect found; #325 hill castles ok; #312 and the #323 model open, need a client] pre-1.7.10
- #312 RedPower 1.2.5: microblock and cover visuals and names, pick block, dark insulated wire icons.
- #310 RedPower 1.4.7: windmill turning only after a storm. (Pick block on covers is wrong in native 1.4.7 too: no-fix.)
- #323 Railcraft 1.4.7: Metal Post model and bounding box.
- #328 IC2 1.4.7: cable sound and texture.
- #325 Witches and more 1.6.4: castles in hills, mountains, snow.
- #382 Forestry 1.4.7, #248 TE 1.4.7, #388 Sun's Son: confirm on a server what can be confirmed.

## K [code worker finished 2026-12-12 (#103, sky fog merged); the no-cause points are with the client-diagnosis worker, session c] 1.7.10 rendering
- #103 Legends: spinning Symbiote model, generator's flickering red pillar, Iron Man suits drawing with the player, flight animations flashing, suits on armor stands look like leather.
- #105 Traincraft: uneven track brightness.
- #370 LOTR: sky rendering and z-fighting in its dimension.
- #308 Mystcraft: black squares in custom skies, lag looking straight down.
- #268 MFR: conveyor item pose, golden outline.
- #324 IC2: geothermal generator flicker, charge pad texture, dynamite and machine explosions.
- #147 HuajiAge: white square on thrown items.

## L [running, with worker D; #114 radiation and bombs, #289/#345, #295 with worker G] 1.12.2 rendering
- #114 HBM NTM: most models fail to load, radiation, bombs other than the MIRV.
- #89 Chisel: connected textures (CTM bridge).
- #125 Thaumcraft 6: points still open in the issue.
- #158: scanner report shows as blank paper.
- #252 / #316 Betweenlands: caving rope light, sky inside the rift, pebble pile in water.
- #247 Prehistoric Nature: blue plane under water.
- #397 PortalGun 7.1.0: second portal, travelling through a pair, firing by real click.
- #336 Galacticraft: Shift/Space controls, third-person landing camera, Moon footprints.
- #138 RedstoneControl: signal probe item invisible, other listed blocks.
- #289 / #345 Candy World: remaining points, mob spawn biome.
- #295 CustomOreGen: config screen options (low priority).

## Waiting on the reporter [reporter]
#191 (spark profile), #177 (log lines), #307 (mod list, log), #150, #168, #282, #315, #375, #378, #393, #394, #405, #407, #464, #465, #466, #473,
#485, #491, #492, #496, #505, #107, #133, #338, #344.

## Not the layer's defect [no-fix]
- #340 TFC-Florae patches an older TerraFirmaCraft; #381 Cavern II keeps its own 0-256 height.
- #489 Cacophony against the native Alex's Caves port: the two mods mismatch; depends on #519 for the Forge build.

## Worker changes during the day (2026-12-12)
The first workers on queues D, E, F, G and C's added queue stalled or handed back early; replaced by fresh workers:
- 1.12.2 rendering (queue D leftovers #470 + queue L + #501 point 5): new worker, headless client A, notes `docs/agent-notes/worker-l-2026-12-12.md`.
- Pre-1.7.10 (queue J): new worker, notes `worker-j-2026-12-12.md`.
- 1.7.10 behaviour (queue I: #143, #128, #403, #337, #144): new worker.
- Server leftovers of G (#233, #114 radiation/bombs, #293 1.12.2, #289/#345, #342, #383, #324 explosions, #295): new worker, notes `worker-g2-2026-12-12.md`.
- #184/#178, #183, #151/#132: new worker, headless client B, notes `worker-f2-2026-12-12.md`.
- 1.7.10 rendering (queue K + #128 portal rendering): new worker, code only, no client, notes `worker-k-2026-12-12.md`.
Owner rules added: headless runs only at the very end of a queue, one run with all the queue's mods; gate once per ~10 fixes.
Done: #504 (fixed, server-run), #311 (no layer defect, commented).

- Later on 2026-12-12: two feature workers started: generic player-class-swap coremod support (#336, replaces the Galacticraft compat class) and legacy shader programs (GLSL 120 translator, real programs; #470, #316, #114).
- #517 (Terramity guidebook recipe and seven advancements, Patchouli component) added to the 1.20.1 leftovers worker on the owner's request.

## Evening run (2026-12-12, after the afternoon workers were stopped at about 16:06)
All committed worker work was merged (master 911b4b2e4). New since the afternoon: #520 Aquatic Abyss (new issue), reporter retests on #513 (softlock on the
loading screen), #324 (only the "Better than Iron" achievement left), #370 (z-fighting below y=62/63, clouds follow FOV), #112 (reporter confirms the fix).
Seven workers [running]:
- n1 1.20.1 crashes: #513, #517/#509, #486 (notes `worker-n1-2026-12-12.md`).
- n2 1.20.1 leftovers: owed server run of #483/#479/#519, then #511, #303, #320, #309 (`worker-n2-2026-12-12.md`).
- n3 1.7.10 behaviour: #520, #324 achievement, #516 points 10 and 3 (`worker-n3-2026-12-12.md`).
- 1.7.10 rendering, code only: #370, #103, #308, #105, #268, #147 (`worker-k-2026-12-12.md`).
- Legacy shader programs + 1.12.2 rendering, client A: shader leftovers and the GL check (#470, #316/#252, #114), then queue L, #518, #501.
- Client B: #184/#178, #183, #151/#132 (`worker-f2-2026-12-12.md`).
- Coremod improvements: leftovers of the player swap and coremod gaps workers (`worker-coremod-gaps-2026-12-12.md`).
Not assigned tonight: server leftovers of queue G (#293 1.12.2, #233, #383, #342, #289/#345, #295), #143, #312 and the #323 model (need a client), #245.
