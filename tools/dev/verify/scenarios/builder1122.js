// RFTools' Builder for 1.12.2 with a space chamber far away, one builder for each mode (builder1122-far-chamber.txt).
B12 = (function () {
    var o = {}, BP = Java.type('net.minecraft.core.BlockPos'), OLD = Java.type('legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos');
    var BLOCKS = Java.type('net.minecraft.world.level.block.Blocks'), MODES = ['copy', 'move', 'swap', 'back'], shift = [];
    var WHAT = {b: BLOCKS.BRICKS, d: BLOCKS.DIAMOND_BLOCK, g: BLOCKS.GOLD_BLOCK, '.': BLOCKS.AIR};
    // nine places each: the far chamber, then the place beside the builder, before the builders run
    var BEFORE = {copy: ['bbbbbbbbb', '.........'], move: ['bbbbbbbbb', '.........'], swap: ['ggggggggg', 'bbbbbbbbb'], back: ['d.d.d.d..', 'bbbbbbbbb']};
    function call(f) {
        var r = 'none';
        server.executeBlocking(function () { try { r = '' + f(server.overworld()); } catch (e) { r = 'error ' + e; } });
        log.info('B12 ' + r);
        return r;
    }
    function member(q, name, method) {
        for (var c = q.getClass(); c !== null; c = c.getSuperclass()) {
            var all = method ? c.getDeclaredMethods() : c.getDeclaredFields();
            for (var i = 0; i < all.length; i++) if (all[i].getName() == name && (!method || all[i].getParameterCount() === method - 1)) { all[i].setAccessible(true); return all[i]; }
        }
        throw 'no member ' + name;
    }
    function at(i) { return new BP(1000 + 24 * i, 101, 0); }
    function far(i, n) { return new BP(3001 + 48 * i + n % 3, 101, 1 + Math.floor(n / 3)); }
    function near(i, n) { var p = far(i, n), d = shift[i]; return new BP(p.getX() + d[0], p.getY() + d[1], p.getZ() + d[2]); }
    /** Loads nothing. */
    function builder(level, i) {
        var chunk = level.getChunkSource().getChunkNow(at(i).getX() >> 4, 0), b = chunk === null ? null : chunk.getBlockEntities().get(at(i));
        if (b === null) throw 'no builder ' + i;
        return b.legacy();
    }
    function fill(level, place, what) { for (var n = 0; n < 9; n++) level.setBlock(place(n), WHAT[what.charAt(n)].defaultBlockState(), 3); }
    function look(level, place) {
        var s = '';
        for (var n = 0; n < 9; n++) {
            var b = level.getBlockState(place(n)).getBlock(), c = '?';
            for (var k in WHAT) if (WHAT[k] === b) c = k;
            s += c;
        }
        return s;
    }
    function shifts(level) {
        for (var i = 0; i < 4; i++) {
            var q = builder(level, i);
            if (member(q, 'projDx').getInt(q) === 0) member(q, 'calculateBox', 1).invoke(q); // not saved
            shift[i] = ['projDx', 'projDy', 'projDz'].map(function (f) { return member(q, f).getInt(q); });
        }
    }
    /** The card, the chamber and the blocks; the builders wait for redstone. */
    o.prepare = function () {
        return call(function (level) {
            var Item = Java.type('legacyconnector.v1_12_2.net.minecraft.item.Item'), Stack = Java.type('legacyconnector.v1_12_2.net.minecraft.item.ItemStack');
            var Tag = Java.type('legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound');
            for (var i = 0; i < 4; i++) {
                var q = builder(level, i);
                q.setRSModeInt(2);
                var repo = java.lang.Class.forName('mcjty.rftools.blocks.builder.SpaceChamberRepository', true, q.getClass().getClassLoader());
                var all = member(q, 'hasCard', 1) && repo.getMethods(), channels = null;
                for (var m = 0; m < all.length; m++) if (all[m].getName() == 'getChannels') channels = all[m].invoke(null, q.getWorld());
                var id = channels.newChannel(), channel = channels.getOrCreateChannel(id), a = far(i, 0), b = far(i, 8);
                channel.setDimension(0);
                channel.setMinCorner(new OLD(a.getX(), a.getY(), a.getZ()));
                channel.setMaxCorner(new OLD(b.getX(), b.getY(), b.getZ()));
                channels.save();
                var card = new Stack(Item.getByNameOrId('rftools:space_chamber_card'), 1), tag = new Tag();
                tag.setInteger('channel', id);
                card.setTagCompound(tag);
                var inv = member(q, 'inventoryHelper').get(q);
                inv.setStackInSlot(0, card);
                q.setMode(i);
                member(q, 'calculateBox', 1).invoke(q);
            }
            shifts(level);
            for (i = 0; i < 4; i++) {
                (function (k) {
                    fill(level, function (n) { return far(k, n); }, BEFORE[MODES[k]][0]);
                    fill(level, function (n) { return near(k, n); }, BEFORE[MODES[k]][1]);
                })(i);
            }
            return 'PREPARED ' + (shift.every(function (d) { return d[0] < -1900; }) ? 'far' : JSON.stringify(shift));
        });
    };
    /** Whether the game has any of the chambers' chunks. */
    o.chambers = function () {
        return call(function (level) { return 'CHAMBERS ' + [0, 1, 2, 3].map(function (i) { return level.getChunkSource().getChunkNow(far(i, 0).getX() >> 4, 0) !== null ? 'loaded' : 'away'; }).join(' '); });
    };
    o.run = function () {
        return call(function (level) {
            for (var i = 0; i < 4; i++) {
                var q = builder(level, i);
                q.modifyEnergyStored(java.lang.Long.valueOf('1000000'));
                q.setRSModeInt(0);
                member(q, 'restartScan', 1).invoke(q); // as its own button does: the mode alone starts nothing
            }
            return 'RUN with ' + builder(level, 0).getStoredPower();
        });
    };
    /** What stands in the chamber and beside the builder now. This look loads the land. */
    o.land = function (mode) {
        return call(function (level) {
            if (shift.length === 0) shifts(level);
            var i = MODES.indexOf(mode);
            return 'LAND ' + mode + ' far ' + look(level, function (n) { return far(i, n); }) + ' near ' + look(level, function (n) { return near(i, n); });
        });
    };
    /** Which machines read far land, on a build that counts it. */
    o.counts = function () {
        return call(function () {
            var reads = Java.type('org.kylebeep.legacyconnector.core.TileTickReads');
            return 'COUNTS ' + (typeof reads.counts === 'function' ? reads.counts() : 'this build has none');
        });
    };
    return o;
})();
