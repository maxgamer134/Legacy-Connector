// helpers of the old-plants scenarios: what old mods' plant generators left in new land, and whether it still stands after leaving and rejoining
PL = (function () {
    var J = Java.type, BP = J('net.minecraft.core.BlockPos'), REG = J('net.minecraft.core.registries.BuiltInRegistries'), H = J('net.minecraft.world.level.levelgen.Heightmap$Types');
    var Blocks = J('net.minecraft.world.level.block.Blocks'), Supplier = J('java.util.function.Supplier'), Rnd = J('java.util.Random');
    var o = {kept: null}, home = null, S = J('java.lang.System');
    // kept outside the script too: leaving the world may start a new one
    function keep() { S.setProperty('lc.oldplants', JSON.stringify([o.kept, home])); }
    if (S.getProperty('lc.oldplants') != null) { var was = JSON.parse(String(S.getProperty('lc.oldplants'))); o.kept = was[0]; home = was[1]; }
    var PLANT = /dead_bush|short_grass|fern|tall_grass|dandelion|poppy|orchid|allium|bluet|tulip|daisy|lilac|rose_bush|peony|sunflower|lily_pad|pumpkin|melon$|sugar_cane|vine$|cactus|mushroom$|^biomesoplenty:.*(plant|flower|foliage|coral|cattail|reed|lily|moss|vine)/;
    var GROWS = /sugar_cane|vine|cactus|mushroom|melon/;
    var DROPS = /wheat_seeds|pumpkin|melon|sugar_cane|lily_pad|vine|dandelion|poppy|orchid|allium|bluet|tulip|daisy|lilac|rose_bush|peony|sunflower|dead_bush|cactus|mushroom|^biomesoplenty:.*(plant|flower|foliage)/;
    o.on = function (fn) {
        return String(server.submit(new Supplier({get: function () {
            try { var p = server.getPlayerList().getPlayers().get(0); return String(fn(p, p.serverLevel())); } catch (e) { return 'error: ' + e; }
        }})).get());
    };
    o.create = function (preset) {
        var K = J('net.minecraft.resources.ResourceKey'), L = J('net.minecraft.resources.ResourceLocation');
        J('org.kylebeep.legacyconnector.core.client.LegacyWorldCreation').create('oldplants', 'oldplants', 'creative', false, true, 1711, true, false,
            K.create(J('net.minecraft.core.registries.Registries').WORLD_PRESET, L.parse(preset)), null);
        return 'asked';
    };
    function id(state) { return String(REG.BLOCK.getKey(state.getBlock())); }
    // to the nearest place of a biome, high above it
    o.go = function (biome) {
        return o.on(function (p, l) {
            var found = l.findClosestBiome3d(function (h) { return biome.test(String(h.unwrapKey().get().location())); }, new BP(0, 64, 0), 6400, 32, 64);
            if (found == null) return 'no biome ' + biome;
            var at = found.getFirst();
            home = [at.getX(), at.getZ()]; keep();
            p.getAbilities().flying = true; p.onUpdateAbilities();
            p.teleportTo(l, at.getX() + 0.5, 170.0, at.getZ() + 0.5, 0.0, 60.0);
            return 'at ' + String(found.getSecond().unwrapKey().get().location()) + ' ' + at.getX() + ' ' + at.getZ();
        });
    };
    // makes the land around the place, a few seconds at a time
    o.load = function (r) {
        return o.on(function (p, l) {
            var end = S.nanoTime() + 6e9, cx = home[0] >> 4, cz = home[1] >> 4, n = 0;
            for (var x = -r; x <= r; x++) for (var z = -r; z <= r; z++) {
                if (l.getChunkSource().getChunkNow(cx + x, cz + z) == null) { if (S.nanoTime() > end) return 'making land, ' + n; l.getChunk(cx + x, cz + z); }
                n++;
            }
            return 'land ' + n;
        });
    };
    o.clear = function () { return o.on(function (p, l) { var gone = []; l.getAllEntities().forEach(function (e) { if (e != p && !(e instanceof J('net.minecraft.world.entity.item.ItemEntity'))) gone.push(e); }); gone.forEach(function (e) { e.discard(); }); return 'cleared ' + gone.length; }); };
    function count(l, r) {
        var kinds = {}, cx = home[0] >> 4, cz = home[1] >> 4;
        for (var x = (cx - r) * 16; x < (cx + r + 1) * 16; x++) for (var z = (cz - r) * 16; z < (cz + r + 1) * 16; z++) {
            var y = l.getHeight(H.WORLD_SURFACE, x, z);
            for (var d = 1; d < 4; d++) { var k = id(l.getBlockState(new BP(x, y - d, z))); if (PLANT.test(k)) kinds[k] = (kinds[k] || 0) + 1; }
        }
        return kinds;
    }
    function text(kinds) { return Object.keys(kinds).sort().map(function (k) { return k.replace('minecraft:', '') + ' ' + kinds[k]; }).join(', '); }
    o.count = function (r) { return o.on(function (p, l) { o.kept = count(l, r); keep(); return 'plants ' + text(o.kept); }); };
    // after leaving and rejoining: no kind has fewer than before
    o.still = function (r) {
        return o.on(function (p, l) {
            var now = count(l, r), lost = [];
            for (var k in o.kept) if (!GROWS.test(k) && (now[k] || 0) < o.kept[k]) lost.push(k + ' ' + o.kept[k] + ' to ' + (now[k] || 0));
            return (lost.length ? 'fewer: ' + lost.join(', ') : 'all there') + ' | ' + text(now);
        });
    };
    o.drops = function () {
        return o.on(function (p, l) {
            var all = {}, n = 0;
            l.getAllEntities().forEach(function (e) { if (e instanceof J('net.minecraft.world.entity.item.ItemEntity')) { var k = String(REG.ITEM.getKey(e.getItem().getItem())); all[k] = (all[k] || 0) + 1; if (DROPS.test(k)) n++; } });
            return 'plant drops ' + n + ' of ' + JSON.stringify(all);
        });
    };
    o.above = function (up) { return o.on(function (p, l) { var y = l.getHeight(H.MOTION_BLOCKING, home[0], home[1]); p.getAbilities().flying = true; p.onUpdateAbilities(); p.teleportTo(l, home[0] + 0.5, y + up, home[1] + 0.5, 0.0, 60.0); return 'above ' + home + ' at ' + y; }); };
    // a floor of one block in the air over the place, with nothing on it
    o.floor = function (l, state) {
        for (var x = -9; x <= 9; x++) for (var z = -9; z <= 9; z++) {
            l.setBlock(new BP(home[0] + x, 219, home[1] + z), Blocks.STONE.defaultBlockState(), 2);
            l.setBlock(new BP(home[0] + x, 220, home[1] + z), state, 2);
            for (var y = 221; y < 228; y++) l.setBlock(new BP(home[0] + x, y, home[1] + z), Blocks.AIR.defaultBlockState(), 2);
        }
        return [home[0], 221, home[1]];
    };
    o.on_floor = function (l) { var kinds = {}; for (var x = -9; x <= 9; x++) for (var z = -9; z <= 9; z++) for (var y = 221; y < 228; y++) { var s = l.getBlockState(new BP(home[0] + x, y, home[1] + z)); if (!s.isAir()) kinds[id(s)] = (kinds[id(s)] || 0) + 1; } return text(kinds) || 'nothing'; };
    // the old generator itself, asked twenty times over such a floor
    o.ask = function (l, state, call) { var at = o.floor(l, state), random = new Rnd(1711); for (var i = 0; i < 20; i++) call(random, at); return o.on_floor(l); };
    o.wipe = function () { return o.on(function (p, l) { o.floor(l, Blocks.AIR.defaultBlockState()); for (var x = -9; x <= 9; x++) for (var z = -9; z <= 9; z++) l.setBlock(new BP(home[0] + x, 219, home[1] + z), Blocks.AIR.defaultBlockState(), 2); return 'wiped'; }); };
    o.moss = function (l, tick) {
        var at = o.floor(l, Blocks.MOSS_BLOCK.defaultBlockState()), n = 0;
        for (var x = -2; x <= 2; x++) for (var z = -2; z <= 2; z++) l.setBlock(new BP(at[0] + x, 221, at[2] + z), Blocks.DANDELION.defaultBlockState(), 2);
        for (var x = -2; x <= 2; x++) for (var z = -2; z <= 2; z++) { tick(at[0] + x, 221, at[2] + z); if (l.getBlockState(new BP(at[0] + x, 221, at[2] + z)).is(Blocks.DANDELION)) n++; }
        return 'standing ' + n;
    };
    o.world1710 = function (l) { return J('legacyconnector.v1_7_10.net.minecraft.world.World').mcc$wrap(l); };
    o.world1122 = function (l) { return J('org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122').wrap(l); };
    o.pos1122 = function (at) { return new (J('legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos')['(int,int,int)'])(at[0] | 0, at[1] | 0, at[2] | 0); };
    // the bones of fossils outside the biome where the game builds its own
    o.bones = function (r) {
        return o.on(function (p, l) {
            var n = 0, chunks = {}, m = new BP.MutableBlockPos();
            for (var x = (home[0] >> 4) * 16 - r * 16; x < ((home[0] >> 4) + r + 1) * 16; x++) for (var z = (home[1] >> 4) * 16 - r * 16; z < ((home[1] >> 4) + r + 1) * 16; z++) for (var y = 30; y < 44; y++) {
                m['set(int,int,int)'](x | 0, y | 0, z | 0);
                if (l.getBlockState(m).is(Blocks.BONE_BLOCK) && !/soul_sand/.test(String(l.getBiome(m).unwrapKey().get().location()))) { n++; chunks[(x >> 4) + ' ' + (z >> 4)] = 1; if (n == 1) o.bone = [x, y, z]; }
            }
            return 'bones ' + n + ' in ' + Object.keys(chunks).length + ' chunks';
        });
    };
    o.nether = function () {
        return o.on(function (p, l) {
            var to = server.getLevel(J('net.minecraft.world.level.Level').NETHER);
            home = [8, 8]; p.getAbilities().flying = true; p.onUpdateAbilities(); p.teleportTo(to, 8.5, 100.0, 8.5, 0.0, 60.0);
            return 'in ' + to.dimension().location();
        });
    };
    o.toBone = function () { return o.on(function (p, l) { if (!o.bone) return 'no bone'; var b = o.bone; p.teleportTo(l, b[0] + 0.5, b[1] + 6.0, b[2] - 11.5, 0.0, 30.0); return 'at a fossil ' + b; }); };
    return o;
})();
