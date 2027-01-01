// Dimension names and the old keys (docs/wiki/Mod-Dimensions.md, "Dimension names"), as a tick script (-PserverTickScript, lib.js not needed).
// System property dimtest.phase:
//  - "write": loads chunk 0,0 of legacy dimension dimtest.id (default 100), puts a gold block at 0,200,0, saves and stops. Run it with
//    dimensions.names = none, then rename the dimension's folder to the old key's (dimensions/legacyconnector/dim_<id>), as a world of an
//    older version has it.
//  - "check" (default): logs every legacy dimension's key and whether legacyconnector:dim_<id> and legacyconnector:dim/<id> reach its
//    level, runs "/execute in legacyconnector:dim_<id>", and (after "write") whether the gold block is still there:
//      DIMNAMES <id> -> <key> level=<bool> oldAlias=<bool> slashAlias=<bool> idOf=<id>
//      DIMNAMES marker=<block> folder=<storage folder of the level>
if (typeof DT === "undefined") {
  DT = { tick: 0 };
}
(function () {
  DT.tick++;
  if (DT.tick != 5 && DT.tick != 25) return;
  var Sys = Java.type("java.lang.System");
  var RK = Java.type("net.minecraft.resources.ResourceKey"), RL = Java.type("net.minecraft.resources.ResourceLocation");
  var Reg = Java.type("net.minecraft.core.registries.Registries");
  var LD = Java.type("org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions");
  var DM = Java.type("legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager");
  var BP = Java.type("net.minecraft.core.BlockPos");
  var phase = Sys.getProperty("dimtest.phase", "check"), id = parseInt(Sys.getProperty("dimtest.id", "100"));
  function L(n) { return server.getLevel(RK.create(Reg.DIMENSION, RL.parse(n))); }
  var level = server.getLevel(LD.levelKey(id));
  if (DT.tick == 5) {
    if (level == null) { log.info("DIMNAMES no level for dimension " + id); server.halt(false); return; }
    level.getChunk(0, 0); // loads (generates) it
    if (phase == "write") {
      level.setBlock(new BP(0, 200, 0), Java.type("net.minecraft.world.level.block.Blocks").GOLD_BLOCK.defaultBlockState(), 3);
      log.info("DIMNAMES wrote marker in " + level.dimension().location());
    }
    return;
  }
  if (phase == "write") {
    server.saveAllChunks(false, true, true);
    log.info("DIMNAMES saved");
    server.halt(false);
    return;
  }
  var out = [];
  var ids = DM.mcc$modDimensions().keySet().iterator();
  while (ids.hasNext()) {
    var d = ids.next();
    var key = LD.levelKey(d), lvl = server.getLevel(key);
    var a1 = L("legacyconnector:dim_" + d), a2 = L("legacyconnector:dim/" + d);
    out.push(d + " -> " + key.location() + " level=" + (lvl != null) + " oldAlias=" + (lvl != null && a1 == lvl) + " slashAlias=" + (lvl != null && a2 == lvl)
        + " idOf=" + LD.idOf(key.location()));
  }
  var cmd = server.getCommands().getDispatcher().execute("execute in legacyconnector:dim_" + id + " run time query gametime", server.createCommandSourceStack());
  out.push("command result=" + cmd);
  out.push("marker=" + level.getBlockState(new BP(0, 200, 0)).getBlock() + " folder=" + Java.type("net.minecraft.world.level.dimension.DimensionType").getStorageFolder(level.dimension(), Java.type("java.nio.file.Path").of("world")));
  log.info("DIMNAMES\n" + out.join("\n"));
  server.halt(false);
})();
