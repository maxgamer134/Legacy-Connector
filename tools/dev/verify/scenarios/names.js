// Which names old mods' content has in this build, for comparing two builds (names*.txt). Former names that lead somewhere are listed as well.
NM = (function () {
    var R = Java.type('net.minecraft.core.registries.Registries'), SKIP = {minecraft: 1, neoforge: 1, c: 1};
    function dump() {
        var access = server.registryAccess(), total = 0, kinds = ['BLOCK', 'ITEM', 'FLUID', 'ENCHANTMENT', 'MOB_EFFECT', 'ENTITY_TYPE', 'VILLAGER_PROFESSION', 'BIOME', 'STRUCTURE',
            'POTION', 'SOUND_EVENT', 'ATTRIBUTE', 'DIMENSION_TYPE', 'DATA_COMPONENT_TYPE', 'BLOCK_ENTITY_TYPE', 'PARTICLE_TYPE', 'MENU', 'CHUNK_GENERATOR', 'BIOME_SOURCE'];
        kinds.forEach(function (kind) {
            var reg = access.registryOrThrow(R[kind]), out = [], i = reg.keySet().iterator();
            while (i.hasNext()) { var k = i.next(); if (!SKIP['' + k.getNamespace()]) out.push('' + k); }
            out.sort(); total += out.length;
            for (var n = 0; n < out.length; n += 60) log.info('NAMES ' + kind + ' ' + out.slice(n, n + 60).join(' '));
            try {
                var al = Java.type('org.kylebeep.legacyconnector.v1_20_1.migrate.MissingMappings1201').aliasMap(reg), a = [];
                if (al !== null) { i = al.keySet().iterator(); while (i.hasNext()) { k = i.next(); if (!SKIP['' + k.getNamespace()]) a.push('' + k); } }
                a.sort();
                for (n = 0; n < a.length; n += 60) log.info('FORMER ' + kind + ' ' + a.slice(n, n + 60).join(' '));
            } catch (e) { log.info('FORMER ' + kind + ' not readable: ' + e); }
        });
        var i2 = server.levelKeys().iterator(), l = [];
        while (i2.hasNext()) l.push('' + i2.next().location());
        log.info('NAMES LEVEL ' + l.sort().join(' '));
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
    return {dump: dump, left: left};
})();
