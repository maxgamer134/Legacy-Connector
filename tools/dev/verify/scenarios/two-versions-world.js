// One world with Blood Magic 1.12.2 alone, with its 1.20.1 version beside it, and alone again (twoversions1122-world, twoversions1122-world-c2me): what the
// 1.12.2 mod had is written to lc-two-versions.json in the world's folder at the first start and compared at the others.
(function () {
    var J = Java.type, R = J('net.minecraft.core.registries.BuiltInRegistries'), RL = J('net.minecraft.resources.ResourceLocation'), BP = J('net.minecraft.core.BlockPos');
    var IS = J('net.minecraft.world.item.ItemStack'), Blocks = J('net.minecraft.world.level.block.Blocks'), Files = J('java.nio.file.Files'), S = J('java.lang.String');
    var ROOT = J('net.minecraft.world.level.storage.LevelResource').ROOT, ALTAR = [4, -60, 22], ITEMS = J('net.neoforged.neoforge.capabilities.Capabilities$ItemHandler').BLOCK;

    function on(server, f) {
        return String(server.submit(new (J('java.util.function.Supplier'))({get: f})).get());
    }
    function names(reg, ns) {
        var out = [], it = reg.keySet().iterator();
        while (it.hasNext()) { var k = it.next(); if (String(k.getNamespace()) == ns) out.push(String(k)); }
        return out.sort();
    }
    function file(server) { return server.getWorldPath(ROOT).resolve('lc-two-versions.json').normalize(); }
    function stack(s) { return s.isEmpty() ? '' : String(R.ITEM.getKey(s.getItem())) + ' x' + s.getCount(); }
    function spot(i) { return new BP((i % 12) * 2, -60, Math.floor(i / 12) * 2); }
    function chest(i) { return new BP(i * 2, -60, 18); }
    function player(server) { return server.getPlayerList().getPlayers().get(0); }
    function tile(server, at) {
        var w = J('org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122').wrap(server.overworld());
        return w.getTileEntity(new (J('legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos'))(at[0], at[1], at[2]));
    }
    function older(server) { return J('WayofTime.bloodmagic.util.helper.NetworkHelper').getSoulNetwork(String(player(server).getStringUUID())); }
    function newer(server) { return J('wayoftime.bloodmagic.util.helper.NetworkHelper').getSoulNetwork(player(server).getUUID()); }

    function look(server) {
        var l = server.overworld(), out = {blocks: [], chests: [], inventory: [], altar: ''}, saved = Files.exists(file(server)) ? JSON.parse(new S(Files.readAllBytes(file(server)))) : null;
        var n = saved == null ? names(R.BLOCK, 'bloodmagic').length : saved.blocks.length, c = saved == null ? Math.ceil(names(R.ITEM, 'bloodmagic').length / 27) : saved.chests.length;
        for (var i = 0; i < n; i++) out.blocks.push(String(l.getBlockState(spot(i))));
        for (i = 0; i < c; i++) {
            var be = l.getBlockEntity(chest(i)), slots = [];
            for (var s = 0; s < 27; s++) slots.push(be == null ? 'no chest' : stack(be.getItem(s)));
            out.chests.push(slots);
        }
        for (i = 0; i < 36; i++) out.inventory.push(stack(player(server).getInventory().getItem(i)));
        var at = new BP(ALTAR[0], ALTAR[1], ALTAR[2]), t = tile(server, ALTAR), h = l.getCapability(ITEMS, at, null);
        out.altar = String(R.BLOCK.getKey(l.getBlockState(at).getBlock())) + ' ' + (t == null ? 'no tile' : t.getCurrentBlood() + ' LP') + ' holds ' + (h == null ? 'no items' : stack(h.getStackInSlot(0)));
        var box = new (J('net.minecraft.world.phys.AABB'))(-4, -62, 24, 4, -56, 32), carts = l.getEntitiesOfClass(J('net.minecraft.world.entity.vehicle.MinecartChest').class, box);
        out.cart = 'cart with ' + (carts.size() != 1 ? carts.size() + ' carts' : stack(carts.get(0).getItem(0)));
        out.network = older(server).getCurrentEssence() + ' LP';
        return out;
    }
    function flat(o) {
        var out = o.blocks.concat([]);
        o.chests.forEach(function (c) { out = out.concat(c); });
        return out.concat(o.inventory, [o.altar, o.network, o.cart]);
    }
    // names of the 1.12.2 copy as they are when it is alone
    function plain(s) { return String(s).replace(/bloodmagic_l1122:/g, 'bloodmagic:'); }

    return {
        /** The first start: every block and every item of the mod, a full inventory, an altar with blood and a slate in it, and blood in the network. */
        make: function (server) {
            return on(server, function () {
                var l = server.overworld(), blocks = names(R.BLOCK, 'bloodmagic'), items = names(R.ITEM, 'bloodmagic');
                blocks.forEach(function (n, i) {
                    var st = R.BLOCK.get(RL.parse(n)).defaultBlockState();
                    if (st.getFluidState().isEmpty()) l.setBlock(spot(i), st, 18); // a fluid flows over its neighbours
                });
                for (var i = 0; i * 27 < items.length; i++) {
                    l.setBlock(chest(i), Blocks.CHEST.defaultBlockState(), 3);
                    for (var s = 0; s < 27 && i * 27 + s < items.length; s++) l.getBlockEntity(chest(i)).setItem(s, new IS(R.ITEM.get(RL.parse(items[i * 27 + s])), 1));
                }
                for (i = 0; i < 36; i++) player(server).getInventory().setItem(i, new IS(R.ITEM.get(RL.parse(items[Math.floor(i * items.length / 36)])), 1));
                var at = new BP(ALTAR[0], ALTAR[1], ALTAR[2]);
                l.setBlock(at, R.BLOCK.get(RL.parse('bloodmagic:altar')).defaultBlockState(), 3);
                var t = tile(server, ALTAR), blood = t.fillMainTank(4000), h = l.getCapability(ITEMS, at, null);
                var left = h == null ? 'no item handler' : stack(h.insertItem(0, new IS(R.ITEM.get(RL.parse(items.filter(function (n) { return /:slate/.test(n); })[0]))), false));
                older(server).setCurrentEssence(12345);
                // entities are in files of their own
                var cart = new (J('net.minecraft.world.entity.vehicle.MinecartChest'))(l, 0.5, -60, 28.5);
                cart.setItem(0, new IS(R.ITEM.get(RL.parse('bloodmagic:altar')), 3));
                l.addFreshEntity(cart);
                return 'made ' + blocks.length + ' blocks ' + items.length + ' items, altar took ' + blood + ' left [' + left + ']';
            });
        },
        save: function (server) {
            return on(server, function () {
                var o = look(server);
                Files.write(file(server), new S(JSON.stringify(o)).getBytes('UTF-8'));
                return 'kept ' + o.blocks.filter(function (b) { return b.indexOf('{bloodmagic:') > 0; }).length + ' blocks, ' + o.altar + ', network ' + o.network + ', ' + o.cart;
            });
        },
        /** What differs from the first start; `ns` is the namespace the 1.12.2 mod's things have now. */
        check: function (server, ns) {
            return on(server, function () {
                var was = flat(JSON.parse(new S(Files.readAllBytes(file(server))))), o = look(server), now = flat(o), wrong = [], same = 0;
                for (var i = 0; i < was.length; i++) {
                    var want = ns == 'bloodmagic' ? was[i] : was[i].replace(/bloodmagic:/g, ns + ':');
                    if (now[i] == want) { if (want.indexOf(ns + ':') >= 0) same++; } else wrong.push(i + ' ' + want + ' -> ' + now[i]);
                }
                return 'same ' + same + ' wrong ' + wrong.length + ' [' + wrong.slice(0, 12).join('; ') + '] altar ' + o.altar + ' network ' + o.network;
            });
        },
        /** The 1.20.1 copy's own altar in a chunk with the older one's things, its items in a chest and the offhand, and its own network. */
        addNewer: function (server) {
            return on(server, function () {
                var l = server.overworld(), at = new BP(8, -60, 22), box = new BP(10, -60, 22), altar = R.ITEM.get(RL.parse('bloodmagic:altar'));
                l.setBlock(at, R.BLOCK.get(RL.parse('bloodmagic:altar')).defaultBlockState(), 3);
                l.setBlock(box, Blocks.CHEST.defaultBlockState(), 3);
                l.getBlockEntity(box).setItem(0, new IS(altar, 5));
                player(server).getInventory().offhand.set(0, new IS(altar, 7));
                newer(server).setCurrentEssence(777);
                return 'added';
            });
        },
        newer: function (server) {
            return on(server, function () {
                var l = server.overworld(), b = l.getBlockEntity(new BP(10, -60, 22));
                return String(l.getBlockState(new BP(8, -60, 22))) + ' ' + (b == null ? 'no chest' : stack(b.getItem(0))) + ' ' + stack(player(server).getOffhandItem()) + ' network ' + newer(server).getCurrentEssence();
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
        },
        /** Where the icons of the two items that are models of a loader (OBJ) sit in their slot (0 0: the middle), and whose model is drawn. */
        icons: function (mc, ns) {
            return ['altar', 'demon_pylon'].map(function (n) {
                var m = mc.getItemRenderer().getModel(new IS(R.ITEM.get(RL.parse(ns + ':' + n))), null, null, 0), pose = new (J('com.mojang.blaze3d.vertex.PoseStack'))();
                var drawn = m.applyTransform(J('net.minecraft.world.item.ItemDisplayContext').GUI, pose, false), at = pose.last().pose();
                return n + ' ' + Math.abs(at.m30()).toFixed(2) + ' ' + Math.abs(at.m31()).toFixed(2) + ' ' + String(drawn.getClass().getSimpleName());
            }).join(', ');
        },
        data: function (server) {
            var out = [];
            Files.list(server.getWorldPath(ROOT).resolve('data').normalize()).forEach(function (p) { out.push(String(p.getFileName())); });
            return out.sort().join(' ');
        }
    };
})()
