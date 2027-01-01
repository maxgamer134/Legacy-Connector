// Five suits of a small hero pack made of plain colours, written by the scene and loaded through the mod's own reload. Only the head is painted.
var PACK = (function () {
    var cl = Java.type('legacyconnector.v1_7_10.net.minecraft.client.Minecraft').class.getClassLoader(), Str = Java.type('java.lang.String'), F = Java.type('java.nio.file.Files');
    var H = cl.loadClass('com.fiskmods.heroes.common.hero.Hero'), E = cl.loadClass('com.fiskmods.heroes.pack.HeroPackEngine'), engine = E.getField('INSTANCE').get(null);
    var IA = cl.loadClass('com.fiskmods.heroes.common.hero.ItemHeroArmor'), It = cl.loadClass('legacyconnector.v1_7_10.net.minecraft.item.Item');
    var NI = Java.type('com.mojang.blaze3d.platform.NativeImage'), dir = engine.getPackDir().toPath().resolve('seethrough');
    // colours are ABGR, as the picture class has them
    var suits = {none: [0, 0], full: [0xFFFF0000, 0], half: [0x80FF0000, 0], light: [0, 0xFF00FF00], both: [0x80FF0000, 0x8000FF00], fieldwhite: [0, 0], fieldamber: [0, 0], shieldlight: [0, 0], shieldplain: [0, 0]};
    // the mod's folding shield on the arm in one colour: as a light (always bright, no shading), as one of its own suits has it, and as an ordinary picture
    var shields = {shieldlight: 'null, "shield"', shieldplain: '"shield"'};
    // a force field around the suit, at the strength the mod's own suits give it
    var fields = {fieldwhite: '0xFFFFFF', fieldamber: '0xFFD3A8'};
    var file = function (p) { var f = dir.resolve(p); F.createDirectories(f.getParent()); return f; };
    var write = function (p, t) { F.write(file(p), new Str(t).getBytes(Java.type('java.nio.charset.StandardCharsets').UTF_8)); };
    var paint = function (p, abgr) {
        var i = new NI(64, 64, true);
        for (var x = 0; x < 32; x++) for (var y = 0; y < 16; y++) i.setPixelRGBA(x, y, abgr | 0);
        i.writeToFile(file('assets/seethrough/textures/heroes/' + p + '.png')); i.close();
    };
    var suit = function (name) { return H.getMethod('getHeroFromName', Str.class).invoke(null, 'seethrough:' + name); };
    var create = function (h, i) { return IA.getMethod('create', It, H, Java.type('boolean').class).invoke(null, h.getItem(i), h, false); };
    var onServer = function (f) { var r = ['none']; server.executeBlocking(function () { try { r[0] = f(); } catch (e) { r[0] = 'error ' + e; } }); return r[0]; };
    return {
        write: function () {
            write('heropack.json', '{"domain":"seethrough","name":"See-through","version":1,"packFormat":1}');
            for (var n in suits) {
                write('assets/seethrough/data/heroes/' + n + '.js', 'function init(hero){hero.setName("' + n + '");hero.setTier(1);hero.setHelmet("item.superhero_armor.piece.helmet");'
                    + 'hero.setChestplate("item.superhero_armor.piece.chestpiece");hero.setLeggings("item.superhero_armor.piece.pants");hero.setBoots("item.superhero_armor.piece.boots");}');
                write('assets/seethrough/renderers/heroes/' + n + '.js', 'extend("fiskheroes:hero_basic");loadTextures({"layer1":"seethrough:' + n + '","layer2":"seethrough:none","shield":"seethrough:shield_sheet","lights":"seethrough:' + n
                    + '_lights"});function init(renderer){parent.init(renderer);renderer.setLights((entity, renderLayer) => "lights");}' + (fields[n] ? 'function initEffects(renderer){var f=renderer.bindProperty("fiskheroes:forcefield");f.color.set("'
                    + fields[n] + '");f.setShape(36, 18).setOffset(0.0, 6.0, 0.0).setScale(1.25);f.setCondition(entity => {f.opacity = 0.15;return true;});}' : '') + (shields[n] ? 'var s;function initEffects(renderer){s=renderer.createEffect("fiskheroes:shield");s.texture.set('
                    + shields[n] + ');s.anchor.set("rightArm");s.setRotation(55.0, -20.0, -10.0).setCurve(15.0, 50.0);s.large=true;}'
                    + 'function render(entity, renderLayer, isFirstPersonArm){if(renderLayer!="CHESTPLATE")return;s.unfold=1;s.opacity=0.5;s.setOffset(6.0, 10.25, -0.75);s.render();}' : ''));
                paint(n, suits[n][0]); paint(n + '_lights', suits[n][1]);
            }
            var i = new NI(32, 32, true);
            for (var x = 0; x < 32; x++) for (var y = 0; y < 32; y++) i.setPixelRGBA(x, y, 0xFFFFA33E | 0);
            i.writeToFile(file('assets/seethrough/textures/heroes/shield_sheet.png')); i.close();
            return 'pack written';
        },
        load: function () { return 'reloaded ' + engine.reloadClient(cl.loadClass('com.fiskmods.heroes.pack.HeroPackEngine$ResourceReloadScope').getField('ALL').get(null), false); },
        wear: function (name) {
            return onServer(function () {
                var h = suit(name), p = Java.type('org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge').wrap(server.getPlayerList().getPlayers().get(0)), k = 0;
                for (var i = 0; i < 4; i++) { p.setCurrentItemOrArmor(4 - i, create(h, i)); k++; }
                return 'wears ' + name + ' ' + k;
            });
        },
        // many figures in what the player wears
        crowd: function (x, y, z, side) {
            return onServer(function () {
                var ES = Java.type('net.minecraft.world.entity.EquipmentSlot'), slots = [ES.HEAD, ES.CHEST, ES.LEGS, ES.FEET], me = server.getPlayerList().getPlayers().get(0), level = me.serverLevel(), n = 0;
                for (var i = 0; i < side; i++) for (var j = 0; j < side; j++) {
                    var s = new (Java.type('net.minecraft.world.entity.decoration.ArmorStand'))(level, x + i - side / 2, y, z + j);
                    s.setNoGravity(true);
                    slots.forEach(function (slot) { s.setItemSlot(slot, me.getItemBySlot(slot).copy()); });
                    if (level.addFreshEntity(s)) n++;
                }
                return 'figures ' + n;
            });
        }
    };
})();
