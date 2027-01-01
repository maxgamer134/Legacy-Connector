// Which legacy biomes each mod dimension's chunk manager answers, and what the layer maps them to (docs/wiki/Mod-Dimensions.md).
// Tick script (-PserverTickScript, lib.js not needed). One line per dimension:
//   DIMBIOMES <key> <legacy class>#<biomeID>/<modern id>[unlisted]=count ... -> <mapped modern biome>=count ...
if (typeof DB === "undefined") {
  DB = { tick: 0 };
}
(function () {
  DB.tick++;
  if (DB.tick != 5) return;
  var LD = Java.type("org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions");
  var DM = Java.type("legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager");
  var out = [];
  var ids = DM.mcc$modDimensions().keySet().iterator();
  while (ids.hasNext()) {
    var d = ids.next();
    var key = LD.levelKey(d), level = server.getLevel(key);
    var provider = LD.provider(d);
    if (provider == null) { out.push(key.location() + " no provider"); continue; }
    var legacy = {}, mapped = {};
    try {
      for (var x = -2000; x < 2000; x += 97) {
        for (var z = -2000; z < 2000; z += 97) {
          var b = provider.worldChunkMgr != null ? provider.worldChunkMgr.getBiomeGenAt(x, z)
              : Java.type("legacyconnector.v1_7_10.net.minecraft.world.World").mcc$customBiome(provider, Java.type("legacyconnector.v1_7_10.net.minecraft.world.World").mcc$wrap(level), x, z);
          var n = b == null ? "null" : b.getClass().getSimpleName() + "#" + b.biomeID + "/" + b.mcc$modernId() + (b.mcc$isUnlisted() ? "[unlisted]" : "");
          legacy[n] = (legacy[n] || 0) + 1;
          if (level != null) {
            var m = level.getChunkSource().getGenerator().getBiomeSource().getNoiseBiome(x >> 2, 16, z >> 2, null).unwrapKey().get().location().toString();
            mapped[m] = (mapped[m] || 0) + 1;
          }
        }
      }
    } catch (e) {
      out.push(key.location() + " threw " + e);
      continue;
    }
    function top(o) { return Object.keys(o).sort(function (a, b) { return o[b] - o[a]; }).slice(0, 8).map(function (k) { return k + "=" + o[k]; }).join(" "); }
    out.push(key.location() + " " + (provider.worldChunkMgr == null ? provider.getClass().getName() + " (no chunk manager)" : provider.worldChunkMgr.getClass().getName()) + ": " + top(legacy) + " -> " + top(mapped));
  }
  log.info("DIMBIOMES\n" + out.join("\n"));
  server.halt(false);
})();
