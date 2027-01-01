// Dev probe for core/worldgen/DeniedKinds: the script denies DUNGEON and ICE itself in every chunk with an even x (as a mod's handler would) and
// generates 400 fresh chunks around a snowy biome. Even chunks must have no monster room spawner and no snow, odd chunks (control) have both.
// "asked" must be 1 per chunk and kind. Needs any legacy jar that lets the layer load and does not listen for the kinds itself: Serene Seasons
// refuses ICE everywhere and lays its own ice and snow, which cannot be told from the vanilla feature's ("listeners", part of the control).
if (typeof DK === "undefined") {
  var KindsClass = Java.type("org.kylebeep.legacyconnector.core.worldgen.DeniedKinds"), DkMap = Java.type("java.util.concurrent.ConcurrentHashMap"), DkInt = Java.type("java.lang.Integer");
  DK = { i: 0, done: false, asked: new DkMap(), at: null, even: { rooms: 0, cold: 0, snow: 0 }, odd: { rooms: 0, cold: 0, snow: 0 } };
  var DkSource = Java.type("org.kylebeep.legacyconnector.core.worldgen.DeniedKinds.Source");
  var DkField = KindsClass.class.getDeclaredField("SOURCES"); DkField.setAccessible(true);
  DK.others = DkField.get(null).toArray(); // before ours
  KindsClass.addSource(new DkSource({
    listens: function () { return true; },
    event: function (level, x, z, kind) { var name = String(kind); return name === "DUNGEON" || name === "ICE" ? kind : null; },
    denies: function (level, x, z, kind) { DK.asked.merge(kind + " " + x + "," + z, DkInt.valueOf(1), function (a, b) { return DkInt.valueOf(a + b); }); return (x & 1) === 0; }
  }));
}
if (!DK.done && tick >= 20) {
  var FULL = Java.type("net.minecraft.world.level.chunk.status.ChunkStatus").FULL, BP = Java.type("net.minecraft.core.BlockPos"), B = Java.type("net.minecraft.world.level.block.Blocks");
  var over = server.overworld(), mp = new BP.MutableBlockPos(), Top = Java.type("net.minecraft.world.level.levelgen.Heightmap.Types").WORLD_SURFACE;
  if (DK.at === null) {
    var Snowy = Java.type("net.minecraft.world.level.biome.Biomes").SNOWY_PLAINS;
    var found = over.findClosestBiome3d(function (h) { return h.is(Snowy); }, new BP(4000, 64, 4000), 6400, 32, 64);
    DK.at = found === null ? [250, 250] : [found.getFirst().getX() >> 4, found.getFirst().getZ() >> 4];
  }
  for (var k = 0; k < 8 && DK.i < 400; k++, DK.i++) {
    var cx = DK.at[0] - 10 + DK.i % 20, cz = DK.at[1] - 10 + ((DK.i / 20) | 0), ch = over.getChunk(cx, cz, FULL, true), side = (cx & 1) === 0 ? DK.even : DK.odd;
    for (var x = 0; x < 16; x++) for (var z = 0; z < 16; z++) {
      var top = ch.getHeight(Top, x, z);
      mp.set((cx * 16 + x) | 0, (top + 1) | 0, (cz * 16 + z) | 0);
      if (over.getBiome(mp).value().coldEnoughToSnow(mp)) {
        side.cold++;
        if (ch.getBlockState(mp.set((cx * 16 + x) | 0, top | 0, (cz * 16 + z) | 0)).is(B.SNOW) || ch.getBlockState(mp).is(B.ICE)) side.snow++;
      }
    }
    var it = ch.getBlockEntitiesPos().iterator();
    while (it.hasNext()) {
      var p = it.next(), under;
      if (!ch.getBlockState(p).is(B.SPAWNER)) continue;
      under = ch.getBlockState(p.below());
      if (under.is(B.COBBLESTONE) || under.is(B.MOSSY_COBBLESTONE)) side.rooms++; // not a mineshaft's
    }
  }
  if (DK.i >= 400) {
    DK.done = true;
    var twice = 0, dungeons = 0, ice = 0, e = DK.asked.entrySet().iterator();
    while (e.hasNext()) { var en = e.next(); if (en.getValue() > 1) twice++; if (String(en.getKey()).indexOf("ICE") === 0) ice++; else dungeons++; }
    var ok = DK.even.rooms === 0 && DK.even.snow * 50 <= DK.even.cold && twice === 0;
    var listeners = 0;
    for (var o = 0; o < DK.others.length; o++) if (DK.others[o].listens()) listeners++;
    var control = listeners === 0 && DK.odd.rooms > 0 && DK.odd.snow * 2 > DK.odd.cold && DK.odd.cold > 1000 && DK.even.cold > 1000;
    log.info("SERVERSCRIPT: DENIED KINDS result=" + (ok ? "ok" : "BAD") + " control=" + (control ? "ok" : "BAD") + " denied=" + JSON.stringify(DK.even) + " allowed=" + JSON.stringify(DK.odd)
      + " asked dungeon=" + dungeons + " ice=" + ice + " more than once=" + twice + " listeners=" + listeners);
  }
}
