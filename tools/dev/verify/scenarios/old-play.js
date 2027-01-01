// Helpers of old-play-1710 and old-play-1122: each runs on the server's thread and answers in a line.
var OP = (function () {
    var T = Java.type, BP = T('net.minecraft.core.BlockPos'), IS = T('net.minecraft.world.item.ItemStack'), R = T('net.minecraft.core.registries.BuiltInRegistries'),
        HAND = T('net.minecraft.world.InteractionHand').MAIN_HAND, Items = T('net.minecraft.world.item.Items'), props = T('java.lang.System').getProperties(), o = {};
    function on(f) {
        var out = 'not run';
        server.executeBlocking(function () {
            try { out = String(f(server.overworld(), server.getPlayerList().getPlayers().get(0))); } catch (e) { out = 'error ' + e; }
        });
        return out;
    }
    function spawn(l, type, x, z) {
        var e = type.create(l);
        e.moveTo(x + 0.5, 100, z + 0.5, 0, 0);
        e.setNoAi(true);
        e.setPersistenceRequired();
        l.addFreshEntity(e);
        return e;
    }
    function near(l, name) {
        var it = l.getEntitiesOfClass(T('net.minecraft.world.entity.Mob').class, new (T('net.minecraft.world.phys.AABB'))(-20, 90, -20, 40, 110, 40)).iterator();
        while (it.hasNext()) { var e = it.next(); if (String(T('net.minecraft.world.entity.EntityType').getKey(e.getType())) == 'minecraft:' + name) return e; }
        throw 'no ' + name;
    }
    function legacy(one710) { return one710 ? 'legacyconnector.v1_7_10.net.minecraft.' : 'legacyconnector.v1_12_2.net.minecraft.'; }
    function wrap(one710, e) { return one710 ? T('org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge').wrap(e) : T('org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122').wrap(e); }
    function world(one710, l) { return one710 ? T(legacy(true) + 'world.World').mcc$wrap(l) : T('org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122').wrap(l); }

    o.mobs = function () {
        return on(function (l) {
            var E = T('net.minecraft.world.entity.EntityType');
            spawn(l, E.HUSK, 4, 4); spawn(l, E.IRON_GOLEM, 7, 4); spawn(l, E.COW, 10, 4);
            return 'MOBS';
        });
    };
    /** The first sword of the mod whose ids start so; 'minecraft:iron_sword' as it is. */
    o.arm = function (ids) {
        return on(function (l) {
            var it = R.ITEM.keySet().iterator(), Sword = T(legacy(true) + 'item.ItemSword').class;
            while (it.hasNext()) {
                var k = it.next(), s = String(k);
                if (s.indexOf(ids) != 0) continue;
                var stack = new IS(R.ITEM.get(k));
                if (ids != s) { var old = T(legacy(true) + 'item.ItemStack').mcc$wrap(stack.copy()); if (old == null || !Sword.isInstance(old.getItem())) continue; }
                near(l, 'husk').setItemInHand(HAND, stack);
                return 'ARMED ' + s;
            }
            return 'none of ' + ids;
        });
    };
    o.last = '';
    /** The husk hits the golem; what the hit takes beyond the mob's own strength and the number on the item. */
    o.hit = function () {
        return o.last = on(function (l) {
            var h = near(l, 'husk'), g = near(l, 'iron_golem'), A = T('net.minecraft.world.entity.ai.attributes.Attributes').ATTACK_DAMAGE, n = 0;
            var it = h.getMainHandItem().getAttributeModifiers().modifiers().iterator();
            while (it.hasNext()) { var e = it.next(); if (String(e.modifier().id()) == 'minecraft:base_attack_damage') n = e.modifier().amount(); }
            g.setHealth(100); g.invulnerableTime = 0;
            h.doHurtTarget(g);
            return 'HIT ' + R.ITEM.getKey(h.getMainHandItem().getItem()) + ' more=' + (100 - g.getHealth() - h.getAttributeBaseValue(A) - n).toFixed(1) + ' item=' + n.toFixed(1);
        });
    };
    /** Damage nobody did (an anvil's: today's type of it pushes) and damage with an attacker: how fast the cow is afterwards. */
    o.push = function (one710) {
        return o.last = on(function (l) {
            var D = legacy(one710) + 'util.', cow = near(l, 'cow'), V = T('net.minecraft.world.phys.Vec3'), out = 'PUSH';
            [one710 ? T(D + 'DamageSource').anvil : T(D + 'DamageSource').ANVIL, new (T(D + 'EntityDamageSource'))('current', wrap(one710, near(l, 'husk')))].forEach(function (s) {
                cow.setHealth(10); cow.invulnerableTime = 0; cow.setDeltaMovement(V.ZERO);
                wrap(one710, cow).attackEntityFrom(s, 1);
                out += ' hurt=' + (10 - cow.getHealth()).toFixed(1) + ' pushed=' + (cow.getDeltaMovement().horizontalDistance() > 0.05);
            });
            cow.setHealth(10);
            return out;
        });
    };
    /** Stacks the game itself uses up, as old code sees them afterwards. */
    o.used = function () {
        return o.last = on(function (l, p) {
            function size(s) { return s == null ? 'nothing' : String(s.mcc$count()); }
            l.setBlockAndUpdate(new BP(4, 100, 10), T('net.minecraft.world.level.block.Blocks').CHEST.defaultBlockState());
            var chest = l.getBlockEntity(new BP(4, 100, 10)), old = world(true, l).getTileEntity(4, 100, 10), out = 'USED';
            chest.setItem(3, new IS(Items.COAL, 2));
            out += ' chest=' + size(old.getStackInSlot(3));
            chest.getItem(3).shrink(2);
            out += '/' + size(old.getStackInSlot(3));
            var mine = wrap(true, p).inventory, slot = p.getInventory().selected == 5 ? 6 : 5;
            p.getInventory().setItem(slot, new IS(Items.COAL));
            out += ' player=' + size(mine.getStackInSlot(slot));
            p.getInventory().getItem(slot).shrink(1);
            out += '/' + size(mine.getStackInSlot(slot));
            l.setBlockAndUpdate(new BP(6, 100, 10), T('net.minecraft.world.level.block.Blocks').CRAFTING_TABLE.defaultBlockState());
            p.openMenu(l.getBlockState(new BP(6, 100, 10)).getMenuProvider(l, new BP(6, 100, 10)));
            var menu = p.containerMenu, view = T('org.kylebeep.legacyconnector.v1_7_10.gui.ModernContainers1710').of(menu);
            menu.getSlot(1).set(new IS(Items.OAK_LOG));
            out += ' grid=' + size(view.getSlot(1).getStack());
            menu.clicked(0, 0, T('net.minecraft.world.inventory.ClickType').PICKUP, p);
            out += '/' + size(view.getSlot(1).getStack()) + ' made=' + menu.getCarried();
            menu.setCarried(IS.EMPTY);
            p.closeContainer();
            return out;
        });
    };
    /** Two fake players as mods keep them, one shared and one of their own, with something in the pocket. */
    o.keep = function (one710) {
        return on(function (l) {
            var P = one710 ? 'legacyconnector.v1_7_10.net.minecraftforge.common.util.' : 'legacyconnector.v1_12_2.net.minecraftforge.common.util.';
            var G = T('com.mojang.authlib.GameProfile'), U = T('java.util.UUID'), w = world(one710, l);
            var kept = [T(P + 'FakePlayerFactory').get(w, new G(new U(5, 1), '[Shared]')), new (T(P + 'FakePlayer'))(w, new G(new U(5, 2), '[Own]'))];
            for (var i = 0; i < 2; i++) { kept[i].mcc$entity.getInventory().setItem(4, new IS(Items.COAL, 7)); props.put('op.kept' + i, kept[i]); }
            return 'KEPT ' + kept.length;
        });
    };
    /** The mod gives them the world that was opened next. */
    o.goOn = function (one710) {
        return o.last = on(function (l) {
            var out = 'ON';
            for (var i = 0; i < 2; i++) {
                var k = props.get('op.kept' + i), w = world(one710, l);
                if (one710) T(legacy(true) + 'entity.Entity').mcc$set$worldObj(k, w); else k.setWorld(w);
                var e = k.mcc$entity;
                out += e == null ? ' nobody' : ' here=' + (e.level() == l) + ' pocket=' + e.getInventory().getItem(4).getCount() + ' same=' + (wrap(one710, e) == k);
            }
            return out;
        });
    };
    o.keepWorker = function () {
        return on(function (l) { props.put('op.worker', T('buildcraft.core.proxy.CoreProxy').proxy.getBuildCraftPlayer(world(true, l)).get()); return 'WORKER ' + (props.get('op.worker') != null); });
    };
    o.quarry = function () {
        return on(function (l) {
            var it = R.BLOCK.keySet().iterator();
            while (it.hasNext()) {
                var k = it.next();
                if (!/^buildcraft.*builders$/.test(String(k.getNamespace())) || String(k.getPath()) != 'machineblock') continue;
                l.setBlock(new BP(115, 100, 115), R.BLOCK.get(k).getStateDefinition().getPossibleStates().stream().filter(function (s) { return /meta=2[^0-9]/.test(String(s)); }).findFirst().get(), 3);
                return 'PLACED ' + k;
            }
            return 'none';
        });
    };
    o.ground = function () {
        return on(function (l) {
            var M = T('net.minecraft.world.level.block.Blocks');
            for (var x = 100; x <= 130; x++) for (var z = 100; z <= 130; z++) for (var y = 94; y < 108; y++) {
                l.setBlock(new BP(x, y, z), (y < 100 ? M.STONE : M.AIR).defaultBlockState(), 2);
            }
            return 'GROUND';
        });
    };
    o.feed = function () { return on(function (l) { var q = l.getBlockEntity(new BP(115, 100, 115)).legacy(); q.getBattery().setEnergy(q.getBattery().getMaxEnergyStored()); return 'FED'; }); };
    /** Blocks dug out of the stone since the last mark; the quarry is fed on the way. */
    o.ask = function (only) {
        if (!only) o.feed();
        return on(function (l) {
            var n = 0;
            for (var x = 100; x <= 130; x++) for (var z = 100; z <= 130; z++) for (var y = 94; y < 100; y++) if (l.getBlockState(new BP(x, y, z)).isAir()) n++;
            var was = Number(props.getProperty('op.dug') || '0');
            o.dug = n;
            return 'QUARRY ' + (n - was >= 5 ? 'goes on' : 'waits') + ' (' + n + ' dug)';
        });
    };
    o.mark = function () { props.setProperty('op.dug', String(o.dug)); return 'MARK ' + o.dug; };
    o.health = function (n) {
        return on(function (l, p) {
            p.getAttribute(T('net.minecraft.world.entity.ai.attributes.Attributes').MAX_HEALTH).setBaseValue(n);
            p.setHealth(n);
            return (p.isAlive() ? 'ALIVE ' : 'DEAD ') + p.getHealth();
        });
    };
    o.trap = function () {
        return on(function (l, p) {
            var it = R.BLOCK.keySet().iterator();
            while (it.hasNext()) {
                var k = it.next();
                if (!/^divinerpg:heattrap$/i.test(String(k).replace(/_/g, ''))) continue;
                l.setBlockAndUpdate(new BP(20, 100, 4), R.BLOCK.get(k).defaultBlockState());
                p.setHealth(p.getMaxHealth()); p.clearFire();
                return 'TRAP ' + k;
            }
            return 'none';
        });
    };
    o.sprung = function () {
        return on(function (l, p) { return 'TRAP ' + R.BLOCK.getKey(l.getBlockState(new BP(20, 100, 4)).getBlock()) + ' hurt=' + (p.getHealth() < p.getMaxHealth()) + ' survival=' + !p.isCreative(); });
    };
    return o;
})();
