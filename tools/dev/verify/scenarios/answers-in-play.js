// Answers of the old API a real mod reads in a running game (answers-in-play.txt).
var AP = (function () {
  var T = Java.type, M = T('legacyconnector.v1_12_2.net.minecraft.client.Minecraft'), FS = T('org.kylebeep.legacyconnector.v1_12_2.client.ConfigScreens1122');
  function named(name) { return T('java.lang.Class').forName(name, true, M.class.getClassLoader()); }
  function all(list, seen) {
    for (var i = 0; i < list.size(); i++) {
      var e = list.get(i);
      // a category without a comment has none in Forge either
      if (!e.isProperty()) { if (e.getChildElements() != null) all(e.getChildElements(), seen); continue; }
      seen.one = e;
      try { var c = e.getComment(); seen.n++; if (c == null) seen.none.push(e.getName()); else if (c.length == 0) seen.empty++; } catch (x) { seen.failed.push(e.getName() + ' ' + x); }
    }
  }
  // the mod's own line, standing for a setting without a comment
  function bare(line) {
    var P = T('legacyconnector.v1_12_2.net.minecraftforge.common.config.Property'), f = named('legacyconnector.v1_12_2.net.minecraftforge.common.config.ConfigElement').getDeclaredField('prop');
    f.setAccessible(true); f.set(line, new P('size', '5', P.class.getDeclaredMethod('getType').getReturnType().getEnumConstants()[1]));
    try { return 'says [' + line.getComment() + ']'; } catch (x) { return 'fails ' + x; }
  }
  return {
    // the mod's own config screen and every line of it, whose comment its class puts together
    config: function (id) {
      var factory = FS.factoryFor(id);
      if (factory == null) return 'no factory';
      var screen = factory.createConfigGui(null), seen = { n: 0, empty: 0, none: [], failed: [] };
      M.getMinecraft().displayGuiScreen(screen);
      all(screen.configElements, seen);
      return id + ' settings ' + (seen.n > 0) + ' none ' + seen.none.length + ' failed ' + seen.failed.length + ', without a comment it ' + bare(seen.one) + ' (' + seen.n + ', empty ' + seen.empty + ', ' + seen.one.getClass().getName() + ')';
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
    // settings without a comment have no empty comment line in the files mods saved (one between other lines of a comment is the mod's own)
    files: function () {
      var F = T('java.nio.file.Files'), n = 0, odd = [], all = F.walk(mc.gameDirectory.toPath().resolve('config')).iterator();
      while (all.hasNext()) {
        var f = all.next();
        if (!/\.cfg$/.test('' + f)) continue;
        n++;
        if (/\n(?![ \t]*#)[^\n]*\n[ \t]*#[ \t]*\r?\n(?![ \t]*#)/.test('' + new (T('java.lang.String'))(F.readAllBytes(f), 'UTF-8'))) odd.push('' + f.getFileName());
      }
      return 'files ' + (n > 0) + ' with an empty comment ' + odd.length + ' of ' + n + ' ' + odd.slice(0, 5);
    },
    ingredient: function () {
      var H = T('legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper');
      return 'a number is ' + H.getIngredient(T('java.lang.Integer').valueOf(5)) + ', an ore name is ' + (H.getIngredient('ingotIron').getMatchingStacks().length > 0);
    }
  };
})();
