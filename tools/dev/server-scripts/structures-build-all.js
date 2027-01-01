// Builds every structure the game itself does not have once, for -PserverDevScript (copy this file into an empty directory first: the script is
// renamed when it has run). Structures a mod put in the minecraft namespace are asked too. A structure is asked in the first level that has one of its
// biomes, at up to 12 random places inside those biomes (a mod's own chunk check often refuses any other biome); the first valid start is written into
// the world, chunk by chunk, as /place does.
// When those places are refused, the structure's own placement is asked: every chunk its structure set allows, in rings around the places found, with the
// world's seed and its biomes only, for up to 4 s (a mod can keep one chunk of 256 for itself, and choose the structure there by the biome or by chance).
// When its placement has no valid chunk there either, every chunk around the places is asked the same way (a structure can want its biome for many chunks
// around, which few chunks of a small biome have); the line then says that the chunk is off its placement.
// Several runs: "structures-built.txt" in the script's directory lists what earlier runs built, which is left out; what they never asked comes first, what
// they asked without success last. So a pack with more structures than the time limit allows is finished by running it again with the same directory
// (copy the script into it again). Delete the file to ask everything, for instance after a code change.
// Logs "STRUCTURES: <id>: built, N pieces, M of K chunks in <level>" / "no start (N places in its biomes refused)" / "no biome (...)" / "EMPTY" /
// "FAILED: <error>" and a total per namespace. Stops after 90 s.
var Registries = Java.type("net.minecraft.core.registries.Registries");
var ChunkPos = Java.type("net.minecraft.world.level.ChunkPos");
var BoundingBox = Java.type("net.minecraft.world.level.levelgen.structure.BoundingBox");
var Builtin = Java.type("net.minecraft.world.level.levelgen.structure.BuiltinStructures");
var Random = Java.type("net.minecraft.util.RandomSource");
var Predicate = Java.type("java.util.function.Predicate");
var vanilla = {}, fields = Builtin.class.getFields();
for (var f = 0; f < fields.length; f++) {
  var known = fields[f].get(null);
  if (known instanceof Java.type("net.minecraft.resources.ResourceKey")) vanilla["" + known.location()] = true;
}
var levels = [], all = server.getAllLevels().iterator();
while (all.hasNext()) levels.push(all.next());
var any = new Predicate({ test: function (b) { return true; } });
var Files = Java.type("java.nio.file.Files"), Option = Java.type("java.nio.file.StandardOpenOption");
var dir = Java.type("java.lang.System").getProperty("legacyconnector.serverDevScript");
var memory = dir ? Java.type("java.nio.file.Path").of(dir, "structures-built.txt") : null, earlier = {}, skipped = 0;
if (memory != null && Files.exists(memory)) Files.readAllLines(memory).forEach(function (line) {
  var tab = line.indexOf("\t");
  if (tab > 0 && earlier[line.substring(0, tab)] != "built") earlier[line.substring(0, tab)] = line.substring(tab + 1);
});
function remember(id, result) {
  if (memory != null) Files.writeString(memory, id + "\t" + result + "\n", Option.CREATE, Option.APPEND);
}
// the first valid start in a chunk the structure's sets allow, nearest ring first around each centre (chunk positions); null when none in the time
// everyChunk: the placement is not asked
function byPlacement(structure, level, allowed, centres, everyChunk) {
  var source = level.getChunkSource(), state = source.getGeneratorState(), gen = source.getGenerator(), placements = [], until = Date.now() + 4000;
  server.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).forEach(function (set) {
    if (set.structures().stream().anyMatch(new Predicate({ test: function (entry) { return entry.structure().value() == structure; } }))) placements.push(set.placement());
  });
  if (placements.length == 0 && !everyChunk) return { start: null, asked: -1 };
  var asked = 0;
  for (var r = 0; r < 96; r++) for (var c = 0; c < centres.length; c++) for (var x = -r; x <= r; x++) for (var z = -r; z <= r; z += Math.abs(x) == r || r == 0 ? 1 : 2 * r) {
    if (Date.now() > until) return { start: null, asked: asked };
    var cx = centres[c].x + x, cz = centres[c].z + z, open = !!everyChunk;
    for (var p = 0; p < placements.length && !open; p++) open = placements[p].isStructureChunk(state, cx, cz);
    if (!open) continue;
    asked++;
    var start = structure.generate(server.registryAccess(), gen, gen.getBiomeSource(), source.randomState(), level.getStructureManager(), level.getSeed(), new ChunkPos(cx, cz), 0, level, allowed);
    if (start.isValid()) return { start: start, asked: asked };
  }
  return { start: null, asked: asked };
}
var queue = [[], []], entries = server.registryAccess().registryOrThrow(Registries.STRUCTURE).entrySet().iterator();
while (entries.hasNext()) {
  var one = entries.next(), id = "" + one.getKey().location();
  if (vanilla[id]) continue;
  if (earlier[id] == "built") skipped++;
  else queue[earlier[id] ? 1 : 0].push(one);
}
queue = queue[0].concat(queue[1]);
var began = Date.now(), per = {}, n = 0, left = 0;
for (var q = 0; q < queue.length; q++) {
  var e = queue[q], loc = e.getKey().location(), ns = "" + loc.getNamespace();
  if (Date.now() - began > 90000) { left++; continue; }
  if (!per[ns]) per[ns] = { built: 0, "no start": 0, "no biome": 0, EMPTY: 0, FAILED: 0 };
  var result = "no start", detail = "";
  try {
    var biomes = e.getValue().biomes(), level = null;
    var allowed = (function (set) { return new Predicate({ test: function (b) { return set.contains(b); } }); })(biomes);
    for (var l = 0; l < levels.length && level == null; l++) {
      if (levels[l].getChunkSource().getGenerator().getBiomeSource().possibleBiomes().stream().anyMatch(allowed)) level = levels[l];
    }
    if (level == null) {
      result = "no biome";
      detail = " (its list of " + biomes.size() + " biomes has none a level generates)";
    }
    var asked = 0, centres = [], own = "";
    for (var t = 0; t < 13 && result == "no start"; t++) {
      var source = level.getChunkSource(), gen = source.getGenerator(), start = null;
      if (t == 12) {
        if (centres.length == 0) break;
        var tried = byPlacement(e.getValue(), level, allowed, centres.slice(0, 4));
        own = tried.asked < 0 ? "; it is in no structure set" : ", and so are " + tried.asked + " chunks of its own placement";
        if (tried.start != null) own = ", at a chunk of its own placement (" + tried.asked + " asked)";
        else {
          tried = byPlacement(e.getValue(), level, allowed, centres.slice(0, 4), true);
          own = tried.start == null ? own + ", and " + tried.asked + " chunks around" : ", at a chunk off its placement (" + tried.asked + " asked)";
          if (tried.start == null) break;
        }
        start = tried.start;
      }
      if (start == null) {
      // a random place of its biomes at sea level near a spot of its own (wider after a miss)
      var found = gen.getBiomeSource().findBiomeHorizontal(16 * (200 + 40 * n), gen.getSeaLevel(), 16 * (200 + 40 * t), t < 4 ? 1200 : 4800, t < 4 ? 8 : 32,
          allowed, Random.create(31 * n + t), false, source.randomState().sampler());
      if (found == null) {
        if (t >= 5 && asked == 0) t = 11; // its biome is nowhere near: nothing to ask around
        continue;
      }
      asked++;
      var pos = new ChunkPos(found.getFirst());
      centres.push(pos);
      start = e.getValue().generate(server.registryAccess(), gen, gen.getBiomeSource(), source.randomState(), level.getStructureManager(), level.getSeed() + t, pos, 0, level, any);
      if (!start.isValid()) continue;
      }
      var pieces = start.getPieces().size(), box = start.getBoundingBox(), chunks = 0, total = 0;
      if (pieces == 0) { result = "EMPTY"; break; }
      for (var cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) for (var cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
        total++;
        if (chunks >= 16) continue; // enough of a big one
        level.getChunk(cx, cz);
        var c = new ChunkPos(cx, cz);
        start.placeInChunk(level, level.structureManager(), gen, level.getRandom(),
            new BoundingBox(c.getMinBlockX(), level.getMinBuildHeight(), c.getMinBlockZ(), c.getMaxBlockX(), level.getMaxBuildHeight(), c.getMaxBlockZ()), c);
        chunks++;
      }
      result = "built";
      detail = ", " + pieces + " pieces, " + chunks + " of " + total + " chunks in " + level.dimension().location() + own;
    }
    if (result == "no start") detail = " (" + asked + " places in its biomes in " + level.dimension().location() + " refused" + own + ")";
  } catch (x) {
    result = "FAILED";
    detail = ": " + x;
    if (x.printStackTrace) x.printStackTrace();
  }
  per[ns][result]++;
  n++;
  remember("" + loc, result);
  log.info("STRUCTURES: " + loc + ": " + result + detail);
}
for (var k in per) log.info("STRUCTURES TOTAL: " + k + ": " + JSON.stringify(per[k]));
log.info("STRUCTURES DONE: " + n + " asked, " + left + " left out (time limit), " + skipped + " built by earlier runs, " + (Date.now() - began) + " ms");
"done";
