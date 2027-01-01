// What a world keeps of 1.12.2 mods' things over a restart (kept-in-world1122.txt). Only what release 0.6.3 has too is used.
W12 = (function () {
    var o = {}, BP = Java.type('net.minecraft.core.BlockPos'), B = Java.type('net.minecraft.world.level.block.Blocks'), ET = Java.type('net.minecraft.world.entity.EntityType'),
        WB = Java.type('org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122'), P = Java.type('org.kylebeep.legacyconnector.v1_12_2.entity.Professions1122'), CT = Java.type('net.minecraft.nbt.CompoundTag'),
        VR = Java.type('legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry'), TXT = Java.type('net.minecraft.network.chat.Component'), CAREER = 'legacyconnector_career', CHESTS = {opened: 3, locked: 6};
    function call(f) {
        var r = 'none';
        server.executeBlocking(function () { try { r = '' + f(server.getPlayerList().getPlayers().get(0), server.overworld()); } catch (e) { r = 'error ' + e; } });
        log.info('W12 ' + r);
        return r;
    }
    function at(p, name) { return new BP(CHESTS[name], 101, 4); }
    function shows(p, level) {
        var out = [];
        Object.keys(CHESTS).forEach(function (n) {
            var t = WB.wrap(level).getTileEntity(new (Java.type('legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos'))(CHESTS[n], 101, 4));
            out.push(n + ' ' + (t === null ? 'no chest' : t.getTileData().mcc$modern().contains('arcaneLockOwnerMost') ? 'has an owner' : 'free'));
        });
        return 'CHESTS ' + out.join(', ');
    }
    /** The spell's own code: it locks a chest and, used again, unlocks it. */
    function toggle(p, level, name) {
        var spell = Java.type('electroblob.wizardry.registry.Spells').arcane_lock, m = null;
        Java.from(spell.getClass().getDeclaredMethods()).forEach(function (x) { if (x.getName() === 'toggleLock') m = x; });
        m.setAccessible(true);
        return m.invoke(spell, WB.wrap(level), new (Java.type('legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos'))(CHESTS[name], 101, 4), Java.type('org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122').wrap(p));
    }
    function all(level, want) {
        var out = [], i = level.getAllEntities().iterator();
        while (i.hasNext()) { var e = i.next(); if (want(e)) out.push(e); }
        return out;
    }
    function rats(level) { return all(level, function (e) { return ('' + e.getType()).indexOf('rats') >= 0 && e.hasCustomName(); }); }
    o.chests = function () {
        return call(function (p, level) {
            Object.keys(CHESTS).forEach(function (n) { level.setBlock(at(p, n), B.CHEST.defaultBlockState(), 3); });
            toggle(p, level, 'opened');
            toggle(p, level, 'locked');
            return shows(p, level);
        });
    };
    o.unlock = function () { return call(function (p, level) { toggle(p, level, 'opened'); return shows(p, level); }); };
    o.shows = function () { return call(shows); };
    /** A villager of each career of Immersive Engineering's engineer. */
    o.villagers = function () {
        return call(function (p, level) {
            var prof = null, i = VR.mcc$professions().iterator(), n = 0;
            while (i.hasNext()) { var x = i.next(); if (('' + x.getRegistryName()).indexOf('immersiveengineering') >= 0) prof = x; }
            prof.mcc$careers().forEach(function (c, k) {
                var v = ET.VILLAGER.create(level);
                v.setPos(-6 + n * 1.5, 101, 7);
                v.setNoAi(true);
                v.setVillagerXp(1);
                v.setVillagerData(v.getVillagerData().setProfession(P.modern(prof)));
                v.setCustomName(TXT.literal('career ' + n));
                v.setPersistenceRequired();
                P.career(v, c);
                if (level.addFreshEntity(v)) n++;
            });
            return 'VILLAGERS ' + n;
        });
    };
    function careers(level, f) {
        var vs = all(level, function (e) { return e.getType() === ET.VILLAGER && e.hasCustomName(); });
        vs.forEach(f);
        return vs.length;
    }
    /** As if the mod named its careers differently from its next version on. */
    o.rename = function () {
        return call(function (p, level) {
            return 'RENAMED ' + careers(level, function (v) { var d = v.getPersistentData(); d.putString(CAREER, d.getString(CAREER) + '_before'); });
        });
    };
    o.careers = function () {
        return call(function (p, level) {
            var right = 0, n = careers(level, function (v) {
                var c = P.career(v), want = ('' + v.getCustomName().getString()).split(' ')[1] | 0, list = P.legacy(v.getVillagerData().getProfession()).mcc$careers();
                log.info('W12 villager ' + want + ': ' + (c === null ? 'none' : c.getName() + ', number ' + list.indexOf(c)));
                if (c !== null && list.indexOf(c) === want) right++;
            });
            return 'CAREERS ' + right + ' of ' + n;
        });
    };
    o.rat = function () {
        return call(function (p, level) {
            var i = rats(level).length, e = i === 0 ? null : rats(level)[0], t = new CT();
            if (e === null) return 'RAT gone';
            e.saveWithoutId(t);
            return 'RAT ' + e.getCustomName().getString().replace(/"/g, '') + ' toga ' + t.getBoolean('Toga') + ' cheese ' + t.getInt('CheeseFeedings');
        });
    };
    o.sigil = function () {
        return call(function (p, level) {
            var all1 = all(level, function (e) { return ('' + e.getType()).indexOf('fire_sigil') >= 0; }), t = new CT();
            if (all1.length !== 1) return 'SIGIL ' + (all1.length === 0 ? 'gone' : all1.length + ' times');
            all1[0].saveWithoutId(t);
            return 'SIGIL damage ' + t.getFloat('damageMultiplier') + ' lifetime ' + t.getInt('lifetime');
        });
    };
    /** The numbers of the spell its sigil is made with. */
    function numbers() {
        var spell = Java.type('electroblob.wizardry.registry.Spells').fire_sigil, c = Java.type('electroblob.wizardry.spell.Spell').class, out = [];
        ['properties', 'globalProperties'].forEach(function (n) {
            var f = c.getDeclaredField(n);
            f.setAccessible(true);
            var v = f.get(spell);
            if (v === null) return;
            var m = Java.type('electroblob.wizardry.util.SpellProperties').class.getDeclaredField('baseValues');
            m.setAccessible(true);
            out.push(m.get(v));
        });
        return out;
    }
    /**
     * From the moment this world is closed until {@link #whole} the mods miss what their entities ask for: a sigil cannot be made without the numbers of
     * its spell, a rat is made without its settings but fails in every tick.
     */
    o.broken = function () {
        return call(function () {
            var R = Java.type('com.github.alexthe666.rats.RatsMod'), Stopped = Java.type('net.neoforged.neoforge.event.server.ServerStoppedEvent');
            o.settings = R.CONFIG_OPTIONS;
            Java.type('net.neoforged.neoforge.common.NeoForge').EVENT_BUS.addListener(Java.type('net.neoforged.bus.api.EventPriority').NORMAL, false, Stopped.class, function (e) { if (o.settings) { R.CONFIG_OPTIONS = null; o.numbers = numbers().map(function (m) { var c = new (Java.type('java.util.HashMap'))(m); m.clear(); return [m, c]; }); log.info('W12 settings missing, ' + o.numbers.length + ' lists of numbers empty'); } });
            return 'BROKEN';
        });
    };
    o.whole = function () {
        return call(function () {
            var R = Java.type('com.github.alexthe666.rats.RatsMod');
            if (o.settings) o.was = 'rat ' + (R.CONFIG_OPTIONS === null) + ' sigil ' + o.numbers.every(function (n) { return n[0].isEmpty(); });
            if (o.settings) { R.CONFIG_OPTIONS = o.settings; o.numbers.forEach(function (n) { n[0].putAll(n[1]); }); }
            o.settings = null;
            return 'WHOLE was missing ' + o.was;
        });
    };
    return o;
})();
