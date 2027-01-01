(function (server, mc, save, lane) {
    // The entities an original server saved in the chunk at the base, against what stands here after the conversion: the stacks they hold, as the mod is
    // handed them, and what mods saved on them (ForgeData, ForgeCaps). Answers 'ENTITIES found=N/M stacks=S differences=K | path: original -> here | ...'
    var out = 'none';
    server.executeBlocking(function () {
        try {
            var Files = Java.type('java.nio.file.Files'), Nbt = Java.type('net.minecraft.nbt.NbtIo'), Acc = Java.type('net.minecraft.nbt.NbtAccounter');
            var Box = Java.type('net.minecraft.world.phys.AABB'), R = Java.type('net.minecraft.core.registries.BuiltInRegistries');
            var expected = JSON.parse(String(Files.readString(save.resolve('expected.json'))));
            var O = server.overworld(), diffs = [], found = 0, stacks = 0;
            function legacyStack(s) {
                if (lane == '1122') {
                    var T = Java.type('legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound');
                    return Java.type('org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122').fromModern(s).writeToNBT(new T()).mcc$modern();
                }
                var N = Java.type('legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound');
                return Java.type('legacyconnector.v1_7_10.net.minecraft.item.ItemStack').mcc$wrap(s).writeToNBT(new N()).mcc$modern();
            }
            function diff(a, b, path, skip) {
                if (a == null || b == null) {
                    diffs.push(path + ': ' + String(a).substring(0, 80) + ' -> ' + String(b).substring(0, 80));
                } else if (a.getId() == 10 && b.getId() == 10) {
                    var keys = {}, it = a.getAllKeys().iterator();
                    while (it.hasNext()) keys[String(it.next())] = 1;
                    Object.keys(keys).sort().forEach(function (k) {
                        if (skip.indexOf(k) < 0) diff(a.get(k), b.get(k), path + '.' + k, []);
                    });
                } else if (String(a) != String(b)) {
                    diffs.push(path + ': ' + String(a).substring(0, 80) + ' -> ' + String(b).substring(0, 80));
                }
            }
            server.saveEverything(true, true, false); // what mods saved on an entity stands in its persistent data from the first save on
            var x = expected.nbt[0][0], z = expected.nbt[0][2];
            var raw = Nbt.readCompressed(save.resolve('original-chunk-' + (x >> 4) + '.' + (z >> 4) + '.nbt'), Acc.unlimitedHeap());
            var list = raw.getCompound('Level').getList('Entities', 10);
            for (var i = 0; i < list.size(); i++) {
                var orig = list.getCompound(i), id = String(orig.getString('id'));
                var pos = orig.getList('Pos', 6), px = pos.getDouble(0), py = pos.getDouble(1), pz = pos.getDouble(2);
                var kind = id.toLowerCase().replace('minecraft:', '').replace('entityhorse', 'donkey').replace('minecartchest', 'chest_minecart').replace('minecarthopper', 'hopper_minecart');
                var near = O.getEntities(null, new Box(px - 8, py - 3, pz - 8, px + 8, py + 3, pz + 8));
                var e = null;
                for (var j = 0; j < near.size(); j++) {
                    var it0 = near.get(j);
                    if (String(R.ENTITY_TYPE.getKey(it0.getType()).getPath()) == kind && (e == null || it0.distanceToSqr(px, py, pz) < e.distanceToSqr(px, py, pz))) e = it0;
                }
                if (e == null) {
                    var about = [], all = O.getAllEntities().iterator();
                    while (all.hasNext()) {
                        var other = all.next();
                        if (String(R.ENTITY_TYPE.getKey(other.getType()).getPath()) == kind) about.push(String(other.blockPosition()));
                    }
                    diffs.push(kind + ': not at ' + Math.round(px) + ',' + Math.round(py) + ',' + Math.round(pz) + ', of its kind elsewhere: ' + about.slice(0, 3).join(' '));
                    continue;
                }
                found++;
                var here = [], there = [];
                function take(s) { if (!s.isEmpty()) here.push(s); }
                if (kind == 'item') take(e.getItem());
                else if (kind == 'donkey') for (var k = 500; k < 520; k++) take(e.getSlot(k).get());
                else if (kind.indexOf('minecart') >= 0) for (var k = 0; k < e.getContainerSize(); k++) take(e.getItem(k));
                else {
                    var it = e.getHandSlots().iterator();
                    while (it.hasNext()) take(it.next());
                }
                if (kind == 'item') there.push(orig.getCompound('Item'));
                else {
                    ['Items', 'HandItems', 'Equipment'].forEach(function (key) {
                        var l = orig.getList(key, 10);
                        for (var k = 0; k < l.size(); k++) if (!l.getCompound(k).isEmpty()) there.push(l.getCompound(k));
                    });
                }
                if (here.length != there.length) diffs.push(kind + ': ' + there.length + ' stacks -> ' + here.length);
                for (var k = 0; k < Math.min(here.length, there.length); k++) {
                    stacks++;
                    var path = kind + '[' + k + ' ' + String(there[k].get('id')) + ']';
                    diff(there[k], legacyStack(here[k]), path, ['id', 'Slot']);
                }
                var data = e.getPersistentData();
                if (orig.contains('ForgeData')) diff(orig.getCompound('ForgeData'), data, kind + '.ForgeData', []);
                if (orig.contains('ForgeCaps') && !orig.getCompound('ForgeCaps').isEmpty()) {
                    var caps = data.getCompound(lane == '1122' ? 'LegacyConnector1122Caps' : 'LegacyConnectorExtended').getCompound('ForgeCaps');
                    diff(orig.getCompound('ForgeCaps'), caps, kind + '.ForgeCaps', []);
                }
            }
            out = 'ENTITIES found=' + found + '/' + list.size() + ' stacks=' + stacks + ' differences=' + diffs.length + ' | ' + diffs.join(' | ').substring(0, 6000);
        } catch (e) {
            out = 'err ' + e + ' ' + (e.stack || '');
        }
    });
    return out;
})
