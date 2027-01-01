// A mod's own tile entity in the game's furnace block, the same world without that mod, and with it again. Loaded by the gone*-scenarios after each start.
var gmT = Java.type, gmMc = gmT('net.minecraft.client.Minecraft').getInstance(), gmBP = gmT('net.minecraft.core.BlockPos'), gmIS = gmT('net.minecraft.world.item.ItemStack'),
    gmItems = gmT('net.minecraft.core.registries.BuiltInRegistries').ITEM, gmOld = false;
function gmOn(f) {
    var out = 'not run', s = gmMc.getSingleplayerServer();
    s.executeBlocking(function() { try { out = String(f(s.overworld(), s)); } catch (e) { out = 'error ' + e; } });
    return out;
}
function gmStack(id, n) { return new gmIS(gmItems.get(gmT('net.minecraft.resources.ResourceLocation').parse(id)), n); }
function gmLegacy(stack) { return gmOld ? gmT('legacyconnector.v1_7_10.net.minecraft.item.ItemStack').mcc$wrap(stack) : gmT('org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122').fromModern(stack); }
// what: {slot: [item, count]}
function gmPut(x, type, what) {
    return gmOn(function(l) {
        var t = new (gmT(type))();
        for (var k in what) t.setInventorySlotContents(+k, gmLegacy(gmStack(what[k][0], what[k][1])));
        if (gmOld) gmT('legacyconnector.v1_7_10.net.minecraft.world.World').mcc$wrap(l).setTileEntity(x, 150, 0, t);
        else gmT('org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122').wrap(l).setTileEntity(new (gmT('legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos'))(x, 150, 0), t);
        return 'put ' + t.getClass().getSimpleName();
    });
}
// the kind of thing in the block and all it holds
function gmHas(x) {
    return gmOn(function(l) {
        var be = l.getBlockEntity(new gmBP(x, 150, 0)), block = String(gmT('net.minecraft.core.registries.BuiltInRegistries').BLOCK.getKey(l.getBlockState(new gmBP(x, 150, 0)).getBlock())), sum = {}, i, s;
        if (be == null) return block + ' nothing';
        var add = function(s) { if (!s.isEmpty()) { var k = String(gmItems.getKey(s.getItem()).getPath()); sum[k] = (sum[k] || 0) + s.getCount(); } };
        if (be instanceof gmT('net.minecraft.world.Container')) for (i = 0; i < be.getContainerSize(); i++) add(be.getItem(i));
        else {
            var t = be.legacy();
            if (t == null) return block + ' no tile';
            for (i = 0; i < t.getSizeInventory(); i++) { s = t.getStackInSlot(i); if (s != null) add(gmOld ? gmT('legacyconnector.v1_7_10.net.minecraft.item.ItemStack').mcc$toModern(s) : gmT('org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122').toModern(s)); }
            be = t;
        }
        return block + ' ' + be.getClass().getSimpleName() + ' ' + Object.keys(sum).sort().map(function(k) { return k + '=' + sum[k]; }).join(' ') + '.';
    });
}
// a player takes a slot out of the game's furnace
function gmTake(x, slot) {
    return gmOn(function(l) {
        var t = l.getBlockEntity(new gmBP(x, 150, 0));
        if (t instanceof gmT('net.minecraft.world.Container')) t.setItem(slot, gmIS.EMPTY);
        else { t = t.legacy(); t.decrStackSize(slot, 64); t.markDirty(); }
        return 'taken';
    });
}
function gmDisk(x) { return gmOn(function(l) { return 'disk ' + l.getBlockEntity(new gmBP(x, 150, 0)).saveWithoutMetadata(l.registryAccess()); }); }
function gmSave() { return gmOn(function(l, s) { s.saveEverything(false, true, false); return 'saved'; }); }
// what lies around the place
function gmLies(x) {
    return gmOn(function(l) {
        var sum = {}, all = l.getEntitiesOfClass(gmT('net.minecraft.world.entity.item.ItemEntity').class, new (gmT('net.minecraft.world.phys.AABB'))(x - 1, 149, -2, x + 2, 153, 3));
        all.forEach(function(e) { var s = e.getItem(), k = String(gmItems.getKey(s.getItem()).getPath()); sum[k] = (sum[k] || 0) + s.getCount(); });
        return 'lies ' + Object.keys(sum).sort().map(function(k) { return k + '=' + sum[k]; }).join(' ') + '.';
    });
}
function gmBreak(x) { return gmOn(function(l) { return 'broken ' + l.destroyBlock(new gmBP(x, 150, 0), false); }); }
'gone mod helpers'
