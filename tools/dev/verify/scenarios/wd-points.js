// Creative tabs, spells cast one after the other, and the arcane workbench's apply button. Lines starting with WD are read.
var wp = {};
(function () {
    var T = function (s) { return Java.type(s); };
    var Reg = T('net.minecraft.core.registries.BuiltInRegistries'), P = T('net.minecraft.core.BlockPos');
    var Blocks = T('net.minecraft.world.level.block.Blocks'), Stack = T('net.minecraft.world.item.ItemStack');
    var rl = function (s) { return T('net.minecraft.resources.ResourceLocation').parse(s); };
    var say = function (s) { log.info('WD ' + s); return s; };
    var srv = function (f) { var o = ''; server.executeBlocking(function () { try { o = f(server.overworld(), server.getPlayerList().getPlayers().get(0)); } catch (x) { o = 'error ' + x; say(o); } }); return o; };
    var field = function (cls, name) { var c = cls; while (c != null) { try { var f = c.getDeclaredField(name); f.setAccessible(true); return f; } catch (e) { c = c.getSuperclass(); } } return null; };

    // ---- creative tabs
    wp.tabList = function (ns) {
        var o = [], all = T('net.minecraft.world.item.CreativeModeTabs').allTabs();
        for (var i = 0; i < all.size(); i++) { var t = all.get(i), k = '' + Reg.CREATIVE_MODE_TAB.getKey(t), n = '' + t.getDisplayName().getString(); if (k.indexOf(ns) >= 0 || n.toLowerCase().indexOf(ns) >= 0) o.push(t); }
        return o;
    };
    // opens the creative inventory and picks the n-th tab of the namespace (or whose name holds it)
    wp.tab = function (ns, n) {
        var CMS = T('net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen');
        var s = new CMS(mc.player, mc.level.enabledFeatures(), true); mc.setScreen(s);
        var l = wp.tabList(ns);
        if (n >= l.length) return say('tabs ' + ns + ': ' + l.length);
        var t = l[n], m = CMS.class.getDeclaredMethod('selectTab', T('net.minecraft.world.item.CreativeModeTab').class); m.setAccessible(true);
        // the tab may stand on another page of the tab row
        m.invoke(s, t);
        var items = t.getDisplayItems(), raw = [], it = items.iterator(), c = 0;
        while (it.hasNext()) { var st = it.next(); c++; var nm = '' + st.getHoverName().getString(); if (/^(item|tile|block|spell)\.|\.name$/.test(nm)) raw.push(nm);
            var md = mc.getItemRenderer().getModel(st, mc.level, mc.player, 0); if (md == mc.getModelManager().getMissingModel() || ('' + md.getParticleIcon(T('net.neoforged.neoforge.client.model.data.ModelData').EMPTY).contents().name()).indexOf('missingno') >= 0) raw.push('nopicture:' + nm); }
        say('tab ' + n + ' of ' + l.length + ' "' + t.getDisplayName().getString() + '" stacks ' + c + ' faults ' + raw.length + ' ' + raw.slice(0, 20).join('; '));
        return 'tab';
    };

    // ---- spells
    wp.stage = function () {
        return srv(function (l, pl) {
            var it = l.getAllEntities().iterator(), gone = [];
            while (it.hasNext()) { var e = it.next(); if (e != pl) gone.push(e); }
            gone.forEach(function (e) { try { e.discard(); } catch (x) {} });
            for (var x = -8; x <= 8; x++) for (var z = -6; z <= 20; z++) { l.setBlock(new P(x, 99, z), Blocks.SMOOTH_STONE.defaultBlockState(), 2); for (var y = 100; y <= 106; y++) if (!l.getBlockState(new P(x, y, z)).isAir()) l.setBlock(new P(x, y, z), Blocks.AIR.defaultBlockState(), 2); }
            pl.removeAllEffects(); pl.clearFire(); pl.setHealth(pl.getMaxHealth()); pl.getFoodData().setFoodLevel(20);
            pl.teleportTo(l, 0.5, 100, 0.5, 0, 12);
            var z2 = T('net.minecraft.world.entity.EntityType').HUSK.create(l); z2.setPos(0.5, 100, 7.5); z2.setYRot(180); z2.setYHeadRot(180); z2.setNoAi(true); z2.setPersistenceRequired(); l.addFreshEntity(z2);
            return 'stage';
        });
    };
    // casts by command as the player; what the command answers goes to the chat, what it throws is named here
    wp.cast = function (spell, forms) {
        return srv(function (l, pl) {
            var d = server.getCommands().getDispatcher(), src = pl.createCommandSourceStack().withPermission(4), errs = [];
            for (var i = 0; i < forms.length; i++) {
                var cmd = forms[i].replace('%', spell);
                try { var r = d.execute(cmd, src); return say('cast ' + spell + ' result ' + r + (i ? ' with "' + cmd + '"' : '')); }
                catch (x) { errs.push(('' + x).slice(0, 110)); }
            }
            return say('cast-refused ' + spell + ' : ' + errs[0]);
        });
    };
    wp.after = function (spell) {
        return srv(function (l, pl) {
            var it = l.getAllEntities().iterator(), made = {};
            while (it.hasNext()) { var e = it.next(); if (e == pl) continue; var k = '' + Reg.ENTITY_TYPE.getKey(e.getType()).getPath(); made[k] = (made[k] || 0) + 1; }
            var fx = [], ef = pl.getActiveEffects().iterator(); while (ef.hasNext()) fx.push('' + Reg.MOB_EFFECT.getKey(ef.next().getEffect().value()).getPath());
            var target = null, t2 = l.getAllEntities().iterator(); while (t2.hasNext()) { var en = t2.next(); if (Reg.ENTITY_TYPE.getKey(en.getType()).getPath() == 'husk') target = en; }
            return say('after ' + spell + ' entities ' + JSON.stringify(made) + ' player ' + Math.round(pl.getHealth()) + 'hp ' + fx.join(',') + ' target ' + (target == null ? 'gone' : Math.round(target.getHealth()) + 'hp'));
        });
    };
    wp.commands = function (re) {
        return srv(function (l, pl) { var o = [], it = server.getCommands().getDispatcher().getRoot().getChildren().iterator(); while (it.hasNext()) { var n = it.next(); if (re.test('' + n.getName())) o.push('' + server.getCommands().getDispatcher().getSmartUsage(n, pl.createCommandSourceStack().withPermission(4)).values()) ; o.push(''); } return say('commands ' + o.filter(function (s) { return s; }).join(' ')); });
    };
})();
'wp loaded'

// ---- the arcane workbench, the wand, what the players of #183 and #531 named
(function () {
    var T = function (s) { return Java.type(s); };
    var Reg = T('net.minecraft.core.registries.BuiltInRegistries'), P = T('net.minecraft.core.BlockPos'), D = T('net.minecraft.core.Direction');
    var Blocks = T('net.minecraft.world.level.block.Blocks'), Stack = T('net.minecraft.world.item.ItemStack');
    var HAND = T('net.minecraft.world.InteractionHand').MAIN_HAND;
    var rl = function (s) { return T('net.minecraft.resources.ResourceLocation').parse(s); };
    var say = function (s) { log.info('WD ' + s); return s; };
    var srv = function (f) { var o = ''; server.executeBlocking(function () { try { o = f(server.overworld(), server.getPlayerList().getPlayers().get(0)); } catch (x) { o = 'error ' + x; say(o); } }); return o; };
    var stacks = [];
    // the stacks the mod's own creative tabs hold, by item id: sub types and components as the mod makes them
    wp.gather = function () {
        var CT = T('net.minecraft.world.item.CreativeModeTabs');
        CT.tryRebuildTabContents(mc.level.enabledFeatures(), true, mc.level.registryAccess());
        stacks = []; var l = wp.tabList('wizardry'), ids = [];
        l.forEach(function (t) { var it = t.getDisplayItems().iterator(); while (it.hasNext()) { var s = it.next(); stacks.push(s); ids.push('' + Reg.ITEM.getKey(s.getItem())); } });
        return say('gathered ' + stacks.length + ' stacks from ' + l.length + ' tabs; books ' + ids.filter(function (i) { return i.indexOf('spell_book') >= 0; }).length + ' wands ' + ids.filter(function (i) { return /wand/.test(i); }).slice(0, 6).join(','));
    };
    wp.pick = function (re, name) { for (var i = 0; i < stacks.length; i++) { var s = stacks[i]; if (re.test('' + Reg.ITEM.getKey(s.getItem())) && (name == null || ('' + s.getTooltipLines(T('net.minecraft.world.item.Item$TooltipContext').of(mc.level), mc.player, T('net.minecraft.world.item.TooltipFlag').NORMAL)).toLowerCase().indexOf(name) >= 0)) return s.copy(); } return null; };
    var AT = new P(0, 100, 2);
    // places the block, clicks it as a player, puts the stacks into the inventory
    wp.bench = function (block, list) {
        return srv(function (l, pl) {
            pl.closeContainer(); l.setBlock(AT.below(), Blocks.STONE.defaultBlockState(), 3); l.setBlock(AT, Reg.BLOCK.get(rl(block)).defaultBlockState(), 3);
            pl.teleportTo(l, 0.5, 100, 0.5, 0, 30);
            pl.getInventory().clearContent(); var names = [];
            list.forEach(function (s, i) { if (s == null) names.push('MISSING ' + i); else { pl.getInventory().setItem(9 + i, s.copy()); names.push('' + s.getHoverName().getString()); } });
            var hit = new (T('net.minecraft.world.phys.BlockHitResult'))(new (T('net.minecraft.world.phys.Vec3'))(0.5, 101, 2.5), D.UP, AT, false);
            var r = pl.gameMode.useItemOn(pl, l, pl.getMainHandItem(), HAND, hit);
            return say('bench ' + block + ' -> ' + r + ' with ' + names.join(' | ') + ' menu ' + pl.containerMenu.getClass().getSimpleName() + ' slots ' + pl.containerMenu.slots.size());
        });
    };
    // shift-click on every inventory slot that holds something, as a player moves things into the block
    wp.shift = function () {
        return srv(function (l, pl) {
            var m = pl.containerMenu, moved = 0;
            for (var i = 0; i < m.slots.size(); i++) { var s = m.slots.get(i); if (s.container == pl.getInventory() && s.hasItem()) { m.quickMoveStack(pl, i); moved++; } }
            m.broadcastChanges();
            var there = []; for (var j = 0; j < m.slots.size(); j++) { var t = m.slots.get(j); if (t.container != pl.getInventory() && t.hasItem()) there.push(j + '=' + t.getItem().getHoverName().getString()); }
            return say('shift moved ' + moved + '; block slots ' + there.join(', '));
        });
    };
    // the screen's button that applies: a 1.12.2 screen has its own button list, a newer one widgets
    wp.press = function (which) {
        var s = mc.screen, t = null, names = [];
        if (s == null) return say('press: no screen');
        if (s.legacy) {
            var F = T('legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen').class.getDeclaredField('buttonList'); F.setAccessible(true);
            F.get(s.legacy()).forEach(function (b) { if (b.visible) { names.push(b.id + ':' + b.getClass().getSimpleName() + ' ' + b.x + ',' + b.y); if (b.id == which) t = [b.x + b.width / 2, b.y + b.height / 2]; } });
        } else {
            var it = s.children().iterator(), n = 0;
            while (it.hasNext()) { var w = it.next(); if (w.getX && w.getWidth) { names.push(n + ':' + w.getClass().getSimpleName() + ' ' + w.getX() + ',' + w.getY() + ' ' + (w.getMessage ? w.getMessage().getString() : '')); if (n == which) t = [w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2]; n++; } }
        }
        if (t != null) { s.mouseClicked(t[0], t[1], 0); s.mouseReleased(t[0], t[1], 0); }
        return say('press ' + which + (t == null ? ' NOT THERE' : '') + ' of ' + names.join('; '));
    };
    wp.hand = function () { return srv(function (l, pl) { var s = pl.getMainHandItem(), tip = []; var t = s.getTooltipLines(T('net.minecraft.world.item.Item$TooltipContext').of(l), pl, T('net.minecraft.world.item.TooltipFlag').NORMAL); for (var i = 0; i < t.size(); i++) tip.push(t.get(i).getString()); return say('hand ' + tip.join(' / ') + ' | damage ' + s.getDamageValue() + ' of ' + s.getMaxDamage() + ' y ' + Math.round(10 * pl.getY()) / 10); }); };
    // takes the wand out of the block into the first hotbar slot
    wp.take = function () { return srv(function (l, pl) { var m = pl.containerMenu, got = 'none'; for (var j = 0; j < m.slots.size(); j++) { var t = m.slots.get(j); if (t.container != pl.getInventory() && t.hasItem() && ('' + Reg.ITEM.getKey(t.getItem().getItem())).indexOf('wand') >= 0) { pl.getInventory().setItem(0, t.getItem().copy()); t.set(Stack.EMPTY); got = '' + pl.getInventory().getItem(0).getHoverName().getString(); } } pl.closeContainer(); pl.getInventory().selected = 0; return say('took ' + got); }); };
    // the wheel, with the sneak key down, as the game hands it to the mods
    wp.wheel = function (dy) { var C = mc.mouseHandler.getClass(), m = C.getDeclaredMethod('onScroll', java.lang.Long.TYPE, java.lang.Double.TYPE, java.lang.Double.TYPE); m.setAccessible(true); m.invoke(mc.mouseHandler, java.lang.Long.valueOf(mc.getWindow().getWindow()), java.lang.Double.valueOf(0), java.lang.Double.valueOf(dy)); return say('wheel ' + dy); };
    wp.advancements = function () { mc.setScreen(new (T('net.minecraft.client.gui.screens.advancements.AdvancementsScreen'))(mc.player.connection.getAdvancements())); return 'adv'; };
    wp.duel = function (wizard) {
        return srv(function (l, pl) {
            var w = Reg.ENTITY_TYPE.get(rl(wizard)).create(l); w.setPos(0.5, 100, 6.5); w.setPersistenceRequired(); l.addFreshEntity(w);
            var z = T('net.minecraft.world.entity.EntityType').HUSK.create(l); z.setPos(0.5, 100, 14.5); z.setPersistenceRequired(); l.addFreshEntity(z); wp.w = w; wp.z = z;
            return say('duel placed ' + wizard);
        });
    };
    wp.duelState = function () { return srv(function () { var it = wp.w.goalSelector.getAvailableGoals().iterator(), g = []; while (it.hasNext()) { var x = it.next(); if (x.isRunning()) g.push('' + x.getGoal().getClass().getSimpleName()); } return say('duel wizard hp ' + Math.round(wp.w.getHealth()) + ' at ' + Math.round(wp.w.getX()) + ',' + Math.round(wp.w.getZ()) + ' husk hp ' + Math.round(wp.z.getHealth()) + ' alive ' + wp.z.isAlive() + ' target ' + wp.w.getTarget() + ' running ' + g.join(',')); }); };
})();
'wp points loaded'
