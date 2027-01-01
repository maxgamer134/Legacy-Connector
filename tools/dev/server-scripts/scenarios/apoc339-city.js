// #339 ApocalypseCraft 0.27r (1.12.2): finds the nearest apocalypse_craft:city biome, forceloads the area around it and counts what the mod built
// (houses, loot spawner nodes that should have replaced themselves, grid markers). LIBS="lib". Jar in run-subtest/mods/1.12.2.
if (typeof G === "undefined") G = {};
function apocCount(c, r) {
  var lvl = server.overworld(), BP = Java.type("net.minecraft.core.BlockPos"), R = Java.type("net.minecraft.core.registries.BuiltInRegistries");
  var names = {}, chunks = 0;
  for (var cx = (c.getX() >> 4) - r; cx <= (c.getX() >> 4) + r; cx++) for (var cz = (c.getZ() >> 4) - r; cz <= (c.getZ() >> 4) + r; cz++) {
    if (!lvl.hasChunkAt(new BP(cx * 16, 0, cz * 16))) continue; chunks++;
    for (var x = cx * 16; x < cx * 16 + 16; x++) for (var z = cz * 16; z < cz * 16 + 16; z++) for (var y = -64; y < 120; y += 1) {
      var k = "" + R.BLOCK.getKey(lvl.getBlockState(new BP(x, y, z)).getBlock());
      if (k.indexOf("apocalypse_craft") == 0) { var kk = k.substring(17) + (y < 40 ? "@low" : "@high"); names[kk] = (names[kk] || 0) + 1; }
    }
  }
  return "chunks=" + chunks + " " + JSON.stringify(names);
}
if (tick == 3) {
  try {
    var lvl = server.overworld();
    var RK = Java.type("net.minecraft.resources.ResourceKey"), RL = Java.type("net.minecraft.resources.ResourceLocation"), Reg = Java.type("net.minecraft.core.registries.Registries"), BP = Java.type("net.minecraft.core.BlockPos");
    var key = RK.create(Reg.BIOME, RL.parse("apocalypse_craft:city"));
    var pred = new java.util.function.Predicate({ test: function (h) { return h.is(key); } });
    var found = lvl.findClosestBiome3d(pred, new BP(0, 64, 0), 6400, 32, 64);
    log.info("APOC found=" + (found != null) + (found != null ? " at=" + found.getFirst().toShortString() : ""));
    if (found != null) {
      G.c = found.getFirst();
      for (var cx = -5; cx <= 5; cx++) for (var cz = -5; cz <= 5; cz++) lvl.setChunkForced((G.c.getX() >> 4) + cx, (G.c.getZ() >> 4) + cz, true);
    }
  } catch (e) { log.info("APOC find failed " + e); }
}
if (G.c && (tick == 300)) {
  try { log.info("APOC t" + tick + " " + apocCount(G.c, 3)); } catch (e) { log.info("APOC count failed " + e); }
}

if (G.c && (tick == 320 || tick == 800)) {
  try {
    var lvl = server.overworld(), BP = Java.type("net.minecraft.core.BlockPos"), R = Java.type("net.minecraft.core.registries.BuiltInRegistries"), n = 0;
    outer: for (var x = G.c.getX() - 48; x < G.c.getX() + 48; x++) for (var z = G.c.getZ() - 48; z < G.c.getZ() + 48; z++) for (var y = 40; y < 100; y++) {
      var p = new BP(x, y, z), st = lvl.getBlockState(p);
      if (("" + R.BLOCK.getKey(st.getBlock())).indexOf("debuglootspawner") < 0) continue;
      var be = lvl.getBlockEntity(p);
      log.info("APOC spawner " + p.toShortString() + " state=" + st + " scheduled=" + lvl.getBlockTicks().hasScheduledTick(p, st.getBlock()) + " be=" + be + " nbt=" + (be != null ? be.saveWithFullMetadata(lvl.registryAccess()) : "null"));
      if (++n >= 4) break outer;
    }
  } catch (e) { log.info("APOC spawner probe failed " + e); }
}

if (G.c && (tick == 10 || tick == 340)) {
  try {
    var lvl = server.overworld(), BP = Java.type("net.minecraft.core.BlockPos"), R = Java.type("net.minecraft.core.registries.BuiltInRegistries"), RL = Java.type("net.minecraft.resources.ResourceLocation");
    var blk = R.BLOCK.get(RL.parse("apocalypse_craft:debuglootspawner"));
    var cl = blk.getClass().getClassLoader();
    log.info("APOC loader " + cl + " blk=" + blk.getClass());
    var W = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122").wrap(lvl);
    var MV = java.lang.Class.forName("apocalypse_craft.ApocalypseCraftVariables$MapVariables", true, cl);
    try { var mv = MV.getMethod("get", W.getClass().getSuperclass() == null ? W.getClass() : java.lang.Class.forName("legacyconnector.v1_12_2.net.minecraft.world.World")).invoke(null, W); log.info("APOC mapvars devmode=" + MV.getField("DevMode").get(mv)); } catch (e) { var ce = e.getCause ? e.getCause() : e; log.info("APOC mapvars failed " + e); if (e.javaException && e.javaException.getCause()) e.javaException.getCause().printStackTrace(); }
  } catch (e) { log.info("APOC loader probe failed " + e); }
}

if (G.c && (tick == 200 || tick == 340)) {
  try {
    var lvl = server.overworld(), R = Java.type("net.minecraft.core.registries.BuiltInRegistries"), RL = Java.type("net.minecraft.resources.ResourceLocation"), BP = Java.type("net.minecraft.core.BlockPos");
    var dev = R.BLOCK.get(RL.parse("apocalypse_craft:debugdevmode")), CS = Java.type("net.minecraft.world.level.chunk.status.ChunkStatus");
    var pred = new java.util.function.Predicate({ test: function (s) { return s.is(dev); } });
    var found = 0, scanned = 0;
    for (var cx = -60; cx <= 60; cx++) for (var cz = -60; cz <= 60; cz++) for (var pass = 0; pass < 2; pass++) {
      var ccx = pass == 0 ? cx : (G.c.getX() >> 4) + cx, ccz = pass == 0 ? cz : (G.c.getZ() >> 4) + cz;
      if (pass == 1 && (Math.abs(cx) > 20 || Math.abs(cz) > 20)) continue;
      var ch = lvl.getChunk(ccx, ccz, CS.FULL, false); if (ch == null) continue; scanned++;
      var secs = ch.getSections();
      for (var i = 0; i < secs.length; i++) if (secs[i].maybeHas(pred)) {
        for (var x = 0; x < 16; x++) for (var y = 0; y < 16; y++) for (var z = 0; z < 16; z++) if (secs[i].getBlockState(x, y, z).is(dev)) { log.info("APOC devblock at " + (ccx * 16 + x) + "," + (ch.getMinBuildHeight() + i * 16 + y) + "," + (ccz * 16 + z)); found++; }
      }
    }
    log.info("APOC devscan t" + tick + " scannedChunks=" + scanned + " found=" + found);
  } catch (e) { log.info("APOC devscan failed " + e); }
}
