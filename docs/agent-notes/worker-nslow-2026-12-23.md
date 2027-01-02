# Worker nslow, 2026-12-23: a single-player server that gets slower (#659)

Done: `ServerLagLog` names mods, layer code and what grew (`ServerLoad`); 1.12.2 `World.weatherEffects` forgets the dead. No cause of the slowdown proved.

Measured from the log (nightly 712; the warnings are 300 ticks apart at 20 ticks a second, and milliseconds per tick behind is 50 in each of them):
73 to 85 ms per tick until 23:02, 118 to 223 ms from 23:03 to 23:08, 85 ms after the view distance went from 12 to 4 at 23:09:02.

Read and not a cause by themselves: despawning and mob caps of hosted 1.7.10 and 1.12.2 mobs. The mod's `despawnEntity`/`canDespawn` decide, then the
game's own rule; a host has the category of its spawn entry (or of its class) and counts against that cap, and a persistent mob is left out of the count
as in the old game.

## Server checks owed

```checks
check: nslow-tf2-fisk
jar: 1.12.2 C:/Users/Kyleb/IdeaProjects/Legacy-Connector/test-mods-issues/184/jars/TF2-Stuff-Reloaded-1.12.2-1.7.3a.jar
jar: 1.7.10 C:/Users/Kyleb/IdeaProjects/Legacy-Connector/test-mods-audit/1.7.10/FiskHeroes-1.7.10-2.4.0.jar
expect: mods_failed == 0
reject-log: (VerifyError|NoClassDefFoundError|NoSuchMethodError)
control-log: Loading \d+ legacy mod
```

The report itself needs a player and a slow server: in a world started with `-Dlegacyconnector.serverLagMs=200`, wait 30 s, summon a few hundred mobs. Expected in
`latest.log` and under "Slow server" in `logs/legacyconnector-report.txt`: "by mod", "in the layer", and per level "N (M) entities".

## Second round: measurements (branch nslow2)

Scenarios for GitHub's runners (Fisk and Ripples are pinned; TF2 Stuff 1.12.2 is not on Modrinth): `slow659-fisk-rotp slow659-fisk slow659-rotp slow659-nospawn`.
On a machine with the TF2 jar also `slow659-all slow659-tf2`. Each takes ten minutes of game time; "grew" fails the run and is a measurement, not a defect of the
scenario. Read `ms per tick` beside `entities` and `types`: growth with entities and not in `slow659-nospawn` is spawning; growth at equal entities is not.

TF2's `natural` flag: a mercenary despawns only when it is natural, and the mod sets that only on a mob that was GIVEN pack data, so the first of each pack stays for good. The original
order (SpecialSpawn, onInitialSpawn, data handed on in the pack) gives the same, so that is the mod's own rule and not the layer's. The layer's packs were 1 to 3 (the spawn
entry) where 1.12.2 made 1 to 4 tries, so a larger share of the mercenaries was a first one: with every try a success 50% instead of 40%. Fixed for all hosted mobs (`core/SpawnPacks`).

`perf.weakStackViews1122` is gone since the third round: the views are fields of their stacks.

## Third round: TF2 Stuff by reading (branch nslow3)

Nothing was measured. Server: its searches are many (each mercenary asks for living entities within 20 to 60 blocks about every 6 ticks without a target,
every hostile mob gets two more target tasks) but of the same order in 1.12.2. Ours also looked up every item and block entity in the box for classes with no instance; now it
does not. By estimate that was a fraction of a millisecond per tick and does NOT explain 75 to 223 ms. No static collection of TF2 grows in play, it loads no chunks; the only
thing our layer kept longer was the item stack view (now a field of its stack). The falling blocks of the four runs keep their number over
1200 ticks, twice what one lives when ticked, so they stand in chunks that do not tick; `ServerLoadLog` now prints that number ("39 still").

Then the tester's spark profile came (nightly 718, render thread, 120 s, 68 entities of which 52 slimes). It measures three causes:
- `LiveStacks1122` 29% of the render thread: TF2's HUD handler asks for the held stack for every HUD element, its render layers and client tick for every
  slot of every mercenary; each read took a lock shared with the server thread, compared the tag, and every tick threw all stacks away and made them anew. Rewritten.
- Full collections: 2444 MB for the game, 2.2 GB in use, one of 1.4 s about every 19 s (7.6% of the time). The server's median tick is 8.5 ms: it falls behind
  through these, not through tick cost. `HeapWatch` names the case now. That is also the best explanation of 75 to 223 ms, but that session has no memory data.
- Fisk's beams about 26%: another worker's topic (#151).
How much of the lock was waiting for the server thread is not known: the sampler puts waiting and work on the same line.

Also found by reading: with Sodium, Embeddium or Entity Culling (the tester has two of them) every 1.12.2 mob in range was drawn, also behind the player.
`WorldLastDepth` (new on 2026-12-23, perhaps not in the tester's build) cost four depth copies a frame with any `RenderWorldLastEvent` handler.

For GitHub: `entityview1122-behind` (new: 40 mobs behind the player with Sodium, `E: 0/4x`), `portalmod1165-view-sodium` and `botania1144-world-last` (the depth code moved), the
`slow659-*` four again (types now say how many stand still). Only a player sees: a beam behind translucent blocks in 1.7.10/1.12.2 (its first frame after a pause is drawn against the real depth),
a mod's large mobs at the edge of the screen with Sodium (#110).
Also only seen by a player: a gun's ammo display on the right side (Techguns), a drawn bow, an item's own inventory GUI (backpack) that keeps what is put in, armour and hand items of mobs.
