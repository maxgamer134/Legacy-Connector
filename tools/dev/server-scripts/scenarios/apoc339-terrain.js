// #339: terrain under the ApocalypseCraft city biome (height range of the natural surface in the biome's columns) and door states in its buildings.
if (typeof G === "undefined") G = {};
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
      for (var cx = -4; cx <= 4; cx++) for (var cz = -4; cz <= 4; cz++) lvl.setChunkForced((G.c.getX() >> 4) + cx, (G.c.getZ() >> 4) + cz, true);
    }
  } catch (e) { log.info("APOC find failed " + e); }
}
if (G.c && tick == 400) {
  try {
    var lvl = server.overworld(), BP = Java.type("net.minecraft.core.BlockPos"), HM = Java.type("net.minecraft.world.level.levelgen.Heightmap"), R = Java.type("net.minecraft.core.registries.BuiltInRegistries");
    var RK = Java.type("net.minecraft.resources.ResourceKey"), RL = Java.type("net.minecraft.resources.ResourceLocation"), Reg = Java.type("net.minecraft.core.registries.Registries");
    var key = RK.create(Reg.BIOME, RL.parse("apocalypse_craft:city"));
    var cols = 0, city = 0, lo = 999, hi = -999, hist = {}, apocAbove = 0, apocBuried = 0;
    for (var x = G.c.getX() - 64; x < G.c.getX() + 64; x += 2) for (var z = G.c.getZ() - 64; z < G.c.getZ() + 64; z += 2) {
      if (!lvl.hasChunkAt(new BP(x, 0, z))) continue;
      cols++;
      var h = lvl.getHeight(HM.Types.OCEAN_FLOOR, x, z);
      var inCity = lvl.getBiome(new BP(x, h, z)).is(key);
      if (!inCity) continue;
      city++; lo = Math.min(lo, h); hi = Math.max(hi, h); var b = "" + (h >> 2) * 4; hist[b] = (hist[b] || 0) + 1;
    }
    log.info("APOC terrain cols=" + cols + " cityCols=" + city + " surfaceY " + lo + ".." + hi + " hist=" + JSON.stringify(hist));
  } catch (e) { log.info("APOC terrain failed " + e); }
}
if (G.c && tick == 420) {
  try {
    var lvl = server.overworld(), BP = Java.type("net.minecraft.core.BlockPos"), R = Java.type("net.minecraft.core.registries.BuiltInRegistries"), n = 0, out = [];
    for (var x = G.c.getX() - 64; x < G.c.getX() + 64 && n < 24; x++) for (var z = G.c.getZ() - 64; z < G.c.getZ() + 64 && n < 24; z++) for (var y = 40; y < 110 && n < 24; y++) {
      var p = new BP(x, y, z), st = lvl.getBlockState(p), k = "" + R.BLOCK.getKey(st.getBlock());
      if (k.indexOf("door") < 0 || k.indexOf("trap") >= 0) continue;
      out.push(p.toShortString() + " " + st); n++;
    }
    log.info("APOC doors " + out.length + "\n" + out.join("\n"));
  } catch (e) { log.info("APOC doors failed " + e); }
}
if (tick == 2) {
  try {
    var lvl = server.overworld(), gen = lvl.getChunkSource().getGenerator(), src = gen.getBiomeSource(), samp = lvl.getChunkSource().randomState().sampler();
    var counts = {}, total = 0;
    for (var x = -4096; x < 4096; x += 32) for (var z = -4096; z < 4096; z += 32) {
      var h = src.getNoiseBiome(x >> 2, 16, z >> 2, samp);
      var k = "" + h.unwrapKey().get().location(); counts[k] = (counts[k] || 0) + 1; total++;
    }
    var out = []; for (var k in counts) if (k.indexOf("apocalypse") == 0 || k == "minecraft:plains" || k == "minecraft:dark_forest" || k == "minecraft:forest") out.push(k + "=" + (100 * counts[k] / total).toFixed(2) + "%");
    log.info("APOCB total=" + total + " " + out.join(" "));
  } catch (e) { log.info("APOCB failed " + e); }
}
if (G.c && tick == 440) {
  try {
    var lvl = server.overworld(), BP = Java.type("net.minecraft.core.BlockPos"), HM = Java.type("net.minecraft.world.level.levelgen.Heightmap"), R = Java.type("net.minecraft.core.registries.BuiltInRegistries");
    var rows = [], seen = {};
    for (var z = G.c.getZ() - 96; z < G.c.getZ() + 96; z += 3) {
      var row = "";
      for (var x = G.c.getX() - 96; x < G.c.getX() + 96; x += 3) {
        if (!lvl.hasChunkAt(new BP(x, 0, z))) { row += " "; continue; }
        var h = lvl.getHeight(HM.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        var k = "" + R.BLOCK.getKey(lvl.getBlockState(new BP(x, h, z)).getBlock()), ch = "?";
        if (k.indexOf("road") >= 0 || k.indexOf("asphalt") >= 0) ch = "R";
        else if (k.indexOf("apocalypse_craft") == 0) ch = "B";
        else if (k.indexOf("grass") >= 0 || k.indexOf("dirt") >= 0 || k.indexOf("podzol") >= 0) ch = ".";
        else if (k.indexOf("water") >= 0) ch = "~";
        else if (k.indexOf("stone") >= 0 || k.indexOf("deepslate") >= 0 || k.indexOf("andesite") >= 0) ch = "s";
        else if (k.indexOf("leaves") >= 0) ch = "l";
        else seen[k] = (seen[k] || 0) + 1;
        row += ch;
      }
      rows.push(row);
    }
    log.info("APOC map (3 blocks per char, centre " + G.c.toShortString() + ")\n" + rows.join("\n") + "\nother: " + JSON.stringify(seen));
  } catch (e) { log.info("APOC map failed " + e); }
}
// direct template placement (no mod code): doors of two templates placed through the shim, to see which path leaves mismatched halves
if (G.c && tick == 450) {
  try {
    var lvl = server.overworld(), BP = Java.type("net.minecraft.core.BlockPos"), R = Java.type("net.minecraft.core.registries.BuiltInRegistries");
    var W = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122").wrap(lvl);
    var LBP = Java.type("legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos"), LRL = Java.type("legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation");
    var PS = Java.type("legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.PlacementSettings");
    var names = ["rngstruc_secretlab", "city_building_1"], ox = [G.c.getX() + 160, G.c.getX() + 224];
    for (var i = 0; i < 2; i++) {
      for (var cx = -1; cx <= 3; cx++) for (var cz = -1; cz <= 3; cz++) lvl.setChunkForced((ox[i] >> 4) + cx, (G.c.getZ() >> 4) + cz, true);
    }
    G.tpl = { names: names, ox: ox };
    for (var i = 0; i < 2; i++) {
      var t = W.getStructureTemplateManager().getTemplate(server, new LRL("apocalypse_craft", names[i]));
      var ok = t.addBlocksToWorld(W, new LBP(ox[i], 150, G.c.getZ()), new PS());
      log.info("APOC template " + names[i] + " placed " + ok);
    }
  } catch (e) { log.info("APOC template failed " + e + (e.javaException ? " " + e.javaException.getCause() : "")); }
}
if (G.c && tick == 470 && G.tpl) {
  try {
    var lvl = server.overworld(), BP = Java.type("net.minecraft.core.BlockPos"), R = Java.type("net.minecraft.core.registries.BuiltInRegistries"), out = [];
    for (var i = 0; i < 2; i++) { var n = 0, bad = 0, tot = 0;
      for (var x = G.tpl.ox[i]; x < G.tpl.ox[i] + 40; x++) for (var z = G.c.getZ(); z < G.c.getZ() + 40; z++) for (var y = 150; y < 180; y++) {
        var st = lvl.getBlockState(new BP(x, y, z)), k = "" + R.BLOCK.getKey(st.getBlock());
        if (k.indexOf("door") < 0 || k.indexOf("trap") >= 0 || ("" + st).indexOf("half=lower") < 0) continue;
        var up = lvl.getBlockState(new BP(x, y + 1, z)); tot++;
        var a = ("" + st).replace(/half=\w+/, "").replace(/\[|\]|\{.*\}/g, ""), b = ("" + up);
        var f = function (s, p) { var m = ("" + s).match(new RegExp(p + "=(\\w+)")); return m ? m[1] : "?"; };
        if (f(st, "facing") != f(up, "facing") || f(st, "hinge") != f(up, "hinge") || f(st, "open") != f(up, "open")) { bad++; if (bad <= 3) out.push(names0(i) + " " + x + "," + y + "," + z + " " + st + " / " + up); }
      }
      out.push(names0(i) + " doors=" + tot + " mismatched=" + bad);
    }
    function names0(i) { return G.tpl.names[i]; }
    log.info("APOC template doors\n" + out.join("\n"));
  } catch (e) { log.info("APOC template check failed " + e); }
}
