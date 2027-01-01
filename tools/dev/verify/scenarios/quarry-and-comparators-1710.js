// Helpers of quarry-and-comparators-1710: everything runs on the server's thread, and no chunk is loaded by asking.
var D7 = (function () {
    var BP = Java.type('net.minecraft.core.BlockPos'), o = {};
    function on(f) {
        return String(server.submit(new (Java.type('java.util.function.Supplier'))({get: function () {
            try { return f(server.overworld()); } catch (e) { return 'error ' + e; }
        }})).get());
    }
    function there(l, cx, cz) { return l.getChunkSource().getChunkNow(cx, cz) != null; }
    function field(q, name) {
        for (var c = q.getClass(); c != null; c = c.getSuperclass()) {
            try { var f = c.getDeclaredField(name); f.setAccessible(true); return f.get(q); } catch (e) { }
        }
        return '?';
    }
    /** What a comparator gives out. */
    function out(l, x, y, z) { return l.getBlockEntity(new BP(x, y, z)).getOutputSignal(); }
    /** All 27 slots of a legacy chest get a whole stack, through the chest's own method. */
    function fill(tile) {
        var IS = Java.type('net.minecraft.world.item.ItemStack'), LS = Java.type('legacyconnector.v1_7_10.net.minecraft.item.ItemStack');
        for (var i = 0; i < 27; i++) tile.setInventorySlotContents(i, LS.mcc$wrap(new IS(Java.type('net.minecraft.world.item.Items').COBBLESTONE, 64)));
    }
    o.quarry = function () {
        return on(function (l) {
            var R = Java.type('net.minecraft.core.registries.BuiltInRegistries').BLOCK, it = R.keySet().iterator();
            while (it.hasNext()) {
                var k = it.next();
                if (!/^buildcraft.*builders$/.test(String(k.getNamespace())) || String(k.getPath()) != 'machineblock') continue;
                l.setBlock(new BP(15, 100, 15), R.get(k).getStateDefinition().getPossibleStates().stream().filter(function (s) {
                    return /meta=2[^0-9]/.test(String(s)); }).findFirst().get(), 3);
                return 'PLACED ' + k;
            }
            return 'none';
        });
    };
    o.dug = 0;
    /** The quarry gets its energy and says how far it is: blocks dug out of the stone below it, and since the last mark. */
    o.ask = function () {
        return on(function (l) {
            for (var c = 0; c < 4; c++) if (!there(l, c & 1, c >> 1)) return 'NOT LOADED ' + (c & 1) + ',' + (c >> 1);
            var q = l.getBlockEntity(new BP(15, 100, 15)).legacy(), n = 0;
            q.getBattery().setEnergy(q.getBattery().getMaxEnergyStored());
            for (var x = 0; x <= 30; x++) for (var z = 0; z <= 30; z++) for (var y = 94; y < 100; y++) if (l.getBlockState(new BP(x, y, z)).isAir()) n++;
            o.last = n;
            var p = server.getPlayerList().getPlayers().get(0);
            return 'QUARRY ' + field(q, 'stage') + ', ' + (n - o.dug >= 5 ? 'goes on' : 'waits') + ', player ' + (p.getX() > 2000 ? 'far' : 'near') + ' (' + n + ' dug)';
        });
    };
    o.mark = function () { o.dug = o.last; return 'MARK ' + o.dug; };
    /** The mod's tile entity in the left half of a double chest of the game, full; the game's half is empty. */
    o.guest = function () {
        return on(function (l) {
            var tile = l.getBlockEntity(new BP(14, 101, -8)).legacy().getClass().getConstructor().newInstance();
            Java.type('legacyconnector.v1_7_10.net.minecraft.world.World').mcc$wrap(l).setTileEntity(10, 101, -8, tile);
            fill(tile);
            return 'GUEST ' + tile.getClass().getSimpleName() + ' in ' + l.getBlockState(new BP(10, 101, -8)).getBlock();
        });
    };
    o.both = function () { return on(function (l) { return 'HALVES ' + out(l, 11, 101, -9); }); };
    /** A chest in the last loaded chunk (12), a stone in the next one and a comparator behind the stone. */
    o.edge = function () {
        return on(function (l) {
            if (!there(l, 12, 0)) return 'EDGE chest not loaded';
            if (there(l, 13, 0)) return 'EDGE comparator still loaded';
            fill(l.getBlockEntity(new BP(207, 101, 5)).legacy());
            fill(l.getBlockEntity(new BP(207, 101, 2)).legacy());
            return 'EDGE filled, comparator ' + (there(l, 13, 0) ? 'loaded' : 'not loaded');
        });
    };
    o.behind = function () { return on(function (l) { return there(l, 13, 0) ? 'BEHIND ' + out(l, 209, 101, 5) : 'BEHIND not loaded'; }); };
    /** The second chest, whose comparator lies right beside it across the same edge. */
    o.beside = function () { return on(function (l) { return there(l, 13, 0) ? 'BESIDE ' + out(l, 208, 101, 2) : 'BESIDE not loaded'; }); };
    /** What the chest itself answers a comparator. */
    o.answer = function () { return on(function (l) { var p = new BP(207, 101, 5); return 'ANSWER ' + l.getBlockState(p).getAnalogOutputSignal(l, p); }); };
    /** Both chests of the edge full, or empty again, while all is loaded. */
    o.both12 = function (full) {
        return on(function (l) {
            [5, 2].forEach(function (z) {
                var tile = l.getBlockEntity(new BP(207, 101, z)).legacy();
                if (full) fill(tile); else for (var i = 0; i < 27; i++) tile.setInventorySlotContents(i, null);
            });
            return full ? 'FULL' : 'EMPTY';
        });
    };
    return o;
})();
