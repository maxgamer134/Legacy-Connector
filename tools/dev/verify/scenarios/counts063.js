// The numbers mods give their saved maps, in a world that goes from the original game to this build, to release 0.6.3 and back (counts*.txt).
// Only what release 0.6.3 has too is used for the numbers themselves.
C63 = (function () {
    var o = {v: '1.12.2', had: {}}, F = Java.type('java.nio.file.Files'), IO = Java.type('net.minecraft.nbt.NbtIo'), ACC = Java.type('net.minecraft.nbt.NbtAccounter'),
        CT = Java.type('net.minecraft.nbt.CompoundTag'), BA = Java.type('byte[]'), MapId = Java.type('net.minecraft.world.level.saveddata.maps.MapId'),
        DC = Java.type('net.minecraft.core.component.DataComponents'), Items = Java.type('net.minecraft.world.item.Items'), MIS = Java.type('net.minecraft.world.item.ItemStack');
    function saves(name) { return mc.gameDirectory.toPath().resolve('saves').resolve(name); }
    function root() { return server.getWorldPath(Java.type('net.minecraft.world.level.storage.LevelResource').ROOT); }
    function call(f) {
        var r = 'none';
        server.executeBlocking(function () { try { r = '' + f(server.getPlayerList().getPlayers().get(0)); } catch (e) { r = 'error ' + e; } });
        log.info('C63 ' + r);
        return r;
    }
    function late() { return o.v === '1.12.2'; }
    function pkg() { return 'legacyconnector.' + (late() ? 'v1_12_2' : 'v1_7_10') + '.net.minecraft.'; }
    function world() {
        return late() ? Java.type('org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122').wrap(server.overworld()) : Java.type(pkg() + 'world.World').mcc$wrap(server.overworld());
    }
    function ask(type, name) { return late() ? world().loadData(type.class, name) : world().loadItemData(type.class, name); }
    function item(key, empty) {
        var T = Java.type('twilightforest.item.TFItems');
        if (late()) return key === 'magicmap' ? (empty ? T.magic_map_empty : T.magic_map) : (empty ? T.maze_map_empty : T.maze_map);
        return key === 'magicmap' ? (empty ? T.emptyMagicMap : T.magicMap) : (empty ? T.emptyMazeMap : T.mazeMap);
    }
    function old(stack) { return late() ? Java.type('org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122').fromModern(stack) : Java.type(pkg() + 'item.ItemStack').mcc$wrap(stack); }
    function now(stack) { return late() ? Java.type('org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122').toModern(stack) : Java.type(pkg() + 'item.ItemStack').mcc$toModern(stack); }
    function notes() { var p = root().resolve('numbers-seen.json'); return F.exists(p) ? JSON.parse('' + F.readString(p)) : {}; }
    function fields(data) {
        var t = new (Java.type(pkg() + 'nbt.NBTTagCompound'))(), w = data.writeToNBT(t);
        return (late() && w ? w : t).mcc$modern();
    }
    function centre(key, n) {
        if (key === 'map') { var m = server.overworld().getMapData(new MapId(n | 0)); return m === null ? null : m.centerX + ' ' + m.centerZ; }
        var d = ask(Java.type(key === 'magicmap' ? 'twilightforest.TFMagicMapData' : 'twilightforest.TFMazeMapData'), key + '_' + n);
        if (d === null) return null;
        var f = fields(d);
        return f.getInt('xCenter') + ' ' + f.getInt('zCenter');
    }
    function taken(key) {
        var out = {}, s = F.newDirectoryStream(root().resolve('data'), key + '_*.dat'), i = s.iterator();
        while (i.hasNext()) { var m = /_(\d+)\.dat$/.exec('' + i.next().getFileName()); if (m) out[m[1]] = true; }
        s.close();
        Object.keys(notes()).forEach(function (k) { var p = k.split('_'); if (p[0] === key) out[p[1]] = true; });
        return out;
    }
    function tag(x, z, dimension) {
        var c = new CT(), k = new BA(16384);
        for (var i = 0; i < 16384; i++) k[i] = i < 8192 ? 18 : 34;
        c.putInt('dimension', dimension | 0); c.putInt('xCenter', x | 0); c.putInt('zCenter', z | 0); c.putByte('scale', 2);
        c.putShort('width', 128); c.putShort('height', 128); c.putByteArray('colors', k); c.putBoolean('trackingPosition', true); c.putBoolean('unlimitedTracking', false);
        return c;
    }
    function said(c) { return 'magicmap ' + (c.contains('magicmap') ? c.getInt('magicmap') : 'none') + ' mazemap ' + (c.contains('mazemap') ? c.getInt('mazemap') : 'none') + ' map ' + (c.contains('map') ? c.getInt('map') : 'none'); }
    /** The counters in the file the original server wrote (not compressed). */
    o.original = function (name) { try { return 'ORIGINAL ' + said(IO.read(saves(name).resolve('data/idcounts.dat'))); } catch (e) { return 'error ' + e; } };
    /** The counters in this layer's file of a world that is closed. */
    o.counts = function (name) {
        try {
            var f = saves(name).resolve('data/legacy_idcounts.dat');
            return F.exists(f) ? 'COUNTS ' + said(IO.readCompressed(f, ACC.unlimitedHeap()).getCompound('data').getCompound('data')) : 'COUNTS no file';
        } catch (e) { return 'error ' + e; }
    };
    /** Before the world is opened: a note to know it by, and world data named after a class of the game as the original wrote it. */
    o.prepare = function (name) {
        try {
            F.writeString(saves(name).resolve('numbers-seen.json'), '{}');
            var r = new CT();
            r.put('data', tag(100, 100, 0));
            IO.writeCompressed(r, saves(name).resolve('data/net.minecraft.seen.Places.dat'));
            return 'PREPARED';
        } catch (e) { return 'error ' + e; }
    };
    o.copy = function (from, to) {
        try {
            var a = saves(from), b = saves(to), i = F.walk(a).iterator();
            while (i.hasNext()) { var p = i.next(); F.copy(p, b.resolve('' + a.relativize(p))); }
            return 'COPIED';
        } catch (e) { return 'error ' + e; }
    };
    o.came = function () { return call(function () { return 'CAME ' + F.exists(root().resolve('numbers-seen.json')); }); };
    o.hold = function (key) {
        return call(function (p) {
            o.had = taken(key);
            p.getInventory().clearContent();
            p.getInventory().setItem(0, key === 'map' ? new MIS(Items.MAP, 2) : now(new (Java.type(pkg() + 'item.ItemStack'))(item(key, true), 2)));
            p.inventoryMenu.broadcastChanges();
            return 'HOLDS ' + p.getInventory().getItem(0);
        });
    };
    /** The number of the map the use of the empty one gave, and whether a map of that number was there before. */
    o.made = function (key) {
        return call(function (p) {
            var n = -1;
            for (var i = 0; i < p.getInventory().getContainerSize(); i++) {
                var s = p.getInventory().getItem(i);
                if (s.isEmpty()) continue;
                if (key === 'map') { if (s.is(Items.FILLED_MAP)) n = s.get(DC.MAP_ID).id(); continue; }
                var l = old(s);
                if (l !== null && item(key, false).equals(l.getItem())) n = l.getItemDamage();
            }
            if (n < 0) return 'MADE ' + key + ' nothing';
            var c = notes();
            c[key + '_' + n] = centre(key, n);
            F.writeString(root().resolve('numbers-seen.json'), JSON.stringify(c));
            log.info('C63 ' + key + ' ' + n + ' at ' + c[key + '_' + n]);
            return 'MADE ' + key + ' ' + n + (o.had[n] ? ' A SECOND TIME' : ' new');
        });
    };
    /** Every map from number 0 on is there: the original's two where it made them, and those that were noted with the place they were made with. */
    o.kept = function (key, count) {
        return call(function () {
            var there = 0, same = true, c = notes(), all = [];
            for (var n = 0; n < count; n++) {
                var at = centre(key, n);
                all.push(at);
                if (at !== null) there++;
                if (n > 1 && (c[key + '_' + n] === undefined || c[key + '_' + n] !== at)) same = false;
            }
            log.info('C63 ' + key + ' ' + all.join(', '));
            return 'KEPT ' + key + ' ' + there + ' of ' + count + ': ' + all[0] + ', ' + all[1] + ', others as noted ' + same;
        });
    };
    /** An original world allows no commands. */
    o.go = function (x) {
        return call(function (p) {
            p.setGameMode(Java.type('net.minecraft.world.level.GameType').CREATIVE);
            p.teleportTo(x + 0.5, 150, 8.5);
            return 'AT ' + p.getBlockX();
        });
    };
    /** World data named after a class of the game, as release 0.6.3 stored it: under the name the class has in this layer. */
    o.later = function () {
        return call(function () {
            var M = Java.type(pkg() + 'world.storage.MapData'), name = pkg() + 'seen.Places', d = new M(name);
            d.readFromNBT(new (Java.type(pkg() + 'nbt.NBTTagCompound'))(tag(200, 200, 0)));
            if (late()) world().setData(name, d); else world().setItemData(name, d);
            d.markDirty();
            return 'LATER ' + fields(d).getInt('xCenter');
        });
    };
    o.places = function () {
        return call(function () {
            var d = ask(Java.type(pkg() + 'world.storage.MapData'), 'net.minecraft.seen.Places'), k = root().resolve('data/net.minecraft.seen.Places.dat.original-1');
            return 'PLACES ' + (d === null ? 'none' : fields(d).getInt('xCenter')) + ' original ' + (F.exists(k) ? IO.readCompressed(k, ACC.unlimitedHeap()).getCompound('data').getInt('xCenter') : 'not kept');
        });
    };
    /** A dimension of today's: a data pack in the world, there from the next time it is opened. */
    o.pack = function () {
        return call(function () {
            var p = root().resolve('datapacks/caves'), d = p.resolve('data/examplemod/dimension');
            F.createDirectories(d);
            F.writeString(p.resolve('pack.mcmeta'), '{"pack":{"pack_format":48,"description":"a dimension"}}');
            F.writeString(d.resolve('caves.json'), '{"type":"minecraft:overworld","generator":{"type":"minecraft:flat","settings":{"biome":"minecraft:plains","layers":[{"block":"minecraft:bedrock","height":1}],"lakes":false,"features":false,"structure_overrides":[]}}}');
            return 'PACK';
        });
    };
    /** As builds that counted apart left it: map 60 of the game, and map 60 of a mod that shows the new dimension. */
    o.two = function () {
        return call(function () {
            var key = null;
            server.levelKeys().forEach(function (k) { if ('' + k.location() === 'examplemod:caves') key = k; });
            if (key === null) return 'TWO no dimension';
            var n = late() ? Java.type(pkg().replace('net.minecraft.', 'net.minecraftforge.') + 'common.DimensionManager').mcc$idOf(key) : Java.type(pkg() + 'world.WorldProvider').dimensionId(key);
            server.overworld().setMapData(new MapId(60), Java.type('net.minecraft.world.level.saveddata.maps.MapItemSavedData').createFresh(100, 100, 0, false, false, Java.type('net.minecraft.world.level.Level').OVERWORLD));
            Java.type('org.kylebeep.legacyconnector.core.LayerSavedData').write(server.overworld().getDataStorage(), 'legacy_map_60', o.v, tag(30016, 64, n));
            return 'TWO ' + n;
        });
    };
    o.shown = function () {
        return call(function () {
            var g = server.overworld().getMapData(new MapId(60)), m = server.overworld().getMapData(new MapId(61)), x = server.overworld().getMapData(new MapId(62));
            return 'COPY game ' + (g === null ? 'none' : g.centerX) + ' mod ' + (m === null ? 'none' : m.centerX + ' ' + m.dimension.location()) + ' more ' + (x !== null);
        });
    };
    return o;
})();
