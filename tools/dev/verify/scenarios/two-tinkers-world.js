// One world with Tinkers' Construct 1.7.10 alone, with its 1.12.2 version beside it, and alone again (twoversions1710-world): what the 1.7.10 mod had is
// written to lc-two-tinkers.json in the world's folder at the first start and compared at the others.
(function () {
    var J = Java.type, R = J('net.minecraft.core.registries.BuiltInRegistries'), RL = J('net.minecraft.resources.ResourceLocation'), BP = J('net.minecraft.core.BlockPos');
    var IS = J('net.minecraft.world.item.ItemStack'), Blocks = J('net.minecraft.world.level.block.Blocks'), Files = J('java.nio.file.Files'), S = J('java.lang.String');
    var ROOT = J('net.minecraft.world.level.storage.LevelResource').ROOT, S7 = J('legacyconnector.v1_7_10.net.minecraft.item.ItemStack');

    function on(server, f) {
        return String(server.submit(new (J('java.util.function.Supplier'))({get: f})).get());
    }
    function names(reg, ns) {
        var out = [], it = reg.keySet().iterator();
        while (it.hasNext()) { var k = it.next(); if (String(k.getNamespace()) == ns) out.push(String(k)); }
        return out.sort();
    }
    function both(reg) { return names(reg, 'mantle').concat(names(reg, 'tconstruct')); }
    function file(server) { return server.getWorldPath(ROOT).resolve('lc-two-tinkers.json').normalize(); }
    function stack(s) { return s.isEmpty() ? '' : String(R.ITEM.getKey(s.getItem())) + ' x' + s.getCount(); }
    /** The same stack with its data (a tool's materials, a pattern's kind). */
    function whole(server, s) { return stack(s) + (s.isEmpty() ? '' : ' ' + plain(s.save(server.registryAccess()).get('components'))); }
    function old(s) { return s == null ? IS.EMPTY : S7.mcc$toModern(s); }
    function spot(i) { return new BP((i % 16) * 2, -60, Math.floor(i / 16) * 2); }
    function chest(i) { return new BP((i % 16) * 2, -60, 44 + Math.floor(i / 16) * 2); }
    function player(server) { return server.getPlayerList().getPlayers().get(0); }
    function player7(server) { return J('org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge').wrap(player(server)); }
    function tile(server, at) { return player7(server).getEntityWorld().getTileEntity(at.getX(), at.getY(), at.getZ()); }
    function kind(t) { return t == null ? '' : String(t.getClass().getName()).replace(/.*\./, ''); }
    function pickaxe() {
        var T = J('tconstruct.tools.TinkerTools');
        return J('tconstruct.library.crafting.ToolBuilder').instance.buildTool(new S7(T.pickaxeHead, 1, 2), new S7(T.toolRod, 1, 0), new S7(T.binding, 1, 1), 'Old Faithful');
    }
    function bag(server) { return J('tconstruct.armor.player.TPlayerStats').get(player7(server)).knapsack; }
    function hold(l, at, s) { l.setBlock(at, Blocks.CHEST.defaultBlockState(), 3); l.getBlockEntity(at).setItem(0, s); }

    function look(server) {
        var l = server.overworld(), out = {blocks: [], tiles: [], chests: [], inventory: [], data: []}, saved = Files.exists(file(server)) ? JSON.parse(new S(Files.readAllBytes(file(server)))) : null;
        var n = saved == null ? both(R.BLOCK).length : saved.blocks.length, c = saved == null ? Math.ceil(both(R.ITEM).length / 27) : saved.chests.length;
        for (var i = 0; i < n; i++) {
            var at = spot(i), t = tile(server, at), k = kind(t);
            out.blocks.push(String(l.getBlockState(at)));
            out.tiles.push(k);
            if (k == 'LavaTankLogic' && t.tank.getFluidAmount() > 0) out.data.push('tank ' + t.tank.getFluid().getFluid().getName() + ' ' + t.tank.getFluidAmount());
            if ((k == 'PatternChestLogic' || k == 'CastingTableLogic') && t.getStackInSlot(0) != null) out.data.push(k + ' ' + whole(server, old(t.getStackInSlot(0))));
        }
        for (i = 0; i < c; i++) {
            var be = l.getBlockEntity(chest(i)), slots = [];
            for (var s = 0; s < 27; s++) slots.push(be == null ? 'no chest' : whole(server, be.getItem(s)));
            out.chests.push(slots);
        }
        for (i = 0; i < 36; i++) out.inventory.push(whole(server, player(server).getInventory().getItem(i)));
        out.data.push('knapsack ' + whole(server, old(bag(server).getStackInSlot(0))));
        var carts = 'no cart', slimes = [], it = l.getEntities().getAll().iterator();
        while (it.hasNext()) {
            var e = it.next(), type = String(R.ENTITY_TYPE.getKey(e.getType()));
            if (type == 'minecraft:chest_minecart') carts = 'cart with ' + whole(server, e.getItem(0));
            if (/^tconstruct/.test(type)) slimes.push(type);
        }
        out.data.push(carts, 'mobs ' + slimes.sort().join(' '));
        return out;
    }
    function flat(o) {
        var out = o.blocks.concat(o.tiles);
        o.chests.forEach(function (c) { out = out.concat(c); });
        return out.concat(o.inventory, o.data);
    }
    // names of the 1.7.10 copy as they are when it is alone, and beside the newer one
    function plain(s) { return String(s).replace(/(tconstruct|mantle)_l1710:/g, '$1:'); }
    function beside(s) {
        // a stack's data keeps the names the mod knows, which whole() prints as they are alone
        var data = s.search(/ \{/);
        var name = data < 0 ? s : s.substring(0, data);
        return name.replace(/\b(tconstruct|mantle):/g, '$1_l1710:') + (data < 0 ? '' : s.substring(data));
    }

    return {
        /** The first start: every block and item of the mod and its Mantle, a built pickaxe, a tank of molten iron, things in the mod's own tiles and its knapsack. */
        make: function (server) {
            return on(server, function () {
                var l = server.overworld(), blocks = both(R.BLOCK), items = both(R.ITEM), filled = [], fluid = J('legacyconnector.v1_7_10.net.minecraftforge.fluids.BlockFluidBase').class;
                blocks.forEach(function (n, i) {
                    var st = R.BLOCK.get(RL.parse(n)).defaultBlockState();
                    if (!st.getFluidState().isEmpty()) return;
                    l.setBlock(spot(i), st, 18);
                    // a fluid flows over its neighbours; Forge's 1.7.10 fluid blocks are blocks to the game
                    if (fluid.isInstance(player7(server).getEntityWorld().getBlock(spot(i).getX(), -60, spot(i).getZ()))) l.setBlock(spot(i), Blocks.AIR.defaultBlockState(), 18);
                });
                for (var i = 0; i * 27 < items.length; i++) {
                    l.setBlock(chest(i), Blocks.CHEST.defaultBlockState(), 3);
                    for (var s = 0; s < 27 && i * 27 + s < items.length; s++) l.getBlockEntity(chest(i)).setItem(s, new IS(R.ITEM.get(RL.parse(items[i * 27 + s])), 1));
                }
                for (i = 0; i < 36; i++) player(server).getInventory().setItem(i, new IS(R.ITEM.get(RL.parse(items[Math.floor(i * items.length / 36)])), 1));
                player(server).getInventory().setItem(0, old(pickaxe()));
                bag(server).setInventorySlotContents(0, pickaxe());
                blocks.forEach(function (n, i) {
                    var t = tile(server, spot(i)), k = kind(t);
                    if (filled.indexOf(k) >= 0) return;
                    if (k == 'LavaTankLogic') {
                        var F = J('legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry'), FS = J('legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack');
                        t.tank.fill(new FS(F.getFluid('iron.molten'), 1000), true);
                    } else if (k == 'PatternChestLogic' || k == 'CastingTableLogic') {
                        t.setInventorySlotContents(0, pickaxe());
                    } else return;
                    t.markDirty();
                    filled.push(k);
                });
                // entities are in files of their own
                var cart = new (J('net.minecraft.world.entity.vehicle.MinecartChest'))(l, -3.5, -60, 8.5);
                cart.setItem(0, old(pickaxe()));
                l.addFreshEntity(cart);
                return 'made ' + blocks.length + ' blocks ' + items.length + ' items, filled ' + filled.sort().join(' ');
            });
        },
        save: function (server) {
            return on(server, function () {
                var o = look(server);
                Files.write(file(server), new S(JSON.stringify(o)).getBytes('UTF-8'));
                var there = function (list) { return list.filter(function (b) { return /(tconstruct|mantle):/.test(b); }).length; }, all = [];
                o.chests.forEach(function (c) { all = all.concat(c); });
                return 'kept ' + there(o.blocks) + ' blocks ' + there(all) + ' items ' + o.tiles.filter(function (t) { return t != ''; }).length + ' tiles, '
                    + o.data.map(function (d) { return d.substring(0, 60); }).join(' | ');
            });
        },
        /** What differs from the first start; `next` when the newer copy is there. */
        check: function (server, next) {
            return on(server, function () {
                var was = flat(JSON.parse(new S(Files.readAllBytes(file(server))))), now = flat(look(server)), wrong = [], same = 0;
                for (var i = 0; i < Math.max(was.length, now.length); i++) {
                    var want = next ? beside(String(was[i])) : was[i];
                    if (now[i] == want) { if (/(tconstruct|mantle)(_l1710)?:/.test(want)) same++; } else wrong.push(i + ' ' + want + ' -> ' + now[i]);
                }
                return 'same ' + same + ' wrong ' + wrong.length + ' [' + wrong.slice(0, 12).map(function (w) { return w.substring(0, 300); }).join('; ') + ']';
            });
        },
        /** Things of the 1.12.2 copy under names both have, in a chunk with the older one's things and in the offhand. */
        addNewer: function (server) {
            return on(server, function () {
                var l = server.overworld(), shared = function (reg) { return names(reg, 'tconstruct').filter(function (n) { return reg.containsKey(RL.parse(n.replace(':', '_l1710:'))); }); };
                var blocks = shared(R.BLOCK).filter(function (n) { return !/slime/.test(n); }), items = shared(R.ITEM), item = R.ITEM.get(RL.parse(items[0]));
                l.setBlock(new BP(-4, -60, 12), R.BLOCK.get(RL.parse(blocks.length ? blocks[0] : names(R.BLOCK, 'tconstruct')[0])).defaultBlockState(), 18);
                hold(l, new BP(-6, -60, 12), new IS(item, 1));
                player(server).getInventory().offhand.set(0, new IS(item, 1));
                return 'added, both have ' + blocks.length + ' blocks ' + items.length + ' items: ' + blocks.concat(items).slice(0, 12).join(' ');
            });
        },
        newer: function (server) {
            return on(server, function () {
                var l = server.overworld(), b = l.getBlockEntity(new BP(-6, -60, 12));
                return String(l.getBlockState(new BP(-4, -60, 12))) + ' ' + (b == null ? 'no chest' : stack(b.getItem(0))) + ' ' + stack(player(server).getOffhandItem());
            });
        },
        backups: function (server) {
            var out = [], root = server.getWorldPath(ROOT).resolve('legacyconnector_backups').normalize();
            if (Files.isDirectory(root)) Files.walk(root).filter(function (p) { return Files.isRegularFile(p); }).forEach(function (p) {
                out.push(String(root.relativize(p)).replace(/\\/g, '/').replace(/[0-9a-f]{8}-[0-9a-f-]{27}/, 'player'));
            });
            return out.length + ' ' + out.sort().join(' ');
        },
        /** The inventory as it is (in creative the game shows the creative tabs). */
        show: function (mc) {
            var i = mc.player.getInventory();
            mc.setScreen(new (J('net.minecraft.client.gui.screens.inventory.ContainerScreen'))(J('net.minecraft.world.inventory.ChestMenu').oneRow(1, i), i, J('net.minecraft.network.chat.Component').literal('inventory')));
            return 'open';
        }
    };
})()
