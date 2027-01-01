// Every item and block of a few 1.7.10 mods, with what the mod itself calls it (its own name and the subtype), for a world that goes to another build or game folder
// (moved1710-*.txt). What each place held is kept in the world's command storage, as text. Only what release 0.6.3 has too is used.
MV = (function () {
    var o = {}, OLD = 'legacyconnector.v1_7_10.net.minecraft.', BP = Java.type('net.minecraft.core.BlockPos'), REG = Java.type('net.minecraft.core.registries.BuiltInRegistries'),
        Stack = Java.type('net.minecraft.world.item.ItemStack'), Items = Java.type('net.minecraft.world.item.Items'), Blocks = Java.type('net.minecraft.world.level.block.Blocks'),
        OldStack = Java.type(OLD + 'item.ItemStack'), OldItem = Java.type(OLD + 'item.Item'), OldBlock = Java.type(OLD + 'block.Block'), World = Java.type(OLD + 'world.World'),
        Inv = Java.type(OLD + 'inventory.IInventory').class, CT = Java.type('net.minecraft.nbt.CompoundTag'), LT = Java.type('net.minecraft.nbt.ListTag'), ST = Java.type('net.minecraft.nbt.StringTag'),
        KEY = Java.type('net.minecraft.resources.ResourceLocation').parse('scene:was'), MODS = ['tconstruct', 'thermalfoundation', 'thermalexpansion', 'railcraft'], WIDE = 32;
    function call(f) {
        var r = 'none';
        server.executeBlocking(function () { try { r = '' + f(server.overworld(), server.getPlayerList().getPlayers().get(0)); } catch (e) { r = 'error ' + e + ' ' + (e.stack || ''); } });
        log.info('MV ' + r);
        return r;
    }
    function ours(reg) {
        var out = [], i = reg.keySet().iterator();
        while (i.hasNext()) { var k = i.next(); if (MODS.indexOf('' + k.getNamespace()) >= 0) out.push(k); }
        return out.sort(function (a, b) { return '' + a < '' + b ? -1 : 1; });
    }
    function twin(id) { return ('' + id).indexOf('_deepslate') > 0 ? ' deepslate' : ''; }
    function stack(s) {
        if (s.isEmpty()) return 'nothing';
        var old = OldStack.mcc$wrap(s);
        return OldItem.itemRegistry.getNameForObject(old.getItem()) + '@' + old.mcc$legacyDamage() + ' x' + s.getCount() + twin(REG.ITEM.getKey(s.getItem()));
    }
    function place(n) { return new BP(4 + 2 * (n % WIDE), 120, 4 + 2 * Math.floor(n / WIDE)); }
    function barrel(n) { return new BP(4 + 2 * (n % WIDE), 110, 4 + 2 * Math.floor(n / WIDE)); }
    function tile(level, p) { var b = level.getBlockEntity(p); return b !== null && typeof b.legacy === 'function' ? b.legacy() : null; }
    function block(level, p) {
        var b = level.getBlockState(p).getBlock();
        if (b === Blocks.AIR) return 'air';
        var w = World.mcc$wrap(level), s = OldBlock.blockRegistry.getNameForObject(w.getBlock(p.getX(), p.getY(), p.getZ())) + '@' + w.getBlockMetadata(p.getX(), p.getY(), p.getZ())
            + twin(REG.BLOCK.getKey(b)), t = tile(level, p), in0 = null;
        if (t !== null) s += ' tile ' + t.getClass().getSimpleName();
        if (t !== null && Inv.isInstance(t) && t.getSizeInventory() > 0) { in0 = t.getStackInSlot(0); s += ' holds ' + (in0 === null ? 'nothing' : stack(OldStack.mcc$toModern(in0))); }
        return s;
    }
    function text(list) { var t = new LT(); list.forEach(function (s) { t.add(ST.valueOf(s)); }); return t; }
    function look(level, player, n) {
        var got = {items: [], blocks: [], pockets: []}, i;
        for (i = 0; i < n.items; i++) got.items.push(stack(level.getBlockEntity(barrel(Math.floor(i / 27))).getItem(i % 27)));
        for (i = 0; i < n.blocks; i++) got.blocks.push(block(level, place(i)));
        for (i = 0; i < 36; i++) got.pockets.push(stack(player.getInventory().getItem(i)));
        return got;
    }
    /** Every item in barrels, every block on its own place with seven feathers in it where it takes them, some tool parts in the pockets. */
    o.make = function () {
        return call(function (level, player) {
            var items = ours(REG.ITEM), put = 0, pockets = 0, full = 0, blocks = 0;
            items.forEach(function (k) {
                var s = new Stack(REG.ITEM.get(k)), b = barrel(Math.floor(put / 27));
                if (put % 27 === 0) level.setBlock(b, Blocks.BARREL.defaultBlockState(), 2);
                level.getBlockEntity(b).setItem(put % 27, s); put++;
                if (/^TConstruct:(hatchetHead|toolRod|arrowhead)@/.test(stack(s)) && pockets < 36 && /@(20|31|10\d\d) /.test(stack(s))) player.getInventory().setItem(pockets++, s.copy());
            });
            ours(REG.BLOCK).forEach(function (k) {
                var b = REG.BLOCK.get(k), p = place(blocks);
                if (b instanceof Java.type('net.minecraft.world.level.block.LiquidBlock') || b instanceof Java.type('net.minecraft.world.level.block.FallingBlock')) return;
                level.setBlock(p.below(), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(p, b.defaultBlockState(), 18);
                blocks++;
                try {
                    var t = tile(level, p);
                    if (t !== null && Inv.isInstance(t) && t.getSizeInventory() > 0) { t.setInventorySlotContents(0, OldStack.mcc$wrap(new Stack(Items.FEATHER, 7))); t.markDirty(); full++; }
                } catch (e) { log.info('MV ' + k + ' takes nothing: ' + e); }
            });
            o.n = {items: put, blocks: blocks};
            return 'MADE items ' + put + ' blocks ' + blocks + ' filled ' + full + ' pockets ' + pockets;
        });
    };
    o.note = function () {
        return call(function (level, player) {
            var got = look(level, player, o.n), tag = new CT();
            for (var k in got) tag.put(k, text(got[k]));
            server.getCommandStorage().set(KEY, tag);
            var gone = got.blocks.filter(function (s) { return s === 'air'; }).length, full = got.blocks.filter(function (s) { return s.indexOf('FeatherX') > 0 || s.indexOf('feather@0 x7') > 0; }).length;
            return 'NOTED items ' + got.items.length + ' blocks ' + (got.blocks.length - gone) + ' full ' + full;
        });
    };
    /** Compares each place with what was noted. */
    o.check = function () {
        return call(function (level, player) {
            var tag = server.getCommandStorage().get(KEY), was = {}, out = [], wrong = 0;
            ['items', 'blocks', 'pockets'].forEach(function (k) { was[k] = []; var l = tag.getList(k, 8); for (var i = 0; i < l.size(); i++) was[k].push('' + l.getString(i)); });
            if (was.items.length === 0) return 'nothing was noted';
            var got = look(level, player, {items: was.items.length, blocks: was.blocks.length});
            for (var k in was) {
                var bad = 0;
                was[k].forEach(function (s, i) { if (s !== got[k][i]) { bad++; if (bad <= 60) log.info('MV WRONG ' + k + ' ' + i + ': ' + s + ' is ' + got[k][i]); } });
                out.push(k + ' ' + (was[k].length - bad) + ' of ' + was[k].length); wrong += bad;
            }
            return 'CHECKED ' + (wrong === 0 ? 'all right ' : 'wrong ' + wrong + ' ') + out.join(', ');
        });
    };
    /** Puts this game's config/legacyconnector into the save, as it is and as a game would have it that gave the signs' names to the hatchet heads. */
    o.folders = function () {
        return call(function (level, player) {
            var F = Java.type('java.nio.file.Files'), from = server.getServerDirectory().resolve('config/legacyconnector'),
                save = server.getWorldPath(Java.type('net.minecraft.world.level.storage.LevelResource').ROOT), files = 0;
            ['config-own', 'config-other'].forEach(function (n) {
                var to = save.resolve(n);
                F.createDirectories(to);
                var all = F.list(from).iterator();
                while (all.hasNext()) { var f = all.next(); if (F.isRegularFile(f)) { F.copy(f, to.resolve(f.getFileName())); files++; } }
            });
            var other = save.resolve('config-other/learned-names.txt'), lines = ('' + F.readString(other)).split('\n'), at = {}, swapped = [];
            lines.forEach(function (l, i) { var c = l.split('\t'), m = c[0] === 'tconstruct' && c.length > 2 ? /^(signhead|hatchethead)_(\d+)$/.exec(c[1]) : null; if (m) at[m[1] + m[2]] = i; });
            for (var k in at) {
                var n = /^signhead(\d+)$/.exec(k);
                if (n === null || at['hatchethead' + n[1]] === undefined) continue;
                var a = lines[at[k]].split('\t'), b = lines[at['hatchethead' + n[1]]].split('\t'), name = a[2];
                swapped.push(n[1] + ' ' + a[2] + '/' + b[2]);
                a[2] = b[2]; b[2] = name;
                lines[at[k]] = a.join('\t'); lines[at['hatchethead' + n[1]]] = b.join('\t');
            }
            F.writeString(other, lines.join('\n'));
            F.deleteIfExists(save.resolve('config-other/names.txt'));
            log.info('MV swapped ' + swapped.join(', '));
            return 'FOLDERS files ' + files + ' swapped ' + swapped.length;
        });
    };
    return o;
})();
