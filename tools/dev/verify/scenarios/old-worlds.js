// A world that a release saved with one of every block, item and mob of its old mods (tools/dev/verify/old_saves.py on claude/old-saves-forms; lcs-made.tsv in the
// world says what stood where). Counts what is there when another build opens it, mines and lays what has another name now, and notes all for the next opening.
OW = (function () {
    var o = {}, BP = Java.type('net.minecraft.core.BlockPos'), REG = Java.type('net.minecraft.core.registries.BuiltInRegistries'), RL = Java.type('net.minecraft.resources.ResourceLocation'),
        Stack = Java.type('net.minecraft.world.item.ItemStack'), Files = Java.type('java.nio.file.Files'), Root = Java.type('net.minecraft.world.level.storage.LevelResource').ROOT, SIDE = 64,
        CT = Java.type('net.minecraft.nbt.CompoundTag'), LT = Java.type('net.minecraft.nbt.ListTag'), ST = Java.type('net.minecraft.nbt.StringTag'), KEY = RL.parse('scene:held');
    function call(f) {
        var r = 'none';
        server.executeBlocking(function () { try { r = '' + f(server.overworld(), server.getPlayerList().getPlayers().get(0)); } catch (e) { r = 'error ' + e + ' ' + (e.stack || ''); } });
        log.info('OW ' + r);
        return r;
    }
    function run(c) { server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c); }
    function place(n, y) {
        var row = Math.floor(n / SIDE) % SIDE, col = n % SIDE;
        return new BP(Math.floor(col / 4) * 16 + col % 4 * 3 + 2, y + Math.floor(n / (SIDE * SIDE)) * 5, Math.floor(row / 4) * 16 + row % 4 * 3 + 2);
    }
    // NovaCraft's EntityVoidLightningBolt: its readEntityFromNBT is nothing but setDead(), so the mod itself ends it whenever a world is opened (0.5.8 loses it as well).
    var ENDS = {'nova_craft:void_lightning_bolt': true};
    function made() {
        var l = Files.readAllLines(server.getWorldPath(Root).resolve('lcs-made.tsv')), out = [];
        for (var i = 0; i < l.size(); i++) { var c = ('' + l.get(i)).split('\t'); if (!ENDS[c[2]] || c[0] !== 'entity_type') out.push({kind: c[0], n: +c[1], name: c[2]}); }
        return out;
    }
    function reg(m) { return m.kind === 'block' ? REG.BLOCK : m.kind === 'item' ? REG.ITEM : REG.ENTITY_TYPE; }
    /** The name it has today: its own, another one, or null when nobody knows it. */
    function today(m) { var is = reg(m).getOptional(RL.parse(m.name)); return is.isPresent() ? '' + reg(m).getKey(is.get()) : null; } // containsKey doesn't know former names
    function slot(level, n) { return level.getBlockEntity(place(Math.floor(n / 27), 80)).getItem(n % 27); }
    function mobs(level) {
        var out = {}, i = level.getAllEntities().iterator();
        while (i.hasNext()) { var e = i.next(), t = e.getTags().iterator(); while (t.hasNext()) { var s = '' + t.next(); if (/^lcs\d+$/.test(s)) out[+s.substring(3)] = '' + REG.ENTITY_TYPE.getKey(e.getType()); } }
        return out;
    }
    function there(level, m, all) {
        if (m.kind === 'block') return '' + REG.BLOCK.getKey(level.getBlockState(place(m.n, 100)).getBlock());
        if (m.kind === 'item') { var s = slot(level, m.n); return s.isEmpty() ? 'minecraft:air' : '' + REG.ITEM.getKey(s.getItem()); }
        return all[m.n] || 'minecraft:air';
    }
    // From here on every world of this game stands still before its first tick: nothing flows, burns, falls, explodes or walks off before it is counted.
    Java.type('net.neoforged.neoforge.common.NeoForge').EVENT_BUS.addListener(Java.type('net.neoforged.bus.api.EventPriority').HIGHEST, false,
        Java.type('net.neoforged.neoforge.event.server.ServerStartedEvent').class, new (Java.extend(Java.type('java.util.function.Consumer'), {
            accept: function (e) {
                var s = e.getServer(), R = Java.type('net.minecraft.world.level.GameRules');
                s.tickRateManager().setFrozen(true);
                s.getGameRules().getRule(R.RULE_MOBGRIEFING).set(false, s);
                s.getGameRules().getRule(R.RULE_DOFIRETICK).set(false, s);
                s.getGameRules().getRule(R.RULE_RANDOMTICKING).set(0, s);
                o.began = '' + s.overworld().getGameTime();
                log.info('OW STARTED at ' + o.began);
            }
        }))());
    o.still = function () { return call(function (level) { return 'still ' + server.tickRateManager().isFrozen() + ', ticks since the start ' + ('' + level.getGameTime() - o.began); }); };
    /** "nameless": nobody knows the saved name. "renamed a of b": all that has another name today, and how much of it is there. "gone", "other": the name is known, the place is empty or holds something else. */
    o.count = function () {
        return call(function (level) {
            var all = mobs(level), out = [], nameless = 0, renamed = 0, kept = 0, note = new LT();
            ['block', 'item', 'entity_type'].forEach(function (k) {
                var is = 0, gone = 0, other = 0, rows = made().filter(function (m) { return m.kind === k; });
                rows.forEach(function (m) {
                    var now = today(m), got = there(level, m, all), right = now !== null && got === now;
                    if (now === null) { nameless++; log.info('OW NAMELESS ' + k + ' ' + m.name); }
                    else if (now !== m.name) { renamed++; if (right) kept++; log.info('OW RENAMED ' + k + ' ' + m.name + ' is ' + got); }
                    if (/_deepslate$|slimy_mud|alubrass/.test(m.name) && now === m.name) log.info('OW KEPT ' + k + ' ' + m.name + ' is ' + got);
                    if (right) is++; else { if (got === 'minecraft:air') gone++; else other++; log.info('OW WRONG ' + k + ' ' + m.n + ' ' + m.name + ' is ' + got); }
                    note.add(ST.valueOf(k + ' ' + m.n + ' ' + got));
                });
                out.push(k + ' ' + is + ' of ' + rows.length + ' gone ' + gone + ' other ' + other);
            });
            o.held = note;
            return 'COUNTED ' + out.join(', ') + ', nameless ' + nameless + ', renamed ' + kept + ' of ' + renamed;
        });
    };
    /** Mines every block with another name today (and the first deepslate ores) and lays the one from its chest at the same place; takes each such item in the hand and puts it back. */
    o.use = function (least) {
        return call(function (level, player) {
            var list = made(), items = {}, right = 0, mined = 0, wrong = [], Hit = Java.type('net.minecraft.world.phys.BlockHitResult'), Hand = Java.type('net.minecraft.world.InteractionHand');
            list.forEach(function (m) { if (m.kind === 'item') items[m.name] = m.n; });
            var blocks = list.filter(function (m) { return m.kind === 'block' && today(m) !== null && today(m) !== m.name; }), things = list.filter(function (m) { return m.kind === 'item' && today(m) !== null && today(m) !== m.name; });
            list.forEach(function (m) { if (blocks.length < least && m.kind === 'block' && /_deepslate$/.test(m.name) && items[m.name] !== undefined && today(m) === m.name) blocks.push(m); });
            player.setGameMode(Java.type('net.minecraft.world.level.GameType').SURVIVAL);
            player.getInventory().selected = 8;
            blocks.forEach(function (m) {
                var p = place(m.n, 100), before = there(level, m);
                player.teleportTo(p.getX() + 1.5, 100, p.getZ() + 0.5);
                player.getInventory().setItem(8, new Stack(Java.type('net.minecraft.world.item.Items').NETHERITE_PICKAXE));
                if (/portal/.test(before)) { level.removeBlock(p, false); mined++; log.info('OW USED ' + m.name + ' (a portal: taken away only)'); return; }
                var took = player.gameMode.destroyBlock(p), air = level.getBlockState(p).isAir(), fell = [];
                level.getEntitiesOfClass(Java.type('net.minecraft.world.entity.item.ItemEntity').class, new (Java.type('net.minecraft.world.phys.AABB'))(p).inflate(1.0)).forEach(function (e) {
                    fell.push(e.getItem().getCount() + ' ' + REG.ITEM.getKey(e.getItem().getItem())); e.discard(); });
                if (items[m.name] === undefined) { mined++; log.info('OW USED ' + m.name + ' as ' + before + ' mined ' + took + ' dropped ' + (fell.join(', ') || 'nothing') + ', no item of it'); return; }
                player.getInventory().setItem(8, slot(level, items[m.name]).copy());
                player.gameMode.useItemOn(player, level, player.getMainHandItem(), Hand.MAIN_HAND, new Hit(Java.type('net.minecraft.world.phys.Vec3').atBottomCenterOf(p), Java.type('net.minecraft.core.Direction').UP, p.below(), false));
                var after = there(level, m);
                log.info('OW USED ' + m.name + ' as ' + before + ' mined ' + took + ' dropped ' + (fell.join(', ') || 'nothing') + ' laid ' + after);
                if (took && air && after === before) right++; else wrong.push(m.name + ' ' + before + ' mined ' + took + ' laid ' + after);
            });
            things.forEach(function (m) {
                var c = level.getBlockEntity(place(Math.floor(m.n / 27), 80)), was = there(level, m);
                player.getInventory().setItem(8, c.removeItemNoUpdate(m.n % 27));
                var held = '' + REG.ITEM.getKey(player.getMainHandItem().getItem());
                c.setItem(m.n % 27, player.getInventory().removeItemNoUpdate(8));
                log.info('OW HELD ' + m.name + ' as ' + held + ', back in its chest ' + there(level, m));
                if (held === was && there(level, m) === was && was !== 'minecraft:air') right++; else wrong.push(m.name + ' ' + was + ' held ' + held);
            });
            player.getInventory().setItem(8, Stack.EMPTY);
            player.setGameMode(Java.type('net.minecraft.world.level.GameType').SPECTATOR);
            o.seen = blocks.length > 0 ? blocks[0].n : 0;
            return 'USED right ' + right + ' taken only ' + mined + ' wrong ' + wrong.length + (wrong.length ? ' ' + wrong.join('; ') : '');
        });
    };
    o.note = function () { o.count(); return call(function () { var t = new CT(); t.put('held', o.held); server.getCommandStorage().set(KEY, t); return 'noted ' + o.held.size(); }); };
    /** Against what was noted before the save. */
    o.again = function () {
        return call(function (level) {
            var l = server.getCommandStorage().get(KEY).getList('held', 8), was = {}, all = mobs(level), same = 0, bad = 0;
            for (var i = 0; i < l.size(); i++) { var c = ('' + l.getString(i)).split(' '); was[c[0] + ' ' + c[1]] = c[2]; }
            made().forEach(function (m) { var w = was[m.kind + ' ' + m.n], g = there(level, m, all); if (w === g) same++; else { bad++; log.info('OW CHANGED ' + m.kind + ' ' + m.name + ': ' + w + ' is ' + g); } });
            return 'AGAIN same ' + same + ' changed ' + bad;
        });
    };
    o.look = function () { return call(function (level, player) { var p = place(o.seen || 0, 100); player.setGameMode(Java.type('net.minecraft.world.level.GameType').SPECTATOR); run('tp @a ' + (p.getX() + 1) + ' 103 ' + (p.getZ() + 7) + ' 180 25'); return 'looking at ' + p; }); };
    return o;
})();
