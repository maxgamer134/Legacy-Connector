// The Suit Database of Fisk's Superheroes 1.7.10 for a measured visit (lag-probe.js), and a hero pack of many plain suits written by the scene itself.
var BASE = (function () {
    var J = Java.type, cl = J('legacyconnector.v1_7_10.net.minecraft.client.Minecraft').class.getClassLoader(), Str = J('java.lang.String'), F = J('java.nio.file.Files');
    var E = cl.loadClass('com.fiskmods.heroes.pack.HeroPackEngine'), engine = E.getField('INSTANCE').get(null), NI = J('com.mojang.blaze3d.platform.NativeImage');
    var onClient = function (f) { var r = ['none']; mc.executeBlocking(function () { try { r[0] = f(); } catch (e) { r[0] = 'error ' + e; } }); return r[0]; };
    var gui = function () { var s = mc.screen; return s != null && s.legacy ? s.legacy() : null; };
    var own = function (o, n) { var f = o.getClass().getDeclaredField(n); f.setAccessible(true); return f; };
    return {
        pack: function (count) {
            var dir = engine.getPackDir().toPath().resolve('manysuits'), file = function (p) { var f = dir.resolve(p); F.createDirectories(f.getParent()); return f; };
            var write = function (p, t) { F.write(file(p), new Str(t).getBytes(J('java.nio.charset.StandardCharsets').UTF_8)); };
            write('heropack.json', '{"domain":"manysuits","name":"Many suits","version":1,"packFormat":1}');
            var i = new NI(64, 64, true); for (var x = 0; x < 64; x++) for (var y = 0; y < 32; y++) i.setPixelRGBA(x, y, 0xFF804020 | 0);
            i.writeToFile(file('assets/manysuits/textures/heroes/plain.png')); i.close();
            for (var n = 0; n < count; n++) {
                write('assets/manysuits/data/heroes/s' + n + '.js', 'function init(hero){hero.setName("Suit ' + n + '");hero.setTier(1);hero.setHelmet("item.superhero_armor.piece.helmet");'
                    + 'hero.setChestplate("item.superhero_armor.piece.chestpiece");hero.setLeggings("item.superhero_armor.piece.pants");hero.setBoots("item.superhero_armor.piece.boots");}');
                write('assets/manysuits/renderers/heroes/s' + n + '.js', 'extend("fiskheroes:hero_basic");loadTextures({"layer1":"manysuits:plain","layer2":"manysuits:plain"});');
                write('assets/manysuits/data/fabricator/nodes/s' + n + '.json', '{"suit":"manysuits:s' + n + '"}');
            }
            return 'pack written ' + count;
        },
        load: function () { return 'reloaded ' + engine.reloadClient(cl.loadClass('com.fiskmods.heroes.pack.HeroPackEngine$ResourceReloadScope').getField('ALL').get(null), false); },
        window: function () { var g = gui(); return 'window ' + (g == null ? 'none' : g.getClass().getSimpleName()) + (g != null && g.tree ? ' nodes ' + own(g.tree, 'nodes').get(g.tree).size() + ' of ' + own(g.tree, 'allNodes').get(g.tree).size() : ''); },
        nodes: function () { var t = gui().tree; return own(t, 'nodes').get(t).size(); },
        // the pieces of many heroes in the player's own slots, for a still picture
        fill: function () {
            var H = cl.loadClass('com.fiskmods.heroes.common.hero.Hero'), IA = cl.loadClass('com.fiskmods.heroes.common.hero.ItemHeroArmor'), It = cl.loadClass('legacyconnector.v1_7_10.net.minecraft.item.Item'), make = IA.getMethod('create', It, H, J('boolean').class), r = ['none'];
            server.executeBlocking(function () {
                try {
                    var me = server.getPlayerList().getPlayers().get(0), it = H.getField('REGISTRY').get(null).getValues().iterator(), n = 0, all = [];
                    while (it.hasNext()) { var h = it.next(), name = String(H.getMethod('getNameForHero', H).invoke(null, h)); if (name.indexOf('fiskheroes:') == 0) all.push([name, h]); }
                    all.sort(function (a, b) { return a[0] < b[0] ? -1 : 1; });
                    for (var i = 0; i < all.length && n < 36; i++) { var p = all[i][1].getItem(n % 4); if (p != null) me.getInventory().setItem(n++, make.invoke(null, p, all[i][1], false).mcc$modern()); }
                    r[0] = 'filled ' + n;
                } catch (e) { r[0] = 'error ' + e; }
            });
            return r[0];
        },
        overview: function (type) { return onClient(function () { gui().tree.resetNavigation(new (J('java.lang.Integer'))(type).intValue()); return 'overview ' + type; }); },
        open: function (node) { return onClient(function () { var t = gui().tree; return 'opened ' + t.navigateTo(t.getNode(node)); }); },
        select: function (node, suit) { return onClient(function () { var s = gui().sidebar; var ok = s.select(gui().tree.getNode(node)); if (suit) own(s, 'showPreview').setBoolean(s, true); return 'selected ' + ok; }); },
        show: function () { return onClient(function () { var s = gui().sidebar; own(s, 'showPreview').setBoolean(s, true); return 'shown'; }); },
        search: function (t) { return onClient(function () { gui().searchBox.setText(t); return 'searched ' + t; }); },
        // the wheel, as the window reads it: in and out for so many seconds
        scroll: function (seconds) {
            var T = J('java.lang.Thread'), L = J('java.lang.Long'), D = J('java.lang.Double'), M = mc.mouseHandler, m = M.getClass().getDeclaredMethod('onScroll', J('long').class, J('double').class, J('double').class); m.setAccessible(true);
            var t = new T(function () { for (var i = 0; i < seconds * 10; i++) { var by = i % 8 < 4 ? 1 : -1; mc.execute(function () { m.invoke(M, L.valueOf(mc.getWindow().getWindow()), D.valueOf(0), D.valueOf(by)); }); T.sleep(100); } });
            t.setDaemon(true); t.start(); return 'scrolling';
        },
        close: function () { return onClient(function () { mc.setScreen(null); return 'closed'; }); }
    };
})();
