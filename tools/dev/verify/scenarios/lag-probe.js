// What a client and its server do in a stretch of play: frames and their hitches, where the samples of both threads are (the layer's own code, a mod's, the
// game's), exceptions thrown, memory asked for, and what stays behind (OpenGL objects, heap, particles). It names no mod; a scenario loads it, calls
// LAG.begin(name), plays, calls LAG.end() and reads LAG.page(0), LAG.page(1)... Samples are counts of a Flight Recorder recording made in the game itself.
var LAG = (function () {
    var J = Java.type, Sys = J('java.lang.System'), Files = J('java.nio.file.Files'), Dur = J('java.time.Duration'), Longs = J('long[]');
    var GL = J('org.lwjgl.opengl.GL11C'), GL15 = J('org.lwjgl.opengl.GL15C'), GL30 = J('org.lwjgl.opengl.GL30C'), GL20 = J('org.lwjgl.opengl.GL20C');
    var bus = J('net.neoforged.neoforge.common.NeoForge').EVENT_BUS, MAX = 200000;
    var track = function (cls) {
        var t = { at: new Longs(MAX), n: 0 };
        bus.addListener(J(cls).class, function (e) { if (t.n < MAX) { t.at[t.n] = Sys.nanoTime(); t.n = t.n + 1; } });
        return t;
    };
    var frames = track('net.neoforged.neoforge.client.event.RenderFrameEvent$Pre'), ticks = track('net.neoforged.neoforge.event.tick.ServerTickEvent$Pre');
    var Stats = J('org.kylebeep.legacyconnector.v1_7_10.client.DrawStats'), rec = null, name = '', from = null, pages = [], ready = true, query = 0, faces = 0;
    var GAME = /^(net\.minecraft|com\.mojang|net\.neoforged|org\.lwjgl|java|javax|jdk|sun|com\.sun|it\.unimi|com\.google|org\.joml|org\.spongepowered|io\.netty|org\.apache|org\.slf4j|com\.llamalad7|cpw\.mods\.(modlauncher|bootstraplauncher|cl|jarhandling))\./;
    var SCRIPT = /(^|\.)(nashorn|rhino|mozilla\.javascript)\./;
    var kind = function (c, m) {
        if (SCRIPT.test(c)) return 'script';
        if (/^(org\.kylebeep\.|legacyconnector\.)/.test(c) || m.indexOf('legacyconnector') >= 0) return 'layer';
        return GAME.test(c) ? 'game' : 'mod';
    };
    var brief = function (c, m) { var p = c.split('.'); return p[p.length - 1] + '.' + m; };
    var add = function (o, k, n) { o[k] = (o[k] || 0) + n; };
    var top = function (o, n) { return Object.keys(o).sort(function (a, b) { return o[b] - o[a]; }).slice(0, n).map(function (k) { return o[k] + ' ' + k; }).join(' | '); };
    var spans = function (t, a, b) {
        var d = [];
        for (var i = a + 1; i < b; i++) d.push((t.at[i] - t.at[i - 1]) / 1e6);
        d.sort(function (x, y) { return x - y; });
        var q = function (p) { return d.length ? d[Math.min(d.length - 1, Math.floor(d.length * p))].toFixed(1) : '-'; };
        return { n: d.length, text: d.length + ' median ' + q(0.5) + ' p95 ' + q(0.95) + ' p99 ' + q(0.99) + ' max ' + q(0.99999) + ' ms', median: d.length ? d[Math.floor(d.length / 2)] : 0 };
    };
    var say = function (title, text) { do { pages.push('LAG ' + name + ' ' + title + ': ' + text.substring(0, 1800)); text = text.substring(1800); } while (text.length); };
    // one stack from the innermost frame outwards: the first of the layer's methods, the first of a mod's, and all of the layer's
    var look = function (stack) {
        var fs = stack.getFrames(), r = { leaf: '', layer: '', mod: '', owner: 'game', all: [], mods: [] }, seen = {};
        for (var i = 0; i < fs.size(); i++) {
            var me = fs.get(i).getMethod(), c = String(me.getType().getName()), m = String(me.getName()), k = kind(c, m), s = brief(c, m);
            if (i == 0) r.leaf = s;
            if (k == 'game') continue;
            if (r.owner == 'game') r.owner = k;
            if (k == 'layer' && !r.layer) r.layer = s;
            if (k == 'mod' && !r.mod) r.mod = s;
            if (!seen[s]) { seen[s] = 1; if (k == 'layer') r.all.push(s); else if (k == 'mod') r.mods.push(s); }
        }
        return r;
    };
    var summary = function (file, was, f1, t1, drawn) {
        var F = spans(frames, was.f, f1), T = spans(ticks, was.t, t1), th = {}, ex = {}, alloc = {}, exN = 0, allocAll = 0, slow = [], hitch = {};
        for (var i = was.f + 1; i < f1; i++) if (frames.at[i] - frames.at[i - 1] > Math.max(3 * F.median, 100) * 1e6) slow.push([was.wall + (frames.at[i - 1] - was.nano) / 1e6, was.wall + (frames.at[i] - was.nano) / 1e6]);
        var rf = new (J('jdk.jfr.consumer.RecordingFile'))(file);
        while (rf.hasMoreEvents()) {
            var e = rf.readEvent(), type = String(e.getEventType().getName()), st = e.getStackTrace();
            if (st == null) continue;
            if (type == 'jdk.ExecutionSample' || type == 'jdk.NativeMethodSample') {
                var who = e.getThread('sampledThread'), tn = who == null ? '' : String(who.getJavaName()), nat = type == 'jdk.NativeMethodSample';
                if (tn != 'Render thread' && tn != 'Server thread') continue;
                var s = look(st);
                if (nat && /(glfw|park|wait|sleep|poll|JNI\.invokeP?V)/i.test(s.leaf)) continue;
                var o = th[tn] || (th[tn] = { n: 0, nat: 0, owner: {}, leaf: {}, layer: {}, mod: {}, path: {}, incl: {}, mods: {} });
                o.n++; if (nat) o.nat++;
                add(o.owner, s.owner, 1); add(o.leaf, s.leaf, 1);
                if (s.layer) { add(o.layer, s.layer, 1); add(o.path, s.leaf + ' < ' + s.layer + ' < ' + s.mod, 1); }
                if (s.mod) add(o.mod, s.mod, 1);
                s.all.forEach(function (x) { add(o.incl, x, 1); }); s.mods.forEach(function (x) { add(o.mods, x, 1); });
                if (tn == 'Render thread') { var at = e.getStartTime().toEpochMilli(); for (var h = 0; h < slow.length; h++) if (at >= slow[h][0] && at <= slow[h][1]) { add(hitch, s.leaf + ' < ' + (s.layer || '-') + ' < ' + (s.mod || '-'), 1); break; } }
            } else if (type == 'jdk.JavaExceptionThrow') {
                var x = look(st); exN++; add(ex, e.getClass('thrownClass').getName() + ' ' + (x.layer || x.leaf) + ' < ' + x.mod, 1);
            } else if (type == 'jdk.ObjectAllocationSample') {
                var w = e.getLong('weight') / 1048576, a = look(st); allocAll += w; add(alloc, e.getClass('objectClass').getName() + ' ' + (a.layer || a.leaf) + ' < ' + a.mod, w);
            }
        }
        rf.close();
        say('time', 'frames ' + F.text + ' | server ticks ' + T.text + ' | hitches ' + slow.length + ' ' + slow.slice(0, 12).map(function (h) { return Math.round(h[1] - h[0]); }).join(','));
        say('drawn', drawn);
        ['Render thread', 'Server thread'].forEach(function (tn) {
            var o = th[tn]; if (!o) { say(tn, 'no samples'); return; }
            say(tn, o.n + ' samples, ' + o.nat + ' in native code; innermost that is not the game: ' + top(o.owner, 4));
            say(tn + ' leaf', top(o.leaf, 16)); say(tn + ' layer, innermost', top(o.layer, 20)); say(tn + ' layer, anywhere', top(o.incl, 24));
            say(tn + ' mod, innermost', top(o.mod, 14)); say(tn + ' mod, anywhere', top(o.mods, 20)); say(tn + ' paths', top(o.path, 16));
        });
        if (slow.length) say('in the hitches', top(hitch, 16));
        say('exceptions', exN + ' | ' + top(ex, 10));
        Object.keys(alloc).forEach(function (k) { alloc[k] = Math.round(alloc[k]); });
        say('memory asked for', Math.round(allocAll) + ' MB | ' + top(alloc, 12));
    };
    return {
        begin: function (n) {
            name = n; pages = [];
            rec = new (J('jdk.jfr.Recording'))();
            ['jdk.ExecutionSample', 'jdk.NativeMethodSample'].forEach(function (x) { rec.enable(x).withPeriod(Dur.ofMillis(10)); });
            rec.enable('jdk.ObjectAllocationSample').withStackTrace().with('throttle', '300/s');
            rec.enable('jdk.JavaExceptionThrow').withStackTrace();
            rec.start(); mc.executeBlocking(function () { Stats.startView(); query = GL15.glGenQueries(); GL15.glBeginQuery(0x8C87, query); }); // GL_PRIMITIVES_GENERATED
            from = { f: frames.n, t: ticks.n, wall: Sys.currentTimeMillis(), nano: Sys.nanoTime() };
            return 'begun ' + n;
        },
        end: function () {
            var f1 = frames.n, t1 = ticks.n, file = Files.createTempFile('lag', '.jfr'), drawn = '', was = from;
            mc.executeBlocking(function () { drawn = String(Stats.endView(name)); GL15.glEndQuery(0x8C87); faces = GL15.glGetQueryObjecti(query, 0x8866) / Math.max(1, frames.n - was.f); GL15.glDeleteQueries(query); drawn = faces.toFixed(0) + ' triangles a frame; ' + drawn; });
            rec.stop(); rec.dump(file); rec.close(); ready = false;
            var run = new (J('java.lang.Thread'))(function () {
                try { summary(file, was, f1, t1, drawn); } catch (e) { pages.push('LAG ' + name + ' error ' + e + ' ' + (e.stack || '')); }
                Files.deleteIfExists(file); ready = true;
            }, 'lag-probe');
            run.setDaemon(true); run.start(); return 'ended ' + name;
        },
        ready: function () { return 'ready ' + ready + ' pages ' + pages.length; },
        page: function (i) { return i < pages.length ? pages[i] : 'LAG no more'; },
        frames: frames, spans: spans, triangles: function () { return faces; },
        // what stays behind: every OpenGL object there is, and the heap after a collection
        left: function (n) {
            var r = '';
            mc.executeBlocking(function () {
                var count = function (is) { var k = 0, miss = 0, last = 0; for (var i = 1; i < 400000 && miss < 4000; i++) if (is(i)) { k++; miss = 0; last = i; } else miss++; return k + ' (highest ' + last + ')'; };
                r = 'textures ' + count(function (i) { return GL.glIsTexture(i); }) + ' buffers ' + count(function (i) { return GL15.glIsBuffer(i); }) + ' framebuffers ' + count(function (i) { return GL30.glIsFramebuffer(i); })
                    + ' renderbuffers ' + count(function (i) { return GL30.glIsRenderbuffer(i); }) + ' vertex arrays ' + count(function (i) { return GL30.glIsVertexArray(i); }) + ' programs ' + count(function (i) { return GL20.glIsProgram(i); })
                    + ' particles ' + mc.particleEngine.countParticles() + ' entities ' + mc.level.getEntityCount();
            });
            Sys.gc(); J('java.lang.Thread').sleep(500); Sys.gc();
            var M = J('java.lang.management.ManagementFactory'), d = [];
            M.getPlatformMXBeans(J('java.lang.management.BufferPoolMXBean').class).forEach(function (b) { d.push(b.getName() + ' ' + b.getCount() + ' ' + Math.round(b.getMemoryUsed() / 1048576) + ' MB'); });
            return 'LEFT ' + n + ': ' + r + ' heap ' + Math.round(M.getMemoryMXBean().getHeapMemoryUsage().getUsed() / 1048576) + ' MB classes ' + M.getClassLoadingMXBean().getLoadedClassCount() + ' | ' + d.join(', ');
        }
    };
})();
