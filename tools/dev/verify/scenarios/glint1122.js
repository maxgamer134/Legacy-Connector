// Steps of glint1122-shield: the old enchantment glint picture as a 1.12.2 mod gets it, and what its shimmer adds to the picture of the game.
var GL = (function () {
    var kept = {}, C = Java.type("java.lang.Class"), FIND = C.forName("org.kylebeep.legacyconnector.loader.transform.VanillaJar", true, C.forName("org.kylebeep.legacyconnector.core.pack.GeneratedPack").getClassLoader())
            .getMethod("findLocal", C.forName("java.nio.file.Path"), C.forName("java.lang.String")), NAME = Java.type("org.kylebeep.legacyconnector.v1_7_10.client.TextureLocations").modern("minecraft", "textures/misc/enchanted_item_glint.png");
    var ui = function (f) { var r = [null]; mc.executeBlocking(function () { try { r[0] = f(); } catch (e) { r[0] = "error " + e; } }); return r[0]; };
    function jars() {
        return ["1.7.10", "1.12.2", "1.6.4", "1.5.2", "1.4.7"].filter(function (v) { return FIND.invoke(null, mc.gameDirectory.toPath(), v) != null; });
    }
    return {
        jars: function () { var j = jars(); return "original jars: " + (j.length ? j.join(" ") : "none"); },
        // size and mean of the texture a mod's draw binds now
        picture: function () {
            return ui(function () {
                var G = Java.type("org.lwjgl.opengl.GL11"), was = G.glGetInteger(0x8069);
                mc.getTextureManager().getTexture(NAME).bind();
                var w = G.glGetTexLevelParameteri(0x0DE1, 0, 0x1000), h = G.glGetTexLevelParameteri(0x0DE1, 0, 0x1001), b = Java.type("org.lwjgl.BufferUtils").createByteBuffer(w * h * 4), s = [0, 0, 0];
                G.glGetTexImage(0x0DE1, 0, 0x1908, 0x1401, b);
                for (var i = 0; i < w * h; i++) for (var k = 0; k < 3; k++) s[k] += b.get(i * 4 + k) & 255;
                G.glBindTexture(0x0DE1, was);
                return "picture " + w + "x" + h + " mean " + s.map(function (v) { return (v / (w * h)).toFixed(1); }).join(" ");
            });
        },
        // the sum of the whole picture of the game, the mean of many: one in five ticks, as the shimmer moves
        gather: function (what, pictures) {
            var all = [0, 0, 0], n = 0, last = -5, E = Java.type("net.neoforged.neoforge.client.event.RenderFrameEvent$Post"), B = Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS;
            kept[what] = null;
            mc.execute(function () { mc.gui.getChat().clearMessages(false); });
            B.addListener(Java.type("net.neoforged.bus.api.EventPriority").LOWEST, false, E.class, function (e) {
                if (n >= pictures || mc.player == null || Math.abs(mc.player.tickCount - last) < 5) return;
                last = mc.player.tickCount;
                var image = Java.type("net.minecraft.client.Screenshot").takeScreenshot(mc.getMainRenderTarget());
                try {
                    var p = image.getPixelsRGBA();
                    for (var i = 0; i < p.length; i += 3) { var c = p[i]; all[0] += c & 255; all[1] += c >> 8 & 255; all[2] += c >> 16 & 255; }
                } finally { image.close(); }
                if (++n == pictures) kept[what] = all.map(function (v) { return v / n; });
            });
            return "gathering " + what;
        },
        gathered: function (what) { return kept[what] ? "gathered " + what : "not yet"; },
        adds: function () {
            var d = kept.shining.map(function (v, i) { return v - kept.plain[i]; }), most = Math.max(d[0], d[1], d[2]), least = Math.min(d[0], d[1], d[2]);
            return "shimmer " + d.map(function (v) { return Math.round(v); }).join(" ") + ", " + (most > 20000 ? "seen" : "too little") + ", channels apart " + Math.round(100 * (most - least) / most) + " %";
        }
    };
})();
