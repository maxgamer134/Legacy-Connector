// Dev probe (#307): what a legacy generator (1.7.10 and 1.12.2) sees while the End's void generates, and whether one that checks the ground
// the usual way (surface height, then "is the block under it solid") would build there. Controls: the same check in the overworld must say
// yes, and the running End still answers its emulated bedrock layer at y=-1. Then counts foreign blocks in the generated End chunks.
if (typeof VG === "undefined") VG = { stage: 0, end: {}, over: {}, i: 0, foreign: {}, solid: 0, errors: {} };
function vgNote(where, key) { where[key] = (where[key] || 0) + 1; }
if (VG.stage === 0 && tick >= 150) {
  VG.stage = 1;
  var tries = {
    "1.7.10": function () {
      var W = Java.type("legacyconnector.v1_7_10.net.minecraft.world.World");
      var Gen = Java.extend(Java.type("legacyconnector.v1_7_10.cpw.mods.fml.common.IWorldGenerator"), { generate: function (r, cx, cz, w, g, p) {
        try {
          var id = W.mcc$get$provider(w).dimensionId, x = cx * 16 + 8, z = cz * 16 + 8, h = w.getHeightValue(x, z);
          var build = !w.isAirBlock(x, h - 1, z) && w.getBlock(x, h - 1, z).getMaterial().isSolid();
          if (id == 0) vgNote(VG.over, "1.7.10 build=" + build);
          if (id == 1) vgNote(VG.end, "1.7.10 void=" + (h == 0) + " build=" + build + (h == 0 ? " topSolid=" + w.getTopSolidOrLiquidBlock(x, z) + " precip=" + w.getPrecipitationHeight(x, z) : ""));
        } catch (e) { vgNote(VG.errors, "1.7.10 " + e); }
      } });
      Java.type("legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameRegistry").registerWorldGenerator(new Gen(), 1000);
    },
    "1.12.2": function () {
      var P = Java.type("legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos");
      var L = Java.type("net.minecraft.world.level.Level");
      var Gen = Java.extend(Java.type("legacyconnector.v1_12_2.net.minecraftforge.fml.common.IWorldGenerator"), { generate: function (r, cx, cz, w, g, p) {
        try {
          var dim = w.mcc$levelObject().dimension(), x = cx * 16 + 8, z = cz * 16 + 8, h = w.getHeight(x, z), under = new P(x, h - 1, z);
          var build = !w.isAirBlock(under) && w.getBlockState(under).getMaterial().isSolid();
          if (dim == L.OVERWORLD) vgNote(VG.over, "1.12.2 build=" + build + " sea=" + w.getSeaLevel());
          if (dim == L.END) vgNote(VG.end, "1.12.2 void=" + (h == 0) + " build=" + build + " sea=" + w.getSeaLevel() + (h == 0 ? " topSolid=" + w.getTopSolidOrLiquidBlock(under).getY() + " precip=" + w.getPrecipitationHeight(under).getY() : ""));
        } catch (e) { vgNote(VG.errors, "1.12.2 " + e); }
      } });
      Java.type("legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry").registerWorldGenerator(new Gen(), 1000);
    }
  };
  for (var v in tries) try { tries[v](); } catch (e) { vgNote(VG.errors, v + " register: " + e); }
}
if (VG.stage === 1 && tick >= 153) {
  var RK = Java.type("net.minecraft.resources.ResourceKey"), RL = Java.type("net.minecraft.resources.ResourceLocation"), Regs = Java.type("net.minecraft.core.registries.Registries");
  var FULL = Java.type("net.minecraft.world.level.chunk.status.ChunkStatus").FULL, BP = Java.type("net.minecraft.core.BlockPos"), BR = Java.type("net.minecraft.core.registries.BuiltInRegistries");
  var end = server.getLevel(RK.create(Regs.DIMENSION, RL.parse("minecraft:the_end"))), over = server.overworld();
  // the ring between the main island and the outer islands (chunks 20-40 out) is all void; from 125 on there are islands too
  for (var k = 0; k < 8 && VG.i < 400; k++, VG.i++) {
    var far = VG.i >= 300, n = far ? VG.i - 300 : VG.i, side = far ? 10 : 20, cx = (far ? 125 : 22) + n % side, cz = (far ? 125 : 5) + ((n / side) | 0);
    if (VG.i % 8 === 0) over.getChunk(200 + n % side, 200 + ((n / side) | 0), FULL, true);
    var ch = end.getChunk(cx, cz, FULL, true), mp = new BP.MutableBlockPos();
    for (var x = 0; x < 16; x++) for (var z = 0; z < 16; z++) for (var y = 0; y < 120; y++) {
      var st = ch.getBlockState(mp.set((cx * 16 + x) | 0, y | 0, (cz * 16 + z) | 0));
      if (st.isAir()) continue;
      var id = String(BR.BLOCK.getKey(st.getBlock()));
      if (id == "minecraft:end_stone") { VG.solid++; continue; }
      if (id.indexOf("minecraft:chorus") === 0) continue;
      vgNote(VG.foreign, id + (y < 40 ? " (y<40)" : ""));
    }
  }
  if (VG.i >= 400) {
    VG.stage = 2;
    var live = "";
    try { live += " 1.7.10 " + Java.type("legacyconnector.v1_7_10.net.minecraft.world.World").mcc$wrap(end).isAirBlock(400, -1, 100); } catch (e) { live += " " + e; }
    try { live += " 1.12.2 " + Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122").wrap(end).isAirBlock(new (Java.type("legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos"))(400, -1, 100)); } catch (e) { live += " " + e; }
    log.info("SERVERSCRIPT: VOID GENERATORS end=" + JSON.stringify(VG.end) + "\n   overworld (control, build=true expected)=" + JSON.stringify(VG.over) + "\n   running End, air at y=-1 (control, false expected):" + live
      + "\n   end stone blocks=" + VG.solid + " foreign=" + JSON.stringify(VG.foreign) + "\n   errors=" + JSON.stringify(VG.errors));
  }
}
