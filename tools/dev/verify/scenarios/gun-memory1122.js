// Steps of the scenario gun-memory1122: what is alive in GL, and the program's memory, before and after a number of frames.
var GM = (function () {
    var G11 = Java.type("org.lwjgl.opengl.GL11"), G15 = Java.type("org.lwjgl.opengl.GL15"), G20 = Java.type("org.lwjgl.opengl.GL20"), G30 = Java.type("org.lwjgl.opengl.GL30"), G31 = Java.type("org.lwjgl.opengl.GL31");
    var Files = Java.type("java.nio.file.Files"), Path = Java.type("java.nio.file.Path"), left = 0, asked = 0, name = "", first = null, t0 = 0, done = {};
    function rss() {
        var p = Path.of("/proc/self/status");
        if (!Files.exists(p)) return -1;
        for (var l of Files.readAllLines(p)) if (l.startsWith("VmRSS")) return Math.round(parseInt(l.replace(/[^0-9]/g, "")) / 1024);
        return -1;
    }
    function look() {
        var r = { textures: 0, textureMB: 0, buffers: 0, bufferMB: 0, framebuffers: 0, renderbuffers: 0, arrays: 0, programs: 0, shaders: 0, last: 0 };
        var tex = G11.glGetInteger(0x8069), buf = G11.glGetInteger(0x8F36), rb = G11.glGetInteger(0x8CA7);
        // the driver gives the lowest free number: 4000 numbers without an object are the end
        for (var i = 1, empty = 0; empty < 4000; i++, empty++) {
            var any = false;
            if (G11.glIsTexture(i)) { any = true; r.textures++; G11.glGetError(); G11.glBindTexture(0x0DE1, i); if (G11.glGetError() == 0) r.textureMB += G11.glGetTexLevelParameteri(0x0DE1, 0, 0x1000) * G11.glGetTexLevelParameteri(0x0DE1, 0, 0x1001) * 4 / 1048576; }
            if (G15.glIsBuffer(i)) { any = true; r.buffers++; G15.glBindBuffer(0x8F36, i); r.bufferMB += G15.glGetBufferParameteri(0x8F36, 0x8764) / 1048576; }
            if (G30.glIsFramebuffer(i)) { any = true; r.framebuffers++; }
            if (G30.glIsRenderbuffer(i)) { any = true; r.renderbuffers++; }
            if (G30.glIsVertexArray(i)) { any = true; r.arrays++; }
            if (G20.glIsProgram(i)) { any = true; r.programs++; }
            if (G20.glIsShader(i)) { any = true; r.shaders++; }
            if (any) { empty = 0; r.last = i; }
        }
        G11.glBindTexture(0x0DE1, tex); G15.glBindBuffer(0x8F36, buf); G30.glBindRenderbuffer(0x8D41, rb);
        r.direct = 0; r.directMB = 0;
        for (var b of Java.type("java.lang.management.ManagementFactory").getPlatformMXBeans(Java.type("java.lang.management.BufferPoolMXBean").class)) if (b.getName() == "direct") { r.direct = Number(b.getCount()); r.directMB = Number(b.getMemoryUsed()) / 1048576; }
        r.otherJavaMB = Number(Java.type("java.lang.management.ManagementFactory").getMemoryMXBean().getNonHeapMemoryUsage().getCommitted()) / 1048576;
        r.heapMB = Number(Java.type("java.lang.management.ManagementFactory").getMemoryMXBean().getHeapMemoryUsage().getCommitted()) / 1048576;
        r.programMB = rss();
        return r;
    }
    function frame() {
        if (left <= 0) return;
        if (left == asked) { Java.type("java.lang.System").gc(); first = look(); t0 = Date.now(); }
        if (--left > 0) return;
        Java.type("java.lang.System").gc();
        var now = look(), out = [];
        for (var k in now) { var d = now[k] - first[k]; out.push(k + " " + (/MB/.test(k) ? now[k].toFixed(1) + " " + (d < 0 ? "" : "+") + d.toFixed(1) : now[k] + " " + (d < 0 ? "" : "+") + d)); }
        // steady: fewer new objects than one in ten frames, and less than 5 MB of them
        var objects = ["textures", "buffers", "framebuffers", "renderbuffers", "arrays", "programs", "shaders"].filter(function (k) { return now[k] - first[k] > asked / 10; });
        if (now.textureMB - first.textureMB > 5) objects.push("textureMB");
        if (now.bufferMB - first.bufferMB > 5) objects.push("bufferMB");
        done[name] = { told: asked + " frames in " + Math.round((Date.now() - t0) / 1000) + " s: " + out.join(", "), steady: objects.length ? "GROWS " + objects.join(" ") : "STEADY" };
    }
    Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Java.type("net.neoforged.bus.api.EventPriority").LOWEST, false,
            Java.type("net.neoforged.neoforge.client.event.RenderFrameEvent$Post").class, function (e) { try { frame(); } catch (x) { left = 0; done[name] = { told: "error " + x, steady: "error" }; } });
    return {
        start: function (n, frames) { name = n; left = asked = frames + 1; return "counting " + n; },
        // the framebuffer a mod finds as the game's
        main12: function () {
            var M = Java.type("legacyconnector.v1_12_2.net.minecraft.client.Minecraft").getMinecraft(), f = M.getFramebuffer(), g = mc.getMainRenderTarget();
            return "MAIN12 " + f.getClass().getSimpleName() + " same=" + (f === M.getFramebuffer()) + " numbers=" + (f.framebufferObject == g.frameBufferId && f.framebufferTexture == g.getColorTextureId() && f.framebufferWidth == g.viewWidth);
        },
        anew12: function () {
            var M = Java.type("legacyconnector.v1_12_2.net.minecraft.client.Minecraft").getMinecraft(), f = M.getFramebuffer(), g = mc.getMainRenderTarget();
            g.resize(g.width, g.height, false);
            g.bindWrite(true);
            return "ANEW12 same=" + (f === M.getFramebuffer()) + " numbers=" + (f.framebufferObject == g.frameBufferId && f.framebufferTexture == g.getColorTextureId());
        },
        // the same by a 1.7.10 mod, twice
        main7: function () {
            var C = Java.type("legacyconnector.v1_7_10.net.minecraft.client.Minecraft"), F = Java.type("legacyconnector.v1_7_10.net.minecraft.client.shader.Framebuffer"), M = C.getMinecraft(), g = mc.getMainRenderTarget();
            var f = new F(g.width, g.height, true);
            C.mcc$set$framebufferMc(M, f);
            var same = f === M.getFramebuffer(), numbers = f.framebufferObject == g.frameBufferId && f.framebufferTexture == g.getColorTextureId();
            var h = new F(g.width, g.height, true);
            C.mcc$set$framebufferMc(M, h);
            return "MAIN7 same=" + same + " numbers=" + numbers + " again=" + (h === M.getFramebuffer());
        },
        told: function (n) { return done[n] ? n + " " + done[n].told : "not yet"; },
        steady: function (n) { return done[n] ? n + " " + done[n].steady : "not yet"; }
    };
})();
