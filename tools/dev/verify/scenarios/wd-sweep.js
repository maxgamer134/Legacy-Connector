// A sweep over everything one namespace registers: names and models of items and blocks, item pages in a chest, blocks in a grid,
// every entity standing, and the screen of every block that has a block entity. Nothing fails here: lines starting with WD are read.
var wd = {};
(function () {
    var T = function (s) { return Java.type(s); };
    var Reg = T('net.minecraft.core.registries.BuiltInRegistries'), P = T('net.minecraft.core.BlockPos'), D = T('net.minecraft.core.Direction');
    var RS = T('net.minecraft.util.RandomSource'), MD = T('net.neoforged.neoforge.client.model.data.ModelData');
    var Stack = T('net.minecraft.world.item.ItemStack'), Blocks = T('net.minecraft.world.level.block.Blocks');
    var say = function (s) { log.info('WD ' + s); return s; };
    // long lists in pieces, so that no log line is cut
    var list = function (head, a) { say(head + ' ' + a.length); for (var i = 0; i < a.length; i += 12) say(head + '+ ' + a.slice(i, i + 12).join(' ')); };
    var srv = function (f) { var o = ''; server.executeBlocking(function () { try { o = f(server.overworld(), server.getPlayerList().getPlayers().get(0)); } catch (x) { o = 'error ' + x; say(o); } }); return o; };
    var ids = function (reg, ns) { var a = []; reg.keySet().forEach(function (k) { if ('' + k.getNamespace() == ns) a.push('' + k.getPath()); }); a.sort(); return a; };
    var rl = function (ns, p) { return T('net.minecraft.resources.ResourceLocation').fromNamespaceAndPath(ns, p); };
    var badName = function (n) { return n.length == 0 || /^(item|tile|block|entity|container)\./.test(n) || /\.name$/.test(n); };
    var quadState = function (model, state, data) {
        var n = 0, miss = 0, r = RS.create(42);
        var sides = [null, D.DOWN, D.UP, D.NORTH, D.SOUTH, D.WEST, D.EAST];
        for (var i = 0; i < 7; i++) {
            var q = model.getQuads(state, sides[i], r, data, null);
            for (var j = 0; j < q.size(); j++) { n++; if (('' + q.get(j).getSprite().contents().name()).indexOf('missingno') >= 0) miss++; }
        }
        return [n, miss];
    };
    wd.items = function (ns) {
        var a = ids(Reg.ITEM, ns), miss = [], none = [], names = [], err = [], custom = 0;
        a.forEach(function (p) {
            try {
                var st = new Stack(Reg.ITEM.get(rl(ns, p)));
                if (badName('' + st.getHoverName().getString())) names.push(p + '=' + st.getHoverName().getString());
                var m = mc.getItemRenderer().getModel(st, mc.level, mc.player, 0);
                if (m == mc.getModelManager().getMissingModel()) { miss.push(p); return; }
                if (m.isCustomRenderer()) { custom++; return; }
                var ms = m.getRenderPasses(st, true), n = 0, x = 0;
                for (var i = 0; i < ms.size(); i++) { var q = quadState(ms.get(i), null, MD.EMPTY); n += q[0]; x += q[1]; }
                if (x > 0) miss.push(p); else if (n == 0) none.push(p);
            } catch (e) { err.push(p + ':' + ('' + e).slice(0, 80)); }
        });
        say('items ' + ns + ' ' + a.length + ' drawnByCode ' + custom);
        list('items-missing-picture', miss); list('items-no-quads', none); list('items-raw-name', names); list('items-error', err);
        return a.length;
    };
    wd.blocks = function (ns) {
        var a = ids(Reg.BLOCK, ns), miss = [], none = [], names = [], err = [], states = 0;
        a.forEach(function (p) {
            try {
                var b = Reg.BLOCK.get(rl(ns, p));
                if (badName('' + b.getName().getString())) names.push(p + '=' + b.getName().getString());
                var l = b.getStateDefinition().getPossibleStates(), mi = 0, no = 0;
                for (var i = 0; i < l.size(); i++) {
                    var s = l.get(i); states++;
                    if ('' + s.getRenderShape() != 'MODEL') continue;
                    var m = mc.getBlockRenderer().getBlockModel(s), q = quadState(m, s, MD.EMPTY);
                    if (q[1] > 0 || ('' + m.getParticleIcon(MD.EMPTY).contents().name()).indexOf('missingno') >= 0) mi++; else if (q[0] == 0) no++;
                }
                if (mi) miss.push(p + ':' + mi + '/' + l.size());
                if (no) none.push(p + ':' + no + '/' + l.size());
            } catch (e) { err.push(p + ':' + ('' + e).slice(0, 80)); }
        });
        say('blocks ' + ns + ' ' + a.length + ' states ' + states);
        list('blocks-missing-picture', miss); list('blocks-no-quads', none); list('blocks-raw-name', names); list('blocks-error', err);
        return a.length;
    };
    wd.data = function (ns) {
        return srv(function (l, pl) {
            var rec = 0, adv = 0, made = {}, loot = 0;
            server.getRecipeManager().getRecipes().forEach(function (h) { if ('' + h.id().getNamespace() == ns) rec++; });
            server.getAdvancements().getAllAdvancements().forEach(function (h) { if ('' + h.id().getNamespace() == ns) adv++; });
            return say('data recipes ' + rec + ' advancements ' + adv + ' entities ' + ids(Reg.ENTITY_TYPE, ns).length + ' effects ' + ids(Reg.MOB_EFFECT, ns).length);
        });
    };
    // the double chest the item pages are shown in, in front of a floating player
    var CX = 0, CY = 101, CZ = 3;
    wd.chest = function () {
        return srv(function (l, pl) {
            l.setBlockAndUpdate(new P(CX, CY, CZ), Blocks.CHEST.defaultBlockState().setValue(T('net.minecraft.world.level.block.ChestBlock').TYPE, T('net.minecraft.world.level.block.state.properties.ChestType').LEFT));
            l.setBlockAndUpdate(new P(CX + 1, CY, CZ), Blocks.CHEST.defaultBlockState().setValue(T('net.minecraft.world.level.block.ChestBlock').TYPE, T('net.minecraft.world.level.block.state.properties.ChestType').RIGHT));
            return 'chest';
        });
    };
    wd.page = function (ns, n) {
        return srv(function (l, pl) {
            pl.closeContainer();
            var a = ids(Reg.ITEM, ns), c = T('net.minecraft.world.level.block.ChestBlock').getContainer(Blocks.CHEST, l.getBlockState(new P(CX, CY, CZ)), l, new P(CX, CY, CZ), true);
            c.clearContent();
            for (var i = 0; i < 54 && n * 54 + i < a.length; i++) c.setItem(i, new Stack(Reg.ITEM.get(rl(ns, a[n * 54 + i]))));
            if (n * 54 >= a.length) return 'past the end';
            pl.openMenu(l.getBlockState(new P(CX, CY, CZ)).getMenuProvider(l, new P(CX, CY, CZ)));
            return say('page ' + n + ' ' + a[n * 54]);
        });
    };
    // 48 blocks a sheet, 8 in a row, 2 apart, each on stone
    wd.sheet = function (ns, n) {
        return srv(function (l, pl) {
            pl.closeContainer();
            var a = ids(Reg.BLOCK, ns), y = 120, bad = [];
            for (var x = -2; x <= 18; x++) for (var z = -2; z <= 14; z++) { for (var h = 0; h < 4; h++) l.setBlock(new P(x, y + h, z), Blocks.AIR.defaultBlockState(), 18); l.setBlock(new P(x, y - 1, z), Blocks.SMOOTH_STONE.defaultBlockState(), 18); }
            var row = [];
            for (var i = 0; i < 48 && n * 48 + i < a.length; i++) {
                var bx = (i % 8) * 2, bz = Math.floor(i / 8) * 2;
                try { l.setBlock(new P(bx, y, bz), Reg.BLOCK.get(rl(ns, a[n * 48 + i])).defaultBlockState(), 18); } catch (e) { bad.push(a[n * 48 + i] + ':' + ('' + e).slice(0, 80)); }
                row.push(a[n * 48 + i]);
                if (i % 8 == 7) { say('sheet ' + n + ' row ' + Math.floor(i / 8) + ': ' + row.join(' ')); row = []; }
            }
            if (row.length) say('sheet ' + n + ' last: ' + row.join(' '));
            if (bad.length) list('place-error', bad);
            return 'sheet ' + n;
        });
    };
    // entities that are mobs first (they have attributes), then the rest; five in a row, five blocks apart
    wd.mobList = function (ns) {
        return ids(Reg.ENTITY_TYPE, ns).filter(function (p) { return T('net.minecraft.world.entity.ai.attributes.DefaultAttributes').hasSupplier(Reg.ENTITY_TYPE.get(rl(ns, p))); });
    };
    wd.otherList = function (ns) { var m = wd.mobList(ns); return ids(Reg.ENTITY_TYPE, ns).filter(function (p) { return m.indexOf(p) < 0; }); };
    wd.row = function (ns, kind, n, size) {
        return srv(function (l, pl) {
            var it = l.getAllEntities().iterator(), gone = [];
            while (it.hasNext()) { var e = it.next(); if (e != pl) gone.push(e); }
            gone.forEach(function (e) { try { e.discard(); } catch (x) {} });
            var a = kind == 'mob' ? wd.mobList(ns) : wd.otherList(ns), names = [];
            for (var i = 0; i < size && n * size + i < a.length; i++) {
                var id = a[n * size + i];
                try {
                    var en = Reg.ENTITY_TYPE.get(rl(ns, id)).create(l);
                    if (en == null) { names.push(id + ':none'); continue; }
                    en.setPos((size - 1) * 2.5 - i * 5, 150, 12);
                    en.setYRot(180); en.setYHeadRot(180); en.setYBodyRot(180);
                    if (en.setNoAi) { en.setNoAi(true); en.setPersistenceRequired(); }
                    en.setNoGravity(true); en.setInvulnerable(true);
                    l.addFreshEntity(en);
                    names.push(id + (badName('' + en.getName().getString()) ? '(raw name ' + en.getName().getString() + ')' : ''));
                } catch (x) { names.push(id + ':ERR ' + ('' + x).slice(0, 90)); }
            }
            return say(kind + ' row ' + n + ' of ' + a.length + ' (left to right): ' + names.join(' | '));
        });
    };
    wd.alive = function () { return srv(function (l, pl) { var it = l.getAllEntities().iterator(), o = []; while (it.hasNext()) { var e = it.next(); if (e != pl) o.push(('' + Reg.ENTITY_TYPE.getKey(e.getType()).getPath())); } return say('alive ' + o.slice(0, 20).join(' ')); }); };
    // blocks with a block entity: each is placed, used with an empty hand, and the screen that opens is named
    wd.tiles = function (ns) {
        return ids(Reg.BLOCK, ns).filter(function (p) { return Reg.BLOCK.get(rl(ns, p)).defaultBlockState().hasBlockEntity(); });
    };
    var TY = 100, TZ = 40;
    wd.use = function (ns, n) {
        return srv(function (l, pl) {
            var a = wd.tiles(ns); if (n >= a.length) return 'past the end';
            var at = new P(0, TY, TZ);
            pl.closeContainer(); l.setBlock(at.below(), Blocks.STONE.defaultBlockState(), 3); l.setBlock(at, Blocks.AIR.defaultBlockState(), 3); l.setBlock(at.above(), Blocks.AIR.defaultBlockState(), 3);
            pl.teleportTo(l, 0.5, TY, TZ - 1.6, 0, 30);
            var st = Reg.BLOCK.get(rl(ns, a[n])).defaultBlockState(); l.setBlock(at, st, 3);
            pl.getInventory().clearContent();
            var hit = new (T('net.minecraft.world.phys.BlockHitResult'))(new (T('net.minecraft.world.phys.Vec3'))(0.5, TY + 0.5, TZ + 0.0), D.NORTH, at, false);
            var r = pl.gameMode.useItemOn(pl, l, pl.getMainHandItem(), T('net.minecraft.world.InteractionHand').MAIN_HAND, hit);
            return say('use ' + n + ' ' + a[n] + ' -> ' + r + ' tile ' + (l.getBlockEntity(at) == null ? 'none' : l.getBlockEntity(at).getClass().getSimpleName()));
        });
    };
    wd.screen = function (n) { return say('screen ' + n + ' ' + (mc.screen == null ? 'none' : mc.screen.getClass().getName() + ' title=' + mc.screen.getTitle().getString())); };
    // every item once in the hand, used into the air in survival; what throws is named in the log
    wd.useItems = function (ns, from, count) {
        return srv(function (l, pl) {
            var a = ids(Reg.ITEM, ns), bad = [], n = 0, H = T('net.minecraft.world.InteractionHand').MAIN_HAND;
            pl.teleportTo(l, 0.5, 200, -40, 0, 0);
            for (var i = from; i < from + count && i < a.length; i++) {
                var st = new Stack(Reg.ITEM.get(rl(ns, a[i])), 1);
                pl.setItemInHand(H, st);
                try { pl.gameMode.useItem(pl, l, st, H); pl.stopUsingItem(); pl.getCooldowns().removeCooldown(st.getItem()); n++; } catch (x) { bad.push(a[i] + ':' + ('' + x).slice(0, 100)); }
            }
            pl.getInventory().clearContent();
            list('use-error', bad);
            return say('used ' + n + ' from ' + from);
        });
    };
})();
'wd loaded'
