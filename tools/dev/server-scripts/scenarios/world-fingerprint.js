// Writes down what a fresh world holds, for two runs with one seed to be compared (tools/dev/verify/world_compare.py; suites with `# fresh-world: yes`).
// In the overworld and in up to three dimensions of legacy mods: 21x21 chunks, 300 chunks from 0,0, all asked for at once as a player's view does, each
// finished (FULL) but not ticking, so nothing grows, flows or spawns in them. Then a file fingerprint/<n>.txt in the game folder:
//   area <dim> <centre chunk> <radius> | chunk <dim> <x,z> <block>=<count> ... <hash> | start <dim> <x,z> <structure> <bounding box> |
//   piece <dim> <x,z> <structure> <piece> <bounding box> | done
// The hash is of every block's place and state and of the places of the tile entities.
// No new chunk for 120 s: WORLD FINGERPRINT STUCK with the state of the chunks that wait; the dimension's finished chunks are written all the same.
// LC_FINGERPRINT_PLAYER=1: a player arrives in the middle instead and sees 10 chunks far, 17x17 of them are written down: the way a player's view makes a mod's
// dimension, in the order the old game had (PopulationOrder; without a player there is no order). The world stands still meanwhile, only chunks are made.
// LC_FINGERPRINT_VILLAGE=1: the overworld's area lies around the village nearest to 0,0, and each of its buildings is a line (piece).
// LC_FINGERPRINT_RETURN=1 (without a player): each area is left until its chunks are saved and unloaded, then asked for again and compared with what stood there:
//   WORLD RETURN <dim>: the same | WORLD RETURN CHANGED <dim>: ... | WORLD RETURN NOT UNLOADED <dim>. A second launch with the same world compares its first look
//   with fingerprint/1.txt: WORLD REOPENED <dim>: the same | WORLD REOPENED CHANGED <dim>: ...
// LC_FINGERPRINT_NETHER=1: the Nether too, after the overworld. LC_FINGERPRINT_MORE=1: two more lines per chunk, the biome of every 4x4x4 cell and the kinds of tile
//   entities:  biomes <dim> <x,z> <biome>=<cells> ... <hash> | tiles <dim> <x,z> <type>=<count> ...
// The server stops when everything is written. Starts once the self tests have let go of the world.
if (typeof WF === "undefined") {
  var Sys = Java.type("java.lang.System"), TT = Java.type("net.minecraft.server.level.TicketType"), CP = Java.type("net.minecraft.world.level.ChunkPos");
  var Files = Java.type("java.nio.file.Files"), Paths = Java.type("java.nio.file.Paths"), BLOCKS = Java.type("net.minecraft.core.registries.BuiltInRegistries").BLOCK;
  var STRUCTURES = Java.type("net.minecraft.core.registries.Registries").STRUCTURE;
  var Arrays = Java.type("java.util.Arrays"), STATES = Java.type("net.minecraft.world.level.block.Block").BLOCK_STATE_REGISTRY;
  var STRATEGY = Java.type("net.minecraft.world.level.chunk.PalettedContainer$Strategy").SECTION_STATES, Jigsaw = Java.type("net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece");
  WF = { levels: null, i: -1, cur: null, lines: [], done: false, CENTRE: 300, x: 300, z: 300, RADIUS: 10, MAX_DIMS: 3, WAIT: 120 };
  WF.player = Sys.getenv("LC_FINGERPRINT_PLAYER") == "1";
  WF.village = Sys.getenv("LC_FINGERPRINT_VILLAGE") == "1";
  WF.back = Sys.getenv("LC_FINGERPRINT_RETURN") == "1" && !WF.player;
  WF.nether = Sys.getenv("LC_FINGERPRINT_NETHER") == "1";
  WF.more = Sys.getenv("LC_FINGERPRINT_MORE") == "1";
  if (WF.player) WF.RADIUS = 8;
  WF.arrive = function (level) {
    if (WF.watcher == null) {
      WF.watcher = realPlayer("watcher");
      WF.watcher.setGameMode(Java.type("net.minecraft.world.level.GameType").SPECTATOR);
      server.getPlayerList().setViewDistance(10);
      server.tickRateManager().setFrozen(true);
    }
    WF.watcher.teleportTo(level, WF.x * 16 + 8.5, 200, WF.z * 16 + 8.5, 0, 0);
    // within one dimension a client's next step tells the chunk map where the player is; this one has no client
    level.getChunkSource().move(WF.watcher);
  };
  WF.name = function (level) { return String(level.dimension().location()); };
  WF.pick = function () {
    var old = Java.type("org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator").class;
    var newer = Java.type("org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyChunkGenerator1122").class;
    var mods = [];
    for (var it = server.getAllLevels().iterator(); it.hasNext();) {
      var level = it.next(), generator = level.getChunkSource().getGenerator();
      if (level != server.overworld() && (old.isInstance(generator) || newer.isInstance(generator))) mods.push(level);
    }
    mods.sort(function (a, b) { return WF.name(a) < WF.name(b) ? -1 : 1; });
    var own = [server.overworld()], nether = WF.nether ? server.getLevel(Java.type("net.minecraft.world.level.Level").NETHER) : null;
    if (nether != null) own.push(nether);
    return own.concat(mods.slice(0, WF.MAX_DIMS));
  };
  WF.each = function (action) {
    for (var dx = -WF.RADIUS; dx <= WF.RADIUS; dx++) for (var dz = -WF.RADIUS; dz <= WF.RADIUS; dz++) action(WF.x + dx, WF.z + dz);
  };
  /** The middle of a level's area: 300,300, or the nearest village of the overworld. */
  WF.place = function (level) {
    WF.x = WF.z = WF.CENTRE;
    if (!WF.village || level != server.overworld()) return;
    var at = level.findNearestMapStructure(Java.type("net.minecraft.tags.StructureTags").VILLAGE, new (Java.type("net.minecraft.core.BlockPos"))(0, 64, 0), 100, false);
    if (at == null) return log.error("WORLD FINGERPRINT STUCK {}: no village within 100 regions", WF.name(level));
    WF.x = at.getX() >> 4; WF.z = at.getZ() >> 4;
  };
  WF.ask = function (source) { WF.each(function (x, z) { var p = new CP(x, z); source.addRegionTicket(TT.FORCED, p, 0, p); }); };
  WF.leave = function (source) { WF.each(function (x, z) { var p = new CP(x, z); source.removeRegionTicket(TT.FORCED, p, 0, p); }); };
  /** The lines of the first list the second does not have, short. */
  WF.other = function (a, b) {
    var has = {}, out = [];
    b.forEach(function (l) { has[l] = true; });
    a.forEach(function (l) { if (!has[l]) out.push(l); });
    return out;
  };
  WF.judge = function (what, name, before, after) {
    var lost = WF.other(before, after), now = WF.other(after, before);
    if (!lost.length && !now.length) return log.info("WORLD {} {}: the same, {} lines", what, name, String(after.length));
    log.error("WORLD {} CHANGED {}: {} lines were other before, {} now", what, name, String(lost.length), String(now.length));
    for (var i = 0; i < Math.min(6, Math.max(lost.length, now.length)); i++) log.error("  before {} | now {}", (lost[i] || "-").replace(/\t/g, " "), (now[i] || "-").replace(/\t/g, " "));
  };
  WF.tiles = function (chunk) {
    var at = [];
    for (var it = chunk.getBlockEntitiesPos().iterator(); it.hasNext();) at.push(String(it.next().asLong()));
    return "/" + at.length + "/" + Java.type("java.util.Objects").hashCode(at.sort().join(","));
  };
  WF.text = function (counts) { return Object.keys(counts).sort().map(function (id) { return id + "=" + counts[id]; }).join(" "); };
  WF.moreLines = function (chunk, sections, at) {
    var biomes = {}, places = new (Java.type("java.util.ArrayList"))(), kinds = {}, names = Java.type("net.minecraft.core.registries.BuiltInRegistries").BLOCK_ENTITY_TYPE;
    for (var i = 0; i < sections.length; i++) for (var n = 0; n < 64; n++) {
      var id = String(sections[i].getNoiseBiome(n & 3, n >> 2 & 3, n >> 4).unwrapKey().get().location());
      biomes[id] = (biomes[id] || 0) + 1;
      places.add(id);
    }
    for (var it = chunk.getBlockEntities().values().iterator(); it.hasNext();) {
      var kind = String(names.getKey(it.next().getType()));
      kinds[kind] = (kinds[kind] || 0) + 1;
    }
    WF.lines.push("biomes\t" + at + WF.text(biomes) + "\t" + places.hashCode());
    WF.lines.push("tiles\t" + at + WF.text(kinds));
  };
  WF.write = function (level, x, z, chunk) {
    var counts = {}, hash = 1, sections = chunk.getSections(), at = WF.name(level) + "\t" + x + "," + z + "\t";
    for (var i = 0; i < sections.length; i++) {
      if (sections[i].hasOnlyAir()) continue;
      sections[i].getStates().count(function (state, n) {
        if (state.isAir()) return;
        var id = String(BLOCKS.getKey(state.getBlock()));
        counts[id] = (counts[id] || 0) + n;
      });
      // the game's own packing for the save: the states in the order they first come, whatever order the palette in memory has
      var packed = sections[i].getStates().pack(STATES, STRATEGY), states = packed.paletteEntries(), text = i + ":";
      for (var s = 0; s < states.size(); s++) text += states.get(s) + ";";
      hash = Arrays.hashCode(Java.to([hash, text, packed.storage().isPresent() ? String(Arrays.hashCode(packed.storage().get().toArray())) : "-"], "java.lang.Object[]"));
    }
    WF.lines.push("chunk\t" + at + Object.keys(counts).sort().map(function (id) { return id + "=" + counts[id]; }).join(" ") + "\t" + hash + WF.tiles(chunk));
    if (WF.more) WF.moreLines(chunk, sections, at);
    var registry = server.registryAccess().registryOrThrow(STRUCTURES), starts = [];
    for (var it = chunk.getAllStarts().entrySet().iterator(); it.hasNext();) {
      var e = it.next(), b = e.getValue().isValid() ? e.getValue().getBoundingBox() : null;
      if (b != null) starts.push("start\t" + at + registry.getKey(e.getKey()) + "\t" + [b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()].join(","));
      if (b == null || !WF.village || level != server.overworld()) continue;
      for (var p = e.getValue().getPieces().iterator(); p.hasNext();) {
        var piece = p.next(), box = piece.getBoundingBox(), what = piece instanceof Jigsaw ? piece.getElement() + " " + piece.getRotation() : piece.getClass().getName();
        starts.push("piece\t" + at + registry.getKey(e.getKey()) + "\t" + String(what).replace(/@[0-9a-f]+/g, "") + "\t" + [box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()].join(","));
      }
    }
    WF.lines = WF.lines.concat(starts.sort());
  };
  WF.finish = function () {
    var c = WF.cur, missing = [], from = WF.lines.length;
    if (WF.back) c.chunks = [];
    WF.each(function (x, z) {
      var chunk = c.source.getChunkNow(x, z);
      if (c.chunks && chunk != null) c.chunks.push(chunk);
      if (chunk != null) return WF.write(c.level, x, z, chunk);
      var state = "?";
      try { state = String(c.source.getChunkDebugData(new CP(x, z))).replace(/\s+/g, " "); } catch (e) { }
      missing.push(x + "," + z + " " + state);
    });
    if (!WF.player) WF.leave(c.source);
    var looked = WF.lines.slice(from);
    if (c.before) {  // back again: the second look is compared, not written
      WF.lines.length = from;
      var kept = c.chunks.filter(function (k) { return c.old.indexOf(k) >= 0; }).length;
      if (kept) log.error("WORLD RETURN NOT UNLOADED {}: {} chunks are the ones from before", WF.name(c.level), String(kept));
      if (!missing.length) WF.judge("RETURN", WF.name(c.level), c.before, looked);
    }
    if (missing.length) log.error("WORLD FINGERPRINT STUCK {}: no new chunk for {} s, {} missing: {}", WF.name(c.level), WF.WAIT, missing.length, missing.slice(0, 12).join("; "));
    log.info("WORLD FINGERPRINT {}: {} chunks in {} s, longest wait for the next chunk {} s", WF.name(c.level), c.full, ((Sys.nanoTime() - c.start) / 1e9).toFixed(1), c.longest.toFixed(1));
    if (WF.back && !c.before && !missing.length) {
      var first = Paths.get("fingerprint").resolve("1.txt"), name = "\t" + WF.name(c.level) + "\t";
      if (Files.exists(first)) WF.judge("REOPENED", WF.name(c.level), Java.from(Files.readAllLines(first)).filter(function (l) { return l.indexOf(name) > 0 && l.indexOf("area") != 0; }), looked);
      WF.cur = { level: c.level, source: c.source, before: looked, old: c.chunks, away: 0, start: Sys.nanoTime(), last: Sys.nanoTime(), full: 0, longest: 0 };
      return;
    }
    WF.cur = null;
  };
}
(function () {
  if (WF.done) {
    if (tick >= 700 && !server.isStopped() && !WF.stopped) { WF.stopped = true; server.halt(false); }
    return;
  }
  if (WF.levels == null) {
    if (tick < 40 || server.tickRateManager().isFrozen() && tick < 6000) return;  // a self test holds the world still
    WF.levels = WF.pick();
    log.info("WORLD FINGERPRINT of {} with seed {}", WF.levels.map(WF.name).join(", "), String(server.overworld().getSeed()));
  }
  if (WF.cur == null) {
    if (++WF.i < WF.levels.length) {
      var level = WF.levels[WF.i], source = level.getChunkSource();
      WF.place(level);
      WF.lines.push("area\t" + WF.name(level) + "\t" + WF.x + "," + WF.z + "\t" + WF.RADIUS);
      if (WF.player) WF.arrive(level);
      else WF.ask(source);
      WF.cur = { level: level, source: source, start: Sys.nanoTime(), last: Sys.nanoTime(), full: 0, longest: 0 };
      return;
    }
    var folder = Paths.get("fingerprint"), n = 1;
    Files.createDirectories(folder);
    while (Files.exists(folder.resolve(n + ".txt"))) n++;
    Files.writeString(folder.resolve(n + ".txt"), WF.lines.join("\n") + "\ndone\n");
    log.info("WORLD FINGERPRINT DONE: fingerprint/{}.txt", String(n));
    WF.done = true;
    return;
  }
  var c = WF.cur, full = 0, now = Sys.nanoTime();
  if (c.away != null) {
    // unloaded: no chunk of the area is there, and 100 ticks for those on their way to the disk
    var there = 0;
    WF.each(function (x, z) { if (c.source.getChunkNow(x, z) != null) there++; });
    c.away = there ? 0 : c.away + 1;
    if (c.away < 100 && (now - c.start) / 1e9 < WF.WAIT) return;
    delete c.away;
    c.start = c.last = now;
    WF.ask(c.source);
    return;
  }
  WF.each(function (x, z) { if (c.source.getChunkNow(x, z) != null) full++; });
  var waited = (now - c.last) / 1e9;
  if (full != c.full) { c.full = full; c.last = now; c.longest = Math.max(c.longest, waited); }
  if (full == (2 * WF.RADIUS + 1) * (2 * WF.RADIUS + 1) || waited > WF.WAIT && c.last != now) WF.finish();
})();
