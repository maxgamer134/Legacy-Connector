// Every kind of part the mods have registered with ForgeMultipart (1.6.4, 1.7.10 and 1.12.2), each in a block of its own and many of them in one block: in a chunk
// that is saved, unloaded and read again, and after the game was started again. Loaded by the parts*-all scenarios, after each start anew; what has to stay is
// kept with the player. The places lie far from the spawn, whose chunks stay loaded.
var paT = Java.type, paMc = null, paServer = null, paBP = paT('net.minecraft.core.BlockPos'), paOld = true, paX = 800, paWide = 20, paNow = '', paMcmp = false;
try { paMc = paT('net.minecraft.client.Minecraft').getInstance(); } catch (e) { } // a dedicated server has none: there the scene sets paServer
// an error with the places in the mod's code it came through
function paWhy(e) {
    var out = String(e).substring(0, 200);
    try { var t = e.getStackTrace(), i; for (i = 0; i < t.length && i < 9; i++) out += ' < ' + t[i].getClassName().replace(/^.*\./, '') + '.' + t[i].getMethodName() + ':' + t[i].getLineNumber(); } catch (x) { }
    return out;
}
function paOn(f) {
    var out = 'not run', s = paServer || paMc.getSingleplayerServer();
    s.executeBlocking(function() { try { out = String(f(s.getPlayerList().getPlayers().get(0), s.overworld())); } catch (e) { out = 'error ' + paWhy(e); } });
    return out;
}
// the game cuts an answer after 2000 characters: a long one stands whole in its log
function paSay(what, text) { for (var i = 0; i < text.length; i += 1500) paT('org.slf4j.LoggerFactory').getLogger('LegacyConnector/DevScript').info('PARTS ' + what + ' ' + (i / 1500) + ': ' + text.substring(i, i + 1500)); return text; }
function paWorld(level) { return paOld ? paT('legacyconnector.v1_7_10.net.minecraft.world.World').mcc$wrap(level) : paT('org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122').wrap(level); }
function paAt(n) { return new paBP(paX + 3 * (n % paWide), 150, 3 * Math.floor(n / paWide)); }
// CodeChickenLib's classes have another package when this layer brings them: the class a method of the mod takes
function paArg(owner, name, count, at) {
    var all = paT(owner).class.getMethods();
    for (var i = 0; i < all.length; i++) if (String(all[i].getName()) === name && all[i].getParameterCount() === count) return all[i].getParameterTypes()[at];
    throw 'no method ' + name + ' in ' + owner;
}
function paNew(owner, name, count, at, values, kind) {
    var c = paT(kind === 'int' ? 'java.lang.Integer' : 'java.lang.Double').TYPE;
    return paArg(owner, name, count, at).getConstructor(c, c, c).newInstance(values[0], values[1], values[2]);
}
function paPos(p) { return paOld ? paNew('codechicken.multipart.TileMultipart', 'addPart', 3, 1, [p.getX(), p.getY(), p.getZ()], 'int') : new (paT('legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos'))(p.getX(), p.getY(), p.getZ()); }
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
// from 1.7.10 on a microblock is made from its data, and its material has the block's registry name; 1.6.4's factories know no data
function paByData() { if (!paOld) return true; try { paT('codechicken.multipart.MultiPartRegistry$IPartFactory2'); return true; } catch (e) { return false; } }
// a new part; the microblocks get a shape and a material, the others are as their mod makes them
function paMake(name, size, slot) {
    var R = paT('codechicken.multipart.MultiPartRegistry'), tag = paTag();
    if (/mcr_post$/.test(String(name)) && size % 2) size++; // the mod has posts of even sizes only
    if (paMicro(name)) { tag.setByte('shape', size << 4 | slot); tag.setString('material', paByData() ? 'minecraft:stone' : 'tile.stone'); }
    var part = !paOld || paMicro(name) && paByData() ? R.loadPart(name, tag) : R.createPart(name, false); // loadPart only makes it, too
    if (part != null && paMicro(name)) part.load(tag);
    return part;
}
function paAdd(level, p, part) {
    var TM = paT('codechicken.multipart.TileMultipart'), at = paPos(p), w = paWorld(level);
    if (!TM.canPlacePart(w, at, part)) return false;
    TM.addPart(w, at, part);
    return true;
}
// MCMultiPart 2 (1.12.2): a block state in each slot, and the tile entities of those that have one
function paSlots(t, whole) {
    var out = [];
    t.getParts().forEach(function(slot, info) { out.push(String(slot) + '=' + info.getState()); });
    return out.length + ' ' + out.sort().join(' & ') + (whole ? ' ' + t.writeToNBT(paTag()) : '');
}
// every block that can be a part, with the first other one that fits beside it, and as many as fit into one block
function paPutMcmp() {
    return paOn(function(pl, l) {
        var reg = paT('mcmultipart.multipart.MultipartRegistry').INSTANCE, MH = paT('mcmultipart.api.multipart.MultipartHelper'), UP = paT('legacyconnector.v1_12_2.net.minecraft.util.EnumFacing').UP, w = paWorld(l), player = paPlayer(pl);
        var f = reg.getClass().getDeclaredField('PART_MAP'), n = 0, bad = [], put = [], all = 0;
        f.setAccessible(true);
        var blocks = [];
        f.get(reg).forEach(function(b, part) { if (b != null && b.getRegistryName() != null) blocks.push([b, part]); });
        blocks.sort(function(a, b) { return String(a[0].getRegistryName()) < String(b[0].getRegistryName()) ? -1 : 1; });
        var add = function(x, p, meta) {
            var at = paPos(p), s = x[0].getStateFromMeta(meta);
            return MH.addPart(w, at, x[1].getSlotForPlacement(w, at, s, UP, 0.5, 0, 0.5, player), s, false);
        };
        blocks.forEach(function(x) {
            for (var meta = 0; meta < 16; meta++) {
                var name = x[0].getRegistryName() + '/' + meta, p = paAt(n);
                try {
                    if (x[0].getMetaFromState(x[0].getStateFromMeta(meta)) !== meta) continue;
                    if (!add(x, p, meta)) { bad.push(name); continue; }
                    var two = blocks.some(function(y) { try { return y !== x && add(y, p, 0); } catch (e) { return false; } });
                    if (!two) { bad.push(name + ' alone'); l.removeBlock(p, false); continue; }
                    put.push(name);
                    n++;
                } catch (e) { bad.push(name + ' ' + paWhy(e)); n++; }
                if (meta >= 3) break;
            }
        });
        blocks.forEach(function(x) { for (var meta = 0; meta < 6; meta++) try { if (add(x, paAt(n), meta)) all++; } catch (e) { } });
        n++;
        pl.getPersistentData().putInt('paCount', n);
        return 'put ' + n + ' places of ' + blocks.length + ' blocks, together ' + all + '; ' + put.join(' ') + ' | not placed: ' + bad.join(' ; ');
    });
}
function paText(level, p, whole) {
    var t = paTile(level, p);
    if (t == null) return 'no tile';
    if (paMcmp && t.getParts) return paSlots(t, whole);
    if (!t.jPartList) return 'no parts, ' + t.getClass().getSimpleName();
    var out = [];
    t.jPartList().forEach(function(q) { var tag = paTag(); if (whole) q.save(tag); out.push(String(q.getType()) + (whole ? String(tag).replace(/\b(tm:\d+|pelapsed:-?\d+L),?/, '').replace(/^(\{orient:\db,connMap:)(-?\d+)/, function(all, a, n) { return a + (n & 65535); }) : '')); });
    return out.length + ' ' + out.join(' + ');
}
// whether the part is whole enough to be saved and read again at all: some kinds only are once their item or block has given them their state
function paWhole(part) { var tag = paTag(); part.save(tag); part.load(tag); return String(part.getType()); }
function paPlayer(pl) { return paT(paOld ? 'org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge' : 'org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122').wrap(pl); }
// what the mods' items for parts make, each item with its first 40 subtypes: [name, maker]
function paItems(pl, level) {
    var B = paT('net.minecraft.core.registries.BuiltInRegistries').ITEM, MS = paT('net.minecraft.world.item.ItemStack'), maker = paT('codechicken.multipart.TItemMultiPart').class;
    var seen = new (paT('java.util.HashSet'))(), out = [], it = B.iterator(), player = paPlayer(pl), w = paWorld(level);
    while (it.hasNext()) {
        var m = it.next(), id = String(B.getKey(m));
        if (id.indexOf('minecraft:') === 0 || id === 'minecraft:air') continue;
        var s = new MS(m), ls = paOld ? paT('legacyconnector.v1_7_10.net.minecraft.item.ItemStack').mcc$wrap(s) : paT('org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122').fromModern(s);
        var item = ls == null ? null : ls.getItem();
        if (item == null || !maker.isInstance(item) || /ItemMicroPart/.test(item.getClass().getName()) || !seen.add(item)) continue;
        var list = paOld ? new (paT('java.util.ArrayList'))() : paT('legacyconnector.v1_12_2.net.minecraft.util.NonNullList').create();
        if (paOld) item.getSubItems(item, item.getCreativeTab(), list); else item.getSubItems(item.getCreativeTab(), list);
        for (var i = 0; i < list.size() && i < 40; i++) (function(item, stack, name) {
            out.push([name, function(p) { return item.newPart(stack, player, w, paPos(p), 1, paNew('codechicken.multipart.TItemMultiPart', 'newPart', 6, 5, [0.5, 1.0, 0.5], 'double')); }]);
        })(item, list.get(i), id + '#' + i);
    }
    return out;
}
// the blocks a mod turns into parts when a part is put beside them
function paBlocks() {
    if (!paOld) return [];
    var reg = paT('codechicken.multipart.MultiPartRegistry$').MODULE$, c = reg.codechicken$multipart$MultiPartRegistry$$converters(), out = [], i;
    if (c.keySet) c.keySet().forEach(function(b) { if (b != null) out.push(b); });
    else for (i = 0; i < c.length; i++) { var q = c[i]; if (q != null && q.size() > 0) { var b = paT('legacyconnector.v1_7_10.net.minecraft.block.Block').getBlockById(i); if (b != null) out.push(b); } }
    return out;
}
// each kind in a place of its own, as it is made and as the mods' items make it; the blocks that become parts; then one block with a plate on all six sides, and one
// with every kind that still fits into it
function paPut() {
    return paOn(function(pl, l) {
        var names = paNames(), bad = [], stood = {}, bare = 0, made = 0, turned = 0, i, n = 0, slot;
        var put = function(name, f) {
            try {
                var part = f(paAt(n));
                if (part == null) { bad.push(name + ' none'); return 0; }
                // ProjectRed's pipes know their kind only from the item that lays them: without it each is saved as the plain one
                if (names.indexOf(name) >= 0 && String(part.getType()) !== name) { bad.push(name + ' is only laid by its item'); return 0; }
                var kind = paWhole(part);
                if (!paAdd(l, paAt(n), part)) { bad.push(name + ' does not fit'); return 0; }
                n++; stood[kind] = 1;
                return 1;
            } catch (e) { bad.push(name + ' ' + paWhy(e)); try { l.removeBlock(paAt(n), false); } catch (f) { n++; } return 0; }
        };
        names.forEach(function(name) { bare += put(String(name), function() { return paMake(name, 1, 0); }); });
        paItems(pl, l).forEach(function(x) { made += put(x[0], x[1]); });
        var face = names.filter(function(x) { return /mcr_face$/.test(String(x)); })[0], corner = names.filter(function(x) { return /mcr_cnr$/.test(String(x)); })[0], six = 0, all = 0;
        paBlocks().forEach(function(b) {
            var p = paAt(n), name = 'block ' + b.getUnlocalizedName();
            try {
                paWorld(l).setBlock(p.getX(), p.getY(), p.getZ(), b, 5, 3);
                if (paAdd(l, p, paMake(corner, 1, 7))) { turned++; n++; paTile(l, p).jPartList().forEach(function(q) { stood[String(q.getType())] = 1; }); } else { bad.push(name + ' takes no corner'); l.removeBlock(p, false); }
            } catch (e) { bad.push(name + ' ' + paWhy(e)); try { l.removeBlock(p, false); } catch (f) { n++; } }
        });
        for (slot = 0; slot < 6; slot++) try { if (paAdd(l, paAt(n), paMake(face, 1, slot))) six++; } catch (e) { bad.push('plate ' + slot + ' ' + paWhy(e)); }
        n++;
        names.forEach(function(name) { try { var part = paMake(name, 1, 0); if (part != null) { paWhole(part); if (paAdd(l, paAt(n), part)) all++; } } catch (e) { } });
        for (slot = 1; slot < 8; slot++) names.filter(paMicro).forEach(function(name) { try { if (slot < 6 || !/face|hllw/.test(String(name))) if (paAdd(l, paAt(n), paMake(name, 1, slot))) all++; } catch (e) { } });
        n++;
        pl.getPersistentData().putInt('paCount', n);
        return paSay('put', 'put ' + n + ' places: bare ' + bare + ' of ' + names.length + ', by item ' + made + ', blocks ' + turned + ', six ' + six + ', together ' + all + '; kinds ' + Object.keys(stood).sort().join(' ')
            + ' | never: ' + names.map(String).filter(function(x) { return !stood[x]; }).join(' ') + ' | not placed: ' + bad.join(' ; '));
    });
}
function paCount() { var n = 0; paOn(function(pl) { n = pl.getPersistentData().getInt('paCount'); return ''; }); return n; }
function paKeep() {
    return paOn(function(pl, l) {
        var n = pl.getPersistentData().getInt('paCount'), i, empty = [];
        for (i = 0; i < n; i++) { var s = paText(l, paAt(i), true); pl.getPersistentData().putString('pa' + i, s); if (!/^[1-9]/.test(s)) empty.push(i + ' ' + s); }
        return paSay('kept', 'kept ' + n + ', empty ' + empty.length + ' ' + empty.join(' ; '));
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
        return paSay('same', 'lost ' + lost.length + ' other ' + other.length + ' of ' + n + (lost.length ? ' LOST ' + lost.join(' ; ') : '') + (other.length ? ' OTHER ' + other.join(' ; ') : ''));
    });
}
function paClient() {
    var n = paCount(), i, bad = [];
    for (i = 0; i < n; i++) {
        var s = paOn(function(pl, l) { return paText(l, paAt(i), false); }), c;
        try { c = paText(paMc.level, paAt(i), false); } catch (e) { c = 'error ' + e; }
        if (s !== c) bad.push(i + ' server ' + s + ' client ' + c);
    }
    return paSay('client', 'client differs ' + bad.length + ' of ' + n + ' ' + bad.join(' ; '));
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
