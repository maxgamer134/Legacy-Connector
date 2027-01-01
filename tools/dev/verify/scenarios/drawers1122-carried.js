// Things 1.12.2 had no place for, in a 1.12.2 mod's drawers, over a save and a load (drawers1122-carried.txt).
var CP = (function () {
  var T = Java.type, S = T('net.minecraft.world.item.ItemStack'), I = T('net.minecraft.world.item.Items'), D = T('net.minecraft.core.component.DataComponents');
  var BR = T('net.minecraft.core.registries.BuiltInRegistries'), C = T('net.minecraft.network.chat.Component'), P = T('net.minecraft.core.BlockPos'), L = T('java.util.List');
  var OLD = T('org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122'), W = T('org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122'), OP = T('legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos'), R = T('net.minecraft.core.registries.Registries');
  var E = T('net.minecraft.world.item.enchantment.Enchantments'), INS = T('net.minecraft.world.item.Instruments'), INT = T('java.lang.Integer');
  var taken = 'nothing taken', refused = 'not asked', COUNTS = [2, 1, 2, 32, 1, 2, 128, 1, 2, 1], N = 10;
  function on(f) { var o = ''; server.executeBlocking(function () { try { o = String(f(server.overworld())); } catch (x) { o = 'failed ' + x; } }); return o; }
  function horn(k) { var s = new S(I.GOAT_HORN); s.set(D.INSTRUMENT, BR.INSTRUMENT.getHolderOrThrow(k)); return s; }
  function compass(x, y, z) {
    var s = new S(I.COMPASS);
    s.set(D.LODESTONE_TRACKER, new (T('net.minecraft.world.item.component.LodestoneTracker'))(T('java.util.Optional').of(T('net.minecraft.core.GlobalPos').of(T('net.minecraft.world.level.Level').NETHER, new P(x, y, z))), true));
    return s;
  }
  function stacks(level) {
    var nest = new S(I.BEE_NEST); nest.set(D.BEES, L.of(T('net.minecraft.world.level.block.entity.BeehiveBlockEntity').Occupant.create(40)));
    var plate = new S(I.DIAMOND_CHESTPLATE), trims = level.registryAccess();
    plate.set(D.TRIM, new (T('net.minecraft.world.item.armortrim.ArmorTrim'))(trims.registryOrThrow(R.TRIM_MATERIAL).getHolderOrThrow(T('net.minecraft.world.item.armortrim.TrimMaterials').GOLD), trims.registryOrThrow(R.TRIM_PATTERN).getHolderOrThrow(T('net.minecraft.world.item.armortrim.TrimPatterns').COAST)));
    var paper = new S(I.PAPER, 16); paper.set(D.MAX_STACK_SIZE, INT.valueOf(16));
    var box = new S(I.SHULKER_BOX); box.set(D.CONTAINER, T('net.minecraft.world.item.component.ItemContainerContents').fromItems(L.of(horn(INS.ADMIRE_GOAT_HORN), new S(I.DIAMOND, 5))));
    var sword = new S(I.DIAMOND_SWORD); sword.enchant(level.registryAccess().registryOrThrow(R.ENCHANTMENT).getHolderOrThrow(E.SHARPNESS), 3); sword.set(D.CUSTOM_NAME, C.literal('Old Friend')); sword.setDamageValue(37);
    return [horn(INS.SING_GOAT_HORN), nest, compass(1, 2, 3), paper, box, sword, new S(I.COBBLESTONE, 64), horn(INS.DREAM_GOAT_HORN), plate, compass(7, 8, 9)];
  }
  function text(s, level) {
    if (s == null || s.isEmpty()) return '-';
    return BR.ITEM.getKey(s.getItem()) + ' ' + T('net.minecraft.core.component.DataComponentPatch').CODEC.encodeStart(level.registryAccess().createSerializationContext(T('net.minecraft.nbt.NbtOps').INSTANCE), s.getComponentsPatch()).getOrThrow();
  }
  function tile(level, i) { return W.wrap(level).getTileEntity(new OP((i - 4) | 0, 150, 3)); }
  function put(level, slot, s) { return tile(level, slot).putItemsIntoSlot(0, OLD.fromModern(s.copy()), s.getCount()); }
  function compare(what, level, given) {
    var want = stacks(level), wrong = [], same = 0;
    for (var i = 0; i < N; i++) { var a = text(want[i], level), b = text(given(i), level); if (a === b) same++; else wrong.push(i + ': ' + b); }
    return what + ' ' + same + ' of ' + N + (wrong.length ? ' WRONG ' + wrong.join(' | ') : ' same');
  }
  return {
    place: function () {
      return on(function (level) {
        var key = null; BR.BLOCK.keySet().forEach(function (k) { if (key == null && /storagedrawers:basicdrawers$/.test(('' + k).replace(/_/g, ''))) key = k; });
        for (var x = 0; x < N; x++) { level.setBlockAndUpdate(new P(x - 4, 150, 3), BR.BLOCK.get(key).defaultBlockState()); tile(level, x).setDirection(2); }
        return 'placed ' + key;
      });
    },
    // each thing once, then the same again where two of it belong together; the other tune does not go to the first horn, nor one compass to the other, nor a plain chestplate to the trimmed one
    put: function () {
      return on(function (level) {
        var l = stacks(level);
        for (var i = 0; i < N; i++) put(level, i, l[i]);
        for (var k = 0; k < N; k++) if (COUNTS[k] > l[k].getCount()) put(level, k, l[k]);
        refused = [put(level, 0, l[7]), put(level, 2, l[9]), put(level, 9, l[2]), put(level, 8, new S(I.DIAMOND_CHESTPLATE))].join(' ');
        return 'put';
      });
    },
    refused: function () { return 'others taken in ' + refused; },
    counts: function () { return on(function (level) { var o = []; for (var i = 0; i < N; i++) o.push(tile(level, i).getDrawer(0).getStoredItemCount()); return 'counts ' + o.join(' '); }); },
    held: function () { return on(function (level) { return compare('held', level, function (i) { var s = tile(level, i).getDrawer(0).getStoredItemPrototype(); return s == null ? null : OLD.toModern(s); }); }); },
    take: function () { taken = on(function (level) { return compare('taken', level, function (i) { var s = tile(level, i).takeItemsFromSlot(0, 1); return s == null ? null : OLD.toModern(s); }); }); return taken; },
    // what the world holds of one drawer
    saved: function (i) { return on(function (level) { return '' + level.getBlockEntity(new P((i - 4) | 0, 150, 3)).saveWithFullMetadata(level.registryAccess()); }); },
    taken: function () { return taken; }
  };
})();
