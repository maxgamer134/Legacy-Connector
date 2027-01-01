// Shared steps of the scenes waveb-tc-* (KyleBeep/Legacy-Connector#105): Traincraft 4.4.1 CE (1.7.10) as a player uses it. Ground is the flat world's own (y -60).
load(String(mc.gameDirectory.toPath().resolve("../../tools/dev/verify/scenarios/looks751.js").normalize().toAbsolutePath()));
var TC = (function () {
    var BIR = Java.type("net.minecraft.core.registries.BuiltInRegistries"), IS = Java.type("net.minecraft.world.item.ItemStack");
    var Sup = Java.type("java.util.function.Supplier"), BP = Java.type("net.minecraft.core.BlockPos"), AABB = Java.type("net.minecraft.world.phys.AABB");
    var LS = Java.type("legacyconnector.v1_7_10.net.minecraft.item.ItemStack");
    var EB = Java.type("org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge");
    var FD = Java.type("legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection");
    var Hand = Java.type("net.minecraft.world.InteractionHand").MAIN_HAND;
    var NS = null;
    function say(l) { log.info("TC " + l); }
    function srv(f) { return server.submit(new Sup({ get: function () { try { return f(server.getPlayerList().getPlayers().get(0)); } catch (e) { var m = "error " + e + " " + String(e.stack || "").slice(0, 300); say(m); return m; } } })).get(); }
    function ns() {
        if (NS) return NS;
        var it = BIR.ITEM.keySet().iterator();
        while (it.hasNext()) { var k = it.next(); if (/minecarttender$/i.test(String(k.getPath())) || /^minecartloco3$/i.test(String(k.getPath()))) { NS = String(k.getNamespace()); break; } }
        return NS;
    }
    function one(name) {
        var f = L751.stacks(ns()).filter(function (s) { return String(s.getHoverName().getString()).trim() === name; });
        return f.length ? f[0].copy() : null;
    }
    function van(id, n) { return new IS(BIR.ITEM.get(Java.type("net.minecraft.resources.ResourceLocation").parse(id)), n | 0); }
    /** Uses the item on the top of the block under x y z, looking along yaw. */
    function use(name, x, y, z, yaw) {
        var st = one(name);
        if (st === null) return "NOITEM " + name;
        return L751.use(st, x, y, z, yaw || 0);
    }
    function entities() {
        var out = [], it = server.overworld().getAllEntities().iterator();
        while (it.hasNext()) { var e = it.next(); if (String(BIR.ENTITY_TYPE.getKey(e.getType()).getNamespace()) !== "minecraft") out.push(e); }
        return out;
    }
    function legacy(e) { return EB.wrap(e); }
    function desc(e) { var l = legacy(e); return String(l.getClass().getSimpleName()) + " at " + e.getX().toFixed(2) + "," + e.getY().toFixed(2) + "," + e.getZ().toFixed(2); }
    function find(simple) { var f = entities().filter(function (e) { return String(legacy(e).getClass().getSimpleName()) === simple; }); return f.length ? f[f.length - 1] : null; }
    function clear(x1, z1, x2, z2) {
        var c = server.createCommandSourceStack().withSuppressedOutput();
        server.getCommands().performPrefixedCommand(c, "fill " + x1 + " -60 " + z1 + " " + x2 + " -55 " + z2 + " minecraft:air");
        server.getCommands().performPrefixedCommand(c, "fill " + x1 + " -61 " + z1 + " " + x2 + " -61 " + z2 + " minecraft:stone");
    }
    function rails(x1, z1, x2, z2, y) {
        var n = 0, water = 0;
        for (var x = x1; x <= x2; x++) for (var z = z1; z <= z2; z++) {
            var id = String(BIR.BLOCK.getKey(server.overworld().getBlockState(new BP(x | 0, y | 0, z | 0)).getBlock()));
            if (id.indexOf(ns() + ":") === 0) n++;
            if (id === "minecraft:water" || id === "minecraft:lava") water++;
        }
        return [n, water];
    }
    /** A straight line along +z of n "Straight (1x6)" pieces starting at x z. */
    function line(x, z, n) {
        return srv(function () {
            var r = [];
            for (var i = 0; i < n; i++) r.push(String(use("Straight (1x6)", x, -60, z + 6 * i, 0)).replace(/Block\{|\}.*$/g, ""));
            return "LINE " + rails(x, z, x, z + 6 * n - 1, -60)[0] + " OF " + 6 * n + " " + r.join(" ");
        });
    }
    function spawnOn(name, x, z, y) {
        return srv(function () {
            var before = entities().length, r = use(name, x, y === undefined ? -59 : y, z, 0);
            var all = entities();
            return "SPAWN " + name + " " + (all.length - before) + " " + r + (all.length > before ? " " + desc(all[all.length - 1]) : "");
        });
    }
    function inv(l) { var o = []; for (var i = 0; i < l.getSizeInventory(); i++) { var s = l.getStackInSlot(i); if (s != null) o.push(i + ":" + String(s.getDisplayName()) + "x" + s.stackSize); } return o.join(", "); }
    function fuel(simple, slotItems, fluidName) {
        return srv(function () {
            var e = find(simple); if (e === null) return "NOENT " + simple;
            var l = legacy(e), notes = [];
            slotItems.forEach(function (s) {
                var st = s[0].indexOf(":") > 0 ? van(s[0], s[1]) : one(s[0]);
                if (st === null) { notes.push("NOITEM " + s[0]); return; }
                var slot = s[2]; if (slot === undefined) slot = 0;
                var field = slot === "fuel" ? l.fuelSlot : slot === "water" ? l.waterSlot : slot;
                l.setInventorySlotContents(field, LS.mcc$wrap(st));
                notes.push(s[0] + "->" + field);
            });
            return "FUEL " + notes.join(" ") + " | " + inv(l);
        });
    }
    function state(simple) {
        return srv(function () {
            var e = find(simple); if (e === null) return "NOENT " + simple;
            var l = legacy(e), o = [desc(e)];
            try { o.push("fuel " + l.getFuel()); } catch (x) {}
            try { o.push("water " + l.getWater()); } catch (x) {}
            try { o.push("on " + l.isLocoTurnedOn()); } catch (x) {}
            try { o.push("inv " + inv(l)); } catch (x) {}
            try { o.push("color " + l.getColor()); } catch (x) {}
            o.push("riders " + e.getPassengers().size());
            return "STATE " + o.join(" | ");
        });
    }
    function turnOn(simple) { return srv(function () { var e = find(simple); if (e === null) return "NOENT"; legacy(e).setLocoTurnedOnFromPacket(true); return "ON " + legacy(e).isLocoTurnedOn(); }); }
    /** The player's right click on the entity with the stack in hand. */
    function click(simple, id) {
        return srv(function (p) {
            var e = find(simple); if (e === null) return "NOENT " + simple;
            p.teleportTo(e.getX() - 2.0, e.getY(), e.getZ());
            var st = id === null ? IS.EMPTY : (id.indexOf(":") > 0 ? van(id, 1) : one(id));
            p.setItemInHand(Hand, st);
            var r = p.interactOn(e, Hand);
            var near = rails((e.getX() - 4) | 0, (e.getZ() - 4) | 0, (e.getX() + 4) | 0, (e.getZ() + 4) | 0, -60);
            return "CLICK " + r + " riding " + (p.getVehicle() !== null) + " hand " + String(p.getItemInHand(Hand).getHoverName().getString()) + "x" + p.getItemInHand(Hand).getCount() + " fluidblocks " + near[1];
        });
    }
    function off() { return srv(function (p) { p.stopRiding(); p.setItemInHand(Hand, IS.EMPTY); return "OFF"; }); }
    function push(simple, vz) { return srv(function () { var e = find(simple); if (e === null) return "NOENT"; var l = legacy(e); l.motionZ = vz; return "PUSHED"; }); }
    function screenName() {
        var s = mc.screen; if (s === null) return "NONE";
        var l = null; try { l = s.legacy(); } catch (x) {}
        return l === null ? String(s.getClass().getSimpleName()) : String(l.getClass().getSimpleName());
    }
    /** Every rolling stock item of the mod placed on its own track one after the other and taken away again: which give no entity or throw. */
    function everyStock(from, count) {
        return srv(function () {
            var list = L751.stacks(ns()).filter(function (s) { return /minecart|loco|zepp/i.test(String(BIR.ITEM.getKey(s.getItem()).getPath())); });
            var bad = [], n = 0;
            list.slice(from, from + count).forEach(function (s) {
                var before = entities();
                var r = L751.use(s, 30, -59, 2, 0);
                var after = entities();
                if (after.length <= before.length) bad.push(String(s.getHoverName().getString()) + " " + r.slice(0, 40)); else { n++; for (var i = before.length; i < after.length; i++) after[i].discard(); }
            });
            say("STOCK " + from + ".." + (from + count) + " of " + list.length + " placed " + n + " failed " + bad.join("; "));
            return "STOCK " + n + " OF " + Math.min(count, Math.max(0, list.length - from)) + " total " + list.length + " failed " + bad.length;
        });
    }
    return { say: say, srv: srv, ns: ns, one: one, use: use, van: van, entities: entities, legacy: legacy, find: find, desc: desc, clear: clear, rails: rails, line: line, spawnOn: spawnOn,
        fuel: fuel, state: state, turnOn: turnOn, click: click, off: off, push: push, screenName: screenName, everyStock: everyStock, inv: inv };
})();
