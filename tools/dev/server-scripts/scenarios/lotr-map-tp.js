// Load-on-read scope check (docs/wiki/Performance.md, "Chunk reads"): LOTR's map teleport (M key) handler reads
// World.getTopSolidOrLiquidBlock for a far, never generated column, then runs /tp there. Inside World.mcc$loadingReads (the scope the
// layer sets around server packet handlers, commands and teleporter placement) it must land on the real ground; outside it the height
// read must not wait for generation (answers sea level). Prepend lib.js. One line: LOTRMAPTP ...
if (typeof LM === "undefined") LM = { tick: 0 };
(function () {
  LM.tick++;
  if (LM.tick != 20) return;
  var out = [];
  try {
    var W = T("legacyconnector.v1_7_10.net.minecraft.world.World");
    var RL = T("net.minecraft.resources.ResourceLocation");
    var RK = T("net.minecraft.resources.ResourceKey");
    var Reg = T("net.minecraft.core.registries.Registries");
    var me = server.getLevel(RK.create(Reg.DIMENSION, RL.parse("lotr:middle_earth")));
    var sp = realPlayer("MapTp");
    server.getPlayerList().op(sp.getGameProfile());
    sp.teleportTo(me, 0.5, 120, 0.5, 0, 0);
    var lp = legacy(sp);
    var LD = T("org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions");
    var DM = T("legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager");
    var loader = null, ids = DM.mcc$modDimensions().keySet().iterator();
    while (ids.hasNext()) { var d = ids.next(); if (LD.levelKey(d).equals(me.dimension()) && LD.provider(d) != null) loader = LD.provider(d).getClass().getClassLoader(); }
    var Cls = T("java.lang.Class"), Int = T("java.lang.Integer");
    var pk = Cls.forName("lotr.common.network.LOTRPacketMapTp", true, loader);
    var hd = Cls.forName("lotr.common.network.LOTRPacketMapTp$Handler", true, loader);
    var MC = T("legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.MessageContext");
    var Side = T("legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side");
    var EPMP = T("legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP");
    var ctx = new MC(Side.SERVER, EPMP.mcc$get$playerNetServerHandler(lp));
    var handler = hd.getConstructor().newInstance();
    function fire(x, z, scoped) {
      var packet = pk.getConstructor(Int.TYPE, Int.TYPE).newInstance(x, z);
      var t0 = java.lang.System.nanoTime();
      var run = function () { handler.onMessage(packet, ctx); };
      if (scoped) W.mcc$loadingReads(run); else run();
      var ms = (java.lang.System.nanoTime() - t0) / 1e6;
      var cx = x >> 4, cz = z >> 4;
      var ground = me.hasChunk(cx, cz) ? me.getHeight(T("net.minecraft.world.level.levelgen.Heightmap$Types").MOTION_BLOCKING_NO_LEAVES, x, z) : "unloaded";
      return (scoped ? "scoped" : "unscoped") + " (" + x + "," + z + "): landed y=" + Math.floor(sp.getY()) + " ground=" + ground
          + " sea=" + me.getSeaLevel() + " dim=" + sp.level().dimension().location() + " " + ms.toFixed(0) + "ms";
    }
    out.push(fire(20000, 20000, true));
    out.push(fire(-24000, 18000, true));
    out.push(fire(30000, -26000, false));
  } catch (e) {
    out.push("threw " + e + (e.getStackTrace ? " at " + e.getStackTrace()[0] : ""));
  }
  log.info("LOTRMAPTP\n" + out.join("\n"));
  server.halt(false);
})();
