// #716 Wintercraft: in December and January its init writes temperature 0 and setEnableSnow() into every vanilla overworld biome and its mutated variants
// (config "Enable Snowing in Every Biome ..."). Lines "WC:": what BiomeGenBase.mcc$climateChanges lists; per modern biome the climate the game shipped, the one after
// the biome modifiers, and the grass colour of each (from the client jar's colormap; swamp and badlands have fixed colours); the render shape of the mod's blocks.
// Expected: every biome a 1.7.10 biome stands on is 0.0 with precipitation; the controls (warm_ocean, meadow, cherry_grove, and without the fixtures nether_wastes, the_end) are unchanged.
// Optional fixtures (hand-made test jars, not in the repository): a 1.6.4 mod setting the Nether to 0.3 with snow and the ocean's rainfall to 0.9 (next to
// Wintercraft's temperature 0: both must arrive), a 1.8.9 mod setting the End to 0.1 with red water and only ForestHills to 0.33 (forest must stay at 0.0),
// with blocks of render type 3 (MODEL), -1, -2, 40 (INVISIBLE) and 2 (ENTITYBLOCK_ANIMATED).
// The blocks with render type -2 (snow globe, candle, ornament, fireplace) are INVISIBLE (their tile renderer draws them), the freezer is MODEL.
var R = Java.type("net.minecraft.core.registries.Registries");
var RL = Java.type("net.minecraft.resources.ResourceLocation");
var BP = Java.type("net.minecraft.core.BlockPos");
function wc(s) { log.info("WC: " + s); }
if (tick == 20) {
  var colors = null;
  try {
    var img = Java.type("javax.imageio.ImageIO").read(Java.type("net.minecraft.world.level.biome.Biome").class.getResourceAsStream("/assets/minecraft/textures/colormap/grass.png"));
    colors = function (t, d) {
      t = Math.max(0, Math.min(1, t)); d = Math.max(0, Math.min(1, d)) * t;
      return (img.getRGB(Math.floor((1 - t) * 255), Math.floor((1 - d) * 255)) & 0xFFFFFF).toString(16);
    };
  } catch (e) { wc("no colormap: " + e); }
  var BG = Java.type("legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase");
  var edits = BG.mcc$climateChanges(), ids = [];
  edits.keySet().forEach(function (b) { ids.push(b.biomeID); });
  wc("climateChanges count=" + edits.size() + " ids=" + ids.join(","));
  wc("owner of ocean=" + BG.mcc$biomeOrOcean(0).mcc$owner + " birch=" + BG.mcc$biomeOrOcean(27).mcc$owner);
  var reg = server.registryAccess().registryOrThrow(R.BIOME);
  var names = [];
  reg.keySet().forEach(function (id) { if ("" + id.getNamespace() == "minecraft") names.push("" + id.getPath()); });
  names.sort().forEach(function (n) {
    var b = reg.get(RL.parse("minecraft:" + n));
    var was = b.modifiableBiomeInfo().getOriginalBiomeInfo().climateSettings(), now = b.modifiableBiomeInfo().get().climateSettings();
    var changed = was.temperature() != now.temperature() || was.downfall() != now.downfall() || was.hasPrecipitation() != now.hasPrecipitation();
    wc((changed ? "CHANGED " : "native  ") + n + " temp " + was.temperature().toFixed(2) + " -> " + b.getBaseTemperature().toFixed(2) + " precip " + was.hasPrecipitation() + " -> "
        + b.hasPrecipitation() + " rain " + was.downfall().toFixed(2) + " -> " + now.downfall().toFixed(2) + " water " + b.getWaterColor().toString(16) + " snows=" + (b.hasPrecipitation() && b.coldEnoughToSnow(new BP(0, 64, 0)))
        + (colors ? " grass " + colors(was.temperature(), was.downfall()) + " -> " + colors(now.temperature(), now.downfall()) : ""));
  });
  Java.type("net.minecraft.core.registries.BuiltInRegistries").BLOCK.forEach(function (block) {
    var id = "" + block.builtInRegistryHolder().key().location();
    if (id.indexOf("wintercraft:") == 0 || id.indexOf("fix189:") == 0) wc("block " + id + " shape=" + block.defaultBlockState().getRenderShape());
  });
  // the generated terrain at spawn: snow layers on the surface, by biome
  var level = server.overworld(), at = level.getSharedSpawnPos(), T = Java.type("net.minecraft.world.level.levelgen.Heightmap$Types"), count = {};
  for (var x = 0; x < 16; x++) for (var z = 0; z < 16; z++) {
    var top = level.getHeightmapPos(T.WORLD_SURFACE, new BP((at.getX() & ~15) + x, 0, (at.getZ() & ~15) + z));
    var k = level.getBiome(top).unwrapKey().get().location() + " " + level.getBlockState(top.below()).getBlock();
    count[k] = (count[k] || 0) + 1;
  }
  wc("spawn chunk surface " + JSON.stringify(count));
}
