// Every item and block of a few 1.7.10 mods, with what the mod itself calls it (its own name and the subtype), for a world that goes to another build or game folder
// (moved1710-*.txt). What each place held is kept in the world's command storage, as text. Only what release 0.6.3 has too is used.
FM = (function () {
    var o = {}, OLD = 'legacyconnector.v1_7_10.net.minecraft.', BP = Java.type('net.minecraft.core.BlockPos'), REG = Java.type('net.minecraft.core.registries.BuiltInRegistries'),
        Stack = Java.type('net.minecraft.world.item.ItemStack'), Items = Java.type('net.minecraft.world.item.Items'), Blocks = Java.type('net.minecraft.world.level.block.Blocks'),
        OldStack = Java.type(OLD + 'item.ItemStack'), OldItem = Java.type(OLD + 'item.Item'), OldBlock = Java.type(OLD + 'block.Block'), World = Java.type(OLD + 'world.World'),
        Inv = Java.type(OLD + 'inventory.IInventory').class, CT = Java.type('net.minecraft.nbt.CompoundTag'), LT = Java.type('net.minecraft.nbt.ListTag'), ST = Java.type('net.minecraft.nbt.StringTag'),
        KEY = Java.type('net.minecraft.resources.ResourceLocation').parse('scene:was'), MODS = ['tconstruct', 'thermalfoundation', 'thermalexpansion', 'railcraft'], WIDE = 32;
    function call(f) {
        var r = 'none';
        server.executeBlocking(function () { try { r = '' + f(server.overworld(), server.getPlayerList().getPlayers().get(0)); } catch (e) { r = 'error ' + e + ' ' + (e.stack || ''); } });
        log.info('FM ' + r);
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
                } catch (e) { log.info('FM ' + k + ' takes nothing: ' + e); }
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
            var tag = server.getCommandStorage().get(KEY), was = {}, out = [], wrong = 0, plain = 0;
            ['items', 'blocks', 'pockets'].forEach(function (k) { was[k] = []; var l = tag.getList(k, 8); for (var i = 0; i < l.size(); i++) was[k].push('' + l.getString(i)); });
            if (was.items.length === 0) return 'nothing was noted';
            var got = look(level, player, {items: was.items.length, blocks: was.blocks.length});
            for (var k in was) {
                var bad = 0;
                was[k].forEach(function (s, i) { if (k === 'blocks' && s !== got[k][i] && s.replace(' deepslate', '') === got[k][i]) { plain++; return; } if (s !== got[k][i]) { bad++; if (bad <= 60) log.info('FM WRONG ' + k + ' ' + i + ': ' + s + ' is ' + got[k][i]); } });
                out.push(k + ' ' + (was[k].length - bad) + ' of ' + was[k].length); wrong += bad;
            }
            return 'CHECKED ' + out.join(', ') + ', forms read as their block ' + plain;
        });
    };
    /** Mines the slab of subtype n that came from a form, and lays down what it dropped at the same place. */
    o.use = function (n) {
        return call(function (level, player) {
            var tag = server.getCommandStorage().get(KEY).getList('blocks', 8), at = -1, Hit = Java.type('net.minecraft.world.phys.BlockHitResult'), Hand = Java.type('net.minecraft.world.InteractionHand');
            for (var i = 0; i < tag.size(); i++) if ('' + tag.getString(i) === 'TConstruct:SpeedSlab@' + n + ' deepslate') at = i;
            if (at < 0) return 'no such form';
            var p = place(at), before = block(level, p);
            player.setGameMode(Java.type('net.minecraft.world.level.GameType').SURVIVAL);
            player.getInventory().selected = 8;
            player.getInventory().setItem(8, new Stack(Items.NETHERITE_PICKAXE));
            player.teleportTo(p.getX() + 1.5, 120, p.getZ() + 0.5);
            var mined = player.gameMode.destroyBlock(p), box = new (Java.type('net.minecraft.world.phys.AABB'))(p).inflate(2), lies = level.getEntitiesOfClass(Java.type('net.minecraft.world.entity.item.ItemEntity').class, box);
            if (lies.size() !== 1) return before + ' mined ' + mined + ' drops ' + lies.size();
            var drop = lies.get(0).getItem().copy(), name = stack(drop);
            lies.get(0).discard();
            player.getInventory().setItem(8, drop);
            player.gameMode.useItemOn(player, level, player.getMainHandItem(), Hand.MAIN_HAND, new Hit(Java.type('net.minecraft.world.phys.Vec3').atBottomCenterOf(p), Java.type('net.minecraft.core.Direction').UP, p.below(), false));
            player.getInventory().setItem(8, Stack.EMPTY);
            player.setGameMode(Java.type('net.minecraft.world.level.GameType').CREATIVE);
            return before + ' drops ' + name + ' laid ' + block(level, p);
        });
    };
    /** Takes each sign head out of its barrel with the mouse, lays it into the player's own slots and brings it back. */
    o.click = function () {
        return call(function (level, player) {
            var tag = server.getCommandStorage().get(KEY).getList('items', 8), Type = Java.type('net.minecraft.world.inventory.ClickType').PICKUP, right = 0, out = [];
            for (var i = 0; i < tag.size(); i++) {
                var was = '' + tag.getString(i);
                if (!/^TConstruct:signHead@102\d x1$/.test(was)) continue;
                var b = barrel(Math.floor(i / 27)), slot = i % 27, held = player.getInventory().getItem(0).copy();
                player.getInventory().setItem(0, Stack.EMPTY);
                player.teleportTo(b.getX() + 0.5, b.getY() + 1, b.getZ() + 0.5);
                player.openMenu(level.getBlockEntity(b));
                var menu = player.containerMenu, seen = [];
                menu.clicked(slot, 0, Type, player); seen.push(stack(menu.getCarried()));
                menu.clicked(54, 0, Type, player); seen.push(stack(player.getInventory().getItem(0)));
                menu.clicked(54, 0, Type, player);
                menu.clicked(slot, 0, Type, player); seen.push(stack(level.getBlockEntity(b).getItem(slot)));
                player.closeContainer();
                player.getInventory().setItem(0, held);
                if (seen.every(function (t) { return t === was; })) right++; else out.push(was + ': ' + seen.join(' / '));
            }
            return 'CLICKED right ' + right + ' wrong ' + out.length + (out.length ? ' ' + out.join('; ') : '');
        });
    };
    return o;
})();
