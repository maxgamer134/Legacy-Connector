// Stacks in mods' own messages between a client and a dedicated server (sent-stacks-server.txt). Loaded on both sides: what the server sends is compared with
// the same stack of the player's inventory, which the game itself keeps the same on both sides.
var SS = (function () {
  var T = Java.type, S = T('net.minecraft.world.item.ItemStack'), I = T('net.minecraft.world.item.Items'), D = T('net.minecraft.core.component.DataComponents');
  var C = T('net.minecraft.network.chat.Component'), R = T('net.minecraft.core.registries.Registries'), E = T('net.minecraft.world.item.enchantment.Enchantments');
  var BP = T('net.minecraft.core.BlockPos'), BR = T('net.minecraft.core.registries.BuiltInRegistries'), AT = new BP(0, -60, 2), N = 7;
  var WM = 'com.minecraftserverzone.weaponmaster.setup.';
  function text(s, access) {
    if (s == null || s.isEmpty()) return '-';
    var c = T('net.minecraft.core.component.DataComponentPatch').CODEC.encodeStart(access.createSerializationContext(T('net.minecraft.nbt.NbtOps').INSTANCE), s.getComponentsPatch()).getOrThrow();
    return s.getCount() + ' ' + BR.ITEM.getKey(s.getItem()) + ' ' + c;
  }
  function compare(what, n, a, b, access) {
    var same = 0, wrong = [];
    for (var i = 0; i < n; i++) { var x = text(a(i), access), y = text(b(i), access); if (x === y && x !== '-') same++; else wrong.push(i + ': ' + x + ' came as ' + y); }
    return what + ' ' + same + ' of ' + n + (wrong.length ? ' WRONG ' + wrong.join(' | ') : ' same');
  }
  function named(s, t) { s.set(D.CUSTOM_NAME, C.literal(t)); return s; }
  function first() { return server.getPlayerList().getPlayers().get(0); }
  function stacks(access) {
    var ench = access.registryOrThrow(R.ENCHANTMENT);
    function e(s, k, l) { s.enchant(ench.getHolderOrThrow(k), l); return s; }
    var a = named(e(e(new S(I.DIAMOND_SWORD), E.SHARPNESS, 5), E.UNBREAKING, 2), 'Old Friend'); a.setDamageValue(37);
    var b = named(e(new S(I.MACE), E.DENSITY, 3), 'Heavy'); b.setDamageValue(12);
    var d = e(new S(I.NETHERITE_PICKAXE), E.EFFICIENCY, 4); d.setDamageValue(200);
    d.set(D.LORE, new (T('net.minecraft.world.item.component.ItemLore'))(T('java.util.List').of(C.literal('one line'))));
    // what no tag of the old version says: a stack size of its own, a name in red
    var f = new S(I.ECHO_SHARD, 7); f.set(D.CUSTOM_NAME, C.literal('Red').withStyle(T('net.minecraft.ChatFormatting').RED)); f.set(D.MAX_STACK_SIZE, T('java.lang.Integer').valueOf(16));
    return [a, b, new S(I.COBBLESTONE, 17), d, f, new S(I.DEEPSLATE_IRON_ORE, 2), T('net.minecraft.world.item.alchemy.PotionContents').createItemStack(I.POTION, T('net.minecraft.world.item.alchemy.Potions').STRONG_SWIFTNESS)];
  }
  function weapons(player) { return T(WM + 'helper.ServerHelper').getPlayerData(T('org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge').wrap(player)).inventory; }
  function modern1710(s) { return s == null ? null : s['mcc$modern'](); }
  function tile(player) {
    return T('org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122').wrap(player).getEntityWorld().getTileEntity(new (T('legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos'))(0, -60, 2));
  }
  var S12 = T('org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122');
  function onClient(f) { var o = ''; mc.executeBlocking(function () { try { o = String(f()); } catch (x) { o = 'failed ' + x; } }); return o; }
  return {
    // server: the player holds the stacks; the 1.7.10 mod tells every client by itself
    give: function () {
      var p = first(), l = stacks(p.registryAccess());
      p.getInventory().clearContent();
      for (var i = 0; i < N; i++) p.getInventory().setItem(i, l[i].copy());
      p.getInventory().setItem(11, l[0].copy()); p.getInventory().setItem(12, l[1].copy());
      return 'given ' + N;
    },
    // client: what the 1.7.10 mod was told
    told: function () { return onClient(function () { var w = weapons(mc.player); return compare('1.7.10 server to client', N, function (i) { return mc.player.getInventory().getItem(i); }, function (i) { return modern1710(w[i]); }, mc.level.registryAccess()); }); },
    // client: two stacks of another name go up in the mod's own message
    up: function () {
      return onClient(function () {
        // the mod's own constructor always sends its empty stack (it asks its field before it is set), so the field is set here
        var M = T(WM + 'networking.server.ItemStackSPacket'), value = M.class.getDeclaredField('value'); value.setAccessible(true);
        for (var i = 11; i < 13; i++) {
          var message = new M(null, i);
          value.set(message, T('legacyconnector.v1_7_10.net.minecraft.item.ItemStack')['mcc$wrap'](named(mc.player.getInventory().getItem(i).copy(), 'Sent up')));
          T(WM + 'networking.Networking').sendToServer(message);
        }
        return 'sent 2';
      });
    },
    arrived: function () { var p = first(), w = weapons(p); return compare('1.7.10 client to server', 2, function (i) { return named(p.getInventory().getItem(11 + i).copy(), 'Sent up'); }, function (i) { return modern1710(w[11 + i]); }, p.registryAccess()); },
    back: function () { return onClient(function () { var w = weapons(mc.player); return compare('1.7.10 and back', 2, function (i) { return named(mc.player.getInventory().getItem(11 + i).copy(), 'Sent up'); }, function (i) { return modern1710(w[11 + i]); }, mc.level.registryAccess()); }); },
    // server: the 1.12.2 crafting station, then its slots one by one, each of which the mod tells the clients
    station: function () {
      var p = first(); p.serverLevel().setBlockAndUpdate(AT, BR.BLOCK.get(T('net.minecraft.resources.ResourceLocation').parse('tconstruct:tooltables')).defaultBlockState());
      var t = tile(p); return 'station ' + (t == null ? 'none' : t.getClass().getSimpleName());
    },
    lay: function () { var p = first(), t = tile(p), l = stacks(p.registryAccess()); for (var i = 0; i < N; i++) t.setInventorySlotContents(i, S12.fromModern(l[i].copy())); return 'laid ' + N; },
    laid: function () { return onClient(function () { var t = tile(mc.player); return compare('1.12.2 server to client', N, function (i) { return mc.player.getInventory().getItem(i); }, function (i) { return S12.toModern(t.getStackInSlot(i)); }, mc.level.registryAccess()); }); },
    // client: the same stacks in the station's window, whose slot 0 is the result
    window: function () { return onClient(function () { var m = mc.player.containerMenu; return compare('window ' + (mc.screen == null ? 'none' : 'open'), N, function (i) { return mc.player.getInventory().getItem(i); }, function (i) { return m.getSlot(1 + i).getItem(); }, mc.level.registryAccess()); }); }
  };
})();
