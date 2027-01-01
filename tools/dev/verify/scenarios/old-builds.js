// The calls of BuildGeneratorsTest in a running world: each of 1.12.2's builders as a mod calls it, in a land made for the call (src/test/.../BuildGenerators.java), compared with what
// the original classes did (src/test/resources/legacyconnector/build-generators/1.12.2.txt). See builds1122-plain.txt.
var OB = (function () {
    var J = Java.type, V = 'legacyconnector.v1_12_2.net.minecraft.', G = V + 'world.gen.feature.';
    var OldBlock = J(V + 'block.Block'), OldPos = J(V + 'util.math.BlockPos'), OldBlocks = J(V + 'init.Blocks'), States = J('org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122');
    var Pos = J('net.minecraft.core.BlockPos'), Big = J('java.math.BigInteger'), Rnd = J('java.util.Random'), Air = J('net.minecraft.world.level.block.Blocks').AIR.defaultBlockState();
    var MASK = Big.ONE.shiftLeft(64).subtract(Big.ONE), SPREAD = new (Big['(java.lang.String,int)'])('9E3779B97F4A7C15', 16);
    var FROM = -16, WIDE = 48, LOW = 32, TALL = 112, CALLS = 32;
    var states = {}, start = null, startName = null, numbers = null, done = {}, left = [];

    var made = {
        'dungeon': function () { return new (J(G + 'WorldGenDungeons'))(); },
        'fossil': function () { return new (J(G + 'WorldGenFossils'))(); },
        'mushroom': function () { return new (J(G + 'WorldGenBigMushroom')['()'])(); },
        'mushroom brown': function () { return new (J(G + 'WorldGenBigMushroom')['(' + V + 'block.Block)'])(OldBlocks.BROWN_MUSHROOM_BLOCK); },
        'mushroom red': function () { return quiet(new (J(G + 'WorldGenBigMushroom')['(' + V + 'block.Block)'])(OldBlocks.RED_MUSHROOM_BLOCK)); },
        'mushroom red told': function () { return new (J(G + 'WorldGenBigMushroom')['(' + V + 'block.Block)'])(OldBlocks.RED_MUSHROOM_BLOCK); },
        'glowstone': function () { return new (J(G + 'WorldGenGlowStone2'))(); },
        'well': function () { return new (J(G + 'WorldGenDesertWells'))(); },
        'ice spike': function () { return new (J(G + 'WorldGenIceSpike'))(); },
        'bonus chest': function () { return new (J(G + 'WorldGeneratorBonusChest'))(); },
        'gateway': function () { return new (J(G + 'WorldGenEndGateway'))(); },
        'island': function () { return new (J(G + 'WorldGenEndIsland'))(); },
        'podium': function () { return new (J(G + 'WorldGenEndPodium'))(false); },
        'podium active': function () { return new (J(G + 'WorldGenEndPodium'))(true); }
    };

    /** A mushroom that tells its neighbours, in a running world, has the faces between two caps closed by today's blocks; without telling it is compared as it was built. See told. */
    function quiet(generator) {
        var tells = J(G + 'WorldGenerator').class.getDeclaredField('doBlockNotify');
        tells.setAccessible(true);
        tells.set(generator, false);
        return generator;
    }

    function onServer(work) {
        var out = null;
        server.executeBlocking(function () {
            try { out = work(server.getPlayerList().getPlayers().get(0)); } catch (e) { out = 'error ' + e + (e.getStackTrace ? ' ' + e.getStackTrace()[0] + ' ' + e.getStackTrace()[1] : ''); }
        });
        return out;
    }

    function create() {
        var Key = J('net.minecraft.resources.ResourceKey'), Id = J('net.minecraft.resources.ResourceLocation');
        J('org.kylebeep.legacyconnector.core.client.LegacyWorldCreation').create('oldbuilds', 'oldbuilds', 'creative', false, true, 0, false, false,
            Key.create(J('net.minecraft.core.registries.Registries').WORLD_PRESET, Id.parse('minecraft:flat')), null);
        return 'asked';
    }

    function mod(a, b) { return (a % b + b) % b; }

    /** BuildGenerators.land. */
    function land(name, x, y, z) {
        if (y < 40 || y >= 78) return 0;
        var patch = mod(Math.floor(x / 5) * 3 + Math.floor(z / 5) * 7, 11), STONE = 16, GRASS = 32, DIRT = 48, SAND = 192, LEAVES = 288;
        switch (name.split(' ')[0]) {
            case 'dungeon':
                if (y >= 62) return y === 62 ? GRASS : 0;
                if ((y === 50 || y === 51) && (mod(x, 13) === 6 || mod(z, 17) === 5)) return 0;
                return y === 51 && mod(x * 7 + z * 3, 41) === 0 ? 54 << 4 | 2 : STONE;
            case 'fossil':
                var top = 60 + Math.floor(patch / 3);
                return y < top ? STONE : y === top ? SAND : 0;
            case 'mushroom':
                if (y < 62) return DIRT;
                if (y === 62) return patch < 4 ? GRASS : patch < 7 ? DIRT : patch < 10 ? 110 << 4 : SAND;
                return y === 70 && mod(x * 5 + z * 3, 7) === 0 ? LEAVES : y === 64 && mod(x, 11) === 9 ? STONE : 0;
            case 'glowstone':
                return y >= 70 ? patch === 3 ? 88 << 4 : 87 << 4 : y < 50 ? 87 << 4 : 0;
            case 'well':
                if (y === 62) return patch === 2 ? SAND | 1 : patch === 5 ? GRASS : SAND;
                return y > 62 || y > 58 && mod(x, 19) === 3 && mod(z, 13) === 4 ? 0 : 24 << 4;
            case 'ice':
                if (y === 62) return patch === 2 ? GRASS : 80 << 4;
                return y > 62 ? 0 : y > 58 ? DIRT : y > 55 ? 79 << 4 : y > 53 && patch < 6 ? 0 : STONE;
            case 'bonus':
                if (y < 62) return DIRT;
                if (y === 62) return GRASS;
                return y === 68 ? patch === 4 ? LEAVES : 0 : y === 63 && mod(x * 5 + z * 3, 9) === 0 ? STONE : y === 63 && patch === 6 ? 9 << 4 : 0;
            default:
                return y < 55 ? 121 << 4 : 0;
        }
    }

    function height(name, random) {
        switch (name.split(' ')[0]) {
            case 'dungeon': return 50 + (random.nextInt(8) === 7 ? 1 : 0);
            case 'mushroom': return 63 + (random.nextInt(10) === 9 ? 1 : 0);
            case 'glowstone': return 69 - (random.nextInt(8) === 7 ? 1 : 0);
            case 'fossil': return 0;
            case 'gateway': case 'podium': return 54 + random.nextInt(6);
            case 'island': return 60 + random.nextInt(6);
            default: return 64 + random.nextInt(10);
        }
    }

    function state(number) {
        if (!states[number]) states[number] = number === 0 ? Air : States.toModern(OldBlock.getBlockById(number >> 4).getStateFromMeta(number & 15));
        return states[number];
    }

    function index(x, y, z) { return ((x - FROM) * WIDE + z - FROM) * TALL + y - LOW; }

    function set(level, pos, to) {
        level.removeBlockEntity(pos);
        level.setBlock(pos, to, 18);
    }

    /** Every block that is not the land's: x, y, z and the game's state. */
    function changed(level) {
        var out = [];
        for (var cx = -1; cx < 2; cx++) for (var cz = -1; cz < 2; cz++) {
            var chunk = level.getChunk(cx, cz);
            for (var s = LOW >> 4; s < LOW + TALL >> 4; s++) {
                var section = chunk.getSection(level.getSectionIndexFromSectionY(s)), empty = section.hasOnlyAir();
                if (empty && s >= 5) continue;
                for (var x = 0; x < 16; x++) for (var z = 0; z < 16; z++) for (var y = 0; y < 16; y++) {
                    var is = section.getBlockState(x, y, z), wx = cx * 16 + x, wy = s * 16 + y, wz = cz * 16 + z;
                    if (is !== start[index(wx, wy, wz)]) out.push([wx, wy, wz, is]);
                }
            }
        }
        return out;
    }

    function prepare(level, name) {
        if (startName !== name) {
            start = new (J('net.minecraft.world.level.block.state.BlockState[]'))(WIDE * WIDE * TALL);
            for (var x = FROM; x < FROM + WIDE; x++) for (var z = FROM; z < FROM + WIDE; z++) for (var y = LOW; y < LOW + TALL; y++) start[index(x, y, z)] = state(land(name, x, y, z));
            startName = name;
        }
        changed(level).forEach(function (c) { set(level, new (Pos['(int,int,int)'])(c[0], c[1], c[2]), start[index(c[0], c[1], c[2])]); });
        var still = changed(level).length;
        if (still > 0) throw 'the land does not stay as it is made: ' + still;
    }

    function call(level, name, i) {
        prepare(level, name);
        var world = J('org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122')['wrap(net.minecraft.world.level.Level)'](level);
        var random = new (Rnd['(long)'])(i * 7919 + 11), x = random.nextInt(16), z = random.nextInt(16), y = height(name, random);
        if (name === 'fossil') {
            x = i % 3 * 16 - 16;
            z = Math.floor(i / 3) % 3 * 16 - 16;
        }
        var yes = made[name]().generate(world, random, new (OldPos['(int,int,int)'])(x, y, z)), total = 0;
        left = changed(level);
        left.forEach(function (c) {
            var old = world.getBlockState(new (OldPos['(int,int,int)'])(c[0], c[1], c[2])), block = OldBlock.getIdFromBlock(old.getBlock()) << 4 | old.getBlock().getMetaFromState(old);
            if (block === 8 << 4) block = 9 << 4;
            if (block === (100 << 4 | 10)) block = 99 << 4 | 10;
            total += ((c[0] * 31 + c[1]) * 31 + c[2]) * (block + 1);
            if (!c[3].hasBlockEntity()) return;
            var tile = level.getBlockEntity(new (Pos['(int,int,int)'])(c[0], c[1], c[2])), what = null;
            if (tile instanceof J('net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity')) {
                what = (tile.getLootTable() === null ? null : tile.getLootTable().location()) + ' ' + J('java.lang.Long').toString(tile.getLootTableSeed());
            } else if (tile instanceof J('net.minecraft.world.level.block.entity.SpawnerBlockEntity')) {
                what = tile.saveWithoutMetadata(level.registryAccess()).getCompound('SpawnData').getCompound('entity').getString('id');
            }
            if (what === null) return;
            var text = c[0] + ' ' + c[1] + ' ' + c[2] + ' ' + what;
            for (var k = 0, h = 7; k < text.length; k++) total += h = h * 31 + text.charCodeAt(k) | 0;
        });
        var sum = Big.valueOf(total).multiply(SPREAD).and(MASK).toString(16);
        var next = Big.valueOf(random.nextInt()).shiftLeft(32).add(Big.valueOf(random.nextInt())).and(MASK).toString(16);
        return (yes ? '+' : '-') + left.length + ' ' + sum + ' ' + next;
    }

    function original(name) {
        if (numbers === null) {
            numbers = {};
            var root = java.lang.System.getenv('LC_REPO_ROOT') ? java.nio.file.Paths.get(java.lang.System.getenv('LC_REPO_ROOT')) : mc.gameDirectory.toPath().resolve('../..');
            String(J('java.nio.file.Files').readString(root.resolve('src/test/resources/legacyconnector/build-generators/1.12.2.txt'))).split(/\r?\n/).forEach(function (line) {
                var part = line.split('\t');
                if (part.length > 1) numbers[part[0]] = part.slice(1);
            });
        }
        return numbers[name];
    }

    /** All calls of one builder beside the original's. */
    function compare(name) {
        if (!done[name]) done[name] = onServer(function (player) {
            var want = original(name), other = [], blocks = 0, built = 0;
            for (var i = 0; i < CALLS; i++) {
                var is = call(player.serverLevel(), name, i);
                if (is !== want[i]) other.push(i);
                blocks += left.length;
                if (is.charAt(0) === '+') built++;
                if (is !== want[i] && other.length === 1) var first = ' | call ' + i + ' is ' + is + ', was ' + want[i];
            }
            return 'BUILT ' + name + (other.length === 0 ? ' as the original' : ' other than the original in ' + other.length) + ' | ' + CALLS + ' calls, ' + built + ' yes, ' + blocks + ' blocks' + (first || '');
        });
        return done[name];
    }

    /** The red mushroom as a mod grows it, which tells the neighbours, beside the same one without: only faces that touch another cap may be closed. */
    function told() {
        return onServer(function (player) {
            var level = player.serverLevel(), faces = J('net.minecraft.world.level.block.PipeBlock').PROPERTY_BY_DIRECTION, sides = J('net.minecraft.core.Direction').values(), closed = 0, other = 0, blocks = 0;
            for (var i = 0; i < CALLS; i++) {
                var was = {};
                call(level, 'mushroom red', i);
                left.forEach(function (c) { was[c[0] + ' ' + c[1] + ' ' + c[2]] = c[3]; });
                var before = left.length;
                call(level, 'mushroom red told', i);
                if (left.length !== before) other++;
                left.forEach(function (c) {
                    var then = was[c[0] + ' ' + c[1] + ' ' + c[2]], now = c[3];
                    blocks++;
                    if (!then || then.getBlock() !== now.getBlock()) { other++; return; }
                    if (then === now) return;
                    for (var k = 0; k < sides.length; k++) {
                        var face = faces.get(sides[k]);
                        if (then.getValue(face) === now.getValue(face)) continue;
                        var beside = level.getBlockState(new (Pos['(int,int,int)'])(c[0], c[1], c[2]).relative(sides[k]));
                        if (now.getValue(face) == false && beside.getBlock() === now.getBlock()) closed++; else other++;
                    }
                });
            }
            return 'TOLD ' + blocks + ' blocks, faces closed between caps ' + closed + ', other ' + other;
        });
    }

    /** One of them to look at: alone in the air, or (ground) in its land; a dungeon cut open. */
    function show(name, ground) {
        return onServer(function (player) {
            var level = player.serverLevel(), want = original(name), i = 0;
            while (want[i].charAt(0) !== '+' || name === 'dungeon' && Number(want[i].split(' ')[0].substring(1)) < 200) i++;
            call(level, name, i);
            var box = [1e9, 1e9, 1e9, -1e9, -1e9, -1e9], keep = {}, loot = '';
            left.forEach(function (c) {
                for (var k = 0; k < 3; k++) {
                    box[k] = Math.min(box[k], c[k]);
                    box[k + 3] = Math.max(box[k + 3], c[k]);
                }
            });
            var cut = name === 'dungeon' ? Math.floor((box[2] + box[5]) / 2) - 1 : -1e9;
            left.forEach(function (c) {
                if (c[2] >= cut) keep[index(c[0], c[1], c[2])] = true;
                var tile = level.getBlockEntity(new (Pos['(int,int,int)'])(c[0], c[1], c[2]));
                if (tile instanceof J('net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity')) {
                    var n = 0;
                    for (var s = 0; s < tile.getContainerSize(); s++) if (!tile.getItem(s).isEmpty()) n++;
                    loot += ' ' + n;
                }
            });
            if (!ground) for (var x = FROM; x < FROM + WIDE; x++) for (var z = FROM; z < FROM + WIDE; z++) for (var y = LOW; y < LOW + TALL; y++) {
                if (!keep[index(x, y, z)]) set(level, new (Pos['(int,int,int)'])(x, y, z), Air);
            }
            var size = Math.max(box[3] - box[0], box[4] - box[1], box[5] - box[2]) + 1, mx = (box[0] + box[3]) / 2 + 0.5, my = (box[1] + box[4]) / 2 + 0.5;
            var back = size * 0.9 + 3, front = name === 'dungeon' ? cut : box[2];
            player.teleportTo(level, mx, my + back * 0.5 - 1.6, front - back, 0.0, Math.atan2(back * 0.5, back + size / 2) * 180.0 / Math.PI);
            return 'SHOWN ' + name + ' size ' + size + (loot === '' ? '' : ' chests with' + loot);
        });
    }

    return {create: create, compare: compare, told: told, show: show};
})();
