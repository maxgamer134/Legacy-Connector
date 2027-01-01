// Two battery boxes, a motor with a frame on it, and a barrel of a mod for the version after, where the day stands still.
var D = {};
D.BP = Java.type("net.minecraft.core.BlockPos");
D.TB = Java.type("org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge");
D.OS = Java.type("legacyconnector.v1_7_10.net.minecraft.item.ItemStack");
D.OW = Java.type("legacyconnector.v1_7_10.net.minecraft.world.World");
D.NS = Java.type("net.minecraft.world.item.ItemStack");
D.Files = Java.type("java.nio.file.Files");
D.Integer = Java.type("java.lang.Integer").TYPE;
D.file = function () { return server.getWorldPath(Java.type("net.minecraft.world.level.storage.LevelResource").ROOT).resolve("stopped-day.txt"); };
D.run = function (on, f) {
    var o = "not run";
    on.executeBlocking(function () { try { o = String(f()); } catch (e) { o = "error " + e; } });
    log.info("DAY " + o);
    return o;
};
D.on = function (f) { return D.run(server, function () { return f(server.overworld(), server.getPlayerList().getPlayers().get(0)); }); };
D.field = function (t, n) {
    for (var c = t.getClass(); c != null; c = c.getSuperclass()) {
        try { var f = c.getDeclaredField(n); f.setAccessible(true); return f.get(t); } catch (e) { /* the superclass has it */ }
    }
    return "no " + n;
};
D.tile = function (w, x) { var e = w.getBlockEntity(new D.BP(x, 149, 6)); return e == null ? null : D.TB.viewOf(e); };
D.machine = function (w) { return D.tile(w, 0).getClass().getClassLoader().loadClass("com.eloraam.redpower.RedPowerMachine"); };
// the box at -4 stands alone, the one at 1 beside the motor at 0
D.battery = function (full) {
    return D.on(function (w) {
        [-4, 1].forEach(function (x) { D.field(D.tile(w, x), "contents")[1] = full ? new D.OS(D.machine(w).getField("itemBatteryPowered").get(null), 1, 1) : null; });
        return full ? "FILLING" : "ALONE";
    });
};
D.held = function (w) { return [-4, 1].map(function (x) { return Number(D.field(D.tile(w, x), "Storage")); }); };
D.volts = function (w) { return [-4, 1, 0].map(function (x) { return Number(D.field(D.field(D.tile(w, x), "cond"), "Vcap")).toFixed(1); }); };
D.clock = function (w) { return Number(Java.type("org.kylebeep.legacyconnector.v1_6_4.bridge.OldClock").of(D.OW.mcc$wrap(w))); };
D.say = function (w) { return "holds " + D.held(w).join(" / ") + " volts " + D.volts(w).join(" / ") + " motor " + D.field(D.tile(w, 0), "Charged") + " day " + w.getDayTime() + " clock ahead " + (D.clock(w) - Number(w.getDayTime())); };
D.full = function () { return D.on(function (w) { var h = D.held(w); return "FULL " + (h[0] > 900 && h[1] > 700) + " " + D.say(w); }); };
D.keep = function () { return D.on(function (w) { D.Files.writeString(D.file(), D.held(w).join(" ")); return "KEPT " + D.say(w); }); };
// neither emptied nor filled from nothing: without the running clock it goes either way, by how the current ran when the day stopped
D.same = function () {
    return D.on(function (w) {
        var was = String(D.Files.readString(D.file())).trim().split(" ").map(Number), now = D.held(w);
        return "SAME " + (was[0] > 0 && was[1] > 0 && Math.abs(now[0] - was[0]) <= 50 && Math.abs(now[1] - was[1]) <= 50) + " was " + was.join(" / ") + " " + D.say(w);
    });
};
// what the sky of both sides shows, and the clock of both sides
D.sides = function () {
    var there = 0, sky = 0;
    mc.executeBlocking(function () { sky = Number(mc.level.getDayTime()); there = D.clock(mc.level) - sky; });
    return D.on(function (w) { var day = Number(w.getDayTime()), here = D.clock(w) - day; return "SIDES " + (Math.abs(here - there) <= 25 && sky == day) + " server " + here + " client " + there + " day " + day + " / " + sky; });
};
D.renderer = function (name, meta) {
    return D.run(mc, function () {
        var m = D.machine(mc.level), id = Java.type("legacyconnector.v1_7_10.net.minecraft.block.Block").getIdFromBlock(m.getField(name).get(null));
        var r = m.getClassLoader().loadClass("com.eloraam.redpower.core.RenderLib").getMethod("getRenderer", D.Integer, D.Integer).invoke(null, id, meta);
        return "RENDERER " + name + " " + (r == null ? "none" : r.getClass().getSimpleName());
    });
};
// the barrel: two clicks within ten ticks put in all the player has of the thing, one click only what is in the hand
D.click = function (w, p, at, stack) {
    var hand = Java.type("net.minecraft.world.InteractionHand").MAIN_HAND;
    p.setItemInHand(hand, stack);
    var hit = new (Java.type("net.minecraft.world.phys.BlockHitResult"))(Java.type("net.minecraft.world.phys.Vec3").atCenterOf(at).add(0, 0, -0.5), Java.type("net.minecraft.core.Direction").NORTH, at, false);
    return String(p.gameMode.useItemOn(p, w, p.getItemInHand(hand), hand, hit));
};
D.stack = function (n) { return new D.NS(Java.type("net.minecraft.world.item.Items").APPLE, n); };
D.barrel = function () {
    return D.on(function (w, p) {
        var items = Java.type("net.minecraft.core.registries.BuiltInRegistries").ITEM, loader = null;
        items.forEach(function (i) {
            if (loader != null || String(items.getKey(i).getNamespace()) != "factorization") return;
            var old = Java.type("org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge").legacyItemOf(new D.NS(i));
            if (old != null && /^factorization\./.test(String(old.getClass().getName()))) loader = old.getClass().getClassLoader();
        });
        if (loader == null) return "BARREL no mod";
        var registry = loader.loadClass("factorization.common.Core").getField("registry").get(null);
        var did = D.click(w, p, new D.BP(4, 149, 7), D.OS.mcc$toModern(registry.getClass().getField("barrel_item").get(registry).copy()));
        var t = D.tile(w, 4);
        return "BARREL " + (t == null ? "none " + did + " " + w.getBlockState(new D.BP(4, 149, 6)) : t.getClass().getSimpleName());
    });
};
D.put = function () {
    return D.on(function (w, p) {
        p.getInventory().setItem(5, D.stack(7));
        var did = D.click(w, p, new D.BP(4, 149, 6), D.stack(16));
        return "BARREL HOLDS " + D.tile(w, 4).getItemCount() + " pocket " + p.getInventory().getItem(5).getCount() + " " + did;
    });
};
D.ready = "ready";
