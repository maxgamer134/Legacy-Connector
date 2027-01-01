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
