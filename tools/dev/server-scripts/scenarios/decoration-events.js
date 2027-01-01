// Dev probe: do mods that generate from Forge's DecorateBiomeEvent.Decorate kinds (Botania's flowers on FLOWERS, Actually Additions' wild plants)
// generate in the overworld? Generates 400 fresh overworld chunks and counts the plants per namespace. Control: vanilla's own plants must be there.
if (typeof DE === "undefined") DE = { i: 0, done: false, count: {} };
if (!DE.done && tick >= 150) {
  var FULL = Java.type("net.minecraft.world.level.chunk.status.ChunkStatus").FULL, BP = Java.type("net.minecraft.core.BlockPos"), BR = Java.type("net.minecraft.core.registries.BuiltInRegistries");
  var over = server.overworld(), Bush = Java.type("net.minecraft.world.level.block.BushBlock"), mp = new BP.MutableBlockPos();
  for (var k = 0; k < 8 && DE.i < 400; k++, DE.i++) {
    var cx = 300 + DE.i % 20, cz = 300 + ((DE.i / 20) | 0), ch = over.getChunk(cx, cz, FULL, true);
    for (var x = 0; x < 16; x++) for (var z = 0; z < 16; z++) for (var y = 50; y < 160; y++) {
      var st = ch.getBlockState(mp.set((cx * 16 + x) | 0, y | 0, (cz * 16 + z) | 0));
      if (st.isAir()) continue;
      var id = String(BR.BLOCK.getKey(st.getBlock()));
      if (id.indexOf("minecraft:") === 0 && !(st.getBlock() instanceof Bush)) continue;
      DE.count[id] = (DE.count[id] || 0) + 1;
    }
  }
  if (DE.i >= 400) {
    DE.done = true;
    log.info("SERVERSCRIPT: DECORATION EVENTS " + JSON.stringify(DE.count));
  }
}
