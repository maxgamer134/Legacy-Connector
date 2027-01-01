// Answers of the old API a real mod reads in a running game (answers-in-play.txt).
var AP = (function () {
  var T = Java.type, M = T('legacyconnector.v1_12_2.net.minecraft.client.Minecraft'), FS = T('org.kylebeep.legacyconnector.v1_12_2.client.ConfigScreens1122');
  function named(name) { return T('java.lang.Class').forName(name, true, M.class.getClassLoader()); }
  function all(list, seen) {
    for (var i = 0; i < list.size(); i++) {
      var e = list.get(i);
      try { var c = e.getComment(); seen.n++; if (c == null) seen.none.push(e.getName()); else if (c.length == 0) seen.empty++; } catch (x) { seen.failed.push(e.getName() + ' ' + x); }
      if (!e.isProperty() && e.getChildElements() != null) all(e.getChildElements(), seen);
    }
  }
  return {
    // the mod's own config screen and every line of it, whose comment its class puts together
    config: function (id) {
      var factory = FS.factoryFor(id);
      if (factory == null) return 'no factory';
      var screen = factory.createConfigGui(null), seen = { n: 0, empty: 0, none: [], failed: [] };
      M.getMinecraft().displayGuiScreen(screen);
      all(screen.configElements, seen);
      return id + ' ' + screen.getClass().getSimpleName() + ' lines ' + (seen.n > 0) + ' none ' + seen.none.length + ' failed ' + seen.failed.length + ' of ' + seen.n + ', empty ' + seen.empty + (seen.none.length ? ' ' + seen.none.slice(0, 5) : '') + (seen.failed.length ? ' ' + seen.failed.slice(0, 3) : '');
    },
    // the biomes the game has as oceans, asked as a mod's own layer asks (a protected method of the class it extends)
    oceans: function () {
      var layer = T('legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayer').class, int = T('java.lang.Integer').TYPE, list = T('legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager').oceanBiomes;
      var Gen = T('legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase'), ask = null, ms = layer.getDeclaredMethods(), yes = [], no = [];
      for (var i = 0; i < ms.length; i++) if (ms[i].getName() == 'isBiomeOceanic') ask = ms[i];
      ask.setAccessible(true);
      for (var k = 0; k < list.size(); k++) { var b = list.get(k); (ask.invoke(null, T('java.lang.Integer').valueOf(Gen.mcc$get$biomeID ? Gen.mcc$get$biomeID(b) : b.biomeID)) ? yes : no).push('' + b.biomeName); }
      return 'oceans ' + yes.length + ' not taken ' + no.length + ' plains ' + ask.invoke(null, T('java.lang.Integer').valueOf(1)) + ': ' + yes.join(', ') + ' / ' + no.join(', ');
    },
    ingredient: function () {
      var H = T('legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper');
      return 'a number is ' + H.getIngredient(T('java.lang.Integer').valueOf(5)) + ', an ore name is ' + (H.getIngredient('ingotIron').getMatchingStacks().length > 0);
    }
  };
})();
