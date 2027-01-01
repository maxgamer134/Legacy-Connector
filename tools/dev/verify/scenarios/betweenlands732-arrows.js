// #732: the mod's own arrows (ordinary and chiromaw barbs) dropped onto several surfaces, watched every tick on the server and the client.
// One ARROW line per arrow and tick (every tick for the first 40, then every tenth and each change of inGround): where it is, what the shim holds
// about the block it stuck in, and what is there now. A "reset" is inGround going from true to false while the arrow lives: the fault to look for.
var BL732 = (function () {
    var Run = Java.type("java.lang.Runnable"), Pos = Java.type("net.minecraft.core.BlockPos"), R = Java.type("net.minecraft.core.registries.BuiltInRegistries");
    var States = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122"), Bridge = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122");
    var Consumer = Java.type("java.util.function.Consumer"), Priority = Java.type("net.neoforged.bus.api.EventPriority"), Bus = Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS;
    var SURFACES = ["stone", "grass", "water", "ice", "snowblock", "snow1", "snow4", "blackice", "swampwater", "mud", "peat", "blsnow", "blsnow4"];
    var arrows = [], self = {}, ticks = 0, on = false;
    function field(o, name) {
        for (var c = o.getClass(); c != null; c = c.getSuperclass()) {
            try { var f = c.getDeclaredField(name); f.setAccessible(true); return f.get(o); } catch (e) { if (("" + e).indexOf("NoSuchField") < 0) return "?" + e; }
        }
        return "?";
    }
    function at(l, x, y, z) {
        var st = l.getBlockState(new Pos(x, y, z)), a = States.toLegacy(st), b = States.toLegacy(st);
        var s = ("" + st).replace("Block{", "").replace("}", "");
        return s + " meta=" + a.getBlock().getMetaFromState(a) + "/" + b.getBlock().getMetaFromState(b) + (a.getBlock() === b.getBlock() ? "" : " BLOCKS-DIFFER");
    }
    function line(side, a, l, e) {
        var p = e.position(), m = e.getDeltaMovement(), lg = side == "S" ? a.legacy : Bridge.wrap(e);
        var ig = "" + field(lg, "inGround"), x = field(lg, "xTile"), y = field(lg, "yTile"), z = field(lg, "zTile");
        var block = field(lg, "inTile");
        var out = side + " " + a.surface + "/" + a.type + " t=" + ticks + " inGround=" + ig + " ticksInGround=" + field(lg, "ticksInGround") + " ticksInAir=" + field(lg, "ticksInAir")
            + " pos=" + p.x.toFixed(3) + "," + p.y.toFixed(3) + "," + p.z.toFixed(3) + " motion=" + m.x.toFixed(3) + "," + m.y.toFixed(3) + "," + m.z.toFixed(3)
            + " tile=" + x + "," + y + "," + z + " inTile=" + (block == null ? "none" : block.getRegistryName()) + " inData=" + field(lg, "inData");
        if (side == "S") {
            out += " atPos=" + at(l, Math.floor(p.x), Math.floor(p.y), Math.floor(p.z));
            if (Number(y) >= 0) out += " atTile=" + at(l, Number(x), Number(y), Number(z));
        }
        return [ig, out];
    }
    function step(side, l) {
        for (var i = 0; i < arrows.length; i++) {
            var a = arrows[i];
            var e = side == "S" ? a.legacy.mcc$entity : l.getEntity(a.id);
            if (e == null || e.isRemoved()) { if (side == "S" && a.gone == null) { a.gone = ticks; log.info("ARROW GONE " + a.surface + "/" + a.type + " t=" + ticks); } continue; }
            var got = line(side, a, l, e), was = a["was" + side];
            if (was == "true" && got[0] == "false") a["resets" + side]++;
            if (got[0] == "true" && side == "S") a.stuck = true;
            if (ticks <= 40 || ticks % 10 == 0 || was != got[0]) log.info("ARROW " + got[1]);
            a["was" + side] = got[0];
        }
    }
    function listen(event, f) {
        Bus.addListener(Priority.NORMAL, false, Java.type(event).class, new Consumer({ accept: function (ev) { try { f(); } catch (e) { log.info("ARROW error " + e); on = false; } } }));
    }
    /** Lane i is the 3 x 3 patch centred on x = 5 * i + 1, z = 1. */
    self.shoot = function () {
        var out = "";
        server.executeBlocking(new Run(function () {
            try {
                var p = server.getPlayerList().getPlayers().get(0), world = Bridge.wrap(p).getEntityWorld();
                var Arrow = Java.type("thebetweenlands.common.entity.projectiles.EntityBLArrow"), Type = Java.type("thebetweenlands.common.item.tools.bow.EnumArrowType");
                for (var i = 0; i < SURFACES.length; i++) {
                    var kinds = ["DEFAULT", "CHIROMAW_BARB"];
                    for (var k = 0; k < 2; k++) {
                        var a = new Arrow(world);
                        a.setPosition(5 * i + 0.7 + 0.6 * k, 153.0, 1.5);
                        a.setType(Type.valueOf(kinds[k]));
                        a.shoot(0.0, -1.0, 0.05, 1.0, 0.0);
                        world.spawnEntity(a);
                        arrows.push({ surface: SURFACES[i], type: kinds[k], legacy: a, id: a.mcc$entity.getId(), resetsS: 0, resetsC: 0, wasS: "", wasC: "", stuck: false, gone: null });
                    }
                }
                out = "shot " + arrows.length;
            } catch (e) { out = "error " + e; }
        }));
        if (!on) {
            on = true;
            listen("net.neoforged.neoforge.event.tick.ServerTickEvent$Post", function () { if (on) { ticks++; step("S", server.overworld()); } });
            listen("net.neoforged.neoforge.client.event.ClientTickEvent$Post", function () { if (on && mc.level != null) step("C", mc.level); });
        }
        log.info("ARROW " + out);
        return out;
    };
    self.report = function () {
        var out = "ARROWS", resets = 0, stuck = 0;
        for (var i = 0; i < arrows.length; i++) {
            var a = arrows[i];
            resets += a.resetsS; if (a.stuck) stuck++;
            log.info("ARROW SUMMARY " + a.surface + "/" + a.type + " stuck=" + a.stuck + " resets=" + a.resetsS + " clientResets=" + a.resetsC + " gone=" + (a.gone == null ? "no" : "t" + a.gone));
            out += " " + a.surface + "/" + a.type.charAt(0) + "=" + (a.stuck ? "s" : "-") + a.resetsS + "," + a.resetsC + (a.gone == null ? "" : "g" + a.gone);
        }
        out = out.replace("ARROWS", "ARROWS resets " + resets + " stuck " + stuck + " of " + arrows.length);
        log.info(out);
        return out;
    };
    return self;
})();
