// #316 census per class and biome: sludge-count finder/teleport + a per-class, per-biome census of the 320x320 box at ticks 600 and 1200. Lines BLCENSUS.
// #316 census per class and biome: sludge-count finder/teleport + a per-class, per-biome census of the 320x320 box at ticks 600 and 1200. Lines BLCENSUS.
var BL_Registries = Java.type("net.minecraft.core.registries.Registries");
var BL_RK = Java.type("net.minecraft.resources.ResourceKey");
var BL_RL = Java.type("net.minecraft.resources.ResourceLocation");
var BL_BP = Java.type("net.minecraft.core.BlockPos");
var BL_BIR = Java.type("net.minecraft.core.registries.BuiltInRegistries");
var BL_AABB = Java.type("net.minecraft.world.phys.AABB");
function blOut(s) { log.info("BLSLUDGE: " + s); }
function blLevel() { return server.getLevel(BL_RK.create(BL_Registries.DIMENSION, BL_RL.parse("thebetweenlands:betweenlands"))); }
if (typeof blPos === "undefined") { blPos = null; blPlayer = null; }
function blRun(label, fn) { try { fn(); } catch (e) { blOut(label + " threw " + e + (e.printStackTrace ? "" : "")); } }
// the reporter's sample point (#316 evidence: -575.5 / 672.5, Sludge Plains on both versions)
if (tick == 19) blPos = [-576, 672];
if (tick == 20) blRun("find", function () {
  var lvl = blLevel();
  var ids = [];
  BL_BIR.ENTITY_TYPE.keySet().forEach(function (k) { if (("" + k).indexOf("sludge") >= 0) ids.push("" + k); });
  blOut("sludge entity types: " + ids.join(","));
  var seen = {};
  for (var r = 0; r <= 40 && blPos == null; r++) {
    for (var dx = -r; dx <= r && blPos == null; dx++) for (var dz = -r; dz <= r; dz++) {
      if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
      var x = dx * 96, z = dz * 96;
      var b = lvl.getUncachedNoiseBiome(x >> 2, 20, z >> 2);
      var name = "" + b.unwrapKey().get().location();
      seen[name] = (seen[name] || 0) + 1;
      if (name.indexOf("sludge_plains") >= 0 && name.indexOf("clearing") < 0) { blPos = [x, z]; blOut("sludge plains at " + x + "," + z + " (" + name + ")"); break; }
    }
  }
  blOut("biomes seen: " + JSON.stringify(seen));
});
if (tick == 40 && blPos != null) blRun("teleport", function () {
  var lvl = blLevel();
  blPlayer = realPlayer("sludgewatch");
  lvl.getChunk(blPos[0] >> 4, blPos[1] >> 4);
  var y = lvl.getHeight(Java.type("net.minecraft.world.level.levelgen.Heightmap$Types").MOTION_BLOCKING_NO_LEAVES, blPos[0], blPos[1]);
  blOut("surface y=" + y);
  blPlayer.teleportTo(lvl, blPos[0] + 0.5, y + 1, blPos[1] + 0.5, 0.0, 0.0);
  blPlayer.setGameMode(Java.type("net.minecraft.world.level.GameType").CREATIVE);
  blOut("player in " + blPlayer.level().dimension().location() + " at " + blPlayer.blockPosition());
});
function blCensus() {
  var lvl = blLevel(), p = blPlayer.blockPosition();
  var box = new BL_AABB(p.getX() - 160, -64, p.getZ() - 160, p.getX() + 160, 400, p.getZ() + 160);
  var counts = {}, byBiome = {}, biomes = {}, total = 0, living = 0;
  var LE = Java.type("net.minecraft.world.entity.LivingEntity");
  lvl.getAllEntities().forEach(function (e) {
    if (!box.contains(e.getX(), e.getY(), e.getZ())) return;
    total++; if (e instanceof LE) living++;
    var id = ("" + BL_BIR.ENTITY_TYPE.getKey(e.getType())).replace("thebetweenlands:", "");
    counts[id] = (counts[id] || 0) + 1;
    var b = "" + lvl.getBiome(e.blockPosition()).unwrapKey().get().location().getPath();
    biomes[b] = (biomes[b] || 0) + 1;
    var k = id + "@" + b; byBiome[k] = (byBiome[k] || 0) + 1;
  });
  var bl = {};
  for (var x = p.getX() - 160; x < p.getX() + 160; x += 16) for (var z = p.getZ() - 160; z < p.getZ() + 160; z += 16) {
    var n = "" + lvl.getUncachedNoiseBiome(x >> 2, 20, z >> 2).unwrapKey().get().location().getPath(); bl[n] = (bl[n] || 0) + 1;
  }
  blOut("CENSUS tick " + tick + " total=" + total + " living=" + living + " player=" + p + "\n  classes=" + JSON.stringify(counts) + "\n  entityBiomes=" + JSON.stringify(biomes)
    + "\n  columnBiomes(16-grid)=" + JSON.stringify(bl) + "\n  classAtBiome=" + JSON.stringify(byBiome));
}
if ((tick == 600 || tick == 1200) && blPlayer != null) blRun("census", blCensus);
// #316 biome hypothesis: for the 16-block grid of the box, the modern biome at the player's tick vs the legacy biome object the 1.12 world answers (registry name and
// class), whether the bridge's object is the very one the mod registered (identity), and the mod's own provider's answer for the same column.
function blBiomeAudit() {
  var lvl = blLevel(), p = blPlayer.blockPosition();
  var WB = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122");
  var BB = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.BiomeBridge1122");
  var LBP = Java.type("legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos");
  var LW = Java.type("legacyconnector.v1_12_2.net.minecraft.world.World");
  var w = WB.wrap(lvl);
  var prov = null; try { prov = LW.mcc$get$provider(w).getBiomeProvider(); } catch (e) { blOut("provider unreadable " + e); }
  var tally = {}, mismatch = 0, same = 0, total = 0, samples = [];
  for (var x = p.getX() - 160; x < p.getX() + 160; x += 16) for (var z = p.getZ() - 160; z < p.getZ() + 160; z += 16) {
    total++;
    var modern = "" + lvl.getBiome(new BL_BP(x|0, p.getY()|0, z|0)).unwrapKey().get().location();
    var lb = w.getBiome(new LBP(x|0, p.getY()|0, z|0));
    var lname = lb == null ? "null" : ("" + lb.getRegistryName());
    var lcls = lb == null ? "null" : ("" + lb.getClass().getName());
    var viaBridge = BB.legacy(lvl.getBiome(new BL_BP(x|0, p.getY()|0, z|0)));
    var ident = (viaBridge === lb);
    var provName = "?";
    try { var pb = prov.getBiome(new LBP(x|0, 0, z|0)); provName = pb == null ? "null" : ("" + pb.getRegistryName()); } catch (e) { provName = "threw " + e; }
    var key = modern + " | legacy=" + lname + " | provider=" + provName + " | sameObj=" + ident;
    tally[key] = (tally[key] || 0) + 1;
    if (!(provName == lname)) mismatch++; else same++;
    if (samples.length < 6 && Math.abs(x % 64) < 16) samples.push(x + "," + z + " " + lcls);
  }
  blOut("BIOMEAUDIT columns=" + total + " providerMatchesWorld=" + same + " mismatches=" + mismatch + "\n  " + JSON.stringify(tally) + "\n  classes " + samples.join("; "));
}
if (tick == 600 && blPlayer != null) blRun("biomeaudit", blBiomeAudit);
