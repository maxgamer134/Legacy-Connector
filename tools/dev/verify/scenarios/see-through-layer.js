// The five suits of see-through-suit.js as a layer over the player, drawn with the calls an old mod makes: RenderPlayerEvent.Specials.Post (1.6.4, 1.7.10) or a
// LayerRenderer of the player's renderer (1.12.2), the game's own biped model a little larger than the head, GL_BLEND and the ordinary blend function.
var LAYER = (function () {
    var suits = {none: [], full: [0xFF0000FF], half: [0x800000FF], light: [0xFF00FF00], both: [0x800000FF, 0x8000FF00]}, worn = [], L = 'legacyconnector.', model, game, bind, GL, err = '', drawn = 0;
    var sheets = {};
    var draw = function () {
        try {
            GL.glEnable(3042); GL.glBlendFunc(770, 771); GL.glColor4f(1, 1, 1, 1);
            worn.forEach(function (argb) { bind(sheets[argb]); model.bipedHead.render(0.0625); });
            GL.glDisable(3042);
            drawn++;
        } catch (e) { err = '' + e; }
    };
    return {
        start: function (version) {
            var at = L + version + '.', N = at + 'net.minecraft.client.', BI = Java.type('java.awt.image.BufferedImage'), DT = Java.type(N + 'renderer.texture.DynamicTexture');
            var r = [''];
            mc.executeBlocking(function () {
                try {
                    game = Java.type(N + 'Minecraft').getMinecraft();
                    GL = Java.type(L + 'v1_7_10.org.lwjgl.opengl.GL11');
                    var textures = game.getTextureManager();
                    bind = function (l) { textures.bindTexture(l); };
                    for (var s in suits) suits[s].forEach(function (argb) {
                        var i = new BI(64, 32, BI.TYPE_INT_ARGB);
                        for (var x = 0; x < 32; x++) for (var y = 0; y < 16; y++) i.setRGB(x, y, argb | 0);
                        sheets[argb] = textures.getDynamicTextureLocation('see_through_' + argb.toString(16), new DT(i));
                    });
                    model = new (Java.type(N + 'model.ModelBiped'))(0.5);
                    if (version == 'v1_12_2') {
                        var layer = new (Java.extend(Java.type(N + 'renderer.entity.layers.LayerRenderer'), {doRenderLayer: draw, shouldCombineTextures: function () { return false; }}))();
                        game.getRenderManager().getSkinMap().values().forEach(function (p) { p.addLayer(layer); });
                    } else {
                        var P = Java.type(at + 'net.minecraftforge.client.event.RenderPlayerEvent$Specials$Post'), E = at + 'cpw.mods.fml.common.eventhandler.';
                        new P(null, null, 0).getListenerList().register(Java.type(at + 'net.minecraftforge.common.MinecraftForge').EVENT_BUS.mcc$busId(), Java.type(E + 'EventPriority').NORMAL,
                            new (Java.extend(Java.type(E + 'IEventListener'), {invoke: draw}))());
                    }
                    r[0] = 'layer added';
                } catch (e) { r[0] = 'error ' + e; }
            });
            return r[0];
        },
        wear: function (name) { worn = suits[name]; drawn = 0; return 'wears ' + name + ' ' + worn.length; },
        drew: function () { return 'drew ' + (drawn > 0) + (err ? ' error ' + err : ''); }
    };
})();
