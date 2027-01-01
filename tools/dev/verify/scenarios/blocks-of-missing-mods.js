// Blocks of three mods in a row of chunks: written down once, compared after other starts.
BM = (function () {
    var F = Java.type('java.nio.file.Files'), B = Java.type('net.minecraft.core.BlockPos'), R = Java.type('net.minecraft.core.registries.BuiltInRegistries').BLOCK, S = Java.type('java.util.function.Supplier'),
        Bs = Java.type('net.minecraft.world.level.block.Blocks'), IS = Java.type('net.minecraft.world.item.ItemStack'), Items = Java.type('net.minecraft.world.item.Items'), FLAGS = 2 | 16, MODS = ['aether_legacy', 'buildcraft', 'alexsmobs'], CHEST = new B(200, 101, 5), o = {last: ''};
    function on(f) { return o.last = String(server.submit(new S({get: function () { try { return f(server.overworld()); } catch (e) { return 'error ' + e; } }})).get()); }
    function file() { return mc.gameDirectory.toPath().resolve('blocks-of-missing-mods.txt'); }
    function at(i) { return new B((i >> 6) * 2, 101, (i & 63) * 2); }
    function read(l, n) { var a = []; for (var i = 0; i < n; i++) { var p = at(i); l.getChunk(p); a.push('' + l.getBlockState(p)); } return a; }
    function chest(l) { l.getChunk(CHEST); var e = l.getBlockEntity(CHEST); if (e == null) return 'none'; var old = e.legacy(); var s = old.getStackInSlot(3); return s == null ? 'empty' : '' + s.mcc$count(); }
    o.make = function () {
        return on(function (l) {
            var it = R.keySet().iterator(), n = 0, by = {}, many = 0;
            while (it.hasNext()) {
                var k = it.next(), ns = MODS.filter(function (m) { return String(k.getNamespace()).indexOf(m) == 0; })[0];
                if (!ns) continue;
                var states = R.get(k).getStateDefinition().getPossibleStates();
                for (var i = 0; i < states.size() && i < 4; i++) {
                    l.setBlock(at(n).below(), Bs.STONE.defaultBlockState(), FLAGS);
                    l.setBlock(at(n++), states.get(states.size() - 1 - i), FLAGS);
                    by[ns] = (by[ns] || 0) + 1;
                }
                if (states.size() > 1) many++;
            }
            l.setBlock(CHEST, R.get(Java.type('net.minecraft.resources.ResourceLocation').parse('aether_legacy:treasure_chest')).defaultBlockState(), FLAGS);
            l.getBlockEntity(CHEST).legacy().setInventorySlotContents(3, Java.type('legacyconnector.v1_7_10.net.minecraft.item.ItemStack').mcc$wrap(new IS(Items.DIAMOND, 7)));
            return 'MADE ' + MODS.map(function (m) { return m + ' ' + (by[m] || 0); }).join(', ') + ', subtypes ' + many + ', chest ' + chest(l);
        });
    };
    /** What stands there now, after the world had its time. */
    o.note = function () {
        return on(function (l) {
            var n = 0;
            while (l.getBlockState(at(n).below()).getBlock() == Bs.STONE) n++;
            F.writeString(file(), read(l, n).join('\n'));
            return 'NOTED ' + n;
        });
    };
    function was() { return ('' + F.readString(file())).split('\n'); }
    /** Without the mods: how many of the places of their blocks are air. */
    o.gone = function () {
        return on(function (l) {
            var b = was(), a = read(l, b.length), mine = 0, air = 0;
            for (var i = 0; i < b.length; i++) if (/\{(aether_legacy|buildcraft|alexsmobs)/.test(b[i])) { mine++; if (/air\}/.test(a[i])) air++; }
            return 'GONE ' + air + ' of ' + mine + ', chest ' + (l.getBlockState(CHEST).isAir() ? 'air' : 'there');
        });
    };
    /** Dirt in the first place, dirt put into the second and taken again, and a lamp over every chunk so that all are saved. */
    o.build = function () {
        return on(function (l) {
            l.setBlock(at(0), Bs.DIRT.defaultBlockState(), 3);
            l.setBlock(at(1), Bs.DIRT.defaultBlockState(), 3);
            l.setBlock(at(1), Bs.AIR.defaultBlockState(), 3);
            var n = was().length, c = 0;
            for (var i = 0; i < n; i += 8) { l.setBlock(at(i).above(8), Bs.GLOWSTONE.defaultBlockState(), 3); c++; }
            l.setBlock(CHEST.above(4), Bs.GLOWSTONE.defaultBlockState(), 3);
            return 'BUILT ' + c;
        });
    };
    o.look = function () {
        return on(function (l) {
            var b = was(), a = read(l, b.length), d = {}, n = 0;
            for (var i = 2; i < b.length; i++) if (a[i] != b[i]) { n++; if (n < 9) d[b[i]] = a[i]; }
            return 'LOOK changed ' + n + ' of ' + (b.length - 2) + ', built ' + a[0] + ' ' + a[1] + ', chest ' + chest(l) + ', light ' + l.getBrightness(Java.type('net.minecraft.world.level.LightLayer').BLOCK, at(8).above(7)) + ' ' + JSON.stringify(d);
        });
    };
    return o;
})();
