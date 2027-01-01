// The Betweenlands 3.9.6 (1.12.2, #316): natural Sludge counts. Finds a Sludge Plains position by the dimension's biome source, puts a real player
// (lib.js realPlayer) there and logs, every 300 ticks, how many Sludges / Smoll Sludges / living entities stand within 160 blocks, next to what the
// mod's own spawner (WorldMobSpawner.INSTANCE, field entityCounts of AreaMobSpawner) believes it has counted for them. Lines start with BLSLUDGE.
//   cat tools/dev/server-scripts/lib.js tools/dev/server-scripts/betweenlands-sludge-count-1122.js > run.js
//   ./gradlew runServerSubTest -PautostopTicks=5200 -PserverTickScriptFrom=100 -PserverTickScript=<abs path of run.js>
// (native 1.12.2 held 0-5 Sludges there after 4 minutes; the layer 12-17.)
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
// BLNOSPAWN: set the line below to true to run the same sample with doMobSpawning off (what remains was spawned by chunk generation)
if (tick == 10 && typeof BL_NOSPAWN !== "undefined" && BL_NOSPAWN) {
  var DMS = Java.type("net.minecraft.world.level.GameRules").RULE_DOMOBSPAWNING;
  for (var lv = server.getAllLevels().iterator(); lv.hasNext();) lv.next().getGameRules().getRule(DMS).set(false, server);
  blOut("doMobSpawning off");
}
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
function blCounts() {
  var lvl = blLevel(), p = blPlayer.blockPosition();
  var box = new BL_AABB(p.getX() - 160, -64, p.getZ() - 160, p.getX() + 160, 400, p.getZ() + 160);
  var counts = {}, living = 0, total = 0;
  lvl.getAllEntities().forEach(function (e) {
    total++;
    var id = "" + BL_BIR.ENTITY_TYPE.getKey(e.getType());
    if (!box.contains(e.getX(), e.getY(), e.getZ())) return;
    if (e instanceof Java.type("net.minecraft.world.entity.LivingEntity")) living++;
    counts[id] = (counts[id] || 0) + 1;
  });
  var top = Object.keys(counts).sort(function (a, b) { return counts[b] - counts[a]; }).slice(0, 8).map(function (k) { return k + "=" + counts[k]; });
  var spawner = "?";
  try {
    var AMS = Java.type("thebetweenlands.common.world.biome.spawning.AreaMobSpawner");
    var f = AMS.class.getDeclaredField("entityCounts"); f.setAccessible(true);
    var WMS = Java.type("thebetweenlands.common.world.biome.spawning.WorldMobSpawner");
    var m = f.get(WMS.INSTANCE);
    var ec = f.get(WMS.INSTANCE);
    spawner = "" + ec;
    var f2 = AMS.class.getDeclaredField("eligibleChunksForSpawning"); f2.setAccessible(true);
    spawner += " eligibleChunks=" + f2.get(WMS.INSTANCE).size();
  } catch (e) { spawner = "unreadable " + e; }
  var listed = "?";
  try {
    var WB = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122");
    var LW = Java.type("legacyconnector.v1_12_2.net.minecraft.world.World");
    var w = WB.wrap(lvl);
    var lst = LW.mcc$get$loadedEntityList(w);
    var lb = 0, LB = Java.type("legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase");
    for (var li = 0; li < lst.size(); li++) if (lst.get(li) instanceof LB) lb++;
    listed = "loadedEntityList=" + lst.size() + " living=" + lb;
  } catch (e) { listed = "unreadable " + e; }
  blOut("tick " + tick + ": " + listed + " sludge=" + (counts["thebetweenlands:sludge"] || 0) + " smoll=" + (counts["thebetweenlands:smoll_sludge"] || 0) + " living(160)=" + living
    + " all(dim)=" + total + " top=[" + top.join(", ") + "]\n    spawner counts: " + spawner);
}
if (tick > 60 && tick % 300 == 0 && blPlayer != null) blRun("count", blCounts);
// The first ticks after the teleport (chunks generate, the mod's chunk-time spawner runs): the mod's per-type count for the swamp hag next to the
// real number of hags in the level, every 5 ticks, to show whether the map the spawner's limit check reads lags behind.
if (tick > 40 && tick <= 160 && tick % 5 == 0 && blPlayer != null) blRun("lag", function () {
  var AMS = Java.type("thebetweenlands.common.world.biome.spawning.AreaMobSpawner");
  var f = AMS.class.getDeclaredField("entityCounts"); f.setAccessible(true);
  var WMS = Java.type("thebetweenlands.common.world.biome.spawning.WorldMobSpawner");
  var ec = f.get(WMS.INSTANCE);
  var Hag = Java.type("thebetweenlands.common.entity.mobs.EntitySwampHag");
  var real = 0, all = 0;
  blLevel().getAllEntities().forEach(function (e) { all++; if ("" + BL_BIR.ENTITY_TYPE.getKey(e.getType()) == "thebetweenlands:swamp_hag") real++; });
  blOut("lag tick " + tick + ": mod count for hag=" + ec.get(Hag.class) + " real hags in level=" + real + " entities in level=" + all);
});

// persistence census (#316): of the Betweenlands creatures standing in the level, how many are persistent (never despawn) and how old (ticks since they
// were added), at 300 / 600 / 900. A generation-spawned entity comes back from its chunk's saved copy; 1.12 let such creatures despawn.
if ((tick == 300 || tick == 600 || tick == 900) && blPlayer != null) blRun("persist", function () {
  var n = 0, persistent = 0, far = 0, farPersistent = 0, byType = {};
  var px = blPlayer.getX(), pz = blPlayer.getZ();
  blLevel().getAllEntities().forEach(function (e) {
    if (!(e instanceof Java.type("net.minecraft.world.entity.Mob"))) return;
    var id = "" + BL_BIR.ENTITY_TYPE.getKey(e.getType());
    if (id.indexOf("thebetweenlands:") != 0) return;
    n++;
    var pr = e.isPersistenceRequired();
    if (pr) { persistent++; byType[id] = (byType[id] || 0) + 1; }
    var d = Math.sqrt((e.getX() - px) * (e.getX() - px) + (e.getZ() - pz) * (e.getZ() - pz));
    if (d > 128) { far++; if (pr) farPersistent++; }
  });
  blOut("persistence tick " + tick + ": mobs=" + n + " persistent=" + persistent + " beyond128=" + far + " of which persistent=" + farPersistent + " persistentByType=" + JSON.stringify(byType));
});

// eligible set vs the mod's map vs the level (#316): every 20 ticks from 41 to 700: size of the spawner's eligible chunk set (updateSpawnerChunks),
// the sum of its per-type map (rebuilt each tick from chunk.getEntityLists of those chunks), the living BL mobs the level holds in those chunks,
// in the whole level, and the generator-spawned entities still pending (World.PENDING).
if (tick > 40 && tick <= 700 && tick % 20 == 0 && blPlayer != null) blRun("eligible", function () {
  var AMS = Java.type("thebetweenlands.common.world.biome.spawning.AreaMobSpawner");
  var WMS = Java.type("thebetweenlands.common.world.biome.spawning.WorldMobSpawner");
  var fe = AMS.class.getDeclaredField("eligibleChunksForSpawning"); fe.setAccessible(true);
  var fc = AMS.class.getDeclaredField("entityCounts"); fc.setAccessible(true);
  var set = fe.get(WMS.INSTANCE), ec = fc.get(WMS.INSTANCE);
  var keys = {}, n = 0;
  set.forEach(function (p) { keys[p.x + "," + p.z] = true; n++; });
  var sum = 0;
  var vals = ec.values();
  for (var i = 0; i < vals.length; i++) sum += vals[i];
  var inSet = 0, total = 0, within8 = 0;
  var pcx = Math.floor(blPlayer.getX()) >> 4, pcz = Math.floor(blPlayer.getZ()) >> 4;
  blLevel().getAllEntities().forEach(function (e) {
    if (!(e instanceof Java.type("net.minecraft.world.entity.Mob"))) return;
    total++;
    var cx = Math.floor(e.getX()) >> 4, cz = Math.floor(e.getZ()) >> 4;
    if (keys[cx + "," + cz]) inSet++;
    if (Math.abs(cx - pcx) <= 8 && Math.abs(cz - pcz) <= 8) within8++;
  });
  var pend = -1;
  try { var pf = Java.type("legacyconnector.v1_12_2.net.minecraft.world.World").class.getDeclaredField("PENDING"); pf.setAccessible(true); pend = pf.get(null).size(); } catch (x) { pend = "?" + x; }
  blOut("eligible tick " + tick + ": set=" + n + " mapSum=" + sum + " mobsInSet=" + inSet + " mobsWithin8=" + within8 + " mobsInLevel=" + total + " pending=" + pend);
});
