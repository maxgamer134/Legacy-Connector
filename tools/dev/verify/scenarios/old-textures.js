// Steps of the scenarios old-textures*: textures the core profile does not have, made and drawn through the GL11 an old mod calls.
// Every texture holds one value, so a tile has one colour; "colours" reads the middle of each and keeps the picture as old-textures.png. They are drawn
// once, at the end of a frame and inside a render context, as the layer calls an old mod's overlay. Drawn between two frames and without one, nothing of them was in the picture.
var OT = (function () {
    var TEX = 0x0DE1, ALPHA = 0x1906, RGBA = 0x1908, LUMINANCE = 0x1909, LUMINANCE_ALPHA = 0x190A, BYTES = 0x1401;
    var Buffers = Java.type("java.nio.ByteBuffer"), Order = Java.type("java.nio.ByteOrder");
    function image(n, values) {
        var b = Buffers.allocateDirect(n * values.length).order(Order.nativeOrder());
        for (var i = 0; i < n; i++) for (var k = 0; k < values.length; k++) b.put((values[k] << 24) >> 24);
        b.flip();
        return b;
    }
    function make(G, internal, size, border, format, pixels, minify, before) {
        var id = G.glGenTextures();
        G.glBindTexture(TEX, id);
        if (before) before();
        G.glTexParameteri(TEX, 0x2801, minify);
        G.glTexParameteri(TEX, 0x2800, 0x2600);
        G.glTexParameteri(TEX, 0x2802, 0x2900);
        G.glTexParameteri(TEX, 0x2803, 0x2900);
        G.glTexImage2D(TEX, 0, internal, size, size, border, format, BYTES, pixels);
        return id;
    }
    function quad(G, x, y, w, h) {
        G.glBegin(7);
        G.glTexCoord2f(0, 0); G.glVertex3f(x, y, 0);
        G.glTexCoord2f(1, 0); G.glVertex3f(x + w, y, 0);
        G.glTexCoord2f(1, 1); G.glVertex3f(x + w, y + h, 0);
        G.glTexCoord2f(0, 1); G.glVertex3f(x, y + h, 0);
        G.glEnd();
    }
    var out = "not run", asked = false;
    function draw() {
            var RS = Java.type("com.mojang.blaze3d.systems.RenderSystem"), RC = Java.type("org.kylebeep.legacyconnector.v1_7_10.client.RenderContext");
            var buffers = mc.renderBuffers().bufferSource(), view = RS.getModelViewStack(), open = false;
            buffers.endBatch();
            RS.backupProjectionMatrix();
            RS.setProjectionMatrix(new (Java.type("org.joml.Matrix4f"))(), Java.type("com.mojang.blaze3d.vertex.VertexSorting").ORTHOGRAPHIC_Z);
            view.pushMatrix(); view.identity(); RS.applyModelViewMatrix(); RS.setShaderColor(1, 1, 1, 1);
            try {
                var G = Java.type("legacyconnector.v1_7_10.org.lwjgl.opengl.GL11"), target = mc.getMainRenderTarget(), w = target.width, h = target.height, NEAREST = 0x2600;
                var tile = function (x, y, a, b) { quad(G, x / w * 2 - 1, y / h * 2 - 1, a / w * 2, b / h * 2); };
                target.bindWrite(true);
                RC.beginWorld(new (Java.type("com.mojang.blaze3d.vertex.PoseStack"))(), buffers, 15728880, Java.type("net.minecraft.client.renderer.texture.OverlayTexture").NO_OVERLAY, 0);
                open = true;
                [0x0B71, 0x0B44, 0x0B50, 0x0B60, 0x0BC0, 0x0BE2, TEX].forEach(function (c) { G.glDisable(c); });
                // the game's brightness texture on the second unit: on in the world, off while an overlay is drawn. At full light it is 252 of 255, not 255.
                var G13 = Java.type("legacyconnector.v1_7_10.org.lwjgl.opengl.GL13");
                G13.glActiveTexture(0x84C1); G.glDisable(TEX); G13.glActiveTexture(0x84C0);
                G.glColor4f(0, 0, 0, 1);
                tile(0, 0, 248, 48);
                G.glEnable(TEX);
                G.glEnable(0x0BE2);
                G.glBlendFunc(0x0302, 0x0303);
                G.glPixelStorei(0x0CF5, 1);
                var tiles = [
                    ["luminance", make(G, LUMINANCE, 4, 0, LUMINANCE, image(16, [128]), NEAREST), [1, 1, 1]],
                    ["alpha", make(G, ALPHA, 4, 0, ALPHA, image(16, [128]), NEAREST), [1, 0.5, 0]],
                    ["luminanceAlpha", make(G, LUMINANCE_ALPHA, 4, 0, LUMINANCE_ALPHA, image(16, [200, 128]), NEAREST), [1, 1, 1]],
                    ["four", make(G, 4, 4, 0, RGBA, image(16, [10, 120, 230, 255]), NEAREST), [1, 1, 1]],
                    ["border", make(G, LUMINANCE, 6, 1, LUMINANCE, image(36, [90]), NEAREST), [1, 1, 1]],
                    ["mipmaps", make(G, RGBA, 64, 0, RGBA, image(4096, [77, 177, 27, 255]), 0x2700, function () { G.glTexParameteri(TEX, 0x8191, 1); }), [1, 1, 1]]
                ];
                tiles.forEach(function (t, i) {
                    G.glBindTexture(TEX, t[1]);
                    G.glColor4f(t[2][0], t[2][1], t[2][2], 1);
                    tile(8 + i * 40, 8, 32, 32);
                });
                G.glColor4f(1, 1, 1, 1);
                RC.end(); open = false;
                buffers.endBatch();
                var im = Java.type("net.minecraft.client.Screenshot").takeScreenshot(target);
                out = tiles.map(function (t, i) {
                    var c = im.getPixelRGBA(24 + i * 40, h - 1 - 24);
                    G.glDeleteTextures(t[1]);
                    return t[0] + " " + (c & 255) + " " + ((c >> 8) & 255) + " " + ((c >> 16) & 255);
                }).join(", ");
                var dir = mc.gameDirectory.toPath().resolve("control/out");
                if (Java.type("java.nio.file.Files").isDirectory(dir)) im.writeToFile(dir.resolve("old-textures.png"));
                im.close();
            } catch (e) { out = "error " + e; }
            finally {
                if (open) RC.end();
                view.popMatrix(); RS.applyModelViewMatrix(); RS.restoreProjectionMatrix();
            }
    }
    Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Java.type("net.neoforged.bus.api.EventPriority").LOWEST, false,
            Java.type("net.neoforged.neoforge.client.event.RenderGuiEvent$Post").class, function (e) { if (asked && out == "not run") draw(); });
    function colours() { asked = true; return out; }
    return { colours: colours };
})();
