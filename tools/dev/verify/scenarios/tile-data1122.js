// What a client is told about a tile entity (tile-data1122.txt). In 1.12.2 a block update sends the tile's getUpdatePacket (null: nothing) and a chunk being
// sent carries its getUpdateTag (id and position when a mod overrides nothing). In 1.8.9 the chunk is followed by the tile's getDescriptionPacket.
// Every row: a tile, one value it saves, and whether the client must know the new value after a block update and after the chunk is sent again, read in the mod.
var TD = (function () {
  var T = Java.type, RL = T('net.minecraft.resources.ResourceLocation'), BP = T('net.minecraft.core.BlockPos'), BR = T('net.minecraft.core.registries.BuiltInRegistries');
  var W = T('org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122'), P = T('legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos');
  var N = T('legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound'), L = T('legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList');
  var S = T('legacyconnector.v1_12_2.net.minecraft.item.ItemStack'), I = T('net.minecraft.world.item.Items'), M = T('net.minecraft.world.item.ItemStack');
  var X = T('org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122');
  function item(slot) { var n = new N(); n.setString('id', 'minecraft:cobblestone'); n.setByte('Count', 5); n.setShort('Damage', 0); if (slot) n.setByte('Slot', 0); return n; }
  function items(n) { var l = new L(); l.appendTag(item(true)); n.setTag('Items', l); }
  function slots(n) { return 'items ' + n.getTagList('Items', 10).tagCount(); }
  function int(k, v) { return { put: function (n) { n.setInteger(k, v); }, get: function (n) { return k + ' ' + n.getInteger(k); } }; }
  // [name, block, state, reload checked, new after an update, new after the chunk, how to write, how to read]
  var rows = [
    ['conduit, neither', 'oe:conduit', '', false, false, false, function (n) { n.setBoolean('Can Hunt', true); }, function (n) { return 'hunt ' + n.getBoolean('Can Hunt'); }],
    // sends nothing by the tile itself, but its client asks for the facing by the mod's own packet when the tile loads
    ['arc lamp, neither, own packet', 'galacticraftcore:arclamp', '', true, false, true, int('Facing', 2).put, int('Facing', 2).get],
    // its tag is the plain one too; the amount a client shows (clientAmount, never saved) comes by the mod's own packet, at markDirty and when the client's tile loads
    ['bin, plain tag, own packet', 'mekanism:basicblock', 'meta=6', true, true, true, function (n) { n.setInteger('itemCount', 64); n.setTag('itemType', item(false)); },
      function (n, t, client) { return 'amount ' + (client ? t.clientAmount : t.getItemCount()); }],
    ['generator, only the tag', 'galacticraftcore:machine', 'meta=0', false, false, true, int('itemCookTime', 300).put, int('itemCookTime', 300).get],
    ['pedestal, only the packet', 'lycanitesmobs:summoningpedestal', '', false, true, false,
      function (n) { n.setString('OwnerUUID', '00000000-0000-0001-0000-000000000002'); n.setString('OwnerName', 'tester'); }, function (n) { return 'owner ' + n.getString('OwnerUUID'); }],
    ['treasure chest, only the packet', 'aether_legacy:treasure_chest', '', true, true, false, int('dungeonType', 2).put, int('dungeonType', 2).get],
    // its packet is made of the tag it does not override: id and position
    ['table, a packet of the plain tag', 'extendedcrafting:table_basic', '', true, false, false, items, slots],
    ['item pedestal, both', 'extendedcrafting:pedestal', '', true, true, true, items, slots],
    ['mana pool, both', 'botania:pool', '', true, true, true, int('mana', 500000).put, int('mana', 500000).get],
    ['drawer of 1.8.9', 'storagedrawers:basicdrawers', '', true, true, true, null, null]];
  function pos(i) { return i < 5 ? [i * 2 - 4, 149, 4] : [(i - 5) * 2 - 4, 151, 6]; }
  function tile(level, i) { var p = pos(i); return W.wrap(level).getTileEntity(new P(p[0], p[1], p[2])); }
  function on(f) { var o = ''; server.executeBlocking(function () { try { o = String(f(server.overworld())); } catch (x) { o = 'failed ' + x; } }); return o; }
  function read(level, i) {
    var t = tile(level, i), r = rows[i];
    if (t == null) return 'no tile';
    if (r[7] == null) return 'holds ' + (t.getDrawer(0).isEmpty() ? 0 : t.getDrawer(0).getStoredItemCount());
    return r[7](t.writeToNBT(new N()), t, level.isClientSide());
  }
  function state(r) {
    var k = RL.parse(r[1]), found = null;
    if (!BR.BLOCK.containsKey(k)) return null;
    var b = BR.BLOCK.get(k);
    if (r[2] === '') return b.defaultBlockState();
    b.getStateDefinition().getPossibleStates().forEach(function (s) { if (found == null && new RegExp('[\\[,]' + r[2] + '[\\],]').test('' + s)) found = s; });
    return found;
  }
  var before = [], after = [], changed = '';
  function check(which, only) {
    var bad = [], n = 0;
    rows.forEach(function (r, i) {
      if (only && !r[3]) return;
      n++;
      var want = which === 'update' ? r[4] : r[5], is = read(mc.level, i);
      if (is !== (want ? after[i] : before[i])) bad.push(r[0] + ': client ' + is + ', wanted ' + (want ? after[i] : before[i]));
    });
    return 'RIGHT ' + (n - bad.length) + ' OF ' + n + (bad.length ? ' ' + bad.join('; ') : '');
  }
  return {
    place: function () {
      return on(function (l) {
        var bad = [];
        rows.forEach(function (r, i) {
          var s = state(r), p = pos(i);
          if (s == null) { bad.push('no ' + r[1]); return; }
          l.setBlock(new BP(p[0], p[1], p[2]), s, 3);
          if (tile(l, i) == null) bad.push(r[1] + ' has no tile');
        });
        return 'PLACED ' + (rows.length - bad.length) + ' OF ' + rows.length + (bad.length ? ' ' + bad.join('; ') : '');
      });
    },
    before: function () { before = rows.map(function (r, i) { return read(mc.level, i); }); return 'BEFORE ' + before.join('; '); },
    change: function () {
      if (changed) return changed; // asked again: not written twice
      var o = on(function (l) {
        after = rows.map(function (r, i) {
          var t = tile(l, i), p = new BP(pos(i)[0], pos(i)[1], pos(i)[2]);
          if (r[6] == null) t.getDrawer(0).setStoredItem(X.fromModern(new M(I.COBBLESTONE)), 5);
          else { var n = t.writeToNBT(new N()); r[6](n); t.readFromNBT(n); }
          t.markDirty();
          l.sendBlockUpdated(p, l.getBlockState(p), l.getBlockState(p), 3);
          return read(l, i);
        });
        return after.join('; ');
      });
      var same = rows.filter(function (r, i) { return after[i] === before[i]; }).map(function (r) { return r[0]; });
      return changed = 'CHANGED ' + (rows.length - same.length) + ' OF ' + rows.length + ' ' + o + (same.length ? ' unchanged: ' + same.join('; ') : '');
    },
    check: check,
    gone: function () { var p = pos(0); return 'gone ' + mc.level.getBlockState(new BP(p[0], p[1], p[2])).isAir(); }
  };
})();
