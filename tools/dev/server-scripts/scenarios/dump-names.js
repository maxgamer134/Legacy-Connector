// Dumps the legacy content of a running pack for the name mapping lists (docs/wiki/Name-Mappings.md): one tab-separated line per entry,
//   NAMES <kind> <modid> <legacy key> <current name> <display name>
// kinds as the lists name them: dimension (key: the dimension id), biome (the biome id; an unlisted biome, numbered per dimension by its
// mod, by its name), block-item (the derived id path, the key the layer looks names up by), effect (the potion id). tools/dev/names_add.py reads the log.
// Tick script (-PserverTickScript), lib.js not needed. -Dnames.mods=<modid,...> limits the dump to those mods (default: all).
if (typeof ND === "undefined") ND = { tick: 0 };
(function () {
  ND.tick++;
  if (ND.tick != 5) return;
  var only = String(java.lang.System.getProperty("names.mods", "")).toLowerCase().split(",").filter(function (s) { return s.length > 0; });
  function wanted(mod) { return mod != null && (only.length == 0 || only.indexOf(String(mod).toLowerCase()) >= 0); }
  function clean(s) { return s == null ? "" : String(s).replace(/[\t\r\n]/g, " "); }
  var out = [], n = { dimension: 0, biome: 0, "block-item": 0, effect: 0 };
  function line(kind, mod, key, name, display) {
    if (!wanted(mod)) return;
    out.push(["NAMES", kind, String(mod).toLowerCase(), clean(key), clean(name), clean(display)].join("\t"));
    n[kind]++;
  }
  var NM = Java.type("org.kylebeep.legacyconnector.core.NameMappings");
  var Kind = Java.type("org.kylebeep.legacyconnector.core.NameMappings$Kind");
  try {
    var DM = Java.type("legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager");
    var LD = Java.type("org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions");
    var ids = DM.mcc$modDimensions().keySet().iterator();
    while (ids.hasNext()) {
      var d = ids.next(), owner = DM.mcc$owner(d), p = LD.provider(d), display = "";
      try { display = p == null ? "" : p.getDimensionName(); } catch (e) {}
      line("dimension", owner, d, LD.id(d).getPath(), display);
    }
  } catch (e) { log.warn("dimensions: " + e); }
  try {
    var B = Java.type("legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase");
    var list = B.getBiomeGenArray();
    for (var i = 0; i < list.length; i++) {
      var b = list[i];
      if (b == null || b.mcc$owner == null || b.getClass().getName().startsWith("legacyconnector.")) continue;
      line("biome", b.mcc$owner, b.biomeID, b.mcc$modernId().getPath(), b.biomeName);
    }
    var unlisted = B.mcc$unlistedBiomes();
    for (var i = 0; i < unlisted.size(); i++) {
      var b = unlisted.get(i);
      line("biome", b.mcc$owner, String(b.biomeName).toLowerCase(), b.mcc$modernId().getPath(), b.biomeName);
    }
  } catch (e) { log.warn("biomes 1.7.10: " + e); }
  try {
    var BR = Java.type("net.minecraft.core.registries.BuiltInRegistries");
    var LMods = Java.type("org.kylebeep.legacyconnector.core.LegacyMods");
    var seen = {}, legacyNs = {};
    var all = LMods.all();
    for (var i = 0; i < all.size(); i++) if (all.get(i).modernId != null) legacyNs[String(all.get(i).modernId)] = 1;
    function walk(registry, isBlock) {
      var it = registry.keySet().iterator();
      while (it.hasNext()) {
        var id = it.next(), ns = id.getNamespace();
        if (!legacyNs[String(ns)]) continue;
        var derived = NM.derived(Kind.BLOCK_ITEM, id).getPath();
        if (seen[ns + ":" + derived]) continue;
        seen[ns + ":" + derived] = 1;
        var display = "";
        try {
          display = isBlock ? registry.get(id).getName().getString() : registry.get(id).getDefaultInstance().getHoverName().getString();
        } catch (e) {}
        line("block-item", ns, derived, id.getPath(), display);
      }
    }
    walk(BR.BLOCK, true);
    walk(BR.ITEM, false);
    // effects of legacy potions (key: the potion id; the id is <mod>:<name key> or <mod>:legacy_potion_<id>)
    var PB = Java.type("org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge");
    var eff = BR.MOB_EFFECT.keySet().iterator();
    while (eff.hasNext()) {
      var id = eff.next(), potion = PB.legacyOf(BR.MOB_EFFECT.get(id));
      if (potion == null) continue;
      var shown = "";
      try { shown = BR.MOB_EFFECT.get(id).getDisplayName().getString(); } catch (e) {}
      line("effect", id.getNamespace(), potion.id, id.getPath(), shown);
    }
  } catch (e) { log.warn("blocks/items/effects: " + e); }
  log.info("NAMESDUMP " + JSON.stringify(n) + "\n" + out.join("\n"));
  server.halt(false);
})();
