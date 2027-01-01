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
    /** The saved values that say how a mob looks. */
    function looks(e) {
        var t = new (T("nbt.CompoundTag"))(), a = [];
        try { e.saveWithoutId(t); } catch (x) { return ""; }
        t.getAllKeys().forEach(function (k) { if (/variant|skin|texture|costume|holiday|christmas|hallo|season|special/i.test(String(k))) a.push(k + "=" + t.get(k)); });
        return a.length ? "{" + a.sort().join(",") + "}" : "";
    }
    /** What can be made: result and number of ways, per kind of recipe. */
    function recipes() {
        var n = {};
        server.getRecipeManager().getRecipes().forEach(function (h) {
            var r = h.value(), st; try { st = r.getResultItem(server.registryAccess()); } catch (e) { st = null; }
            var k = String(BIR.RECIPE_TYPE.getKey(r.getType())) + "\t" + (st === null || st.isEmpty() ? "-" : id(BIR.ITEM, st.getItem()) + " x" + st.getCount());
            n[k] = (n[k] || 0) + 1;
        });
        Object.keys(n).sort().forEach(function (k) { line("RECIPE", k, n[k]); });
    }
    /** What n mobs of a kind drop when the player kills them. */
    function drops(kind) {
        var n = 60, l = server.overworld(), t = BIR.ENTITY_TYPE.get(T("resources.ResourceLocation").parse("minecraft:" + kind)), box = new (T("world.phys.AABB"))(-12, 140, -12, 13, 170, 13), all = {};
        onServer(function () {
            var p = server.getPlayerList().getPlayers().get(0), I = T("world.entity.item.ItemEntity").class;
            l.getEntitiesOfClass(I, box).forEach(function (e) { e.discard(); });
            for (var i = 0; i < n; i++) { var e = t.create(l); e.moveTo(4.5, 149, 4.5, 0, 0); l.addFreshEntity(e); e.hurt(l.damageSources().playerAttack(p), 100000); }
        });
        java.lang.Thread.sleep(1500);
        onServer(function () {
            l.getEntitiesOfClass(T("world.entity.Entity").class, box).forEach(function (e) {
                if (e instanceof T("world.entity.player.Player")) return;
                var k = e.getItem && String(e.getType()).indexOf("item") >= 0 ? id(BIR.ITEM, e.getItem().getItem()) : "mob " + id(BIR.ENTITY_TYPE, e.getType());
                all[k] = (all[k] || 0) + (e.getItem && e.getItem().getCount ? e.getItem().getCount() : 1);
                e.discard();
            });
        });
        line("DROPS", kind, Object.keys(all).sort().map(function (k) { return k + ":" + all[k]; }).join(" "));
    }
    /** A closed tunnel at y 40 with one lamp, so that every light level from 14 down has a place. */
    function tunnel() {
        var l = server.overworld(), B = T("world.level.block.Blocks");
        for (var x = -1; x <= 22; x++) for (var y = 38; y <= 43; y++) for (var z = -2; z <= 2; z++) {
            var wall = x < 0 || x > 21 || y < 40 || y > 42 || z < -1 || z > 1;
            l.setBlockAndUpdate(new BP(x, y, z), (wall ? y === 39 ? B.GRASS_BLOCK : B.STONE : B.AIR).defaultBlockState());
        }
        l.setBlockAndUpdate(new BP(0, 41, 0), B.SEA_LANTERN.defaultBlockState());
    }
    /** How often of 60 questions a mob may spawn by itself at some light levels of the tunnel, and on the platform under the sky. */
    function rules(t) {
        var l = server.overworld(), P = T("world.entity.SpawnPlacements"), N = T("world.entity.MobSpawnType").NATURAL, a = [];
        if (String(t.getCategory()) === "MISC") return;
        [[2, 40], [9, 40], [11, 40], [20, 40]].forEach(function (q) {
            var b = new BP(q[0], q[1], 0), n = 0;
            for (var i = 0; i < 60; i++) if (P.checkSpawnRules(t, l, N, b, l.getRandom())) n++;
            a.push("light " + l.getMaxLocalRawBrightness(b) + ":" + n);
        });
        var b = new BP(6, 149, 6), n = 0;
        for (var i = 0; i < 60; i++) if (P.checkSpawnRules(t, l, N, b, l.getRandom())) n++;
        line("RULE", id(BIR.ENTITY_TYPE, t), a.join(" ") + " sky:" + n);
    }
    function spawns(t) {
        var l = server.overworld(), all = {}, Mob = T("world.entity.Mob"), at = new BP(0, 149, 4), same = {};
        for (var i = 0; i < 24; i++) {
            var e = t.create(l);
            if (e === null || !(e instanceof Mob)) return;
            e.moveTo(0.5, 149, 4.5, 180, 0);
            e.finalizeSpawn(l, l.getCurrentDifficultyAt(at), T("world.entity.MobSpawnType").SPAWN_EGG, null);
            var k = wears(e) + looks(e); all[k] = (all[k] || 0) + 1;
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
    function write(name, lines) {
        var p = mc.gameDirectory.toPath().resolve("../../build/ci-client").normalize().toAbsolutePath();
        Files.createDirectories(p);
        Files.write(p.resolve("census-" + name + ".txt"), new (Java.type("java.lang.String"))((lines || out).join("\n") + "\n").getBytes("UTF-8"));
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
                state = "RECIPE"; onServer(recipes);
                onServer(tunnel); java.lang.Thread.sleep(3000);
                over("RULE", onServer, foreign(BIR.ENTITY_TYPE), rules);
                ["zombie", "skeleton", "creeper", "spider", "enderman", "witch", "pig", "cow", "sheep", "chicken"].forEach(function (k) { state = "DROPS " + k; drops(k); });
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
    /** Compares with the census of an ordinary day (a file beside the scenes); the changed mobs, blocks and items become pages for show(). */
    var pages = [], changes = [];
    function changed(file) {
        var old = {}, key = function (r) { return /^(RECIPE|DATE)$/.test(r[0]) ? r.slice(0, 3).join("\t") : r.slice(0, 2).join("\t"); }, by = { MOB: [], TILE: [], ITEM: [] };
        var path = mc.gameDirectory.toPath().resolve("../../tools/dev/verify/scenarios/" + file).normalize().toAbsolutePath();
        String(new (Java.type("java.lang.String"))(Files.readAllBytes(path), "UTF-8")).split("\n").forEach(function (l) { if (l) old[key(l.split("\t"))] = l; });
        changes = [];
        out.forEach(function (l) {
            var r = l.split("\t"), o = old[key(r)], plain = function (x) { return String(x).replace(/ #[0-9a-f]+/g, ""); };
            if (o === l || r[0] === "DAY") return;
            if (r[0] === "MOB" && o !== undefined && plain(o) === plain(l)) return; // legs and wings move: only other textures or parts count
            if (r[0] === "RULE" || r[0] === "WEARS" || r[0] === "DROPS") { changes.push(l); return; } // chance plays in these: they are read, not counted
            changes.push(l);
            if (by[r[0]]) by[r[0]].push(r[1]);
        });
        pages = [];
        [["MOB", 4], ["TILE", 6], ["ITEM", 21]].forEach(function (k) { for (var i = 0; i < by[k[0]].length; i += k[1]) pages.push([k[0], by[k[0]].slice(i, i + k[1])]); });
        write(file.replace(/^te-ordinary-|\.txt$/g, "") + "-changes", changes);
        return "CHANGED mobs " + by.MOB.length + ", blocks " + by.TILE.length + ", items " + by.ITEM.length + ", pages " + pages.length;
    }
    function rl(n) { return T("resources.ResourceLocation").parse(n); }
    /** Puts page n of the changed things in front of the player, who stands at 0 149 0 and looks south. */
    function show(n) {
        if (n >= pages.length) return "PAGE " + n + " none";
        var pg = pages[n], B = T("world.level.block.Blocks"), r = "PAGE " + n + " " + pg[0] + " " + pg[1].join(" ");
        onServer(function () {
            var l = server.overworld(), box = new (T("world.phys.AABB"))(-16, 130, -16, 17, 180, 17);
            l.getEntitiesOfClass(T("world.entity.Entity").class, box).forEach(function (e) { if (!(e instanceof T("world.entity.player.Player"))) e.discard(); });
            for (var x = -12; x <= 12; x++) for (var y = 148; y <= 158; y++) for (var z = -6; z <= 12; z++) l.setBlockAndUpdate(new BP(x, y, z), (y === 148 || z === 11 ? B.STONE : B.AIR).defaultBlockState());
            pg[1].forEach(function (name, i) {
                try {
                    if (pg[0] === "MOB") {
                        var e = BIR.ENTITY_TYPE.get(rl(name)).create(l);
                        e.moveTo(5.25 - 3.5 * i, 149, 5.5, 180, 0);
                        if (e.setNoAi) { e.setNoAi(true); e.setPersistenceRequired(); e.yHeadRot = 180; e.yBodyRot = 180; }
                        e.setInvulnerable(true); e.setNoGravity(true);
                        l.addFreshEntity(e);
                    } else if (pg[0] === "TILE") {
                        l.setBlockAndUpdate(new BP(5 - 2 * i, 149, 4), B.STONE.defaultBlockState());
                        l.setBlockAndUpdate(new BP(5 - 2 * i, 150, 4), BIR.BLOCK.get(rl(name)).defaultBlockState());
                    } else {
                        var at = new BP(3 - i % 7, 152 - Math.floor(i / 7), 4);
                        l.setBlockAndUpdate(at.south(), B.STONE.defaultBlockState());
                        var f = new (T("world.entity.decoration.ItemFrame"))(l, at, T("core.Direction").NORTH);
                        f.setItem(BIR.ITEM.get(rl(name)).getDefaultInstance(), false); f.setInvisible(true); l.addFreshEntity(f);
                    }
                } catch (e) { r += " [" + name + " " + why(e) + "]"; }
            });
        });
        return r;
    }
    function find(re) { return "FOUND " + out.filter(function (l) { return re.test(l); }).map(function (l) { return l.replace(/\t/g, " ~ ").substring(0, 300); }).slice(0, 12).join(" || "); }
    return { start: start, changed: changed, show: show, pages: function () { return pages; }, done: function () { return "CENSUS " + state; }, find: find, dates: dates, lines: function () { return out; } };
})();
