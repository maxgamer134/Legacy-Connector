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
    // Shots, arcs and a crystal of 1.16.5 mods: 0.6.3 itself does not find them when it opens its world again (log 2 of run 53185615004), no world holds them.
    ['bloodmagic:throwing_dagger', 'bloodmagic:throwing_dagger_syringe', 'cofh_core:electric_arc', 'cofh_core:electric_field', 'draconicevolution:guardian_crystal', 'immersiveengineering:revolvershot',
        'immersiveengineering:revolver_shot_flare', 'immersiveengineering:revolver_shot_homing', 'immersiveengineering:revolver_shot_wolfpack'].forEach(function (n) { ENDS[n] = true; });
    function made() {
        var l = Files.readAllLines(server.getWorldPath(Root).resolve('lcs-made.tsv')), out = [];
        for (var i = 0; i < l.size(); i++) { var c = ('' + l.get(i)).split('\t'); if (!ENDS[c[2]] || c[0] !== 'entity_type') out.push({kind: c[0], n: +c[1], name: c[2]}); }
        return out;
    }
    function reg(m) { return m.kind === 'block' ? REG.BLOCK : m.kind === 'item' ? REG.ITEM : REG.ENTITY_TYPE; }
    /** What names.txt of a start says of renamed subtypes: {name: "mod:numbered form"} and back. */
    function subtypes(file) {
        var of = {}, back = {}, here = false;
        Files.readAllLines(file).forEach(function (l) {
            l = ('' + l).trim();
            if (l.charAt(0) === '[') here = l.indexOf('[block-item]') === 0;
            var c = l.split(/ {2,}/);
            if (here && c.length === 4 && c[2].indexOf(':') > 0) { of[c[2]] = c[0] + ':' + c[1]; back[c[0] + ':' + c[1]] = c[2]; }
        });
        return {of: of, back: back};
    }
    /** 1.12.2 items by what the mod itself calls them, its own name and the subtype: o.stood[saved name] is from the release's level.dat, o.calls[that] the names it has in this start. */
    function identities() {
        o.stood = {}; o.calls = {};
        var file = server.getWorldPath(Root).resolve('level-of-the-release.dat'), spaces = {}, read = 0;
        if (!Files.exists(file)) return;
        var rows = Java.type('net.minecraft.nbt.NbtIo').readCompressed(file, Java.type('net.minecraft.nbt.NbtAccounter').unlimitedHeap())
            .getCompound('legacyconnector_names').getCompound('names').getCompound('1.12.2').getList('item', 10);
        for (var i = 0; i < rows.size(); i++) { var r = rows.getCompound(i), k = '' + r.getString('K'); var is = ('' + r.getString('N') || k) + '@' + r.getInt('M'); if (o.stood[k]) log.info('OW TWO THINGS ' + k + ': ' + o.stood[k] + ', ' + is + '; the release registered the first'); else o.stood[k] = is; spaces[k.split(':')[0]] = true; }
        if (rows.size() === 0) return;
        var Old = Java.type('org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122'), all = REG.ITEM.keySet().iterator();
        while (all.hasNext()) {
            var id = all.next(), name = '' + id;
            if (!spaces['' + id.getNamespace()] || /_deepslate(_\d+)?$/.test(name)) continue;
            var old = Old.fromModern(new Stack(REG.ITEM.get(id))), what = '' + old.getItem().getRegistryName() + '@' + old.getItemDamage();
            (o.calls[what] = o.calls[what] || []).push(name); read++;
        }
        log.info('OW IDENTITIES ' + rows.size() + ' names of the release, ' + read + ' items of this start');
    }
    /** What the saved name has to be called in this start: the name of the same subtype of the same mod, whoever has the saved name now. */
    function expected(m) {
        if (m.kind === 'entity_type') return m.name;
        o.was = o.was || subtypes(server.getWorldPath(Root).resolve('config-own').resolve('names.txt'));
        o.now = o.now || subtypes(mc.gameDirectory.toPath().resolve('config').resolve('legacyconnector').resolve('names.txt'));
        if (!o.stood) identities();
        var form = /_deepslate$/.test(m.name) ? '_deepslate' : '', stem = m.name.substring(0, m.name.length - form.length), kind = o.was.of[stem];
        var calls = m.kind === 'item' ? o.calls[o.stood[stem]] : undefined; // names.txt does not list the subtype that has the item's bare name
        if (calls) return (calls.indexOf(stem) >= 0 ? stem : calls[0]) + form;
        if (m.kind === 'item' && o.stood[stem]) log.info('OW NO ITEM for ' + m.name + ', ' + o.stood[stem]);
        return kind ? (o.now.back[kind] || kind) + form : m.name;
    }
    /** The name it has today: its own, another one, or null when nobody knows it. */
    function today(m) { var is = reg(m).getOptional(RL.parse(expected(m))); return is.isPresent() ? '' + reg(m).getKey(is.get()) : null; } // containsKey doesn't know former names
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
    /** The saved names that stand for something else in this start, and how many of these things are still what they were. */
    o.taken = function () {
        return call(function (level) {
            var names = 0, right = 0;
            made().forEach(function (m) {
                if (m.kind === 'entity_type' || expected(m) === m.name || !reg(m).containsKey(RL.parse(m.name))) return;
                var got = there(level, m);
                names++; if (got === today(m)) right++; else log.info('OW SWAPPED ' + m.kind + ' ' + m.name + ' was ' + (o.stood[m.name] || o.was.of[m.name]) + ', is ' + got);
            });
            return 'TAKEN ' + right + ' of ' + names;
        });
    };
    /** The items the player had on him in the release's world: each is asked for its mod's own name and subtype. */
    o.pockets = function (names) {
        return call(function (level, player) {
            if (!o.stood) identities();
            var right = 0, Old = Java.type('org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122');
            names.forEach(function (name, i) {
                var s = player.getInventory().getItem(10 + i), old = Old.fromModern(s), is = s.isEmpty() ? 'nothing' : '' + old.getItem().getRegistryName() + '@' + old.getItemDamage();
                if (is === o.stood[name] && s.getCount() === 7) right++;
                log.info('OW POCKET ' + name + ' was ' + o.stood[name] + ', is ' + is + ' x' + s.getCount() + ', ' + REG.ITEM.getKey(s.getItem()) + ', ' + s.getHoverName().getString());
            });
            return 'POCKETS ' + right + ' of ' + names.length;
        });
    };
    /** Opens the chest that holds the most things with another name, as a player does. */
    o.open = function () {
        return call(function (level, player) {
            var per = {}, best = 0;
            made().forEach(function (m) { if (m.kind === 'item' && expected(m) !== m.name) { var c = Math.floor(m.n / 27); per[c] = (per[c] || 0) + 1; if (per[c] > (per[best] || 0)) best = c; } });
            var p = place(best, 80);
            player.setGameMode(Java.type('net.minecraft.world.level.GameType').CREATIVE);
            player.teleportTo(p.getX() + 0.5, 81, p.getZ() + 0.5);
            player.openMenu(level.getBlockEntity(p));
            return 'OPENED chest ' + best + ' with ' + (per[best] || 0) + ' renamed: ' + made().filter(function (m) { return m.kind === 'item' && Math.floor(m.n / 27) === best && expected(m) !== m.name; })
                .map(function (m) { return 'slot ' + m.n % 27 + ' saved as ' + m.name + ' is ' + slot(level, m.n).getHoverName().getString(); }).join('; ');
        });
    };
    o.close = function () { return call(function (level, player) { player.closeContainer(); return 'closed'; }); };
    /** Mines every block with another name today (and the first deepslate ores) and lays the one from its chest at the same place; takes each such item in the hand and puts it back. */
    o.use = function (least) {
        return call(function (level, player) {
            var list = made(), items = {}, right = 0, mined = 0, wrong = [], Hit = Java.type('net.minecraft.world.phys.BlockHitResult'), Hand = Java.type('net.minecraft.world.InteractionHand');
            list.forEach(function (m) { if (m.kind === 'item') items[m.name] = m.n; });
            var blocks = list.filter(function (m) { return m.kind === 'block' && today(m) !== null && today(m) !== m.name; }), things = list.filter(function (m) { return m.kind === 'item' && today(m) !== null && today(m) !== m.name; });
            list.forEach(function (m) { if (blocks.length < least && m.kind === 'block' && /_deepslate$/.test(m.name) && items[m.name] !== undefined && today(m) === m.name) blocks.push(m); });
            list.forEach(function (m) { if (things.length < least && m.kind === 'item' && today(m) === m.name) things.push(m); });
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
                var p = place(Math.floor(m.n / 27), 80), was = there(level, m), Type = Java.type('net.minecraft.world.inventory.ClickType').PICKUP, i = m.n % 27, seen = [];
                function id(s) { return s.isEmpty() ? 'minecraft:air' : '' + REG.ITEM.getKey(s.getItem()); }
                player.getInventory().setItem(0, Stack.EMPTY);
                player.teleportTo(p.getX() + 0.5, 81, p.getZ() + 0.5);
                player.openMenu(level.getBlockEntity(p));
                var menu = player.containerMenu;
                menu.clicked(i, 0, Type, player); seen.push(id(menu.getCarried())); // out of the chest with the mouse, into the own slots, and back
                menu.clicked(54, 0, Type, player); seen.push(id(player.getInventory().getItem(0)));
                menu.clicked(54, 0, Type, player);
                menu.clicked(i, 0, Type, player); seen.push(there(level, m));
                player.closeContainer();
                log.info('OW HELD ' + m.name + ' as ' + seen.join(' / ') + ', ' + slot(level, m.n).getHoverName().getString());
                if (was === today(m) && seen.every(function (x) { return x === was; })) right++; else wrong.push(m.name + ' ' + was + ' held ' + seen.join(' / '));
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
    function signs() { return made().filter(function (m) { return m.kind === 'block' && /^tconstruct:.*_sign$/.test(m.name); }); }
    /** Each ordinary sign of a mod: whether the client's sign renderer has a model for its kind of wood. */
    o.signs = function () {
        return call(function (level) {
            var Sign = Java.type('net.minecraft.world.level.block.SignBlock'), field = Java.type('net.minecraft.client.renderer.blockentity.SignRenderer').class.getDeclaredField('signModels'), have = 0, all = signs();
            field.setAccessible(true);
            all.forEach(function (m) {
                var p = place(m.n, 100), block = level.getBlockState(p).getBlock(), tile = level.getBlockEntity(p), wood = Sign.getWoodType(block);
                var model = tile !== null && field.get(mc.getBlockEntityRenderDispatcher().getRenderer(tile)).get(wood) !== null;
                if (model) have++;
                log.info('OW SIGN ' + m.name + ' at ' + p.getX() + ' ' + p.getY() + ' ' + p.getZ() + ' is ' + REG.BLOCK.getKey(block) + ', wood ' + wood.name() + ', model ' + model);
            });
            return 'SIGNS ' + all.length + ' with model ' + have;
        });
    };
    /** The camera three blocks in front of one of them. */
    o.face = function (i) { return call(function (level, player) { var m = signs()[i], p = place(m.n, 100); player.setGameMode(Java.type('net.minecraft.world.level.GameType').SPECTATOR); run('tp @a ' + (p.getX() + 0.5) + ' ' + (p.getY() - 1) + ' ' + (p.getZ() + 3.5) + ' 180 0'); return 'FACING ' + m.name; }); };
    o.look = function () { return call(function (level, player) { var p = place(o.seen || 0, 100); player.setGameMode(Java.type('net.minecraft.world.level.GameType').SPECTATOR); run('tp @a ' + (p.getX() + 1) + ' 103 ' + (p.getZ() + 7) + ' 180 25'); return 'looking at ' + p; }); };
    return o;
})();
