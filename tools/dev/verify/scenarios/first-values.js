// Steps of the scenario first-values: old GLSL programs that read a colour, a texture coordinate or a light the draw has not given per vertex. GL gives every vertex
// its current one then. "new" draws as a 1.16.5 mod does, through the game's uploader with positions alone; "old" as a 1.7.10 mod does on a screen, where
// the corners carry no light. Each program shows what it read as its colour, one tile for each.
var FV = (function () {
    var LP = Java.type("org.kylebeep.legacyconnector.core.glsl.LegacyPrograms"), RS = Java.type("com.mojang.blaze3d.systems.RenderSystem");
    var programs = null, out = "not run", asked = false, frames = 0;
    function program(read, through) {
        var ids = [[35633, "varying vec3 seen; void main() { gl_Position = ftransform(); seen = " + read + "; }"],
            [35632, "varying vec3 seen; void main() { gl_FragColor = vec4(seen, 1.0); }"]].map(function (s) {
            var id = LP.createShader(s[0]); LP.shaderSource(id, s[1]); LP.compileShader(id); return id;
        }), p = LP.createProgram();
        ids.forEach(function (i) { LP.attach(p, i); });
        LP.link(p);
        if (through) LP.drawsThroughBufferUploader(p);
        return p;
    }
    var READS = [["colour", "gl_Color.rgb"], ["texture", "vec3(gl_MultiTexCoord0.xy, 0.0)"], ["light", "vec3(gl_MultiTexCoord1.xy / 240.0, 0.0)"]];
    function drawNew(w, h) {
        var view = RS.getModelViewStack(), Fixed = Java.type("org.kylebeep.legacyconnector.v1_16_5.migrate.GlFixed1165"), T = Java.type("com.mojang.blaze3d.vertex.Tesselator");
        RS.backupProjectionMatrix();
        RS.setProjectionMatrix(new (Java.type("org.joml.Matrix4f"))(), Java.type("com.mojang.blaze3d.vertex.VertexSorting").ORTHOGRAPHIC_Z);
        view.pushMatrix(); view.identity(); RS.applyModelViewMatrix();
        RS.disableCull(); RS.disableDepthTest(); RS.disableBlend();
        try {
            RS.setShaderColor(0.2, 0.6, 0.4, 1);
            Fixed.multiTexCoord2f(0x84C0, 0.25, 0.75);
            Fixed.multiTexCoord2f(0x84C2, 120, 60);
            programs.fresh.forEach(function (p, i) {
                LP.use(p);
                var a = (8 + i * 40) / w * 2 - 1, b = 8 / h * 2 - 1, c = a + 64 / w, d = b + 64 / h;
                var q = T.getInstance().begin(Java.type("com.mojang.blaze3d.vertex.VertexFormat$Mode").QUADS, Java.type("com.mojang.blaze3d.vertex.DefaultVertexFormat").POSITION);
                q.addVertex(a, b, 0); q.addVertex(c, b, 0); q.addVertex(c, d, 0); q.addVertex(a, d, 0);
                Java.type("com.mojang.blaze3d.vertex.BufferUploader").drawWithShader(q.buildOrThrow());
            });
        } finally {
            LP.use(0);
            RS.setShaderColor(1, 1, 1, 1);
            view.popMatrix(); RS.applyModelViewMatrix(); RS.restoreProjectionMatrix();
            RS.enableCull(); RS.enableDepthTest();
        }
    }
    var told = "";
    // the vertex formats a program was drawn with so far, and the light the layer keeps
    function formats(p) {
        try {
            var all = LP.class.getDeclaredField("PROGRAMS");
            all.setAccessible(true);
            var it = all.get(null).get(Java.type("java.lang.Integer").valueOf(p)), f = it.getClass().getDeclaredField("instances");
            f.setAccessible(true);
            return String(f.get(it).keySet());
        } catch (e) { return "unknown " + e; }
    }
    function light(H) { return H.lastBrightnessX + "/" + H.lastBrightnessY + " unit " + H.lightmapTexUnit; }
    // the light's tile once more, and the light set back only when everything is drawn
    function drawLate(gui) {
        var RC = Java.type("org.kylebeep.legacyconnector.v1_7_10.client.RenderContext"), G = Java.type("legacyconnector.v1_7_10.org.lwjgl.opengl.GL11");
        var H = Java.type("legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper"), x = H.lastBrightnessX, y = H.lastBrightnessY;
        gui.flush();
        RC.beginGui(gui);
        try {
            [0x0B71, 0x0B44, 0x0B50, 0x0B60, 0x0BC0, 0x0BE2].forEach(function (c) { G.glDisable(c); });
            G.glEnable(0x0DE1);
            H.setLightmapTextureCoords(H.lightmapTexUnit, 120, 60);
            LP.use(programs.old[2]);
            G.glBegin(7);
            G.glVertex3f(128, 60, 0); G.glVertex3f(128, 92, 0); G.glVertex3f(160, 92, 0); G.glVertex3f(160, 60, 0);
            G.glEnd();
            gui.flush();
            told += ", late " + light(H);
        } finally {
            LP.use(0);
            RC.end();
            gui.flush();
            H.setLightmapTextureCoords(H.lightmapTexUnit, x, y);
        }
    }
    function drawOld(gui) {
        var RC = Java.type("org.kylebeep.legacyconnector.v1_7_10.client.RenderContext"), G = Java.type("legacyconnector.v1_7_10.org.lwjgl.opengl.GL11");
        var H = Java.type("legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper"), x = H.lastBrightnessX, y = H.lastBrightnessY;
        gui.flush();
        RC.beginGui(gui);
        try {
            [0x0B71, 0x0B44, 0x0B50, 0x0B60, 0x0BC0, 0x0BE2].forEach(function (c) { G.glDisable(c); });
            G.glEnable(0x0DE1);
            H.setLightmapTextureCoords(H.lightmapTexUnit, 120, 60);
            programs.old.forEach(function (p, i) {
                LP.use(p);
                G.glColor4f(0.2, 0.6, 0.4, 1);
                G.glTexCoord2f(0.25, 0.75);
                G.glBegin(7);
                var a = 8 + i * 40, b = 60;
                G.glVertex3f(a, b, 0); G.glVertex3f(a, b + 32, 0); G.glVertex3f(a + 32, b + 32, 0); G.glVertex3f(a + 32, b, 0);
                G.glEnd();
            });
            told = "light before " + light(H);
            LP.use(0);
            told += ", after " + light(H) + ", drawn as " + formats(programs.old[2]);
            G.glColor4f(1, 1, 1, 1);
        } finally {
            LP.use(0);
            H.setLightmapTextureCoords(H.lightmapTexUnit, x, y);
            RC.end();
            gui.flush();
        }
    }
    function step(gui) {
        try {
            if (!programs) programs = {
                fresh: READS.map(function (r) { return program(r[1], true); }),
                old: READS.map(function (r) { return program(r[1], false); })
            };
            var ready = programs.fresh.concat(programs.old).every(function (p) { LP.use(p); return LP.currentUsable() != null; });
            LP.use(0);
            if (!ready) { if (++frames > 200) out = "programs not usable: " + LP.programLog(programs.fresh[0]); return; }
            var target = mc.getMainRenderTarget(), w = target.width, h = target.height, scale = mc.getWindow().getGuiScale();
            gui.flush();
            drawNew(w, h);
            drawOld(gui);
            drawLate(gui);
            target.bindWrite(true);
            var im = Java.type("net.minecraft.client.Screenshot").takeScreenshot(target);
            var say = function (x, y) { var c = im.getPixelRGBA(x | 0, y | 0); return (c & 255) + " " + ((c >> 8) & 255) + " " + ((c >> 16) & 255); };
            try {
                out = ["new", "old"].map(function (kind, k) {
                    return kind + " " + READS.map(function (r, i) { return r[0] + " " + (k ? say((24 + i * 40) * scale, 76 * scale) : say(24 + i * 40, h - 25)); }).join(", ");
                }).join("; ");
                told += ", late tile " + say(144 * scale, 76 * scale);
                var dir = mc.gameDirectory.toPath().resolve("control/out");
                if (Java.type("java.nio.file.Files").isDirectory(dir)) im.writeToFile(dir.resolve("first-values.png"));
            } finally { im.close(); }
        } catch (e) { LP.use(0); out = "error " + e; }
    }
    Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Java.type("net.neoforged.bus.api.EventPriority").LOWEST, false,
            Java.type("net.neoforged.neoforge.client.event.RenderGuiEvent$Post").class, function (e) { if (asked && out == "not run") step(e.getGuiGraphics()); });
    return { told: function () { return "TOLD " + told; }, read: function () { asked = true; return out; }, again: function () { out = "not run"; asked = false; return "again"; } };
})();
