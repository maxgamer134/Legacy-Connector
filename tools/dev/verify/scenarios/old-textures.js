// Steps of the scenarios old-textures*: textures the core profile does not have, made and drawn through the GL11 an old mod calls.
// Every texture holds one value, so a tile has one colour; "colours" reads the middle of each and keeps the picture as old-textures.png.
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
    function colours() {
        var out = "not run";
        mc.executeBlocking(function () {
            try {
                var G = Java.type("legacyconnector.v1_7_10.org.lwjgl.opengl.GL11"), target = mc.getMainRenderTarget(), w = target.width, h = target.height, NEAREST = 0x2600;
                target.bindWrite(true);
                G.glPushAttrib(0xFFFFF);
                G.glMatrixMode(0x1701); G.glPushMatrix(); G.glLoadIdentity(); G.glOrtho(0, w, 0, h, -1, 1);
                G.glMatrixMode(0x1700); G.glPushMatrix(); G.glLoadIdentity();
                [0x0B71, 0x0B44, 0x0B50, 0x0B60, 0x0BC0, 0x0BE2, TEX].forEach(function (c) { G.glDisable(c); });
                G.glColor4f(0, 0, 0, 1);
                quad(G, 0, 0, 248, 48);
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
                    quad(G, 8 + i * 40, 8, 32, 32);
                });
                // reading a pixel, as a mod does it, draws what is still collected; the picture is taken past the old calls
                G.glReadPixels(0, 0, 1, 1, RGBA, BYTES, Buffers.allocateDirect(4).order(Order.nativeOrder()));
                G.glMatrixMode(0x1701); G.glPopMatrix();
                G.glMatrixMode(0x1700); G.glPopMatrix();
                G.glPopAttrib();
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
        });
        return out;
    }
    return { colours: colours };
})();
