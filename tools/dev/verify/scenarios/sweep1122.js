// Shared steps of the scenarios sweep1122-*: every block of some mods is placed by the player and opened with an empty hand, every other item is used in the air
// and on a block, as a player would do it one after the other. What happened stands in the log ([SWEEP] ...), the screens in one picture.
// Loaded with: js load(String(mc.gameDirectory.toPath().resolve("../../tools/dev/verify/scenarios/sweep1122.js")...
var SW = (function () {
    var BP = Java.type("net.minecraft.core.BlockPos"), BIR = Java.type("net.minecraft.core.registries.BuiltInRegistries"), Vec3 = Java.type("net.minecraft.world.phys.Vec3");
    var Hit = Java.type("net.minecraft.world.phys.BlockHitResult"), Dir = Java.type("net.minecraft.core.Direction"), Hand = Java.type("net.minecraft.world.InteractionHand");
    var Stack = Java.type("net.minecraft.world.item.ItemStack"), Blocks = Java.type("net.minecraft.world.level.block.Blocks"), BlockItem = Java.type("net.minecraft.world.item.BlockItem");
    var Image = Java.type("com.mojang.blaze3d.platform.NativeImage"), Shot = Java.type("net.minecraft.client.Screenshot"), AABB = Java.type("net.minecraft.world.phys.AABB");
    var FLOOR = 199, AT = new BP(0, FLOOR + 1, 2), W = 320, H = 180, ACROSS = 6;
    var tasks = [], now = null, tick = 0, done = null, placed = 0, blocks = 0, items = 0, missing = [], screens = [], pictures = [], failures = [], file = "";

    function say(s) { log.info("[SWEEP] " + s); }
    function serverPlayer() { return server.getPlayerList().getPlayers().get(0); }
    function onServer(f) { server.execute(function () { try { f(serverPlayer()); } catch (e) { fail("server " + e); } }); }
    function fail(what) { failures.push((now ? now.id : "?") + " " + what); say("FAILED " + (now ? now.id : "?") + " " + what); }
    /** Grass under the place itself, for plants. */
    function floor(x, y, z) { return y > 0 ? Blocks.AIR : x == 0 && z == 2 ? Blocks.GRASS_BLOCK : Blocks.STONE; }
    /** The place as it was before: a stone floor under air, the player in front of the middle, nothing else about. */
    function reset(p) {
        var l = server.overworld();

        if (p.isPassenger()) p.stopRiding();
        p.closeContainer();
        for (var x = -3; x <= 3; x++) for (var z = -3; z <= 5; z++) for (var y = 0; y < 5; y++) {
            var b = new BP(x, FLOOR + y, z), want = floor(x, y, z).defaultBlockState();
            if (l.getBlockState(b) != want) l.setBlock(b, want, 2 | 16);
        }
        var gone = [];
        l.getEntitiesOfClass(Java.type("net.minecraft.world.entity.Entity").class, new AABB(-40, FLOOR - 30, -40, 40, FLOOR + 40, 40)).forEach(function (e) { if (!(e instanceof Java.type("net.minecraft.world.entity.player.Player"))) gone.push(e); });
        gone.forEach(function (e) { e.discard(); });
        p.removeAllEffects();
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20);
        p.getInventory().clearContent();
        p.teleportTo(l, 0.5, FLOOR + 1.0, 0.5, 0, 35);
    }
    function hold(p, id) { p.getInventory().setItem(Java.type('net.minecraft.world.entity.player.Inventory').class.getField('selected').getInt(p.getInventory()), id == null ? Stack.EMPTY : new Stack(BIR.ITEM.get(id))); }
    function top(b) { return new Hit(Vec3.atCenterOf(b).add(0, 0.5, 0), Dir.UP, b, false); }
    function front(b) { return new Hit(Vec3.atCenterOf(b).add(0, 0, -0.5), Dir.NORTH, b, false); }
    function screen() {
        var s = mc.screen;
        if (s == null) return null;
        var g = s.legacy ? s.legacy() : null;
        return String((g || s).getClass().getName());
    }
    /** Notes the open screen with a small picture and closes it. */
    function look() {
        var s = screen();
        if (s == null || s.indexOf("ChatScreen") >= 0) return false;
        screens.push(now.id + " " + s);
        say("SCREEN " + now.id + " " + s);
        try {
            var im = Shot.takeScreenshot(mc.getMainRenderTarget()), small = new Image(W, H, false);
            im.resizeSubRectTo(0, 0, im.getWidth(), im.getHeight(), small);
            im.close();
            pictures.push(small);
        } catch (e) { fail("picture " + e); }
        if (mc.player.containerMenu !== mc.player.inventoryMenu) mc.player.closeContainer();
        mc.setScreen(null);
        return true;
    }
    var STEPS = {
        block: {
            1: function () { onServer(function (p) { reset(p); hold(p, now.key); }); },
            5: function () { mc.gameMode.useItemOn(mc.player, Hand.MAIN_HAND, top(new BP(0, FLOOR, 2))); },
            9: function () { onServer(function (p) {
                var l = p.serverLevel(), n = 0;
                for (var x = -3; x <= 3; x++) for (var z = -3; z <= 5; z++) for (var y = 0; y < 5; y++) if (!l.getBlockState(new BP(x, FLOOR + y, z)).is(floor(x, y, z))) n++;
                if (n > 0) placed++; else { missing.push(now.id); say("NOT PLACED " + now.id); }
                hold(p, null);
            }); look(); },
            12: function () { mc.gameMode.useItemOn(mc.player, Hand.MAIN_HAND, front(AT)); },
            20: function () { look(); },
            21: function () { onServer(function (p) { p.gameMode.destroyBlock(AT); }); },
            23: true
        },
        item: {
            1: function () { onServer(function (p) { reset(p); hold(p, now.key); }); },
            5: function () { mc.gameMode.useItem(mc.player, Hand.MAIN_HAND); },
            13: function () { look(); if (mc.player.isUsingItem()) mc.gameMode.releaseUsingItem(mc.player); },
            15: function () { onServer(function (p) { hold(p, now.key); }); },
            18: function () { mc.gameMode.useItemOn(mc.player, Hand.MAIN_HAND, top(new BP(0, FLOOR, 2))); },
            26: function () { look(); },
            27: true
        }
    };
    function sheet() {
        if (!pictures.length) return;
        var rows = Math.ceil(pictures.length / ACROSS), out = new Image(W * ACROSS, H * rows, true);
        for (var i = 0; i < pictures.length; i++) { pictures[i].copyRect(out, 0, 0, (i % ACROSS) * W, Math.floor(i / ACROSS) * H, W, H, false, false); pictures[i].close(); }
        out.writeToFile(mc.gameDirectory.toPath().resolve("control").resolve("out").resolve(file + ".png"));
        out.close();
    }
    function onTick() {
        if (done != null || !tasks) return;
        if (now == null) {
            now = tasks.shift();
            tick = 0;
            if (now == null) {
                try { sheet(); } catch (e) { say("no sheet: " + e); }
                done = "DONE blocks " + placed + " of " + blocks + ", items " + items + ", screens " + screens.length + ", failures " + failures.length;
                say(done);
                return;
            }
            say(now.kind + " " + now.id);
        }
        var step = STEPS[now.kind][++tick];
        if (step === true) { now = null; return; }
        if (!step) return;
        try { step(); } catch (e) { fail(String(e)); if (e.printStackTrace) e.printStackTrace(); }
    }
    /** Starts with the mods' ids; skip: a regular expression of ids left out (what ends the world or the game). */
    function start(name, mods, skip) {
        file = name;
        mc.options.pauseOnLostFocus = false;
        BIR.ITEM.keySet().stream().sorted().forEach(function (key) {
            if (mods.indexOf(String(key.getNamespace())) < 0 || skip && skip.test(String(key))) return;
            var block = BIR.ITEM.get(key) instanceof BlockItem;
            if (block) blocks++; else items++;
            tasks.push({ kind: block ? "block" : "item", id: String(key), key: key });
        });
        var Tick = Java.type("net.neoforged.neoforge.client.event.ClientTickEvent$Post"), Consumer = Java.type("java.util.function.Consumer");
        Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Java.type("net.neoforged.bus.api.EventPriority").NORMAL, false, Tick.class, new Consumer({ accept: onTick }));
        return "STARTED " + blocks + " blocks " + items + " items";
    }
    return { start: start, state: function () { return done || "AT " + (now ? now.id : "-") + ", " + tasks.length + " left"; }, screens: function () { return screens.join("\n"); }, missing: function () { return "MISSING " + missing.length + " " + missing.join(" "); }, failures: function () { return "FAILURES " + failures.length + " " + failures.slice(0, 20).join(" | "); } };
})();
