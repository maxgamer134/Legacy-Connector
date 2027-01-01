// Dev probe for core/worldgen/DeniedKinds, the decoration kinds: the script denies TREE, FLOWERS and GRASS itself in every chunk with an even x (as a
// mod's DecorateBiomeEvent handler would) and generates 400 fresh chunks around a forest. Odd chunks are the control.
// Counted is what belongs to the chunk it was placed from, since features reach over chunk borders: trunks (a log standing on dirt: the trunk is at the
// feature's origin, which lies in its chunk; branches and leaves are not counted) in the whole chunk, and grass and flowers in the two middle columns
// x 7..8 only (a vanilla patch spreads at most 7 blocks from an origin in the neighbour, so it reaches x 6 or x 9). The tolerance left (a twentieth, a
// tenth for trunks) is for what structures plant and for 2x2 trunks across a border. "asked" must be 1 per chunk and kind. Needs any legacy jar
// that lets the layer load and does not listen for the events itself ("listeners", part of the control).
if (typeof DD === "undefined") {
  var DdKinds = Java.type("org.kylebeep.legacyconnector.core.worldgen.DeniedKinds"), DdMap = Java.type("java.util.concurrent.ConcurrentHashMap"), DdInt = Java.type("java.lang.Integer");
  DD = { i: 0, done: false, asked: new DdMap(), at: null, sources: {}, even: { trunks: 0, grass: 0, flowers: 0 }, odd: { trunks: 0, grass: 0, flowers: 0 } };
  var DdSource = Java.type("org.kylebeep.legacyconnector.core.worldgen.DeniedKinds.Source");
  var DdField = DdKinds.class.getDeclaredField("SOURCES"); DdField.setAccessible(true);
  DD.others = DdField.get(null).toArray(); // before ours
  DdKinds.addSource(new DdSource({
    listens: function () { return true; },
    event: function (level, x, z, kind) { var name = String(kind); return name === "TREE" || name === "FLOWERS" || name === "GRASS" ? kind : null; },
    denies: function (level, x, z, kind) { DD.asked.merge(kind + " " + x + "," + z, DdInt.valueOf(1), function (a, b) { return DdInt.valueOf(a + b); }); return (x & 1) === 0; }
  }));
}
if (!DD.done && tick >= 20) {
  var FULL = Java.type("net.minecraft.world.level.chunk.status.ChunkStatus").FULL, BP = Java.type("net.minecraft.core.BlockPos"), B = Java.type("net.minecraft.world.level.block.Blocks");
  var Tags = Java.type("net.minecraft.tags.BlockTags"), Top = Java.type("net.minecraft.world.level.levelgen.Heightmap.Types").WORLD_SURFACE;
  var over = server.overworld(), mp = new BP.MutableBlockPos();
  if (DD.at === null) {
    var Forest = Java.type("net.minecraft.world.level.biome.Biomes").FOREST;
    var found = over.findClosestBiome3d(function (h) { return h.is(Forest); }, new BP(-4000, 64, 4000), 6400, 32, 64);
    DD.at = found === null ? [-250, 250] : [found.getFirst().getX() >> 4, found.getFirst().getZ() >> 4];
  }
  for (var k = 0; k < 8 && DD.i < 400; k++, DD.i++) {
    var cx = DD.at[0] - 10 + DD.i % 20, cz = DD.at[1] - 10 + ((DD.i / 20) | 0), ch = over.getChunk(cx, cz, FULL, true), side = (cx & 1) === 0 ? DD.even : DD.odd;
    for (var x = 0; x < 16; x++) for (var z = 0; z < 16; z++) {
      var top = ch.getHeight(Top, x, z), middle = x === 7 || x === 8;
      for (var y = top; y > top - 40 && y > over.getMinBuildHeight() + 1; y--) {
        var state = ch.getBlockState(mp.set((cx * 16 + x) | 0, y | 0, (cz * 16 + z) | 0));
        if (state.is(B.GRASS_BLOCK) || state.is(B.DIRT) || state.is(B.PODZOL) || state.is(B.STONE) || state.is(B.SAND) || state.is(B.WATER)) break;
        if (state.is(Tags.LOGS)) {
          var under = ch.getBlockState(mp.set((cx * 16 + x) | 0, (y - 1) | 0, (cz * 16 + z) | 0));
          if (under.is(B.DIRT) || under.is(B.GRASS_BLOCK) || under.is(B.PODZOL)) {
            side.trunks++; // one per column: a 2x2 trunk counts four times, on both sides
            var source = (side === DD.even ? "denied " : "allowed ") + String(state.getBlock().getDescriptionId()).replace("block.minecraft.", "") + " "
              + String(over.getBiome(mp).unwrapKey().get().location());
            DD.sources[source] = (DD.sources[source] || 0) + 1;
          }
        } else if (middle && (state.is(B.SHORT_GRASS) || state.is(B.TALL_GRASS) || state.is(B.FERN) || state.is(B.LARGE_FERN))) side.grass++;
        else if (middle && (state.is(Tags.SMALL_FLOWERS) || state.is(B.LILAC) || state.is(B.ROSE_BUSH) || state.is(B.PEONY))) side.flowers++;
      }
    }
  }
  if (DD.i >= 400) {
    DD.done = true;
    var twice = 0, asked = { TREE: 0, FLOWERS: 0, GRASS: 0 }, e = DD.asked.entrySet().iterator();
    while (e.hasNext()) { var en = e.next(); if (en.getValue() > 1) twice++; asked[String(en.getKey()).split(" ")[0]]++; }
    var ok = DD.even.trunks * 10 <= DD.odd.trunks && DD.even.grass * 20 <= DD.odd.grass && DD.even.flowers * 20 <= DD.odd.flowers && twice === 0
      && asked.TREE > 0 && asked.FLOWERS > 0 && asked.GRASS > 0;
    var listeners = 0;
    for (var o = 0; o < DD.others.length; o++) if (DD.others[o].listens()) listeners++;
    var control = listeners === 0 && DD.odd.trunks > 100 && DD.odd.grass > 100 && DD.odd.flowers > 10;
    log.info("SERVERSCRIPT: DENIED DECORATIONS result=" + (ok ? "ok" : "BAD") + " control=" + (control ? "ok" : "BAD") + " denied=" + JSON.stringify(DD.even)
      + " allowed=" + JSON.stringify(DD.odd) + " asked=" + JSON.stringify(asked) + " more than once=" + twice + " listeners=" + listeners);
    log.info("SERVERSCRIPT: DENIED DECORATIONS trunks by block and biome " + JSON.stringify(DD.sources));
  }
}
