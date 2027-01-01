// worker J probe (issue 519): which of Alex's Caves' mixins merged into the classes they target, and the map decoration type the enum-extension mixin adds
var __p = String(java.lang.System.getProperty("legacyconnector.serverTickScript")).split("\\").join("/");
load(__p.substring(0, __p.lastIndexOf("/") + 1) + "lib.js");
if (tick == 5) {
  var out = "";
  function methodsOf(cls, needle) {
    var found = [];
    var ms = T(cls).class.getDeclaredMethods();
    for (var i = 0; i < ms.length; i++) if (String(ms[i].getName()).indexOf(needle) >= 0) found.push(String(ms[i].getName()));
    return found.join(",");
  }
  out += P("Frog merged finalizeSpawn handler", function () { return methodsOf("net.minecraft.world.entity.animal.frog.Frog", "ac_finalizeSpawn"); });
  out += P("MapDecoration merged render handler", function () { return methodsOf("net.minecraft.world.level.saveddata.maps.MapDecoration", "ac_render"); });
  out += P("PotionUtils stand-in merged getColor handler", function () { return methodsOf("org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyPotionUtils", "ac_getColor"); });
  out += P("AbstractMinecart merged tick handler", function () { return methodsOf("net.minecraft.world.entity.vehicle.AbstractMinecart", "ac_tick"); });
  out += P("FoodData merged eat handler + put-back", function () { return "ac_eat=" + methodsOf("net.minecraft.world.food.FoodData", "ac_eat") + " eat=" + methodsOf("net.minecraft.world.food.FoodData", "eat"); });
  out += P("ChunkStatus merged generate handler + put-back", function () { return "citadel_fillFromNoise=" + methodsOf("net.minecraft.world.level.chunk.status.ChunkStatus", "citadel_fillFromNoise") + " generate=" + methodsOf("net.minecraft.world.level.chunk.status.ChunkStatus", "generate"); });
  out += P("put-back eat runs", function () {
    var Items = T("net.minecraft.world.item.Items");
    var fd = new (T("net.minecraft.world.food.FoodData"))();
    fd.setFoodLevel(5);
    fd.eat(Items.COOKED_BEEF, new (T("net.minecraft.world.item.ItemStack"))(Items.COOKED_BEEF), null);
    return "food level " + fd.getFoodLevel();
  });
  out += P("extension constant", function () {
    var L = T("org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyMapDecorationType");
    var c = L.valueOf("AC_UNDERGROUND_CABIN");
    var holder = c.holder();
    return "ordinal=" + c.ordinal() + " extension=" + c.isExtension() + " frame=" + c.isRenderedOnFrame() + " color=" + c.getMapColor() + " holder=" + holder.unwrapKey().get().location()
      + " roundtrip=" + (L.of(holder) == c);
  });
  out += P("extension type in registry", function () {
    var BR = T("net.minecraft.core.registries.BuiltInRegistries");
    return String(BR.MAP_DECORATION_TYPE.containsKey(T("net.minecraft.resources.ResourceLocation").parse("legacyconnector:extension/ac_underground_cabin")));
  });
  out += P("frog variant holder", function () {
    var BR = T("net.minecraft.core.registries.BuiltInRegistries");
    var fv = BR.FROG_VARIANT.get(T("net.minecraft.resources.ResourceLocation").parse("alexscaves:primordial"));
    var h = T("org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat").holderOf(fv);
    return "holder=" + h + " bound=" + h.isBound();
  });
  out;
}
