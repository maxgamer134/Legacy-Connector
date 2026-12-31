// Old generators beside each other: what they make in 256 places of plain stone, each place's four chunks in the same order, all places at once.
var CFG = Java.type("org.kylebeep.legacyconnector.core.LegacyConfig").class.getDeclaredMethod("values"); CFG.setAccessible(true);
var SBS = { runs: {}, futures: [], round: 0, kept: null };
SBS.TT = Java.type("net.minecraft.server.level.TicketType"); SBS.CP = Java.type("net.minecraft.world.level.ChunkPos");
SBS.ST = Java.type("net.minecraft.world.level.chunk.status.ChunkStatus"); SBS.PLAN = Java.type("org.kylebeep.legacyconnector.core.worldgen.GenerationPlan");
SBS.GENS = ["mekanism.common.world.GenHandler", "com.blakebr0.mysticalagriculture.world.OreGeneration", "blusunrize.immersiveengineering.common.world.IEWorldGen"];
SBS.field = function (n) { var f = SBS.PLAN.class.getDeclaredField(n); f.setAccessible(true); return f.get(null); };
SBS.on = function (f) { return server.submit(new (Java.type("java.util.function.Supplier"))({ get: function () { try { return f(server.overworld()); } catch (e) { return "error: " + e; } } })).get(); };
SBS.known = function () { var r = SBS.field("ROWS"); return SBS.GENS.map(function (g) { var v = r.get(g + " generate"); return v === null ? "unknown" : v[2]; }).join(" "); };
SBS.parallel = function (yes) { CFG.invoke(null).setProperty("worldgen.parallelLegacyGeneration", yes ? "true" : "false"); return "parallel " + Java.type("org.kylebeep.legacyconnector.core.LegacyConfig").parallelLegacyGeneration(); };
SBS.seed = function (n) { Java.type("java.lang.System").setProperty("legacyconnector.shotSeed", String(n)); return "seed " + n; };
SBS.places = function () { var out = []; for (var i = 0; i < 256; i++) out.push([290 + 4 * (i % 16), 290 + 4 * (i >> 4)]); return out; };
SBS.begin = function () { SBS.round = 0; SBS.futures = []; SBS.read = null; SBS.arrivedAt = -1; return "begun"; };
/** One of the four chunks of every place at a time: an old generator builds in 2 by 2 chunks, when the last of the four stands. */
SBS.next = function () {
  var i = SBS.round, chunks = SBS.places().map(function (c) { return [c[0] + (i & 1), c[1] + (i >> 1)]; });
  var held = SBS.on(function (l) { chunks.forEach(function (c) { var p = new SBS.CP(c[0], c[1]); l.getChunkSource().addRegionTicket(SBS.TT.FORCED, p, 33 - Java.type("net.minecraft.server.level.ChunkLevel").byStatus(SBS.ST.FEATURES), p); }); return "held"; });
  if (held != "held") return held;
  SBS.futures = chunks.map(function (c) { return server.overworld().getChunkSource().getChunkFuture(c[0], c[1], SBS.ST.FEATURES, true); });
  SBS.round++;
  return "";
};
SBS.done = function () { var n = 0; SBS.futures.forEach(function (f) { if (f.isDone()) n++; }); return n; };
SBS.go = function () {
  var t = Date.now();
  while (Date.now() - t < 8000) {
    var n = SBS.done();
    if (SBS.kept !== null && SBS.round == 4 && n >= 40) { SBS.field("ROWS").putAll(SBS.kept); SBS.kept = null; SBS.arrivedAt = n; }
    if (n == SBS.futures.length) {
      for (var i = 0; i < n; i++) if (!SBS.futures[i].get().isSuccess()) return "not made: " + SBS.futures[i].get();
      if (SBS.round == 4) return "made all";
      var e = SBS.next(); if (e != "") return e;
    }
    Java.type("java.lang.Thread").sleep(5);
  }
  return "round " + SBS.round + ", " + SBS.done() + " of 256";
};
/** Nothing is known of the old generators, as in a pack's first start; the answers come back while the generators run. */
SBS.forget = function () { var rows = SBS.field("ROWS"); SBS.kept = new (Java.type("java.util.HashMap"))(rows); rows.clear(); SBS.field("PLANS").clear(); return "forgotten " + SBS.known(); };
SBS.arrived = function () { return SBS.arrivedAt >= 40 && SBS.arrivedAt < 250 ? "arrived in the middle" : "arrived at " + SBS.arrivedAt; };
/** Every block that is not the plain land, and every tile entity's saved data, of the 4 by 4 chunks around each place: some places a call. */
SBS.dump = function (name) { var t = Date.now(), a = ""; while (Date.now() - t < 8000 && a != "read all" && a.indexOf("error") != 0) a = SBS.part(name); return a; };
SBS.part = function (name) {
  if (SBS.read === null) { SBS.read = 0; SBS.runs[name] = {}; }
  var B = Java.type("net.minecraft.world.level.block.Blocks"), stone = B.STONE.defaultBlockState(), air = B.AIR.defaultBlockState(), run = SBS.runs[name];
  var fail = SBS.on(function (l) {
    var names = new (Java.type("java.util.IdentityHashMap"))(), min = l.getMinBuildHeight(), P = Java.type("java.util.function.Predicate");
    var odd = function (p) { return new P({ test: function (b) { return b !== p; } }); }, notStone = odd(stone), notAir = odd(air);
    SBS.places().slice(SBS.read, SBS.read + 4).forEach(function (c) { for (var cx = c[0] - 1; cx < c[0] + 3; cx++) for (var cz = c[1] - 1; cz < c[1] + 3; cz++) {
      var chunk = l.getChunk(cx, cz, SBS.ST.EMPTY, true), sections = chunk.getSections();
      chunk.getBlockEntitiesPos().forEach(function (p) { run[p.getX() + "," + p.getY() + "," + p.getZ() + " tile"] = String(chunk.getBlockEntityNbtForSaving(p, l.registryAccess())); });
      for (var i = 0; i < sections.length; i++) {
        var s = sections[i], bottom = min + i * 16, plain = bottom < 64 ? stone : air;
        if (!s.maybeHas(bottom < 64 ? notStone : notAir)) continue;
        for (var y = 0; y < 16; y++) for (var x = 0; x < 16; x++) for (var z = 0; z < 16; z++) {
          var b = s.getBlockState(x, y, z);
          if (b === plain) continue;
          var t = names.get(b); if (t === null) { t = String(b).replace(/^Block\{|\}/g, ""); names.put(b, t); }
          run[(cx * 16 + x) + "," + (bottom + y) + "," + (cz * 16 + z)] = t;
        }
      }
    } });
    return "";
  });
  if (fail != "") return fail;
  SBS.read += 4;
  if (SBS.read < 256) return "read " + SBS.read;
  var out = [], kinds = {};
  for (var k in run) { out.push(k + "\t" + run[k]); var o = / tile$/.test(k) ? "tile entities" : run[k].split(":")[0]; kinds[o] = (kinds[o] || 0) + 1; }
  Java.type("java.nio.file.Files").writeString(Java.type("java.nio.file.Path").of("side-by-side-" + name + ".tsv"), out.sort().join("\n"));
  var m = SBS.PLAN.class.getDeclaredMethod("counts"); m.setAccessible(true); var counts = m.invoke(null);
  SBS.said = "land " + name + ": at once " + SBS.GENS.map(function (g) { var c = counts.get(g); return c === null ? "0" : String(c).split("/")[1]; }).join(" ") + "; calls/most " + SBS.GENS.map(function (g) { return counts.get(g); }).join(" ") + "; blocks " + JSON.stringify(kinds) + "; seed " + server.overworld().getSeed();
  return "read all";
};
SBS.say = function () { return SBS.said; };
/** The land the start before this one wrote down. */
SBS.earlier = function (name) { var run = {}; Java.type("java.nio.file.Files").readAllLines(Java.type("java.nio.file.Path").of("side-by-side-" + name + ".tsv")).forEach(function (l) { var i = l.indexOf("\t"); run[l.substring(0, i)] = l.substring(i + 1); }); SBS.runs[name] = run; return "earlier " + Object.keys(run).length; };
SBS.differ = function (a, b) {
  var A = SBS.runs[a], B = SBS.runs[b], out = [], k;
  for (k in A) if (A[k] !== B[k]) out.push(k + " " + A[k] + " | " + (B[k] || "plain"));
  for (k in B) if (!(k in A)) out.push(k + " plain | " + B[k]);
  return "differ " + a + " " + b + ": " + out.length + " of " + Object.keys(A).length + " " + out.slice(0, 6).join("; ");
};
"loaded";
