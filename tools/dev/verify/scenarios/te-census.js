// Census of a faked day (scenes te-big*): the same questions to every installed mod on every day, so that two days can be compared line by line.
// What a mob's and a block entity's renderer draws (textures, number of corners, place on the sheet), what 24 mobs of a kind wear when they spawn, every item's
// name, tooltip and picture, the title's line, the chat, and what the mods' own date classes say. Written to build/ci-client/census-<name>.txt.
var CE = (function () {
    var Mc = "net.minecraft.", T = function (n) { return Java.type(Mc + n); };
    var BIR = T("core.registries.BuiltInRegistries"), BP = T("core.BlockPos"), Crc = Java.type("java.util.zip.CRC32"), Files = Java.type("java.nio.file.Files");
    var out = [], state = "not started", own = /^(minecraft|neoforge|legacyconnector.*|c|forge)$/;
    function line() { out.push(Array.prototype.join.call(arguments, "\t").replace(/\n/g, "\\n")); }
    function why(e) { var s = String(e && e.getClass ? e.getClass().getSimpleName() + ": " + e.getMessage() : e); return s.replace(/\s+/g, " ").substring(0, 160); }

    /** A place to draw into that keeps, per render type, how much was drawn and where on the sheet. */
    function Draws() {
        var kinds = {}, order = [];
        var Src = Java.type("net.minecraft.client.renderer.MultiBufferSource"), BBB = Java.type("com.mojang.blaze3d.vertex.ByteBufferBuilder"), BB = Java.type("com.mojang.blaze3d.vertex.BufferBuilder");
        this.source = new Src({ getBuffer: function (rt) {
            var k = String(rt), tex = k.match(/[a-z0-9_.-]+:(?:textures\/|dynamic\/)?[A-Za-z0-9_\/.-]+\.png|[a-z0-9_.-]+:dynamic\/[A-Za-z0-9_\/.-]+/), name = k.replace(/^RenderType\[/, "").replace(/[:,].*$/, "");
            k = name + " " + (tex ? tex[0] : "-");
            if (!kinds[k]) { var bytes = new BBB(4096); kinds[k] = { bytes: bytes, b: new BB(bytes, rt.mode(), rt.format()), stride: rt.format().getVertexSize() }; order.push(k); }
            return kinds[k].b;
        } });
        this.end = function () {
            var r = order.map(function (k) {
                var q = kinds[k], m = null, s;
                try {
                    m = q.b.build();
                    if (m === null) s = k + " 0";
                    else { var c = new Crc(); c.update(m.vertexBuffer()); s = k + " " + m.drawState().vertexCount() + " #" + java.lang.Long.toHexString(c.getValue()); }
                } catch (e) { s = k + " " + why(e); }
                if (m !== null) m.close();
                q.bytes.close();
                return s;
            });
            return r.sort().join(" ; ") || "nothing";
        };
    }
    function Pose() { return new (Java.type("com.mojang.blaze3d.vertex.PoseStack"))(); }
    function id(reg, x) { return String(reg.getKey(x)); }
    function foreign(reg) { var a = []; reg.forEach(function (x) { if (!own.test(String(reg.getKey(x).getNamespace()))) a.push(x); }); a.sort(function (x, y) { var p = id(reg, x), q = id(reg, y); return p < q ? -1 : p > q ? 1 : 0; }); return a; }

    /** f over every entry of list on the given thread (client or server), a slice of time each turn, so that the game goes on between. */
    function over(name, side, list, f) {
        var i = 0;
        while (i < list.length) {
            state = name + " " + i + " of " + list.length;
            side(function () {
                var end = java.lang.System.nanoTime() + 400e6;
                while (i < list.length && java.lang.System.nanoTime() < end) { var x = list[i++]; try { f(x); } catch (e) { line(name + "-ERROR", String(x), why(e)); } }
            });
        }
    }
    function onClient(f) { mc.executeBlocking(function () { f(); }); }
    function onServer(f) { server.executeBlocking(function () { f(); }); }

    function wears(e) {
        var a = [], S = T("world.entity.EquipmentSlot").values();
        for (var i = 0; i < S.length; i++) { var st = e.getItemBySlot(S[i]); if (!st.isEmpty()) a.push(S[i].getName() + "=" + id(BIR.ITEM, st.getItem())); }
        return a.join(",") || "-";
    }
    function spawns(t) {
        var l = server.overworld(), all = {}, Mob = T("world.entity.Mob"), at = new BP(0, 149, 4), same = {};
        for (var i = 0; i < 24; i++) {
            var e = t.create(l);
            if (e === null || !(e instanceof Mob)) return;
            e.moveTo(0.5, 149, 4.5, 180, 0);
            e.finalizeSpawn(l, l.getCurrentDifficultyAt(at), T("world.entity.MobSpawnType").SPAWN_EGG, null);
            var k = wears(e); all[k] = (all[k] || 0) + 1;
            e.discard();
        }
        line("WEARS", id(BIR.ENTITY_TYPE, t), Object.keys(all).sort().map(function (k) { return k + ":" + all[k]; }).join(" "));
    }
    function entity(t) {
        var e = t.create(mc.level), n = id(BIR.ENTITY_TYPE, t);
        if (e === null) return;
        e.moveTo(0.5, 149, 4.5, 180, 0);
        e.setId(77);
        var r = mc.getEntityRenderDispatcher().getRenderer(e), tex = "-";
        if (r === null) { line("MOB", n, "no renderer"); return; }
        try { tex = String(r.getTextureLocation(e)); } catch (x) { tex = why(x); }
        var d = new Draws(), err = "";
        try { r.render(e, 180, 0, Pose(), d.source, 15728880); } catch (x) { err = " ERROR " + why(x); }
        line("MOB", n, r.getClass().getName(), tex, d.end() + err);
    }
    function blockEntity(b) {
        var s = b.defaultBlockState();
        if (!s.hasBlockEntity()) return;
        var be = b.newBlockEntity(new BP(0, 149, 4), s);
        if (be === null) return;
        be.setLevel(mc.level);
        var r = mc.getBlockEntityRenderDispatcher().getRenderer(be);
        if (r === null) return;
        var d = new Draws(), err = "";
        try { r.render(be, 0, Pose(), d.source, 15728880, 655360); } catch (x) { err = " ERROR " + why(x); }
        line("TILE", id(BIR.BLOCK, b), r.getClass().getName(), d.end() + err);
    }
    function item(it) {
        var st = it.getDefaultInstance(), n = id(BIR.ITEM, it), tip;
        try { tip = []; st.getTooltipLines(T("world.item.Item").TooltipContext.of(mc.level), mc.player, T("world.item.TooltipFlag").NORMAL).forEach(function (c) { tip.push(String(c.getString())); }); tip = tip.join(" | "); } catch (x) { tip = why(x); }
        var d = new Draws(), err = "";
        try { mc.getItemRenderer().renderStatic(st, T("world.item.ItemDisplayContext").GUI, 15728880, 655360, Pose(), d.source, mc.level, 0); } catch (x) { err = " ERROR " + why(x); }
        line("ITEM", n, String(st.getHoverName().getString()), tip, d.end() + err);
    }
    /** What a class with dates says: its own flags, and the answers of its questions without arguments. */
    function dates(row) {
        var M = Java.type("java.lang.reflect.Modifier"), a = [], c;
        try { c = Java.type("java.lang.Class").forName(row[1], true, Java.type("org.kylebeep.legacyconnector.v1_12_2.Platform1122").class.getClassLoader()); } catch (e) { line("DATE", row[0], row[1], "absent " + why(e)); return; }
        var fs, ms;
        try { fs = c.getDeclaredFields(); ms = c.getDeclaredMethods(); } catch (e) { line("DATE", row[0], row[1], why(e)); return; }
        var wanted = function (t) { return String(t.getName()) === "boolean" || t.isEnum() || String(t.getName()) === "java.lang.Boolean"; };
        for (var i = 0; i < fs.length; i++) if (M.isStatic(fs[i].getModifiers()) && wanted(fs[i].getType()) && !fs[i].isEnumConstant()) try { fs[i].setAccessible(true); a.push(fs[i].getName() + "=" + fs[i].get(null)); } catch (e) { a.push(fs[i].getName() + "?" + why(e)); }
        for (i = 0; i < ms.length; i++) if (M.isStatic(ms[i].getModifiers()) && ms[i].getParameterCount() === 0 && wanted(ms[i].getReturnType()) && /^(is|get|current|in|are|has|check|april|hallo|christ|spook|winter|event)/i.test(String(ms[i].getName()))) try { ms[i].setAccessible(true); a.push(ms[i].getName() + "()=" + ms[i].invoke(null)); } catch (e) { a.push(ms[i].getName() + "()?" + why(e.getCause && e.getCause() || e)); }
        line("DATE", row[0], row[1], a.sort().join(" "));
    }
    function write(name) {
        var p = mc.gameDirectory.toPath().resolve("../../build/ci-client").normalize().toAbsolutePath();
        Files.createDirectories(p);
        Files.write(p.resolve("census-" + name + ".txt"), new (Java.type("java.lang.String"))(out.join("\n") + "\n").getBytes("UTF-8"));
    }
    /** Starts the census in the background; done() says how far it is. rows: the date classes of the mods of this Minecraft version. */
    function start(name, rows) {
        if (state !== "not started") return "already " + state;
        state = "starting";
        new (Java.type("java.lang.Thread"))(function () {
            try {
                line("DAY", String(Java.type("java.time.LocalDateTime").now()));
                onClient(function () { var s = mc.getSplashManager().getSplash(); line("SPLASH", s === null ? "-" : String(R.field(s, "splash"))); });
                over("DATE", onClient, rows, dates);
                over("WEARS", onServer, foreign(BIR.ENTITY_TYPE), spawns);
                over("MOB", onClient, foreign(BIR.ENTITY_TYPE), entity);
                over("TILE", onClient, foreign(BIR.BLOCK), blockEntity);
                over("ITEM", onClient, foreign(BIR.ITEM), item);
                write(name);
                var n = {}; out.forEach(function (l) { var k = l.split("\t")[0]; n[k] = (n[k] || 0) + 1; });
                state = "DONE " + Object.keys(n).sort().map(function (k) { return k + " " + n[k]; }).join(", ");
            } catch (e) { try { write(name); } catch (x) { } state = "FAILED in " + state + " " + why(e); }
        }, "census").start();
        return "started";
    }
    function find(re) { return "FOUND " + out.filter(function (l) { return re.test(l); }).map(function (l) { return l.replace(/\t/g, " ~ ").substring(0, 300); }).slice(0, 12).join(" || "); }
    return { start: start, done: function () { return "CENSUS " + state; }, find: find, dates: dates, lines: function () { return out; } };
})();
