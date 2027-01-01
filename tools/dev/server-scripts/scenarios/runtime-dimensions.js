// Dev probe: dimensions a mod registers while the world runs (ages, RFTools dimensions). For every layer whose mods registered a provider type:
// asks for a free id, registers it, makes its level, reads the level's key, puts a gold block into it and reads it back through the mod API.
// Second launch over the same world: a mod that registers its dimensions from its saved data (Mystcraft) finds the block again under the same key.
if (typeof RD === "undefined") RD = { done: false };
if (!RD.done && tick >= 20) {
  RD.done = true;
  var BP = Java.type("net.minecraft.core.BlockPos"), Blocks = Java.type("net.minecraft.world.level.block.Blocks"), at = new BP(3, 200, 3);
  var lanes = {
    "1.7.10": function (say) {
      var DM = Java.type("legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager");
      var LD = Java.type("org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions");
      var RT = Java.type("org.kylebeep.legacyconnector.v1_7_10.dimension.RuntimeDimensions");
      var all = Java.from(DM.mcc$modDimensions().keySet()), known = all.filter(function (id) { return DM.mcc$registered(id); });
      var types = all.filter(function (id) { return !DM.mcc$registered(id); });
      types.forEach(function (id) { say("type " + LD.label(id) + " placeholder=" + LD.emptyPlaceholder(server.getLevel(LD.levelKey(id)))); });
      known.forEach(function (id) {
        var level = RT.getOrCreate(server, id);
        if (level != null && level.getBlockState(at).is(Blocks.GOLD_BLOCK)) say("restart " + level.dimension().location() + ": the block is still there");
      });
      types.concat(known.map(function (id) { return DM.getProviderType(id); })).filter(function (t, i, a) { return a.indexOf(t) === i; }).slice(0, 3).forEach(function (type) {
        var id = DM.getNextFreeDimId();
        DM.registerDimension(id, type);
        DM.initDimension(id);
        var w = DM.getWorld(id), level = w == null ? null : w.mcc$levelObject();
        if (level == null) return say("new " + id + " of type " + type + ": NO LEVEL");
        level.setBlockAndUpdate(at, Blocks.GOLD_BLOCK.defaultBlockState());
        var provider = Java.type("legacyconnector.v1_7_10.net.minecraft.world.World").mcc$get$provider(w);
        var ok = String(level.dimension().location()).indexOf("_" + id) > 0 && !w.isAirBlock(3, 200, 3) && provider.dimensionId == id;
        say("new " + level.dimension().location() + " of type " + type + " " + provider.getClass().getName() + ": " + (ok ? "PASS" : "WRONG"));
      });
    },
    "1.12.2": function (say) {
      var DM = Java.type("legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager");
      var P = Java.type("legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos");
      Java.from(Java.type("legacyconnector.v1_12_2.net.minecraft.world.DimensionType").values()).filter(function (t) { return t.mcc$providerClass() != null; }).slice(0, 3).forEach(function (type) {
        var ids = [];
        for (var i = 0; i < 2; i++) {
          var id = DM.getNextFreeDimId();
          ids.push(id);
          DM.registerDimension(id, type);
          DM.initDimension(id);
          var w = DM.getWorld(id), level = w == null ? null : w.mcc$levelObject();
          if (level == null) { say("new " + id + " of type " + type.getName() + ": NO LEVEL"); continue; }
          level.setBlockAndUpdate(at, Blocks.GOLD_BLOCK.defaultBlockState());
          var ok = String(level.dimension().location()).indexOf("_" + id) > 0 && !w.isAirBlock(new P(3, 200, 3)) && DM.mcc$idOf(level.dimension()) == id;
          say("new " + level.dimension().location() + " of type " + type.getName() + ": " + (ok ? "PASS" : "WRONG"));
        }
      });
    }
  };
  for (var lane in lanes) {
    var out = [];
    try { lanes[lane](function (s) { out.push(s); }); } catch (e) { out.push("FAILED " + e); }
    log.info("SERVERSCRIPT: RUNTIME DIMENSIONS " + lane + " " + out.join("; "));
  }
}
