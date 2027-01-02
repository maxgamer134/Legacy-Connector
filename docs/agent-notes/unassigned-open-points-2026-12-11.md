---
name: unassigned-open-points-2026-12-11
description: Open issue points that no worker had on its queue on 2026-12-11 (evening) = the next worker queues
metadata:
  node_type: memory
  type: project
  originSessionId: 2a5d077b-2159-488b-ae24-fb96e4ec3e7d
  modified: 2026-12-11T20:41:09.124Z
---

Snapshot of 2026-12-11 (evening), requested by the user: known open points on open GitHub issues that were on NO worker's queue. Built from the "Still open" lists drafted that day; check each issue's latest comments before assigning, points may have been fixed or closed since.

**Need the headless game client (rendering / visuals)**
- #103 Legends Mod 8.6.2: spinning Symbiote model, generator's flickering red pillar, Iron Man suits drawing with the player, flight animations flashing, suits on armor stands look like leather. Jar missing.
- #105 Traincraft: uneven track brightness.
- #114 HBM's NTM: most models fail to load; radiation does not work; bombs other than the MIRV.
- #132 / #151 Fisk's Superheroes: pale Iron Man blade (no original to compare), HeroPack textures (pack files missing). Off-hand items are a known limit, not a defect.
- #158: scanner report shows as blank paper.
- #252 Betweenlands: caving rope light draws as a plain model.
- #268 MineFactory Reloaded: conveyor item pose.
- #327 Xycraft 1.4.7: tank retextures the blocks under it; Fabricator redstone setting.
- #370 LOTRMod: sky rendering and z-fighting in its dimension.
- #397 PortalGun 7.1.0: second portal, travelling through a pair, firing by real mouse click (untested).
- #403 Lightsabers: one half of the double Sith coffin still empty (blades/pose are queued with client worker B).

**Behaviour (mostly server-checkable)**
- #128 Portal Gun 4.0.0-beta-6 (1.7.10): no item sounds, turret not reacting, items duplicating when broken, portal jank. No jar yet.
- #143 Ars Magica 2: compendium creation animation, "unlocking the secrets of the arcane", ender boots gravity inversion.
- #178 / #184 TF2 Stuff Reloaded: boss names and models, Australium not spawning, contracts button, weapons not firing or glitching.
- #183 Electroblob's Wizardry: spells in the wand and arcane workbench, spell name on screen, unwanted darkening.
- #191 low TPS and missing mob sounds (needs a spark profile from the reporter).
- #293 Thermal Expansion: 1.7.10 inventory flicker, Augment screen, state loss; 1.12.2 back-to-front Florbs, dark fluid buckets, furnace smelting after reload.
- #308 Mystcraft: new age possibly created on every entry of one book, black squares in custom skies, lag looking down.
- #311 Thermal: JEI recipe lookup for Creosote and Resin backwards and incomplete; ground and special ore tags not rechecked.
- #336 Galacticraft 1.12.2: Shift/Space controls, third-person landing camera, Moon footprints.
- #382 Forestry 1.4.7: cursor stack count not going down while dragging over slots.
- #383 Thermal: Jade not showing items, search bar behaviour (needs reporter's versions).
- #124 Roguelike Dungeons: about 10 of 114 chests still empty on the reporter's seed.

**Probably not ours / not reproduced (decide or close)**
- #340 TFC-Florae, #381 Cavern II: judged the mods' own behaviour, not yet commented as such.
- #489 Alex's Caves: Cacophony cannot link to the native 1.21.1 Alex's Caves port.
- #177 pre-generation log spam, #307 End structures at y=0: not reproduced.

**Only untested on our side (no known defect)**
#78, #133, #134, #135, #136, #150, #168, #282, #295, #309, #320, #325, #328, #378, #396, #470, #482, #484, #488, #496, #503.

**Assigned at the time (so not in this list):** #483, #303, #233, #75, #107 (1.20.1/TC worker); #245, #337, #344, #504, #505, #324, #323 (server worker); #342, #289/#345, #89, #125 (1.12.2 client worker); #147, #112, #388, #247, #403, #312/#310 (second client worker). See [[worker-run-setup]] for how to queue them.
