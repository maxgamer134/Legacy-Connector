// RFTools' Builder for 1.7.10 with a space chamber far away, one builder for each mode (builder1710-far-chamber.txt).
B17 = (function () {
    var o = {}, BP = Java.type('net.minecraft.core.BlockPos'), MOD = 'mcjty.rftools.blocks.spaceprojector.';
    var BLOCKS = Java.type('net.minecraft.world.level.block.Blocks'), MODES = ['copy', 'move', 'swap', 'back'], shift = [];
    var WHAT = {b: BLOCKS.BRICKS, d: BLOCKS.DIAMOND_BLOCK, g: BLOCKS.GOLD_BLOCK, '.': BLOCKS.AIR};
    // nine places each: the far chamber, then the place beside the builder, before the builders run
    var BEFORE = {copy: ['bbbbbbbbb', '.........'], move: ['bbbbbbbbb', '.........'], swap: ['ggggggggg', 'bbbbbbbbb'], back: ['d.d.d.d..', 'bbbbbbbbb']};
    function call(f) {
        var r = 'none';
        server.executeBlocking(function () { try { r = '' + f(server.overworld()); } catch (e) { r = 'error ' + e; } });
        log.info('B17 ' + r);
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
    /** The card, the chamber and the blocks; they wait for redstone. */
    o.prepare = function () {
        return call(function (level) {
            var Stack = Java.type('legacyconnector.v1_7_10.net.minecraft.item.ItemStack'), Tag = Java.type('legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound');
            var At = Java.type('mcjty.lib.varia.Coordinate'), Chambers = Java.type(MOD + 'SpaceChamberRepository'), Setup = Java.type(MOD + 'SpaceProjectorSetup');
            for (var i = 0; i < 4; i++) {
                var q = builder(level, i), channels = Chambers.getChannels(q.getWorldObj()), id = channels.newChannel(), channel = channels.getOrCreateChannel(id), a = far(i, 0), b = far(i, 8);
                channel.setDimension(0);
                channel.setMinCorner(new At(a.getX(), a.getY(), a.getZ()));
                channel.setMaxCorner(new At(b.getX(), b.getY(), b.getZ()));
                channels.save(q.getWorldObj());
                var card = new Stack(Setup.spaceChamberCardItem, 1, 0), tag = new Tag();
                tag.setInteger('channel', id);
                card.setTagCompound(tag);
                member(q, 'inventoryHelper').get(q).setStackInSlot(0, card);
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
                q.modifyEnergyStored(1000000);
                // it asks for strong power, which 1.7.10 has from a lever on the block itself and not from a redstone block beside it
                level.setBlock(at(i).below(), Java.type('net.minecraft.commands.arguments.blocks.BlockStateParser').parseForBlock(level.holderLookup(Java.type('net.minecraft.core.registries.Registries').BLOCK), 'minecraft:lever[face=ceiling,powered=true]', false).blockState(), 3);
            }
            return 'RUN with ' + member(builder(level, 0), 'storage').get(builder(level, 0)).getEnergyStored() + ' powered ' + member(builder(level, 0), 'powered').getInt(builder(level, 0));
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
