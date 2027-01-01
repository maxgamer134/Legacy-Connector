// Every kind of part the mods have registered with ForgeMultipart (1.6.4, 1.7.10 and 1.12.2), each in a block of its own and many of them in one block: in a chunk
// that is saved, unloaded and read again, and after the game was started again. Loaded by the parts*-all scenarios, after each start anew; what has to stay is
// kept with the player. The places lie far from the spawn, whose chunks stay loaded.
var paT = Java.type, paMc = paT('net.minecraft.client.Minecraft').getInstance(), paBP = paT('net.minecraft.core.BlockPos'), paOld = true, paX = 800, paWide = 12, paNow = '';
function paOn(f) {
    var out = 'not run', s = paMc.getSingleplayerServer();
    s.executeBlocking(function() { try { out = String(f(s.getPlayerList().getPlayers().get(0), s.overworld())); } catch (e) { out = 'error ' + e; } });
    return out;
}
function paWorld(level) { return paOld ? paT('legacyconnector.v1_7_10.net.minecraft.world.World').mcc$wrap(level) : paT('org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122').wrap(level); }
function paAt(n) { return new paBP(paX + 3 * (n % paWide), 150, 3 * Math.floor(n / paWide)); }
function paPos(p) { return paOld ? new (paT('codechicken.lib.vec.BlockCoord'))(p.getX(), p.getY(), p.getZ()) : new (paT('legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos'))(p.getX(), p.getY(), p.getZ()); }
function paTile(level, p) {
    return paOld ? paWorld(level).getTileEntity(p.getX(), p.getY(), p.getZ()) : paWorld(level).getTileEntity(paPos(p));
}
function paTag() { return new (paT(paOld ? 'legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound' : 'legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound'))(); }
// the names in the order of the registry
function paNames() {
    var reg = paT('codechicken.multipart.MultiPartRegistry$').MODULE$, out = [], i, a;
    if (paOld) { a = reg.codechicken$multipart$MultiPartRegistry$$idMap(); for (i = 0; i < a.length; i++) out.push(String(a[i]._1())); }
    else { a = reg.codechicken$multipart$MultiPartRegistry$$idToName(); for (i = 0; i < a.length; i++) out.push(a[i]); }
    return out;
}
function paMicro(name) { return /^(ccmb:)?mcr_/.test(String(name)); }
// a new part; the microblocks get a shape and a material, the others are as their mod makes them
function paMake(name, size, slot) {
    var R = paT('codechicken.multipart.MultiPartRegistry'), tag = paTag();
    if (paMicro(name)) { tag.setByte('shape', size << 4 | slot); tag.setString('material', paOld ? 'tile.stone' : 'minecraft:stone'); }
    if (!paOld) return R.loadPart(name, tag);
    var part = R.createPart(name, false);
    if (part != null && paMicro(name)) part.load(tag);
    return part;
}
function paAdd(level, p, part) {
    var TM = paT('codechicken.multipart.TileMultipart'), at = paPos(p), w = paWorld(level);
    if (!TM.canPlacePart(w, at, part)) return false;
    TM.addPart(w, at, part);
    return true;
}
function paText(level, p, whole) {
    var t = paTile(level, p);
    if (t == null) return 'no tile';
    if (!t.jPartList) return 'no parts, ' + t.getClass().getSimpleName();
    var out = [];
    t.jPartList().forEach(function(q) { var tag = paTag(); if (whole) q.save(tag); out.push(String(q.getType()) + (whole ? tag : '')); });
    return out.length + ' ' + out.join(' + ');
}
// each kind in a place of its own; after them one block with a plate on all six sides, and one with every kind that still fits into it
function paPut() {
    return paOn(function(pl, l) {
        var names = paNames(), bad = [], put = [], i, n = 0, slot;
        names.forEach(function(name) {
            try {
                var part = paMake(name, 1, 0);
                if (part == null) bad.push(name + ' not made');
                else if (paAdd(l, paAt(n), part)) { put.push(String(name)); n++; } else bad.push(name + ' does not fit');
            } catch (e) { bad.push(name + ' ' + String(e).substring(0, 160)); l.removeBlock(paAt(n), false); }
        });
        var face = names.filter(function(x) { return /mcr_face$/.test(String(x)); })[0], six = 0, all = 0;
        for (slot = 0; slot < 6; slot++) if (paAdd(l, paAt(n), paMake(face, 1, slot))) six++;
        n++;
        names.forEach(function(name) { try { if (paAdd(l, paAt(n), paMake(name, 1, 0))) all++; } catch (e) { bad.push('together: ' + name + ' ' + String(e).substring(0, 160)); } });
        for (slot = 1; slot < 8; slot++) names.filter(paMicro).forEach(function(name) { try { if (slot < 6 || !/face|hllw/.test(String(name))) if (paAdd(l, paAt(n), paMake(name, 1, slot))) all++; } catch (e) { } });
        n++;
        pl.getPersistentData().putInt('paCount', n);
        return 'put ' + put.length + ' of ' + names.length + ' kinds, six ' + six + ', together ' + all + '; ' + put.join(' ') + (bad.length ? ' | NOT: ' + bad.join(' ; ') : '');
    });
}
function paCount() { var n = 0; paOn(function(pl) { n = pl.getPersistentData().getInt('paCount'); return ''; }); return n; }
function paKeep() {
    return paOn(function(pl, l) {
        var n = pl.getPersistentData().getInt('paCount'), i, empty = [];
        for (i = 0; i < n; i++) { var s = paText(l, paAt(i), true); pl.getPersistentData().putString('pa' + i, s); if (!/^[1-9]/.test(s)) empty.push(i + ' ' + s); }
        return 'kept ' + n + ', empty ' + empty.length + ' ' + empty.join(' ; ');
    });
}
// "kinds": the same parts are there; "whole": and each saves the same (a part that counts on by itself does not)
function paSame() {
    return paOn(function(pl, l) {
        var n = pl.getPersistentData().getInt('paCount'), i, lost = [], other = [];
        for (i = 0; i < n; i++) {
            var was = String(pl.getPersistentData().getString('pa' + i)), now = paText(l, paAt(i), true);
            if (was === now) continue;
            var kinds = function(s) { return s.replace(/\{.*?\}(?= \+ |$)/g, ''); };
            if (kinds(was) === kinds(now)) other.push(i + ' was ' + was + ' is ' + now); else lost.push(i + ' was ' + was + ' is ' + now);
        }
        return 'lost ' + lost.length + ' other ' + other.length + ' of ' + n + (lost.length ? ' LOST ' + lost.join(' ; ') : '') + (other.length ? ' OTHER ' + other.join(' ; ') : '');
    });
}
function paClient() {
    var n = paCount(), i, bad = [];
    for (i = 0; i < n; i++) {
        var s = paOn(function(pl, l) { return paText(l, paAt(i), false); }), c;
        try { c = paText(paMc.level, paAt(i), false); } catch (e) { c = 'error ' + e; }
        if (s !== c || !/^[1-9]/.test(s)) bad.push(i + ' server ' + s + ' client ' + c);
    }
    return 'client differs ' + bad.length + ' of ' + n + ' ' + bad.join(' ; ');
}
function paIds() {
    return paOn(function(pl, l) {
        var n = pl.getPersistentData().getInt('paCount'), i, ids = {};
        for (i = 0; i < n; i++) { var b = l.getBlockEntity(paAt(i)), k = b == null ? 'nothing' : String(b.saveWithoutMetadata(l.registryAccess()).getCompound('legacy').getString('id')); ids[k] = (ids[k] || 0) + 1; }
        return 'saved as ' + JSON.stringify(ids);
    });
}
// whether any chunk of the places is still there, without reading it
function paLoaded() {
    return paOn(function(pl, l) {
        var n = pl.getPersistentData().getInt('paCount'), i, some = 0;
        for (i = 0; i < n; i++) if (l.getChunkSource().getChunkNow(paAt(i).getX() >> 4, paAt(i).getZ() >> 4) != null) some++;
        return 'loaded ' + some;
    });
}
var paMarks = null;
function paMark() { return paOn(function(pl, l) { paMarks = []; var n = pl.getPersistentData().getInt('paCount'), i; for (i = 0; i < n; i++) paMarks.push(l.getBlockEntity(paAt(i))); return 'marked ' + n; }); }
function paFresh() { return paOn(function(pl, l) { var old = 0; paMarks.forEach(function(b, i) { if (b != null && l.getBlockEntity(paAt(i)) === b) old++; }); return 'still the old ones ' + old; }); }
'parts helpers'
