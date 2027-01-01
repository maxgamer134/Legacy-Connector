// A mod's own loom, whose pattern is chosen with the game's button packet, and a mod's crossbow, which the mod itself places in the hand (silent-members1122.txt).
var SM = (function () {
  var T = Java.type, S = T('net.minecraft.world.item.ItemStack'), I = T('net.minecraft.world.item.Items'), BR = T('net.minecraft.core.registries.BuiltInRegistries'), P = T('net.minecraft.core.BlockPos');
  function on(f) { var o = ''; server.executeBlocking(function () { try { o = String(f(server.getPlayerList().getPlayers().get(0))); } catch (x) { o = 'failed ' + x; } }); return o; }
  function key(reg, re) { var k = null; reg.keySet().forEach(function (x) { if (k == null && re.test('' + x)) k = x; }); return k; }
  function text(s) { return s.isEmpty() ? '-' : '' + BR.ITEM.getKey(s.getItem()); }
  return {
    place: function () { return on(function (p) { var k = key(BR.BLOCK, /^patternbanners:.*loom/); p.level().setBlockAndUpdate(new P(0, 150, 2), BR.BLOCK.get(k).defaultBlockState()); return 'placed ' + k; }); },
    // the banner and the dye go where a player puts them: into the first and the third slot
    fill: function () {
      return on(function (p) {
        var m = p.containerMenu;
        if (!m.getSlot(0).mayPlace(new S(I.WHITE_BANNER)) || !m.getSlot(2).mayPlace(new S(I.RED_DYE))) return 'slots refuse';
        m.getSlot(0).set(new S(I.WHITE_BANNER)); m.getSlot(2).set(new S(I.RED_DYE, 4)); m.broadcastChanges();
        return 'filled ' + text(m.getSlot(0).getItem()) + ' ' + text(m.getSlot(2).getItem());
      });
    },
    // one click on the second pattern of the first row
    choose: function () {
      var s = mc.screen, x = s.getGuiLeft() + 60 + 14 + 7, y = s.getGuiTop() + 13 + 7;
      s.mouseClicked(x, y, 0); s.mouseReleased(x, y, 0);
      return 'clicked ' + s.getClass().getSimpleName();
    },
    result: function () {
      return on(function (p) {
        var r = p.containerMenu.getSlot(3).getItem(), l = r.get(T('net.minecraft.core.component.DataComponents').BANNER_PATTERNS);
        return 'result ' + text(r) + ' layers ' + (l == null ? 0 : l.layers().size());
      });
    },
    hold: function () { return on(function (p) { var k = key(BR.ITEM, /^crossbow:crossbow$/) || key(BR.ITEM, /^(?!minecraft).*:crossbow$/); p.getInventory().setItem(0, new S(BR.ITEM.get(k))); p.getInventory().setItem(1, new S(I.ARROW, 16)); return 'holds ' + k; }); }
  };
})();
