// Shared steps of the scenes te-*: what mods do on a day of the calendar. The game's clock starts at the scene's `date:` line.
var TE = (function () {
    var RL12 = "legacyconnector.v1_12_2.net.minecraft.", EIO = "crazypants.enderio.";
    var Bridge = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122"), Mc = "net.minecraft.";
    var seen = {}, seenCount = 0, most = 0;
    /** What Java itself says the day is. */
    function today() { return "TODAY " + new (Java.type("java.util.Date"))() + " | " + Java.type("java.util.Calendar").getInstance().getTime() + " | " + Java.type("java.time.Instant").now(); }
    function celeb(name) {
        var C = R.type(EIO + "base.scheduler.Celeb");
        return name + " " + C[name].isOn() + " " + C[name];
    }
    function thread() {
        var S = R.type(EIO + "base.scheduler.Scheduler").instance, l = R.field(S, "events"), n = 0;
        for (var i = 0; i < l.size(); i++) if (String(l.get(i).getClass().getSimpleName()) === "Celeb11") n++;
        return "SCHEDULER " + S.getState() + " events " + l.size() + " of them new year " + n;
    }
    /** How many firework rockets the server has held since the first question, each counted once. */
    function fireworks() {
        return R.onServer(function (p) {
            var now = 0;
            p.serverLevel().getAllEntities().forEach(function (e) {
                if (String(Java.type(Mc + "core.registries.BuiltInRegistries").ENTITY_TYPE.getKey(e.getType())) === "minecraft:firework_rocket") { now++; if (!seen[e.getId()]) { seen[e.getId()] = 1; seenCount++; } }
            });
            most = Math.max(most, now);
            return "FIREWORKS " + seenCount + " now " + now + " most " + most;
        });
    }
    /** What the rockets in the air carry: the number of explosions in their stacks. */
    function stars() {
        return R.onServer(function (p) {
            var a = [];
            p.serverLevel().getAllEntities().forEach(function (e) { if (e.getItem && /firework/i.test(String(e.getItem()))) { var f = e.getItem().get(Java.type(Mc + "core.component.DataComponents").FIREWORKS); a.push(f ? f.explosions().size() + ":" + f.flightDuration() : "none"); } });
            return "STARS " + a.slice(0, 20).join(" ");
        });
    }
    function chat(re) {
        return R.client(function () {
            var out = [];
            mc.gui.getChat().allMessages.forEach(function (m) { var s = String(m.content().getString()); if (re.test(s)) out.push(s); });
            return "CHAT " + out.length + " " + out.join(" / ");
        });
    }
    /** n wither skeletons as Ender IO makes them from a captured kind; what they wear and hold. */
    function skeletons(n) {
        return R.onServer(function (p) {
            var M = R.type(EIO + "util.CapturedMob"), P = R.type(RL12 + "util.math.BlockPos"), S = R.type(RL12 + "inventory.EntityEquipmentSlot"), w = Bridge.wrap(p.serverLevel());
            var mob = M.create(new (R.type(RL12 + "util.ResourceLocation"))("minecraft:wither_skeleton")), at = new P(0, 149, 4), all = {}, cls = "";
            for (var i = 0; i < n; i++) {
                var e = mob.getEntity(w, at, null, false);
                cls = String(e.getClass().getName());
                var k = "head=" + name(e.getItemStackFromSlot(S.HEAD)) + " hand=" + name(e.getItemStackFromSlot(S.MAINHAND));
                all[k] = (all[k] || 0) + 1;
            }
            return "SKELETONS " + n + " " + cls.replace(/.*\./, "") + " " + Object.keys(all).sort().map(function (k) { return k + ":" + all[k]; }).join(", ");
        });
    }
    function name(s) { return s.isEmpty() ? "-" : String(s.getItem().getRegistryName()).replace("minecraft:", ""); }
    /** Spawns them for real until `want` of them show the day's thing (RegExp on head|hand); those stand in a row, the others go. */
    function row(re, want) {
        return R.onServer(function (p) {
            var M = R.type(EIO + "util.CapturedMob"), P = R.type(RL12 + "util.math.BlockPos"), F = R.type(RL12 + "util.EnumFacing"), l = p.serverLevel(), w = Bridge.wrap(l);
            var ES = Java.type(Mc + "world.entity.EquipmentSlot"), B = Java.type(Mc + "core.registries.BuiltInRegistries");
            var mob = M.create(new (R.type(RL12 + "util.ResourceLocation"))("minecraft:wither_skeleton")), have = {}, made = 0, kept = 0;
            l.getAllEntities().forEach(function (e) { have[e.getId()] = 1; });
            for (var i = 0; i < 200 && kept < want; i++) {
                mob.doSpawn(w, new P(0, 148, 4), F.UP, false);
                var fresh = [];
                l.getAllEntities().forEach(function (e) { if (!have[e.getId()]) { have[e.getId()] = 1; fresh.push(e); } });
                fresh.forEach(function (e) {
                    made++;
                    var k = e.getItemBySlot ? B.ITEM.getKey(e.getItemBySlot(ES.HEAD).getItem()) + "|" + B.ITEM.getKey(e.getItemBySlot(ES.MAINHAND).getItem()) : "";
                    if (!re.test(k)) { e.discard(); return; }
                    e.setNoAi(true); e.setSilent(true); e.setPersistenceRequired();
                    e.moveTo(-1.5 + kept * 1.5 + 0.0, 149, 3.5, 180, 0); e.setYHeadRot(180); e.setYBodyRot(180);
                    kept++;
                });
            }
            return "ROW made " + made + " kept " + kept;
        });
    }
    /** The result of Ender IO's infinity fog, n times (its own method spawnResult, called directly). */
    function fog(n) {
        return R.onServer(function (p) {
            var l = p.serverLevel(), w = Bridge.wrap(l), B = Java.type(Mc + "core.registries.BuiltInRegistries"), all = {}, have = {};
            var reg = Java.type(Mc + "resources.ResourceLocation"), b = R.type(EIO + "base.init.ModObject").blockInfinityFog.getBlockNN();
            l.getAllEntities().forEach(function (e) { have[e.getId()] = 1; });
            var m = null;
            for (var c = b.getClass(); c != null && m === null; c = c.getSuperclass()) { var ms = c.getDeclaredMethods(); for (var i = 0; i < ms.length; i++) if (String(ms[i].getName()) === "spawnResult") m = ms[i]; }
            m.setAccessible(true);
            var P = R.type(RL12 + "util.math.BlockPos"), rnd = new (Java.type("java.util.Random"))();
            for (var j = 0; j < n; j++) m.invoke(b, w, new P(0, 151, 20), rnd);
            l.getAllEntities().forEach(function (e) { if (!have[e.getId()]) { var k = String(B.ENTITY_TYPE.getKey(e.getType())).replace("minecraft:", ""); all[k] = (all[k] || 0) + 1; if (k !== "snow_golem" || all[k] > 3) e.discard(); else { e.setNoAi(true); e.moveTo(-3 + all[k] * 1.5, 149, 3.5, 180, 0); e.setYHeadRot(180); e.setYBodyRot(180); } } });
            return "FOG " + n + " golems " + (all.snow_golem || 0) + " " + JSON.stringify(all);
        });
    }
    /** Ender IO's machine window: the words of the power bar, whether its star field was drawn. */
    function bar() {
        var P = R.type(EIO + "base.machine.gui.PowerBar"), G = R.type(EIO + "base.gui.GuiContainerBaseEIO");
        var f = P.class.getDeclaredField("langLastTick"), h = G.class.getDeclaredField("LAYERSEED"), g = P.class.getDeclaredField("lang");
        f.setAccessible(true); h.setAccessible(true); g.setAccessible(true);
        return "BAR words changed " + (f.get(null) != 0) + " first word " + g.get(null).get(0) + " | stars " + (h.get(null) !== null);
    }
    function config(re) {
        var F = Java.type("java.nio.file.Files"), out = [], it = F.walk(mc.gameDirectory.toPath().resolve("config")).iterator();
        while (it.hasNext()) { var p = it.next(), n = String(p); if (!/enderio.*cfg$/i.test(n)) continue; var l = F.readAllLines(p); for (var i = 0; i < l.size(); i++) if (re.test(String(l.get(i)))) out.push(n.replace(/.*config./, "") + ":" + String(l.get(i)).trim()); }
        return "CONFIG " + out.join(" ; ");
    }
    return { today: today, celeb: celeb, thread: thread, fireworks: fireworks, stars: stars, chat: chat, skeletons: skeletons, row: row, fog: fog, bar: bar, config: config };
})();
