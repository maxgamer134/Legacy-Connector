// Recipes of old mods that ask which grid they lie in and where (old-grid-place.txt).
var OG = (function () {
  var T = Java.type, S = T('net.minecraft.world.item.ItemStack'), I = T('net.minecraft.world.item.Items'), BL = T('net.minecraft.world.level.block.Blocks'), BR = T('net.minecraft.core.registries.BuiltInRegistries');
  var TABLE = new (T('net.minecraft.core.BlockPos'))(0, 149, 2), CLICK = T('net.minecraft.world.inventory.ClickType');
  function on(f) { var o = ''; server.executeBlocking(function () { try { o = String(f(server.overworld(), server.getPlayerList().getPlayers().get(0))); } catch (x) { o = 'failed ' + x; } }); return o; }
  function name(s) { return s.isEmpty() ? '-' : String(BR.ITEM.getKey(s.getItem())); }
  function table(level, player) {
    level.setBlockAndUpdate(TABLE, BL.CRAFTING_TABLE.defaultBlockState());
    player.openMenu(level.getBlockState(TABLE).getMenuProvider(level, TABLE));
    return player.containerMenu;
  }
  // the grid's slots filled: {slot: stack}; what the result slot says; the grid emptied again
  function made(menu, n, at) {
    for (var i = 0; i < n; i++) menu.getSlot(1 + i).set(S.EMPTY);
    for (var k in at) menu.getSlot(1 + Number(k)).set(at[k].copy());
    var out = name(menu.getSlot(0).getItem());
    for (var j = 0; j < n; j++) menu.getSlot(1 + j).set(S.EMPTY);
    return out;
  }
  function sword() { return new (T('legacyconnector.v1_7_10.net.minecraft.item.ItemStack'))(T('com.rwtema.extrautils.ExtraUtils').ethericSword)['mcc$modern']().copy(); }
  return {
    // Extra Utilities: an ethereal sword alone gives a soul, in the player's own four slots only
    soul: function () {
      return on(function (level, player) {
        var s = sword(), hand = 0, tab = 0, what = '-', i, at;
        for (i = 0; i < 4; i++) { at = {}; at[i] = s; var r = made(player.inventoryMenu, 4, at); if (r !== '-') { hand++; what = r; } }
        var m = table(level, player);
        for (i = 0; i < 9; i++) { at = {}; at[i] = s; if (made(m, 9, at) !== '-') tab++; }
        player.closeContainer();
        return 'SOUL by hand ' + hand + ' of 4 ' + what + ', in the table ' + tab + ' of 9';
      });
    },
    // and is taken out with the mouse
    take: function () {
      return on(function (level, player) {
        var m = player.inventoryMenu; m.getSlot(4).set(sword()); m.clicked(0, 0, CLICK.PICKUP, player);
        var o = name(m.getCarried()) + ', left ' + name(m.getSlot(4).getItem());
        m.setCarried(S.EMPTY); m.getSlot(4).set(S.EMPTY);
        return 'TAKEN ' + o;
      });
    },
    // Extra Alchemy: a potion in the middle of the table and two or more empty bottles round it
    split: function () {
      return on(function (level, player) {
        var p = T('net.minecraft.world.item.alchemy.PotionContents').createItemStack(I.POTION, T('net.minecraft.world.item.alchemy.Potions').SWIFTNESS), b = new S(I.GLASS_BOTTLE);
        var hand = made(player.inventoryMenu, 4, { 0: p, 1: b, 2: b }), m = table(level, player);
        var o = 'SPLIT beside ' + made(m, 9, { 3: b, 4: p, 5: b }) + ', corners ' + made(m, 9, { 0: b, 4: p, 8: b }) + ', top row ' + made(m, 9, { 0: b, 1: p, 2: b }) + ', by hand ' + hand;
        player.closeContainer();
        return o;
      });
    },
    // the same left standing in an open table for the picture: in the middle row, or in the top row
    table: function (row) {
      return on(function (level, player) {
        var p = T('net.minecraft.world.item.alchemy.PotionContents').createItemStack(I.POTION, T('net.minecraft.world.item.alchemy.Potions').SWIFTNESS), m = table(level, player), at = 3 * row;
        m.getSlot(1 + at).set(new S(I.GLASS_BOTTLE)); m.getSlot(2 + at).set(p); m.getSlot(3 + at).set(new S(I.GLASS_BOTTLE));
        var out = m.getSlot(0).getItem();
        return 'TABLE row ' + row + ' ' + name(out) + ' x' + out.getCount();
      });
    },
    close: function () { return on(function (level, player) { player.closeContainer(); player.getInventory().clearContent(); return 'closed'; }); },
    show: function () {
      return on(function (level, player) { player.getInventory().setItem(0, sword()); player.inventoryMenu.getSlot(1).set(sword()); return 'shown'; });
    }
  };
})();
