// Botania's flowers, each in a station of its own on the flat world's ground, each with what it works on. fl.report() says per flower
// what it did (WD flower ... lines). Functional flowers are kept full of mana.
var fl = {};
(function () {
    var T = function (s) { return Java.type(s); };
    var P = T('net.minecraft.core.BlockPos'), Blocks = T('net.minecraft.world.level.block.Blocks'), Items = T('net.minecraft.world.item.Items');
    var Stack = T('net.minecraft.world.item.ItemStack'), ItemEntity = T('net.minecraft.world.entity.item.ItemEntity'), AABB = T('net.minecraft.world.phys.AABB');
    var ET = T('net.minecraft.world.entity.EntityType'), D = T('net.minecraft.core.Direction'), Vec3 = T('net.minecraft.world.phys.Vec3');
    var Hit = T('net.minecraft.world.phys.BlockHitResult'), HAND = T('net.minecraft.world.InteractionHand').MAIN_HAND;
    var say = function (s) { log.info('WD ' + s); return s; };
    var srv = function (f) { var o = ''; server.executeBlocking(function () { try { o = f(server.overworld(), server.getPlayerList().getPlayers().get(0)); } catch (x) { o = 'error ' + x; say(o); } }); return o; };
    var G = -61, Y = -60, st = [], modern = false;
    var at = function (s, x, y, z) { return new P(s.x + x, y, s.z + z); };
    var set = function (l, p, b) { l.setBlock(p, b.defaultBlockState(), 3); };
    var drop = function (l, s, x, z, item, n) { var e = new ItemEntity(l, s.x + x + 0.5, Y + 0.3, s.z + z + 0.5, new Stack(item, n || 1)); e.setDeltaMovement(0, 0, 0); l.addFreshEntity(e); return e; };
    var mob = function (l, s, x, z, type, ai) { var e = type.create(l); e.setPos(s.x + x + 0.5, Y, s.z + z + 0.5); if (!ai) e.setNoAi(true); e.setPersistenceRequired(); l.addFreshEntity(e); return e; };
    var ground = function (l, s, x, z, b) { set(l, at(s, x, G, z), b); };
    var box = function (s, r) { return new AABB(s.x - r, Y - 2, s.z - r, s.x + r + 1, Y + 6, s.z + r + 1); };
    var count = function (l, s, r, block) { var n = 0; for (var x = -r; x <= r; x++) for (var y = G; y <= Y + 2; y++) for (var z = -r; z <= r; z++) if (l.getBlockState(at(s, x, y, z)).getBlock() == block) n++; return n; };
    var items = function (l, s, r) { var o = [], it = l.getEntitiesOfClass(ItemEntity.class, box(s, r)).iterator(); while (it.hasNext()) { var e = it.next(); o.push('' + e.getItem().getCount() + 'x' + e.getItem().getItem()); } return o.join(','); };
    var beOf = function (l, s) { return l.getBlockEntity(at(s, 0, Y, 0)); };
    var tile = function (l, s) { var be = beOf(l, s); if (be == null) return null; return modern ? be : be.legacy().getSubTile(); };
    var field = function (o, name) { var c = o.getClass(); while (c != null) { try { var f = c.getDeclaredField(name); f.setAccessible(true); return f; } catch (e) { c = c.getSuperclass(); } } return null; };
    var mana = function (t) { var f = field(t, 'mana'); return f == null ? 'nofield' : f.getInt(t); };
    var fill = function (t) { var f = field(t, 'mana'); if (f != null) f.setInt(t, t.getMaxMana()); };

    // what each flower needs (up) and what is read afterwards (see)
    var gen = function (name, up) { return { n: name, up: up, gen: true, see: function (l, s) { return 'mana ' + mana(tile(l, s)); } }; };
    var fun = function (name, up, see) { return { n: name, up: up, see: function (l, s) { return see(l, s) + ' mana-left ' + mana(tile(l, s)); } }; };
    var hp = function (l, s) { return s.m == null ? 'none' : (s.m.isAlive() ? 'hp ' + Math.round(s.m.getHealth()) + '/' + Math.round(s.m.getMaxHealth()) : 'dead'); };
    var dist = function (s) { return Math.round(10 * Math.sqrt(Math.pow(s.m.getX() - s.x - 0.5, 2) + Math.pow(s.m.getZ() - s.z - 0.5, 2))) / 10; };
    var effects = function (e) { var o = [], it = e.getActiveEffects().iterator(); while (it.hasNext()) o.push('' + it.next().getDescriptionId()); return o.join(','); };
    var crops = function (l, s, x0) { var a = 0, n = 0; for (var x = -2; x <= 2; x++) for (var z = -2; z <= 2; z++) { var b = l.getBlockState(at(s, x0 + x, Y, z)); if (b.getBlock() == Blocks.WHEAT) { a += b.getBlock().getAge(b); n++; } } return n + ' wheat, ages ' + a; };
    var farm = function (l, s, x0) { for (var x = -2; x <= 2; x++) for (var z = -2; z <= 2; z++) { if (x == 0 && z == 0 && x0 == 0) continue; set(l, at(s, x0 + x, G, z), Blocks.FARMLAND); set(l, at(s, x0 + x, Y, z), Blocks.WHEAT); } };
    var LIST = [
        gen('hydroangeas', function (l, s) { ground(l, s, 1, 0, Blocks.WATER); }),
        gen('endoflame', function (l, s) { drop(l, s, 1, 0, Items.COAL, 4); }),
        gen('thermalily', function (l, s) { ground(l, s, 1, 0, Blocks.LAVA); }),
        gen('arcanerose', function (l, s) { var o = new (T('net.minecraft.world.entity.ExperienceOrb'))(l, s.x + 1.5, Y + 0.5, s.z + 0.5, 30); l.addFreshEntity(o); }),
        gen('munchdew', function (l, s) { for (var x = -2; x <= 2; x++) l.setBlock(at(s, x, Y + 2, 2), Blocks.CHERRY_LEAVES.defaultBlockState().setValue(T('net.minecraft.world.level.block.LeavesBlock').PERSISTENT, true), 3); }),
        gen('entropinnyum', function (l, s) { var t = ET.TNT.create(l); t.setPos(s.x + 2.5, Y, s.z + 0.5); t.setFuse(40); l.addFreshEntity(t); }),
        gen('kekimurus', function (l, s) { set(l, at(s, 2, Y, 0), Blocks.CAKE); }),
        gen('gourmaryllis', function (l, s) { drop(l, s, 1, 0, Items.BREAD, 1); }),
        gen('spectrolus', function (l, s) { drop(l, s, 0, 1, Items.WHITE_WOOL, 1); }),
        gen('rafflowsia', function (l, s) { s.want.push([2, 0, 'endoflame']); }),
        fun('bellethorn', function (l, s) { s.m = mob(l, s, 2, 0, ET.HUSK); }, hp),
        fun('dreadthorn', function (l, s) { s.m = mob(l, s, 2, 0, ET.COW); }, hp),
        fun('bellethornChibi', function (l, s) { s.m = mob(l, s, 1, 0, ET.HUSK); }, hp),
        fun('jadedAmaranthus', function (l, s) { }, function (l, s) { var n = 0; for (var x = -4; x <= 4; x++) for (var z = -4; z <= 4; z++) if ((x || z) && !l.getBlockState(at(s, x, Y, z)).isAir()) n++; return 'new plants ' + n; }),
        fun('orechid', function (l, s) { for (var x = -3; x <= 3; x++) for (var z = -3; z <= 3; z++) if (x || z) ground(l, s, x, z, Blocks.STONE); }, function (l, s) { var o = []; for (var x = -3; x <= 3; x++) for (var z = -3; z <= 3; z++) { var b = '' + l.getBlockState(at(s, x, G, z)).getBlock(); if (b.indexOf('ore') >= 0) o.push(b.replace('Block{', '').replace('}', '')); } return 'ores ' + o.length + ' ' + o.slice(0, 4).join(','); }),
        fun('exoflame', function (l, s) { set(l, at(s, 2, Y, 0), Blocks.FURNACE); var f = l.getBlockEntity(at(s, 2, Y, 0)); f.setItem(0, new Stack(Items.RAW_IRON, 8)); }, function (l, s) { var f = l.getBlockEntity(at(s, 2, Y, 0)); return 'furnace in ' + f.getItem(0).getCount() + ' out ' + f.getItem(2).getCount(); }),
        fun('agricarnation', function (l, s) { farm(l, s, 0); }, function (l, s) { return crops(l, s, 0); }),
        fun('agricarnationChibi', function (l, s) { farm(l, s, 0); }, function (l, s) { return crops(l, s, 0); }),
        fun('hopperhock', function (l, s) { set(l, at(s, -1, Y, 0), Blocks.CHEST); drop(l, s, 3, 0, Items.DIAMOND, 3); }, function (l, s) { var c = l.getBlockEntity(at(s, -1, Y, 0)), n = 0; for (var i = 0; i < 27; i++) n += c.getItem(i).getCount(); return 'in chest ' + n + ' lying ' + items(l, s, 5); }),
        fun('tangleberrie', function (l, s) { s.m = mob(l, s, 6, 0, ET.HUSK, true); }, function (l, s) { return 'husk now at ' + dist(s) + ' (put at 6)'; }),
        fun('jiyuulia', function (l, s) { s.m = mob(l, s, 2, 0, ET.COW, true); }, function (l, s) { return 'cow now at ' + dist(s) + ' (put at 2)'; }),
        fun('rannuncarpus', function (l, s) { drop(l, s, 1, 0, Items.COBBLESTONE, 4); }, function (l, s) { return 'placed cobblestone ' + count(l, s, 5, Blocks.COBBLESTONE) + ' lying ' + items(l, s, 5); }),
        fun('hyacidus', function (l, s) { s.m = mob(l, s, 2, 0, ET.COW); }, function (l, s) { return hp(l, s) + ' effects ' + effects(s.m); }),
        fun('pollidisiac', function (l, s) { s.m = mob(l, s, 2, 0, ET.COW); s.m2 = mob(l, s, 2, 1, ET.COW); drop(l, s, 1, 0, Items.WHEAT, 4); }, function (l, s) { return 'in love ' + s.m.isInLove() + ' ' + s.m2.isInLove() + ' lying ' + items(l, s, 5); }),
        fun('clayconia', function (l, s) { for (var x = -2; x <= 2; x++) for (var z = -2; z <= 2; z++) if (x || z) ground(l, s, x, z, Blocks.SAND); }, function (l, s) { return 'sand ' + count(l, s, 2, Blocks.SAND) + '/24, lying ' + items(l, s, 5); }),
        fun('loonium', function (l, s) { }, function (l, s) { return 'lying ' + items(l, s, 5); }),
        fun('daffomill', function (l, s) { s.e = drop(l, s, 0, -3, Items.STICK, 1); }, function (l, s) { return s.e.isAlive() ? 'stick moved ' + Math.round(10 * Math.sqrt(Math.pow(s.e.getX() - s.x - 0.5, 2) + Math.pow(s.e.getZ() - s.z + 2.5, 2))) / 10 : 'stick gone'; }),
        fun('medumone', function (l, s) { s.m = mob(l, s, 2, 0, ET.COW, true); }, function (l, s) { return 'effects ' + effects(s.m); }),
        fun('marimorphosis', function (l, s) { for (var x = -3; x <= 3; x++) for (var z = -3; z <= 3; z++) if (x || z) ground(l, s, x, z, Blocks.STONE); }, function (l, s) { return 'stone left ' + count(l, s, 3, Blocks.STONE) + '/48'; }),
        fun('bubbell', function (l, s) { for (var x = 2; x <= 4; x++) for (var z = -1; z <= 1; z++) ground(l, s, x, z, Blocks.WATER); }, function (l, s) { var n = 0; for (var x = 2; x <= 4; x++) for (var z = -1; z <= 1; z++) if (l.getBlockState(at(s, x, G, z)).getBlock() == Blocks.WATER) n++; return 'water left ' + n + '/9'; }),
        fun('tigerseye', function (l, s) { s.m = mob(l, s, 2, 0, ET.CREEPER); s.m.ignite(); }, function (l, s) { return 'creeper alive ' + s.m.isAlive(); })
    ];
    // 1.12.2 takes the flower's type in an item's data, 1.20.1 has a block per flower
    var place = function (l, pl, p, name) {
        var stack;
        if (modern) {
            var id = name.replace(/([A-Z])/g, '_$1').toLowerCase().replace('_chibi', '_chibi');
            var B = T('net.minecraft.core.registries.BuiltInRegistries').BLOCK, key = T('net.minecraft.resources.ResourceLocation').parse('botania:' + id);
            if (!B.containsKey(key)) return 'no block ' + id;
            l.setBlock(p, B.get(key).defaultBlockState(), 3); return 'placed';
        }
        stack = T('org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122').toModern(T('vazkii.botania.common.item.block.ItemBlockSpecialFlower').ofType(name));
        pl.setItemInHand(HAND, stack);
        var r = pl.gameMode.useItemOn(pl, l, stack, HAND, new Hit(new Vec3(p.getX() + 0.5, p.getY(), p.getZ() + 0.5), D.UP, p.below(), false));
        return '' + r;
    };
    fl.setup = function (isModern) {
        modern = isModern;
        return srv(function (l, pl) {
            st = [];
            for (var i = 0; i < LIST.length; i++) st.push({ f: LIST[i], x: (i % 6) * 14 - 35, z: Math.floor(i / 6) * 14 + 10, want: [] });
            var bad = [];
            st.forEach(function (s) {
                for (var x = -6; x <= 7; x++) for (var z = -6; z <= 6; z++) for (var y = Y; y <= Y + 3; y++) l.setBlock(at(s, x, y, z), Blocks.AIR.defaultBlockState(), 2);
                try {
                    var r = place(l, pl, at(s, 0, Y, 0), s.f.n);
                    if (beOf(l, s) == null) { bad.push(s.f.n + ':' + r); return; }
                    s.f.up(l, s);
                    s.want.forEach(function (w) { place(l, pl, at(s, w[0], Y, w[1]), w[2]); });
                } catch (e) { bad.push(s.f.n + ':' + ('' + e).slice(0, 120)); }
            });
            pl.getInventory().clearContent();
            return say('flowers set up ' + st.length + ' not set up: ' + bad.join(' | '));
        });
    };
    fl.refill = function () { return srv(function (l) { var n = 0; st.forEach(function (s) { try { var t = tile(l, s); if (t != null && !s.f.gen) { fill(t); n++; } } catch (e) {} }); return 'filled ' + n; }); };
    fl.report = function (label) {
        return srv(function (l) {
            st.forEach(function (s) { var r; try { r = beOf(l, s) == null ? 'flower gone' : s.f.see(l, s); } catch (e) { r = 'error ' + ('' + e).slice(0, 120); } say('flower ' + label + ' ' + s.f.n + (s.f.gen ? ' (generating)' : '') + ': ' + r); });
            return 'report';
        });
    };
    // looks at station i from above
    fl.look = function (i) { return srv(function (l, pl) { var s = st[i]; pl.teleportTo(l, s.x + 0.5, Y + 4, s.z - 3.5, 0, 45); return s.f.n; }); };
    fl.size = function () { return LIST.length; };
})();
'fl loaded'
