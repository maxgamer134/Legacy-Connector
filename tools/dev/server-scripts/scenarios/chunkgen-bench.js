// Chunk generation benchmark (tools/dev/chunkgen-bench.sh, which prepends lib.js). Two kinds of phases, run one after the other:
//  - "gen" for each level in bench.dims: loads a fresh square of chunks with a region ticket far from spawn (no player), waits until every
//    chunk in it is FULL and logs
//      CHUNKBENCH <level> chunks=<n> secs=<wall> cps=<chunks per second> ticks=<n> meanMspt=<..> p99Mspt=<..> maxMspt=<..> biomes=<id=chunks,...>
//  - "walk" (bench.walk seconds, 0 = none) in each level of bench.walkDims: a player is teleported into fresh land (teleportSecs: how long
//    that blocks the server thread, NeoForge loads an entity's chunk synchronously when it moves: the /tp, portal and respawn case), then
//    flies in a straight line at up to bench.walkSpeed blocks per second, as a player exploring does. Like a client, which does not move
//    into chunks the server has not sent, it moves on only while the chunk 2 ahead of it is loaded; blocks= is how far it got (the
//    generation keeping up), and the tick times show what the generation costs the server thread meanwhile:
//      CHUNKWALK <level> secs=<..> teleportSecs=<..> blocks=<..> waitedTicks=<..> ticks=<n> meanMspt=<..> p99Mspt=<..> maxMspt=<..> over50=<ticks over 50 ms> missingNear=<mean>/<max>
// MSPT is the server thread's own time per tick (MinecraftServer tick times): a worker that makes the server thread wait shows as long ticks.
// System properties: bench.dims (comma separated level ids; default: overworld and every legacy mod dimension; "none" for no gen phase),
// bench.radius (ticket radius, default 6: 13x13 chunks), bench.timeout (seconds per level, default 240), bench.offset (block distance of
// each phase from 0,0, default 20000), bench.hop (ticks between 1000-block teleports during the walk, 0 = none: hops= meanHopSecs=
// maxHopSecs= on the CHUNKWALK line), bench.walk (seconds, default 0), bench.walkSpeed (blocks per second, default 10), bench.walkDims
// (default minecraft:overworld).
if (typeof B === "undefined") {
  B = {};
  var Sys = Java.type("java.lang.System");
  var RL = Java.type("net.minecraft.resources.ResourceLocation");
  var RK = Java.type("net.minecraft.resources.ResourceKey");
  var Reg = Java.type("net.minecraft.core.registries.Registries");
  B.radius = parseInt(Sys.getProperty("bench.radius", "6"));
  B.timeout = parseInt(Sys.getProperty("bench.timeout", "240"));
  B.offset = parseInt(Sys.getProperty("bench.offset", "20000"));
  B.walk = parseInt(Sys.getProperty("bench.walk", "0"));
  B.walkSpeed = parseFloat(Sys.getProperty("bench.walkSpeed", "10"));
  B.hop = parseInt(Sys.getProperty("bench.hop", "0"));
  B.phases = [];
  var byName = function (n) { return server.getLevel(RK.create(Reg.DIMENSION, RL.parse(n.trim()))); };
  var want = Sys.getProperty("bench.dims", "");
  if (want == "none") {
  } else if (want) {
    want.split(",").forEach(function (n) {
      var lvl = byName(n);
      if (lvl != null) B.phases.push({ kind: "gen", level: lvl }); else log.info("CHUNKBENCH skip " + n + " (no such level)");
    });
  } else {
    B.phases.push({ kind: "gen", level: server.overworld() });
    var it = server.getAllLevels().iterator();
    // every legacy mod dimension (legacyconnector:dim/<id> or a configured name such as lotr:middle_earth) and a replaced End
    var LCG = Java.type("org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator");
    while (it.hasNext()) {
      var l = it.next();
      if (l != server.overworld() && (LCG.class.isInstance(l.getChunkSource().getGenerator()) || l.dimension().location().getNamespace() == "legacyconnector")) B.phases.push({ kind: "gen", level: l });
    }
  }
  if (B.walk > 0) {
    Sys.getProperty("bench.walkDims", "minecraft:overworld").split(",").forEach(function (n) {
      var lvl = byName(n);
      if (lvl != null) B.phases.push({ kind: "walk", level: lvl }); else log.info("CHUNKWALK skip " + n + " (no such level)");
    });
  }
  B.i = -1; B.cur = null; B.results = [];
  log.info("CHUNKBENCH start: " + B.phases.length + " phase(s), radius " + B.radius + ", walk " + B.walk + " s");
}
function benchLastMspt() {
  try {
    var times = server.getTickTimesNanos();
    return times[(server.getTickCount() + times.length - 1) % times.length] / 1e6;
  } catch (e) { return -1; }
}
function benchStats(c) {
  var a = c.mspt.slice().sort(function (x, y) { return x - y; });
  var n = a.length, sum = 0, over = 0;
  for (var i = 0; i < n; i++) { sum += a[i]; if (a[i] > 50) over++; }
  var p99 = n ? a[Math.min(n - 1, Math.floor(n * 0.99))] : 0;
  return "ticks=" + n + " meanMspt=" + (n ? (sum / n).toFixed(1) : "0") + " p99Mspt=" + p99.toFixed(0) + " maxMspt=" + (n ? a[n - 1].toFixed(0) : "0") + " over50=" + over;
}
(function () {
  var Sys = Java.type("java.lang.System");
  var now = Sys.nanoTime();
  var TT = Java.type("net.minecraft.server.level.TicketType");
  var CP = Java.type("net.minecraft.world.level.ChunkPos");
  if (B.cur != null) {
    var c = B.cur;
    if (c.started) c.mspt.push(benchLastMspt());
    c.started = true;
    var secs = (now - c.start) / 1e9;
    var cs = c.level.getChunkSource();
    if (c.kind == "gen") {
      var r = B.radius, full = 0;
      for (var dx = -r; dx <= r; dx++) for (var dz = -r; dz <= r; dz++) if (cs.getChunkNow(c.pos.x + dx, c.pos.z + dz) != null) full++;
      var total = (2 * r + 1) * (2 * r + 1);
      if (full >= total || secs > B.timeout) {
        // the biomes the square got (chunk centres at sea level): shows a dimension that lost its own biomes
        var biomes = {};
        for (var bx2 = -r; bx2 <= r; bx2++) for (var bz2 = -r; bz2 <= r; bz2++) {
          var ch = cs.getChunkNow(c.pos.x + bx2, c.pos.z + bz2);
          if (ch == null) continue;
          var h = ch.getNoiseBiome(2, 16, 2);
          var k = h.unwrapKey().isPresent() ? String(h.unwrapKey().get().location()) : "?";
          biomes[k] = (biomes[k] || 0) + 1;
        }
        var bl = Object.keys(biomes).sort(function (a, b) { return biomes[b] - biomes[a]; }).slice(0, 8).map(function (k) { return k + "=" + biomes[k]; }).join(",");
        cs.removeRegionTicket(TT.FORCED, c.pos, r, c.pos);
        var line = "CHUNKBENCH " + c.level.dimension().location() + " chunks=" + full + "/" + total + " secs=" + secs.toFixed(1)
            + " cps=" + (full / secs).toFixed(2) + " " + benchStats(c) + (full < total ? " TIMEOUT" : "") + " biomes=" + bl;
        log.info(line);
        B.results.push(line);
        B.cur = null;
      }
      return;
    }
    // hop (bench.hop ticks, stress): every that many ticks the player teleports 1000 blocks on, into fresh land, as /tp hopping does
    if (B.hop > 0 && c.ticks > 0 && c.ticks % B.hop == 0) {
      var h0 = Java.type("java.lang.System").nanoTime();
      c.z0 += 1000;
      c.player.teleportTo(c.level, c.x, c.y, c.z0, -90.0, 0.0);
      var hs = (Java.type("java.lang.System").nanoTime() - h0) / 1e9;
      c.hops++; c.hopSum += hs; if (hs > c.hopMax) c.hopMax = hs;
    }
    c.ticks++;
    // walk: move the player along +x, flying at a fixed height, never onto a chunk that is not loaded yet (a client cannot either)
    var want = c.x + B.walkSpeed / 20.0;
    if (cs.getChunkNow((Math.floor(want) >> 4) + 2, Math.floor(c.z0) >> 4) != null) c.x = want; else c.waited++;
    c.player.teleportTo(c.level, c.x, c.y, c.z0, -90.0, 0.0);
    cs.move(c.player); // the player's chunk tickets follow it (ServerPlayer.doTick does this; this player's connection is not ticked)
    var x = c.x;
    var px = Math.floor(x) >> 4, pz = Math.floor(c.z0) >> 4, missing = 0;
    for (var dx2 = -4; dx2 <= 4; dx2++) for (var dz2 = -4; dz2 <= 4; dz2++) if (cs.getChunkNow(px + dx2, pz + dz2) == null) missing++;
    c.missSum += missing; c.missN++; if (missing > c.missMax) c.missMax = missing;
    if (secs > B.walk) {
      var line2 = "CHUNKWALK " + c.level.dimension().location() + " secs=" + secs.toFixed(1) + " teleportSecs=" + c.teleportSecs.toFixed(1)
          + " blocks=" + Math.round(x - c.x0) + " waitedTicks=" + c.waited + " " + benchStats(c)
          + " missingNear=" + (c.missSum / Math.max(1, c.missN)).toFixed(1) + "/" + c.missMax
          + (B.hop > 0 ? " hops=" + c.hops + " meanHopSecs=" + (c.hopSum / Math.max(1, c.hops)).toFixed(2) + " maxHopSecs=" + c.hopMax.toFixed(2) : "");
      log.info(line2);
      B.results.push(line2);
      try { c.player.connection.disconnect(Java.type("net.minecraft.network.chat.Component").literal("bench done")); } catch (e) { log.info("CHUNKWALK disconnect: " + e); }
      B.cur = null;
    }
    return;
  }
  B.i++;
  if (B.i >= B.phases.length) {
    if (!B.done) {
      B.done = true;
      log.info("CHUNKBENCH done\n" + B.results.join("\n"));
      server.halt(false);
    }
    return;
  }
  var ph = B.phases[B.i];
  var level = ph.level;
  var ang = B.i * 2.399963; // golden angle: every phase gets its own direction (fresh chunks)
  var bx = Math.round(Math.cos(ang) * B.offset), bz = Math.round(Math.sin(ang) * B.offset);
  if (ph.kind == "gen") {
    var pos = new CP(bx >> 4, bz >> 4);
    level.getChunkSource().addRegionTicket(TT.FORCED, pos, B.radius, pos);
    B.cur = { kind: "gen", level: level, pos: pos, start: now, mspt: [] };
    log.info("CHUNKBENCH begin " + level.dimension().location() + " at chunk " + pos.x + "," + pos.z);
  } else {
    var sp = realPlayer("ChunkWalker");
    var GT = Java.type("net.minecraft.world.level.GameType");
    sp.setGameMode(GT.CREATIVE);
    sp.getAbilities().flying = true;
    sp.onUpdateAbilities();
    var y = 140;
    var t0 = Java.type("java.lang.System").nanoTime();
    sp.teleportTo(level, bx + 0.5, y, bz + 0.5, -90.0, 0.0); // synchronous: loads (generates) the chunk there
    var t1 = Java.type("java.lang.System").nanoTime();
    level.getChunkSource().move(sp);
    B.cur = { kind: "walk", level: level, player: sp, x0: bx + 0.5, x: bx + 0.5, z0: bz + 0.5, y: y, start: t1, mspt: [], missSum: 0, missN: 0, missMax: 0,
      waited: 0, teleportSecs: (t1 - t0) / 1e9, ticks: 0, hops: 0, hopSum: 0, hopMax: 0 };
    log.info("CHUNKWALK begin " + level.dimension().location() + " at " + bx + "," + bz + " speed " + B.walkSpeed);
  }
})();
