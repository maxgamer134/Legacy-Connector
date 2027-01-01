// Which names old mods' content has in this build, for comparing two builds (names*.txt). Former names that lead somewhere are listed as well.
NM = (function () {
    var R = Java.type('net.minecraft.core.registries.Registries'), SKIP = {minecraft: 1, neoforge: 1, c: 1};
    /** The run keeps 300 characters of a line: short lines, and a count that shows whether all came through. */
    function tell(what, kind, names) {
        var line = '';
        names.forEach(function (n) {
            if (line.length + n.length > 170) { log.info(what + ' ' + kind + line); line = ''; }
            line += ' ' + n;
        });
        if (line !== '') log.info(what + ' ' + kind + line);
        log.info('COUNT ' + what + ' ' + kind + ' ' + names.length);
    }
    /** NeoForge's own table of former names, the same in every build. */
    function former(reg) {
        for (var c = reg.getClass(); c !== null; c = c.getSuperclass()) {
            var all = c.getDeclaredFields();
            for (var n = 0; n < all.length; n++) if (all[n].getName() == 'aliases') { all[n].setAccessible(true); return all[n].get(reg); }
        }
        throw 'no table of former names';
    }
    function dump() {
        var access = server.registryAccess(), total = 0, kinds = ['BLOCK', 'ITEM', 'FLUID', 'ENCHANTMENT', 'MOB_EFFECT', 'ENTITY_TYPE', 'VILLAGER_PROFESSION', 'BIOME', 'STRUCTURE',
            'POTION', 'SOUND_EVENT', 'ATTRIBUTE', 'DIMENSION_TYPE', 'DATA_COMPONENT_TYPE', 'BLOCK_ENTITY_TYPE', 'PARTICLE_TYPE', 'MENU', 'CHUNK_GENERATOR', 'BIOME_SOURCE'];
        kinds.forEach(function (kind) {
            var reg = access.registryOrThrow(R[kind]), out = [], i = reg.keySet().iterator();
            while (i.hasNext()) { var k = i.next(); if (!SKIP['' + k.getNamespace()]) out.push('' + k); }
            out.sort(); total += out.length;
            tell('NAMES', kind, out);
            try {
                var al = former(reg), a = [];
                { i = al.keySet().iterator(); while (i.hasNext()) { k = i.next(); if (!SKIP['' + k.getNamespace()]) a.push('' + k); } }
                a.sort();
                tell('FORMER', kind, a);
            } catch (e) { log.info('FORMER ' + kind + ' not readable: ' + e); }
        });
        var i2 = server.levelKeys().iterator(), l = [];
        while (i2.hasNext()) l.push('' + i2.next().location());
        tell('NAMES', 'LEVEL', l.sort());
        return 'NAMED ' + total;
    }
    // what is left of a stack that holds a name nobody has
    function left() {
        var P = Java.type('net.minecraft.nbt.TagParser'), S = Java.type('net.minecraft.world.item.ItemStack');
        ['{id:"minecraft:diamond_sword",count:1,components:{"minecraft:damage":5}}',
         '{id:"minecraft:diamond_sword",count:1,components:{"minecraft:damage":5,"minecraft:enchantments":{levels:{"minecraft:sharpness":3,"gone:edge":2}}}}',
         '{id:"minecraft:diamond_sword",count:1,components:{"minecraft:damage":5,"gone:part":{a:1}}}',
         '{id:"gone:item",count:1}'].forEach(function (s) {
            var r = S.parse(server.registryAccess(), P.parseTag(s));
            log.info('LEFT ' + s + ' -> ' + (r.isPresent() ? r.get() + ' ' + r.get().getComponentsPatch() : 'nothing'));
        });
        return 'LOOKED';
    }
    // the file of learned names, as short lines: numbered>name<former names
    function learned() {
        var lines = Java.type('java.nio.file.Files').readAllLines(mc.gameDirectory.toPath().resolve('config/legacyconnector/learned-names.txt')), by = {}, all = 0;
        for (var n = 0; n < lines.size(); n++) {
            var c = ('' + lines.get(n)).split('\t');
            if (c.length < 3 || c[0].charAt(0) === '#') continue;
            (by[c[0]] = by[c[0]] || []).push(c[1] + '>' + c[2] + (c.length > 3 && c[3] ? '<' + c[3] : ''));
        }
        for (var ns in by) { tell('LEARNED', ns, by[ns]); all += by[ns].length; }
        return 'LEARNED ' + all;
    }
    return {dump: dump, left: left, learned: learned};
})();
