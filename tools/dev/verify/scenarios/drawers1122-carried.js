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
  // what version 0.6.3 saved for the same ten drawers (run of this scene on its commit): it had put both compasses, and the plain chestplate to the trimmed one, together
  var SAVED = [
    '{id:"legacyconnector:legacy_tile_1_12_2",legacy:{Cap:32,Dir:2b,Drawers:[{Count:2,Item:{Count:1b,Damage:0s,id:"minecraft:goat_horn",tag:{"mcc$components":{"minecraft:instrument":"minecraft:sing_goat_horn"}}}}],Upgrades:[],id:"storagedrawers:basicdrawers.1",x:-4,y:150,z:3},x:-4,y:150,z:3}',
    '{id:"legacyconnector:legacy_tile_1_12_2",legacy:{Cap:32,Dir:2b,Drawers:[{Count:1,Item:{Count:1b,Damage:0s,id:"minecraft:bee_nest",tag:{"mcc$components":{"minecraft:bees":[{entity_data:{id:"minecraft:bee"},min_ticks_in_hive:600,ticks_in_hive:40}]}}}}],Upgrades:[],id:"storagedrawers:basicdrawers.1",x:-3,y:150,z:3},x:-3,y:150,z:3}',
    '{id:"legacyconnector:legacy_tile_1_12_2",legacy:{Cap:32,Dir:2b,Drawers:[{Count:3,Item:{Count:1b,Damage:0s,id:"minecraft:compass"}}],Upgrades:[],id:"storagedrawers:basicdrawers.1",x:-2,y:150,z:3},x:-2,y:150,z:3}',
    '{id:"legacyconnector:legacy_tile_1_12_2",legacy:{Cap:32,Dir:2b,Drawers:[{Count:32,Item:{Count:1b,Damage:0s,id:"minecraft:paper"}}],Upgrades:[],id:"storagedrawers:basicdrawers.1",x:-1,y:150,z:3},x:-1,y:150,z:3}',
    '{id:"legacyconnector:legacy_tile_1_12_2",legacy:{Cap:32,Dir:2b,Drawers:[{Count:1,Item:{Count:1b,Damage:0s,id:"minecraft:shulker_box",tag:{BlockEntityTag:{Items:[{Count:1b,Damage:0s,Slot:0b,id:"minecraft:goat_horn","mcc$item":"minecraft:goat_horn",tag:{"mcc$components":{"minecraft:instrument":"minecraft:admire_goat_horn"}}},{Count:5b,Damage:0s,Slot:1b,id:"minecraft:diamond"}]}}}}],Upgrades:[],id:"storagedrawers:basicdrawers.1",x:0,y:150,z:3},x:0,y:150,z:3}',
    '{id:"legacyconnector:legacy_tile_1_12_2",legacy:{Cap:32,Dir:2b,Drawers:[{Count:2,Item:{Count:1b,Damage:37s,id:"minecraft:diamond_sword",tag:{display:{Name:"Old Friend"},ench:[{id:16s,lvl:3s}]}}}],Upgrades:[],id:"storagedrawers:basicdrawers.1",x:1,y:150,z:3},x:1,y:150,z:3}',
    '{id:"legacyconnector:legacy_tile_1_12_2",legacy:{Cap:32,Dir:2b,Drawers:[{Count:128,Item:{Count:1b,Damage:0s,id:"minecraft:cobblestone"}}],Upgrades:[],id:"storagedrawers:basicdrawers.1",x:2,y:150,z:3},x:2,y:150,z:3}',
    '{id:"legacyconnector:legacy_tile_1_12_2",legacy:{Cap:32,Dir:2b,Drawers:[{Count:1,Item:{Count:1b,Damage:0s,id:"minecraft:goat_horn",tag:{"mcc$components":{"minecraft:instrument":"minecraft:dream_goat_horn"}}}}],Upgrades:[],id:"storagedrawers:basicdrawers.1",x:3,y:150,z:3},x:3,y:150,z:3}',
    '{id:"legacyconnector:legacy_tile_1_12_2",legacy:{Cap:32,Dir:2b,Drawers:[{Count:3,Item:{Count:1b,Damage:0s,id:"minecraft:diamond_chestplate"}}],Upgrades:[],id:"storagedrawers:basicdrawers.1",x:4,y:150,z:3},x:4,y:150,z:3}',
    '{id:"legacyconnector:legacy_tile_1_12_2",legacy:{Cap:32,Dir:2b,Drawers:[{Count:2,Item:{Count:1b,Damage:0s,id:"minecraft:compass"}}],Upgrades:[],id:"storagedrawers:basicdrawers.1",x:5,y:150,z:3},x:5,y:150,z:3}'
  ];
  var OLD_COUNTS = [2, 1, 3, 32, 1, 2, 128, 1, 3, 2];
  function oldStacks(level) { var l = stacks(level); l[2] = l[9] = new S(I.COMPASS); l[3] = new S(I.PAPER); l[8] = new S(I.DIAMOND_CHESTPLATE); return l; }
  function oldTile(level, i) { return W.wrap(level).getTileEntity(new OP((i - 4) | 0, 150, 5)); }
  function compare(what, level, given, wanted) {
    var want = wanted || stacks(level), wrong = [], same = 0;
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
    taken: function () { return taken; },
    // the drawers of a world of version 0.6.3, as a loaded chunk reads them
    load063: function () {
      return on(function (level) {
        var key = null; BR.BLOCK.keySet().forEach(function (k) { if (key == null && /storagedrawers:basicdrawers$/.test(('' + k).replace(/_/g, ''))) key = k; });
        for (var x = 0; x < N; x++) {
          var at = new P(x - 4, 150, 5), state = BR.BLOCK.get(key).defaultBlockState(), tag = T('net.minecraft.nbt.TagParser').parseTag(SAVED[x].split('z:3').join('z:5'));
          level.setBlockAndUpdate(at, state);
          level.setBlockEntity(T('net.minecraft.world.level.block.entity.BlockEntity').loadStatic(at, state, tag, level.registryAccess()));
        }
        return 'loaded';
      });
    },
    counts063: function () { return on(function (level) { var o = []; for (var i = 0; i < N; i++) o.push(oldTile(level, i).getDrawer(0).getStoredItemCount()); return 'counts ' + o.join(' ') + (o.join(' ') == OLD_COUNTS.join(' ') ? ' as saved' : ' WRONG'); }); },
    held063: function () { return on(function (level) { return compare('held', level, function (i) { var s = oldTile(level, i).getDrawer(0).getStoredItemPrototype(); return s == null ? null : OLD.toModern(s); }, oldStacks(level)); }); },
    // a horn with the same tune still goes to the old one, another does not; the same for the sword and a plain compass
    joins063: function () {
      return on(function (level) {
        var l = stacks(level), p = function (i, s) { return oldTile(level, i).putItemsIntoSlot(0, OLD.fromModern(s.copy()), s.getCount()); };
        return 'same ' + [p(0, l[0]), p(7, l[7]), p(5, l[5]), p(4, l[4]), p(2, new S(I.COMPASS))].join(' ') + ', others ' + [p(0, l[7]), p(7, l[0]), p(2, l[2]), p(8, l[8])].join(' ');
      });
    },
    take063: function () { return on(function (level) { return compare('taken', level, function (i) { var s = oldTile(level, i).takeItemsFromSlot(0, 1); return s == null ? null : OLD.toModern(s); }, oldStacks(level)); }); }
  };
})();
