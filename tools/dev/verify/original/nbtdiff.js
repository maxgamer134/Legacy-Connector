(function (server, mc, save, lane) {
    // The whole NBT of the tile entities an original server saved, and of the stacks in its chests, against what stands here after the conversion, key by
    // key. A mod's tile entity is compared as the mod itself writes it again; a stack in one of the game's containers as the mod is handed it.
    // Answers 'NBT tiles=N stacks=M differences=K | path: original -> here | ...'
    var out = 'none';
    server.executeBlocking(function () {
        try {
            var Files = Java.type('java.nio.file.Files'), Nbt = Java.type('net.minecraft.nbt.NbtIo'), Acc = Java.type('net.minecraft.nbt.NbtAccounter');
            var BP = Java.type('net.minecraft.core.BlockPos'), R = Java.type('net.minecraft.core.registries.BuiltInRegistries');
            var expected = JSON.parse(String(Files.readString(save.resolve('expected.json'))));
            var O = server.overworld(), reg = server.registryAccess(), diffs = [], tiles = 0, stacks = 0;
            function legacyStack(s) {
                if (lane == '1122') {
                    var T = Java.type('legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound');
                    return Java.type('org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122').fromModern(s).writeToNBT(new T()).mcc$modern();
                }
                var N = Java.type('legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound');
                return Java.type('legacyconnector.v1_7_10.net.minecraft.item.ItemStack').mcc$wrap(s).writeToNBT(new N()).mcc$modern();
            }
            // differences that are not a loss, each with its reason; they are counted apart
            var allowed = 0, caps = 0, rules = [
                [/\]\.mcc:(item|legacy): null ->/, 'the layer\'s own note of which present item stands for the stack'],
                [/\]\.tag\.mcc:components: null ->/, 'the present game\'s own data carried with the stack'],
                [/\]\.tag\.SkullOwner: /, 'the game resolves the player\'s name to the profile'],
                [/minecraft:written_book\]\.tag\.(generation|resolved): null -> 0/, 'defaults the present game writes into a book'],
                [/\.TicksElapsed: /, 'a counter that runs while the world is open'],
                [/^[^ ]+ (minecraft:ender chest|minecraft:tconstruct\.toolstation|ccmp:saved_multipart)\.id: /,
                    'the tile writes its id in its own spelling, or leaves it to its host; it reads back after a reload']];
            function diff(a, b, path, skip) {
                if (a == null || b == null) {
                    diffs.push(path + ': ' + String(a).substring(0, 80) + ' -> ' + String(b).substring(0, 80));
                } else if (a.getId() == 10 && b.getId() == 10) {
                    var keys = {}, it = a.getAllKeys().iterator();
                    while (it.hasNext()) keys[String(it.next())] = 1;
                    it = b.getAllKeys().iterator();
                    while (it.hasNext()) keys[String(it.next())] = 1;
                    Object.keys(keys).sort().forEach(function (k) {
                        if (skip.indexOf(k) < 0) diff(a.get(k), b.get(k), path + '.' + k, []);
                    });
                } else if (a.getId() == 9 && b.getId() == 9) {
                    if (a.size() != b.size()) diffs.push(path + ': ' + String(a).substring(0, 120) + ' -> ' + String(b).substring(0, 120));
                    else for (var i = 0; i < a.size(); i++) diff(a.get(i), b.get(i), path + '[' + i + ']', []);
                } else if (String(a) != String(b)) {
                    diffs.push(path + ': ' + String(a).substring(0, 80) + ' -> ' + String(b).substring(0, 80));
                }
            }
            expected.nbt.forEach(function (p) {
                var x = p[0], y = p[1], z = p[2], at = new BP(x, y, z);
                var raw = Nbt.readCompressed(save.resolve('original-chunk-' + (x >> 4) + '.' + (z >> 4) + '.nbt'), Acc.unlimitedHeap());
                var list = raw.getCompound('Level').getList('TileEntities', 10), orig = null;
                for (var i = 0; i < list.size(); i++) {
                    var t = list.getCompound(i);
                    if (t.getInt('x') == x && t.getInt('y') == y && t.getInt('z') == z) orig = t;
                }
                var name = (x & 15) + ',' + y + ',' + (z & 15);
                if (orig == null) {
                    diffs.push(name + ': the original saved no tile entity');
                    return;
                }
                tiles++;
                var label = name + ' ' + String(orig.getString('id'));
                var be = O.getBlockEntity(at);
                if (be == null) {
                    diffs.push(label + ': gone, the block is ' + String(O.getBlockState(at)));
                    return;
                }
                var now = be.saveWithFullMetadata(reg);
                if (now.contains('legacy')) {
                    diff(orig, now.getCompound('legacy'), label, []);
                    return;
                }
                var items = orig.getList('Items', 10);
                for (var j = 0; j < items.size(); j++) {
                    var item = items.getCompound(j), slot = item.getByte('Slot') & 255;
                    stacks++;
                    if (item.contains('ForgeCaps')) caps++;
                    var s = be.getItem(slot);
                    var wanted = String(item.get('id').getId() == 8 ? item.getString('id') : expected.ids[String(item.getShort('id'))] || item.getShort('id'));
                    var path = label + '[' + slot + ' ' + wanted + ']';
                    if (s.isEmpty()) {
                        diffs.push(path + ': gone');
                        continue;
                    }
                    var key = String(R.ITEM.getKey(s.getItem()));
                    if (wanted.indexOf(':') > 0 && key.split(':')[0] != wanted.split(':')[0].toLowerCase().replace(/[^a-z0-9_.-]/g, '_')) diffs.push(path + ': is ' + key);
                    diff(item, legacyStack(s), path, ['id', 'Slot']);
                }
            });
            diffs = diffs.filter(function (d) {
                var fine = rules.some(function (r) { return r[0].test(d); });
                if (fine) allowed++;
                return !fine;
            });
            out = 'NBT tiles=' + tiles + ' stacks=' + stacks + ' differences=' + diffs.length + ' allowed=' + allowed + ' caps=' + caps + ' | ' + diffs.join(' | ').substring(0, 6000);
        } catch (e) {
            out = 'err ' + e + ' ' + (e.stack || '');
        }
    });
    return out;
})
