// Read only: what is on the disk while the world stays open.
var lcSrv = function (f) {
  var out = 'none';
  server.executeBlocking(function () { try { out = f(); } catch (e) { out = 'err ' + e; } });
  return out;
};
var lcPos = function () { var BP = Java.type('net.minecraft.core.BlockPos'); return new BP(3, -59, 3); };
var lcWorldDir = function () { return server.getWorldPath(Java.type('net.minecraft.world.level.storage.LevelResource').ROOT); };
var lcWorld = function () { return Java.type('legacyconnector.v1_7_10.net.minecraft.world.World').mcc$wrap(server.overworld()); };
// Count of slot 1 of the chest at 3,-59,3 as region/r.0.0.mca holds it (chunk 0,0)
var lcDiskCount = function () {
  var b = Java.type('java.nio.file.Files').readAllBytes(lcWorldDir().resolve('region').resolve('r.0.0.mca'));
  var bb = Java.type('java.nio.ByteBuffer').wrap(b);
  var off = (bb.getInt(0) >>> 8) * 4096;
  if (off == 0) return -1;
  var len = bb.getInt(off);
  if (bb.get(off + 4) != 2) return 'compression ' + bb.get(off + 4);
  var BIS = Java.type('java.io.ByteArrayInputStream');
  var IIS = Java.type('java.util.zip.InflaterInputStream');
  var DIS = Java.type('java.io.DataInputStream');
  var tag = Java.type('net.minecraft.nbt.NbtIo').read(new DIS(new IIS(new BIS(b, off + 5, len - 1))));
  var tiles = tag.getList('block_entities', 10);
  for (var i = 0; i < tiles.size(); i++) {
    var t = tiles.getCompound(i);
    if (t.getInt('x') != 3 || t.getInt('y') != -59 || t.getInt('z') != 3) continue;
    var items = t.getCompound('legacy').getList('Items', 10);
    for (var j = 0; j < items.size(); j++) if (items.getCompound(j).getByte('Slot') == 1) return items.getCompound(j).getByte('Count');
    return 'no slot 1';
  }
  return 'no chest';
};
// keepInventory and the border's size as level.dat holds them
var lcDiskLevel = function () {
  var t = Java.type('net.minecraft.nbt.NbtIo').readCompressed(lcWorldDir().resolve('level.dat'), Java.type('net.minecraft.nbt.NbtAccounter').unlimitedHeap());
  var d = t.getCompound('Data');
  return 'keep=' + d.getCompound('GameRules').getString('keepInventory') + ' border=' + Math.round(d.getDouble('BorderSize'));
};
var lcRule = function (v) {
  server.getGameRules().getRule(Java.type('net.minecraft.world.level.GameRules').RULE_KEEPINVENTORY).set(v, server);
};
var lcDump = function () {
  var h = server.overworld().getCapability(Java.type('net.neoforged.neoforge.capabilities.Capabilities$ItemHandler').BLOCK, lcPos(), null);
  var o = [];
  for (var i = 0; i < h.getSlots(); i++) {
    var s = h.getStackInSlot(i);
    if (!s.isEmpty()) o.push(i + '=' + s.save(server.registryAccess()));
  }
  return o.join(';');
};
'helpers'
