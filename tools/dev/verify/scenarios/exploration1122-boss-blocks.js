// For the scenarios of Exploration Expansion's boss blocks (#788): what stands in the world, and a search for boss rooms the world made by itself.
var EE = (function () {
    var R = Java.type("net.minecraft.core.registries.BuiltInRegistries"), Pos = Java.type("net.minecraft.core.BlockPos"), Run = Java.type("java.lang.Runnable");
    var NS = "exploration_expantion:", self = {}, areas = 0, chunks = 0, found = {}, left = {}, markers = {}, here = null, waited = 0, note = "", looked = 0;
    var BOSS = ["theshroommenace", "mutanthusk", "bigiceskeleton", "mutantflower", "aztecstatue"];
    var BLOCKS = ["mushroomkingspawner", "sandzombiespawner", "gianticecreeperspawner", "overgrownmutant", "aztecsgiantspawnblock", "enderbossspawner", "endergoulspawner", "endgiantspawner", "netherbossspawner", "hellguard"];
    var MARK = ["giantcavegen", "overworldcavesgen", "enddungeongen2", "giantendcavesgen"];
    function sync(f) { var out = [null]; server.executeBlocking(new Run(function () { try { out[0] = f(); } catch (e) { out[0] = "error " + e; } })); return out[0]; }
    function show(m) { var k = Object.keys(m).sort(); return k.length ? k.map(function (x) { return x + "=" + m[x]; }).join(",") : "none"; }
    function count(l) { var c = {}; for (var e of l.getAllEntities()) { var n = "" + R.ENTITY_TYPE.getKey(e.getType()); if (n.indexOf(NS) == 0) { n = n.substring(NS.length); c[n] = (c[n] || 0) + 1; } } return c; }
    /** The mod's creatures in the player's world, the block at a place and the player's mode. */
    self.at = function (x, y, z) {
        return sync(function () {
            var p = server.getPlayerList().getPlayers().get(0), l = p.serverLevel();
            return "mode " + p.gameMode.getGameModeForPlayer().getName() + " difficulty " + l.getDifficulty().getKey() + " block " + R.BLOCK.getKey(l.getBlockState(new Pos(x, y, z)).getBlock()).getPath() + " mobs " + show(count(l));
        });
    };
    function census(l) {
        var C = Java.type("net.minecraft.world.level.ChunkPos");
        for (var x = here[0]; x < here[0] + 16; x++) for (var z = here[1]; z < here[1] + 16; z++) {
            var c = l.getChunk(x, z), secs = c.getSections(); chunks++;
            for (var s of secs) {
                if (s.hasOnlyAir()) continue;
                if (!s.maybeHas(function (st) { var k = "" + R.BLOCK.getKey(st.getBlock()); return k.indexOf(NS) == 0 && (BLOCKS.indexOf(k.substring(NS.length)) >= 0 || MARK.indexOf(k.substring(NS.length)) >= 0); })) continue;
                for (var i = 0; i < 4096; i++) {
                    var k = "" + R.BLOCK.getKey(s.getBlockState(i & 15, i >> 8, (i >> 4) & 15).getBlock());
                    if (k.indexOf(NS) != 0) continue; k = k.substring(NS.length);
                    if (BLOCKS.indexOf(k) >= 0) left[k] = (left[k] || 0) + 1; else if (MARK.indexOf(k) >= 0) { k += "@" + ("" + s.getNoiseBiome((i & 15) >> 2, i >> 10, ((i >> 4) & 15) >> 2).unwrapKey().get().location().getPath()); markers[k] = (markers[k] || 0) + 1; }
                }
            }
        }
        for (var e of l.getAllEntities()) {
            var n = "" + R.ENTITY_TYPE.getKey(e.getType()); if (n.indexOf(NS) != 0) continue; n = n.substring(NS.length);
            if (BOSS.indexOf(n) >= 0) { found[n] = (found[n] || 0) + 1; note = n + "@" + e.blockPosition().toShortString().replace(/ /g, ""); self.last = [n, e.getX(), e.getY(), e.getZ()]; }
        }
    }
    /** Looks for the biome along a square spiral with 256 blocks between two looks, some hundred looks at a time; a place counts when the land around it is the biome too. */
    var sx = 0, sz = 0, dx = 1, dz = 0, run = 1, step = 0, turns = 0;
    function scan(l, biome) {
        var src = l.getChunkSource().getGenerator().getBiomeSource(), sampler = l.getChunkSource().randomState().sampler();
        function is(x, z) { var k = src.getNoiseBiome(x >> 2, 18, z >> 2, sampler).unwrapKey(); return k.isPresent() && ("" + k.get().location()) == biome; }
        for (var n = 0; n < 400; n++) {
            sx += dx; sz += dz; looked++;
            if (++step == run) { step = 0; var t = dx; dx = -dz; dz = t; if (++turns % 2 == 0) run++; }
            var x = sx * 256, z = sz * 256;
            if (is(x, z) && is(x - 80, z) + is(x + 80, z) + is(x, z - 80) + is(x, z + 80) >= 3) return [x, z];
        }
        return null;
    }
    /** A ticket for the piece of land (every chunk of it ticks): the chunks are made beside the game's ticks; a forced chunk would be made at once, with the game standing still. */
    function hold(l, on) {
        var T = Java.type("net.minecraft.server.level.TicketType").FORCED, C = Java.type("net.minecraft.world.level.ChunkPos"), c = new C(here[0] + 8, here[1] + 8), s = l.getChunkSource();
        if (on) s.addRegionTicket(T, c, 10, c); else s.removeRegionTicket(T, c, 10, c);
    }
    /** One step of the search: loads 16 x 16 chunks of a biome, waits until they are made and have run for a while, then counts. Asked until it says done. */
    self.search = function (biome, boss, most) {
        return sync(function () {
            var l = server.overworld();
            if (found[boss] || areas >= most) return "done " + self.result();
            if (here == null) {
                var at = scan(l, biome);
                if (at == null) return looked > 60000 ? "no more " + biome : "looking for " + biome + " " + looked;
                here = [(at[0] >> 4) - 8, (at[1] >> 4) - 8]; waited = 0;
                hold(l, true);
                return "loading";
            }
            for (var x = 0; x < 16; x++) for (var z = 0; z < 16; z++) if (l.getChunkSource().getChunkNow(here[0] + x, here[1] + z) == null) { waited = 0; return "loading " + areas; }
            if (waited == 0) waited = server.getTickCount();
            if (server.getTickCount() - waited < 100) return "settling " + areas;
            census(l); areas++;
            if (!found[boss]) hold(l, false);
            here = null; return "counted " + self.result();
        });
    };
    /** Like search, but sets the mod's own cave marker nine times into the finished land of the biome; from there on the mod's code builds the rooms, one in ten with a boss. */
    self.rooms = function (biome, boss, most) {
        return sync(function () {
            var l = server.overworld();
            if (found[boss] || areas >= most) return "done " + self.result();
            if (here == null) {
                var at = scan(l, biome);
                if (at == null) return looked > 60000 ? "no more " + biome : "looking for " + biome + " " + looked;
                here = [(at[0] >> 4) - 8, (at[1] >> 4) - 8]; waited = 0;
                hold(l, true); return "loading";
            }
            for (var x = 0; x < 16; x++) for (var z = 0; z < 16; z++) if (l.getChunkSource().getChunkNow(here[0] + x, here[1] + z) == null) return "loading " + areas;
            if (waited == 0) {
                var mark = R.BLOCK.get(Java.type("net.minecraft.resources.ResourceLocation").parse(NS + "giantcavegen")).defaultBlockState();
                for (var i = 0; i < 3; i++) for (var j = 0; j < 3; j++) l.setBlockAndUpdate(new Pos(here[0] * 16 + 64 + i * 64, 20, here[1] * 16 + 64 + j * 64), mark);
                waited = server.getTickCount();
            }
            if (server.getTickCount() - waited < 200) return "settling " + areas;
            census(l); areas++;
            if (!found[boss]) hold(l, false);
            here = null; return "counted " + self.result();
        });
    };
    self.next = function () { found = {}; left = {}; markers = {}; areas = 0; chunks = 0; here = null; self.last = null; note = ""; looked = 0; sx = 0; sz = 0; dx = 1; dz = 0; run = 1; step = 0; turns = 0; return "ready"; };
    self.result = function () { return "chunks " + chunks + " bosses " + show(found) + " blocks " + show(left) + " markers " + show(markers) + " " + note; };
    /** Holds the found boss still and puts the player beside it. */
    self.visit = function () {
        return sync(function () {
            if (!self.last) return "nothing to visit";
            var p = server.getPlayerList().getPlayers().get(0), l = server.overworld();
            for (var e of l.getAllEntities()) if (("" + R.ENTITY_TYPE.getKey(e.getType())) == NS + self.last[0]) { e.setNoAi(true); e.setInvulnerable(true); self.last = [self.last[0], e.getX(), e.getY(), e.getZ()]; }
            p.teleportTo(l, self.last[1], self.last[2] + 2, self.last[3] - 9, 0, 5); return "visiting " + self.last[0];
        });
    };
    return self;
})();
