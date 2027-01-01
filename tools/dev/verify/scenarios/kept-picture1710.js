// Steps of the scenario kept-picture1710: a 1.7.10 mod's own framebuffer, its picture taken out before the framebuffer is deleted.
var KP = (function () {
    var F = Java.type("legacyconnector.v1_7_10.net.minecraft.client.shader.Framebuffer"), G = Java.type("org.lwjgl.opengl.GL11"), G3 = Java.type("org.lwjgl.opengl.GL30");
    var kept = -1, left = -1, object = -1, shown = "nothing", trouble = "";
    function filled(r, g, b) {
        var f = new F(32, 32, true);
        f.setFramebufferColor(r, g, b, 1);
        f.framebufferClear();
        return f;
    }
    function make() {
        shown = "nothing";
        var f = filled(0.8, 0.2, 0.4), other = filled(0.2, 0.8, 0.4);
        kept = f.framebufferTexture; object = f.framebufferObject; left = other.framebufferTexture;
        var two = kept > 0 && left > 0 && kept != left ? 2 : 0;
        f.framebufferTexture = -1;
        f.deleteFramebuffer();
        other.deleteFramebuffer();
        mc.getMainRenderTarget().bindWrite(true);
        return "MADE texture " + f.framebufferTexture + " object " + f.framebufferObject + " depth " + f.depthBuffer + ", " + two + " textures";
    }
    function pixel(id) {
        if (!G.glIsTexture(id)) return "gone";
        var before = G.glGetInteger(0x8069), b = Java.type("org.lwjgl.BufferUtils").createByteBuffer(32 * 32 * 4);
        G.glBindTexture(0x0DE1, id);
        var w = G.glGetTexLevelParameteri(0x0DE1, 0, 0x1000), h = G.glGetTexLevelParameteri(0x0DE1, 0, 0x1001);
        if (w == 32 && h == 32) G.glGetTexImage(0x0DE1, 0, 0x1908, 0x1401, b);
        G.glBindTexture(0x0DE1, before);
        if (w != 32 || h != 32) return "another texture " + w + "x" + h;
        var at = (16 * 32 + 16) * 4;
        return [0, 1, 2].map(function (i) { return b.get(at + i) & 255; }).join(" ");
    }
    function draw(gui) {
        if (kept <= 0 || !G.glIsTexture(kept)) return;
        var RC = Java.type("org.kylebeep.legacyconnector.v1_7_10.client.RenderContext"), L = Java.type("legacyconnector.v1_7_10.org.lwjgl.opengl.GL11");
        gui.flush();
        RC.beginGui(gui);
        try {
            [0x0B71, 0x0B44, 0x0B50, 0x0B60, 0x0BC0, 0x0BE2].forEach(function (c) { L.glDisable(c); });
            L.glEnable(0x0DE1);
            L.glBindTexture(0x0DE1, kept);
            L.glColor4f(1, 1, 1, 1);
            L.glBegin(7);
            L.glTexCoord2f(0, 1); L.glVertex3f(8, 8, 0);
            L.glTexCoord2f(0, 0); L.glVertex3f(8, 72, 0);
            L.glTexCoord2f(1, 0); L.glVertex3f(72, 72, 0);
            L.glTexCoord2f(1, 1); L.glVertex3f(72, 8, 0);
            L.glEnd();
        } finally {
            RC.end();
            gui.flush();
        }
        if (shown != "nothing") return;
        var target = mc.getMainRenderTarget(), scale = mc.getWindow().getGuiScale();
        var im = Java.type("net.minecraft.client.Screenshot").takeScreenshot(target);
        try {
            var c = im.getPixelRGBA((40 * scale) | 0, (40 * scale) | 0);
            shown = (c & 255) + " " + ((c >> 8) & 255) + " " + ((c >> 16) & 255);
        } finally { im.close(); }
        target.bindWrite(true);
    }
    Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Java.type("net.neoforged.bus.api.EventPriority").LOWEST, false,
            Java.type("net.neoforged.neoforge.client.event.RenderGuiEvent$Post").class, function (e) { try { draw(e.getGuiGraphics()); } catch (x) { trouble = " error " + x; } });
    return { make: make, read: function () {
        return "kept " + pixel(kept) + ", framebuffer " + (G3.glIsFramebuffer(object) ? "there" : "gone") + "; left " + (pixel(left) == "51 204 102" ? "there" : "gone") + "; on the screen " + shown + trouble;
    } };
})();
