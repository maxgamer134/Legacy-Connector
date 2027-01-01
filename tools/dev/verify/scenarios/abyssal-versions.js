// Explored land of a mod's dimension while the world goes from the mod's build for one Minecraft version to the other's and back (abyssalcraft-land-1710-1122).
// What is there is written to lc-land-<name>.json in the world's folder and compared at the later starts.
(function () {
    var J = Java.type, R = J('net.minecraft.core.registries.BuiltInRegistries'), BP = J('net.minecraft.core.BlockPos'), F = J('java.nio.file.Files'), S = J('java.lang.String');
    var Blocks = J('net.minecraft.world.level.block.Blocks'), Items = J('net.minecraft.world.item.Items'), IS = J('net.minecraft.world.item.ItemStack');
    var ROOT = J('net.minecraft.world.level.storage.LevelResource').ROOT, AT = 200, Y = 100;
    function I(v) { return J('java.lang.Integer').valueOf(v | 0); }
    function on(server, f) { return String(server.submit(new (J('java.util.function.Supplier'))({get: function () { try { return f(); } catch (e) { return 'error ' + e; } }})).get()); }
    function level(server) { var out = null, it = server.getAllLevels().iterator(); while (it.hasNext()) { var l = it.next(); if (/abyssal_?wasteland/i.test(String(l.dimension().location()))) out = l; } return out; }
    function file(server, name) { return server.getWorldPath(ROOT).resolve('lc-land-' + name + '.json').normalize(); }
    function item(ns) { var it = R.ITEM.keySet().iterator(), l = []; while (it.hasNext()) { var k = it.next(); if (String(k.getNamespace()) == ns) l.push(String(k)); } return l.sort(); }
    function look(server) {
        var l = level(server), blocks = {}, biomes = {}, land = [], chest = [], p = new (BP.MutableBlockPos || J('net.minecraft.core.BlockPos$MutableBlockPos'))();
        for (var x = AT - 16; x < AT + 32; x++) for (var z = AT - 16; z < AT + 32; z++) for (var y = l.getMinBuildHeight(); y < 128; y++) {
            var s = l.getBlockState(p.set(I(x), I(y), I(z)));
            if (s.isAir()) continue;
            var n = String(R.BLOCK.getKey(s.getBlock())); blocks[n] = (blocks[n] || 0) + 1;
            if (x == AT + 9 && z == AT + 9) land.push(y + ' ' + String(s));
        }
        for (x = AT - 16; x < AT + 32; x += 4) for (z = AT - 16; z < AT + 32; z += 4) { n = String(l.getBiome(p.set(I(x), I(60), I(z))).getRegisteredName()); biomes[n] = (biomes[n] || 0) + 1; }
        var be = l.getBlockEntity(new BP(AT, Y + 1, AT));
        for (var i = 0; i < 27; i++) if (be != null && be.getItem) { var st = be.getItem(i); if (!st.isEmpty()) chest.push(String(R.ITEM.getKey(st.getItem())) + ' x' + st.getCount()); }
        return {name: String(l.dimension().location()), blocks: blocks, biomes: biomes, column: land, chest: be == null ? ['no chest'] : chest};
    }
    function text(o) { return Object.keys(o).sort().map(function (k) { return k + '=' + o[k]; }).join(' '); }
    return {
        levels: function (server) { return on(server, function () { var l = [], it = server.getAllLevels().iterator(); while (it.hasNext()) l.push(String(it.next().dimension().location())); return 'levels ' + l.sort().join(' '); }); },
        go: function (server) { return on(server, function () { var l = level(server); if (l == null) return 'no such dimension'; server.getPlayerList().getPlayers().get(0).teleportTo(l, AT + 0.5, Y + 6, AT - 6.5, 0, 35); return 'there ' + l.dimension().location(); }); },
        // a floor of vanilla blocks with a chest of vanilla and of the mod's things
        build: function (server) {
            return on(server, function () {
                var l = level(server), own = item('abyssalcraft'), i;
                for (var x = -3; x <= 3; x++) for (var z = -3; z <= 3; z++) l.setBlockAndUpdate(new BP(AT + x, Y, AT + z), (x + z) % 2 == 0 ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState());
                l.setBlockAndUpdate(new BP(AT, Y + 1, AT), Blocks.CHEST.defaultBlockState());
                var be = l.getBlockEntity(new BP(AT, Y + 1, AT));
                be.setItem(0, new IS(Items.DIAMOND, 5)); be.setItem(1, new IS(Items.BOOK, 3));
                for (i = 0; i < 10 && i < own.length; i++) be.setItem(2 + i, new IS(R.ITEM.get(J('net.minecraft.resources.ResourceLocation').parse(own[Math.floor(i * own.length / 10)])), 1));
                be.setChanged();
                return 'built, ' + own.length + ' items of the mod';
            });
        },
        keep: function (server, name) { return on(server, function () { var o = look(server); F.write(file(server, name), new S(JSON.stringify(o)).getBytes()); return 'LAND ' + name + ' ' + o.name + ' | ' + text(o.blocks) + ' | ' + text(o.biomes) + ' | ' + o.chest.join(', '); }); },
        compare: function (server, name) {
            return on(server, function () {
                var was = JSON.parse(new S(F.readAllBytes(file(server, name)))), now = look(server), gone = [], more = [], k;
                for (k in was.blocks) if ((now.blocks[k] || 0) < was.blocks[k]) gone.push(k + ' ' + was.blocks[k] + '>' + (now.blocks[k] || 0));
                for (k in now.blocks) if (now.blocks[k] > (was.blocks[k] || 0)) more.push(k + ' ' + (was.blocks[k] || 0) + '>' + now.blocks[k]);
                var lost = was.chest.filter(function (c) { return now.chest.indexOf(c) < 0; });
                return 'AGAINST ' + name + ' blocks fewer [' + gone.join(', ') + '] more [' + more.join(', ') + '] biomes ' + (text(was.biomes) == text(now.biomes) ? 'same' : text(was.biomes) + ' > ' + text(now.biomes))
                        + ' column ' + (was.column.join() == now.column.join() ? 'same' : 'other') + ' chest lost [' + lost.join(', ') + ']';
            });
        },
        // each block of the mod, by name: then > now
        counts: function (server, name) {
            return on(server, function () {
                var was = JSON.parse(new S(F.readAllBytes(file(server, name)))).blocks, now = look(server).blocks, all = {}, k;
                for (k in was) all[k] = 1; for (k in now) all[k] = 1;
                return 'COUNTS ' + Object.keys(all).filter(function (n) { return n.indexOf('abyssalcraft:') == 0; }).sort().map(function (n) { return n.substring(13) + ' ' + (was[n] || 0) + '>' + (now[n] || 0); }).join(', ');
            });
        },
        // the vanilla things alone
        own: function (server) { return on(server, function () { var l = level(server), n = 0; for (var x = -3; x <= 3; x++) for (var z = -3; z <= 3; z++) if (l.getBlockState(new BP(AT + x, Y, AT + z)).is((x + z) % 2 == 0 ? Blocks.GOLD_BLOCK : Blocks.OAK_PLANKS)) n++; var c = look(server).chest; return 'floor ' + n + ' of 49, ' + (c.indexOf('minecraft:diamond x5') >= 0 && c.indexOf('minecraft:book x3') >= 0 ? 'diamonds and books there' : c.join(', ')); }); }
    };
})()
