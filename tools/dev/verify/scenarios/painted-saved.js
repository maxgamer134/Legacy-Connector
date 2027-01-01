// Ender IO's painted block with the paint as an earlier build saved it: the game's block by its old metadata.
var psT = Java.type, psPos = new (psT('net.minecraft.core.BlockPos'))(0, 150, 0), psMc = psT('net.minecraft.client.Minecraft').getInstance();
function psOn(f) {
    var out = 'not run', s = psMc.getSingleplayerServer();
    s.executeBlocking(function() { try { out = String(f(s.overworld())); } catch (e) { out = 'error ' + e; } });
    return out;
}
function psTile(level, x) { return psT('org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122').wrap(level).getTileEntity(new (psT('legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos'))(x, 150, 0)); }
function psState(name, meta) { return psT('legacyconnector.v1_12_2.net.minecraft.block.Block').getBlockFromName(name).getStateFromMeta(meta); }
function psPaint(x, name, meta) { return psOn(function(l) { var t = psTile(l, x); t.setPaintSource(psState(name, meta)); t.markDirty(); return 'painted ' + t.getPaintSource(); }); }
// the saved state somewhere in the tag gets the properties an earlier build wrote
function psOld(tag, meta) {
    var n = 0;
    Java.from(new (psT('java.util.ArrayList'))(tag.getAllKeys()).toArray()).forEach(function(k) {
        if (!tag.contains(k, 10)) return;
        var c = tag.getCompound(k);
        if (c.contains('Name', 8) && c.contains('Properties', 10)) {
            var p = new (psT('net.minecraft.nbt.CompoundTag'))();
            p.putString('meta', String(meta));
            c.put('Properties', p);
            n++;
        } else n += psOld(c, meta);
    });
    return n;
}
function psEarlier(x, meta) {
    return psOn(function(l) {
        var b = l.getBlockEntity(psPos.offset(x, 0, 0)), tag = b.saveWithoutMetadata(l.registryAccess()).copy(), n = psOld(tag, meta);
        b.loadWithComponents(tag, l.registryAccess());
        b.setChanged();
        return 'rewritten ' + n + ' ' + psTile(l, x).getPaintSource();
    });
}
function psPaints() { return psOn(function(l) { return 'paint ' + [0, 1, 2].map(function(x) { return psTile(l, x).getPaintSource(); }).join(' '); }); }
function psClient() { try { return 'client ' + [0, 1, 2].map(function(x) { return psTile(psMc.level, x).getPaintSource(); }).join(' '); } catch (e) { return 'client error ' + e; } }
'painted'
