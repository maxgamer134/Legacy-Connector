// Shared steps of the scenarios *-looks751 (KyleBeep/Legacy-Connector#751): the mod's items as its creative tabs list them, placed through the
// game's own use of an item, and what the screen shows. Loaded with: js load(String(mc.gameDirectory.toPath().resolve("../../tools/dev/verify/scenarios/looks751.js")...
var L751 = (function () {
    var BIR = Java.type("net.minecraft.core.registries.BuiltInRegistries"), IS = Java.type("net.minecraft.world.item.ItemStack");
    var Tabs = Java.type("net.minecraft.world.item.CreativeModeTabs"), Sup = Java.type("java.util.function.Supplier");
    var Hand = Java.type("net.minecraft.world.InteractionHand").MAIN_HAND, Dir = Java.type("net.minecraft.core.Direction");
    var BP = Java.type("net.minecraft.core.BlockPos"), Vec = Java.type("net.minecraft.world.phys.Vec3");
    var Hit = Java.type("net.minecraft.world.phys.BlockHitResult"), cache = {}, want = 0, kept = {}, model = 0;

    function onServer(f) {
        return server.submit(new Sup({ get: function () { try { return f(server.getPlayerList().getPlayers().get(0)); } catch (e) { return "error " + e; } } })).get();
    }
    function id(st) { return String(BIR.ITEM.getKey(st.getItem())); }
    /** Every different stack of the namespace in the creative tabs, in the tabs' order. */
    function stacks(ns) {
        if (cache[ns]) return cache[ns];
        Tabs.tryRebuildTabContents(mc.player.connection.enabledFeatures(), true, mc.level.registryAccess());
        var out = [], seen = new (Java.type("java.util.HashSet"))(), tabs = BIR.CREATIVE_MODE_TAB.iterator();
        while (tabs.hasNext()) {
            var it = tabs.next().getDisplayItems().iterator();
            while (it.hasNext()) {
                var st = it.next();
                if (id(st).indexOf(ns + ":") !== 0) continue;
                if (seen.add(id(st) + "|" + st.getComponentsPatch())) out.push(st);
            }
        }
        return cache[ns] = out;
    }
    function label(st) { return id(st) + "|" + st.getHoverName().getString(); }
    function find(ns, re) { return stacks(ns).filter(function (st) { return re.test(label(st)); }); }
    /** Fills the player's 36 slots with page n (from 0) of the namespace's items; or with the given stacks. */
    function fill(list, n) {
        var part = list.slice(n * 36, n * 36 + 36);
        want = part.length;
        return onServer(function (p) {
            p.getInventory().clearContent();
            for (var i = 0; i < part.length; i++) p.getInventory().setItem((i + 9) % 36 | 0, part[i].copy());
            p.inventoryMenu.broadcastChanges();
            return "PAGE " + n + " HAS " + part.length + " OF " + list.length;
        });
    }
    /** The server's side of a player's right click with the stack on the top of the block below x y z, looking along yaw. */
    function use(st, x, y, z, yaw) {
        return onServer(function (p) {
            var had = p.getItemInHand(Hand), s = st.copy(), below = new BP(x | 0, (y - 1) | 0, z | 0);
            p.setYRot(yaw || 0); p.setYHeadRot(yaw || 0);
            p.setItemInHand(Hand, s);
            var r = p.gameMode.useItemOn(p, p.serverLevel(), s, Hand, new Hit(new Vec(x + 0.5, y, z + 0.5), Dir.UP, below, false));
            p.setItemInHand(Hand, had);
            return String(r) + " " + p.serverLevel().getBlockState(new BP(x | 0, y | 0, z | 0));
        });
    }
    /** Uses the first item matching each pattern on a row of places; answers how many places hold a block afterwards, and what is missing. */
    function row(ns, patterns, x, y, z, dx, yaw) {
        var bad = [], n = 0;
        patterns.forEach(function (re, i) {
            var f = find(ns, re), at = x + i * dx;
            if (!f.length) { bad.push("no item " + re); return; }
            var r = use(f[0], at, y, z, yaw);
            if (/minecraft:air|^error/.test(r)) bad.push(label(f[0]) + " -> " + r); else n++;
        });
        return "PLACED " + n + " OF " + patterns.length + (bad.length ? " NOT " + bad.join("; ") : "");
    }
    /** How many of the namespace's items have a quad with the missing texture. A lookup, not a picture: the pictures decide. */
    // the grey concrete is what the layer draws for a block without a usable model: such a cube is no picture of the item either (a facade of gray concrete is)
    function missing(ns) {
        var bad = [], own = 0, all = stacks(ns), rnd = Java.type("net.minecraft.util.RandomSource").create(1);
        all.forEach(function (st) {
            var m = mc.getItemRenderer().getModel(st, mc.level, mc.player, 0);
            if (m.isCustomRenderer()) { own++; return; }
            var faces = [null, Dir.UP, Dir.DOWN, Dir.NORTH, Dir.SOUTH, Dir.EAST, Dir.WEST], hit = false, grey = false;
            faces.forEach(function (d) {
                var q = m.getQuads(null, d, rnd).iterator();
                while (q.hasNext()) {
                    var n = String(q.next().getSprite().contents().name());
                    if (n === "minecraft:missingno") hit = true;
                    if (n === "minecraft:block/gray_concrete") grey = true;
                }
            });
            if (hit || grey && !/gray concrete/i.test(label(st))) bad.push(label(st));
        });
        return "MISSING " + bad.length + " OF " + all.length + " (own renderer " + own + ") " + bad.slice(0, 12).join("; ");
    }
    /** The mean colour of a part of the game's screen, in window pixels: "r,g,b". */
    function pixels(x, y, w, h) {
        var img = Java.type("net.minecraft.client.Screenshot").takeScreenshot(mc.getMainRenderTarget()), r = 0, g = 0, b = 0;
        for (var i = 0; i < w; i++) for (var j = 0; j < h; j++) {
            var c = img.getPixelRGBA((x + i) | 0, (y + j) | 0);
            r += c & 255; g += (c >> 8) & 255; b += (c >> 16) & 255;
        }
        img.close();
        var n = w * h;
        return [Math.round(r / n), Math.round(g / n), Math.round(b / n)];
    }
    /** A colour word for a mean colour, so an expect can ask for "RED". */
    function hue(c) {
        var r = c[0], g = c[1], b = c[2], name = "OTHER";
        if (r > 1.6 * g && r > 1.6 * b) name = "RED";
        else if (b > 1.4 * r && b > 1.2 * g) name = "BLUE";
        else if (g > 1.4 * r && g > 1.4 * b) name = "GREEN";
        return name + " " + c.join(",");
    }
    /** The mods are there and none of them failed: a scene without its mod must not get as far as its first picture. */
    function loaded(ids) {
        var A = Java.type("org.kylebeep.legacyconnector.api.LegacyApi"), bad = ids.filter(function (i) { return !A.isLoaded(i); });
        return "LOADED " + (ids.length - bad.length) + " OF " + ids.length + (bad.length ? " NOT " + bad.join(", ") : "");
    }
    /** The purple of the missing texture, in any light: no green, as much red as blue. */
    function purple(c) { return c[0] > 50 && Math.abs(c[0] - c[2]) <= 3 && c[1] <= c[0] * 0.05; }
    /** What a w x h part of a picture holds: EMPTY (all in the slot's grey), MISSING (purple and black by turns) or DRAWN. at(x, y) answers [r, g, b]. */
    function part(at, x, y, w, h) {
        var other = 0, pink = 0, black = 0, n = w * h;
        for (var i = 0; i < w; i++) for (var j = 0; j < h; j++) {
            var c = at(x + i, y + j);
            if (Math.abs(c[0] - 139) > 6 || Math.abs(c[1] - 139) > 6 || Math.abs(c[2] - 139) > 6) other++;
            if (purple(c)) pink++; else if (c[0] < 12 && c[1] < 12 && c[2] < 12) black++;
        }
        return other < n * 0.02 ? "EMPTY" : pink > n * 0.12 && black > n * 0.12 ? "MISSING" : "DRAWN";
    }
    function picture(f) {
        var img = Java.type("net.minecraft.client.Screenshot").takeScreenshot(mc.getMainRenderTarget());
        try {
            return f(function (x, y) { var c = img.getPixelRGBA(x | 0, y | 0); return [c & 255, (c >> 8) & 255, (c >> 16) & 255]; }, img.getWidth(), img.getHeight());
        } finally { img.close(); }
    }
    /** The 36 slots of the open inventory, read from the screen: "DRAWN n OF n" when every item of the last fill is there and drawn. */
    function drawn() {
        var s = mc.screen;
        if (s === null || String(s.getClass().getName()).indexOf("InventoryScreen") < 0 || String(s.getClass().getName()).indexOf("Creative") >= 0) return "NO INVENTORY " + s;
        var g = mc.getWindow().getGuiScale();
        return picture(function (at) {
            var ok = 0, bad = [], slots = s.getMenu().slots;
            for (var i = 9; i < 45; i++) {
                var slot = slots.get(i | 0);
                if (slot.getItem().isEmpty()) continue;
                var is = part(at, (s.getGuiLeft() + slot.x) * g, (s.getGuiTop() + slot.y) * g, 16 * g, 16 * g);
                if (is === "DRAWN") ok++; else bad.push(is + " " + label(slot.getItem()));
            }
            return "DRAWN " + ok + " OF " + want + (ok === want && want > 0 ? " ALL" : " NOT " + bad.join("; "));
        });
    }
    /**
     * How much of the whole screen has the missing texture's purple, counted as points of an 854 x 480 window whatever the size is: a mod's own magenta
     * block then stays under the same limit in a large picture.
     */
    function pink() {
        return picture(function (at, w, h) { var n = 0; for (var x = 0; x < w; x++) for (var y = 0; y < h; y++) if (purple(at(x, y))) n++; return "PURPLE " + Math.round(n * 854 * 480 / (w * h)); });
    }
    /** How many pixels of the whole screen are strongly red, and how many strongly blue (the sky's blue is not). */
    function strong() {
        return picture(function (at, w, h) {
            var r = 0, b = 0;
            for (var x = 0; x < w; x++) for (var y = 0; y < h; y++) {
                var c = at(x, y);
                if (c[0] > 60 && c[0] > 2 * c[1] && c[0] > 2 * c[2]) r++;
                if (c[2] > 60 && c[2] > 2 * c[0] && c[2] > 2 * c[1]) b++;
            }
            return "RED " + r + " BLUE " + b;
        });
    }
    /** Keeps the screen under a name, for changed(name). */
    function keep(name) {
        return kept[name] = picture(function (at, w, h) { var a = []; for (var y = 0; y < h; y += 2) for (var x = 0; x < w; x += 2) a.push(at(x, y)); return a; }), "KEPT " + name;
    }
    /** How much of the screen, in percent, differs from the kept one: "CHANGED 12". */
    function changed(name) {
        return picture(function (at, w, h) {
            // "items", "items-0", "painted-items" ... is the open inventory: only its window (176 x 166), the world behind it has other blocks by then
            var a = kept[name], n = 0, i = 0, all = 0, s = /(^|-)items/.test(name) ? mc.getWindow().getGuiScale() : 0;
            for (var y = 0; y < h; y += 2) for (var x = 0; x < w; x += 2) {
                var c = at(x, y), o = a[i++];
                if (s && (Math.abs(x - w / 2) > 88 * s || Math.abs(y - h / 2) > 83 * s)) continue;
                all++;
                if (Math.abs(c[0] - o[0]) + Math.abs(c[1] - o[1]) + Math.abs(c[2] - o[2]) > 30) n++;
            }
            return "CHANGED " + Math.ceil(100 * n / all);
        });
    }
    function models() { return Java.type("java.lang.System").identityHashCode(mc.getModelManager().getMissingModel()); }
    /** Before the resources are loaded again; reloaded() then answers RELOADED only once other models are in place. */
    function mark() { model = models(); return "MARKED"; }
    function reloaded() { return mc.getOverlay() !== null ? "loading" : models() === model ? "old models" : "RELOADED"; }
    function field(o, names) {
        for (var c = o.getClass(); c !== null; c = c.getSuperclass()) {
            var fs = c.getDeclaredFields();
            for (var i = 0; i < fs.length; i++) if (names.indexOf(String(fs[i].getName())) >= 0) { fs[i].setAccessible(true); return fs[i].get(o); }
        }
        return null;
    }
    return { onServer: onServer, stacks: stacks, find: find, label: label, fill: fill, use: use, row: row, missing: missing, pixels: pixels, hue: hue,
        loaded: loaded, part: part, purple: purple, drawn: drawn, picture: picture, pink: pink, strong: strong, keep: keep, changed: changed, mark: mark, reloaded: reloaded,
        field: field, forget: function () { cache = {}; } };
})();
