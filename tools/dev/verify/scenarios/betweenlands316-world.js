// helpers of the betweenlands316 world scenarios (KyleBeep/Legacy-Connector#316); everything that reads the world runs on the server thread
BL = (function () {
    var BP = Java.type('net.minecraft.core.BlockPos'), REG = Java.type('net.minecraft.core.registries.BuiltInRegistries'), Supplier = Java.type('java.util.function.Supplier');
    var o = {};
    o.on = function (fn) {
        return String(server.submit(new Supplier({ get: function () {
            try { var p = server.getPlayerList().getPlayers().get(0); return String(fn(p, p.serverLevel())); } catch (e) { return 'error: ' + e; }
        } })).get());
    };
    o.dimension = function () {
        var it = server.getAllLevels().iterator();
        while (it.hasNext()) { var l = it.next(); if (String(l.dimension().location()) == 'thebetweenlands:betweenlands') return l; }
        throw new Error('no Betweenlands');
    };
    o.fly = function (p, l, x, y, z, pitch) { p.getAbilities().flying = true; p.onUpdateAbilities(); p.teleportTo(l, x, y, z, 0.0, pitch); return 'moved to ' + l.dimension().location(); };
    o.type = function (e) { return String(REG.ENTITY_TYPE.getKey(e.getType())).replace('thebetweenlands:', ''); };
    o.count = function (l, name) { var n = 0; l.getAllEntities().forEach(function (e) { if (o.type(e) == name) n++; }); return n; };
    // the place nearest to the world's centre whose biome and whose surroundings (r blocks each way) are the wanted one
    o.find = function (l, biome, r) {
        function is(x, z) { return String(l.getUncachedNoiseBiome(x >> 2, 30, z >> 2).unwrapKey().get().location().getPath()) == biome; }
        for (var ring = 0; ring <= 100; ring++) for (var a = -ring; a <= ring; a++) for (var b = -ring; b <= ring; b++) {
            if (Math.max(Math.abs(a), Math.abs(b)) != ring) continue;
            var x = a * 48, z = b * 48;
            if (is(x, z) && is(x + r, z) && is(x - r, z) && is(x, z + r) && is(x, z - r)) return [x, z];
        }
        return null;
    };
    // counts the blocks of the loaded chunks round the player that a test accepts
    o.blocks = function (p, l, radius, low, high, test) {
        var n = 0, m = new (Java.type('net.minecraft.core.BlockPos$MutableBlockPos'))(), c = p.chunkPosition();
        for (var cx = c.x - radius; cx <= c.x + radius; cx++) for (var cz = c.z - radius; cz <= c.z + radius; cz++) {
            var chunk = l.getChunk(cx, cz);
            for (var x = 0; x < 16; x++) for (var z = 0; z < 16; z++) for (var y = low; y <= high; y++) {
                var s = chunk.getBlockState(m.set((cx << 4) + x, y, (cz << 4) + z));
                if (!s.isAir() && test(chunk, m, s)) n++;
            }
        }
        return n;
    };
    o.id = function (s) { return String(REG.BLOCK.getKey(s.getBlock())); };
    o.at = function (l, x, y, z) { return o.id(l.getBlockState(new BP(x, y, z))); };
    return o;
})();
"loaded"
