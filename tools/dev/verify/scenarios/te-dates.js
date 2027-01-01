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
    /** Vampirism's ghost made as the mod makes it, step by step; ghost() afterwards says what became of it. */
    var dracula = null;
    function makeGhost(hide) {
        return R.onServer(function (p) {
            var w = Bridge.wrap(p.serverLevel()), out = [];
            dracula = new (R.type("de.teamlapen.vampirism.entity.special.EntityDraculaHalloween"))(w);
            dracula.setOwnerId(p.getUUID()); out.push("owner id " + (dracula.getOwnerId() != null) + " owner " + (dracula.getOwner() != null));
            dracula.makeHide(hide);
            out.push("world takes it " + w.spawnEntity(dracula));
            return "MADE " + out.join(", ") + " | " + ghostNow();
        });
    }
    function ghostNow() {
        var m = dracula.mcc$modern();
        return m.getClass().getSimpleName() + " " + Java.type(Mc + "core.registries.BuiltInRegistries").ENTITY_TYPE.getKey(m.getType()) + " removed " + m.getRemovalReason() + " in level " + m.isAddedToLevel()
            + " " + (m.isInvisible() ? "hides" : "stands") + " at " + [m.getX(), m.getY(), m.getZ()].map(function (v) { return Math.round(v); }).join(" ") + " health " + m.getHealth() + " ticks " + m.tickCount
            + " owner " + (dracula.getOwner() != null) + " hiding " + R.field(dracula, "hiding") + " seen " + R.field(dracula, "seen") + " day " + Bridge.wrap(server.overworld()).isDaytime();
    }
    /** Every ghost the world holds now, whoever made it. */
    function ghosts() {
        return R.onServer(function () {
            var a = [], T = Java.type(Mc + "core.registries.BuiltInRegistries").ENTITY_TYPE;
            server.overworld().getAllEntities().forEach(function (e) { if (/dracula/.test(String(T.getKey(e.getType())))) a.push((e.isInvisible() ? "hides" : "stands") + " " + Math.round(e.getX()) + " " + Math.round(e.getY()) + " " + Math.round(e.getZ()) + " ticks " + e.tickCount); });
            return "GHOSTS " + a.length + " " + a.join(", ");
        });
    }
    /** The glowing particles in the air now, by their colour. */
    function ring() {
        return R.client(function () {
            var n = 0, c = {}, kinds = {}; var at = "-";
            R.field(mc.particleEngine, "particles").values().forEach(function (q) { q.forEach(function (p) {
                n++; kinds[p.getClass().getSimpleName()] = 1; at = ["x", "y", "z"].map(function (f) { return Math.round(R.field(p, f) * 10) / 10; }).join(" ");
                var k = ["rCol", "gCol", "bCol"].map(function (f) { return Math.round(R.field(p, f) * 255); }).join("/"); c[k] = (c[k] || 0) + 1;
            }); });
            return "RING " + n + " colours " + Object.keys(c).length + " " + Object.keys(c).map(function (k) { return k + ":" + c[k]; }).join(" ") + " " + Object.keys(kinds).join(",") + " last at " + at;
        });
    }
    function ghost() { return R.onServer(function () { return "GHOST " + ghostNow(); }); }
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
            var reg = Java.type(Mc + "resources.ResourceLocation"), b = null;
            Java.type(Mc + "core.registries.BuiltInRegistries").BLOCK.forEach(function (x) { if (/infinity_fog$/.test(String(Java.type(Mc + "core.registries.BuiltInRegistries").BLOCK.getKey(x)))) b = x.legacy(); });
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
    /** n mobs of an old kind of the layer, with the spawn setup a mod's own class inherits: what they wear on the head. */
    function heads(version, kind, n) {
        return R.onServer(function (p) {
            var all = {}, old = version === "1.7.10", base = old ? "legacyconnector.v1_7_10.net.minecraft." : RL12, C = R.type(base + "entity.monster." + kind);
            var w = old ? R.type("org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge").wrap(p).mcc$world() : Bridge.wrap(p.serverLevel());
            for (var i = 0; i < n; i++) {
                var e = new C(w), k;
                e.setPosition(0.5, 149, 4.5);
                if (old) { e.onSpawnWithEgg(null); var s = e.getEquipmentInSlot(4); k = s ? String(s.getItem().getUnlocalizedName()) : "-"; }
                else { e.onInitialSpawn(w.getDifficultyForLocation(new (R.type(RL12 + "util.math.BlockPos"))(0, 149, 4)), null); k = name(e.getItemStackFromSlot(R.type(RL12 + "inventory.EntityEquipmentSlot").HEAD)); }
                all[k] = (all[k] || 0) + 1;
            }
            return "HEADS " + version + " " + kind + " " + Object.keys(all).sort().map(function (k) { return "[" + k + "]:" + all[k]; }).join(" ");
        });
    }
    /** Ender IO 1.7.10's own wither skeleton, n times. */
    function skeletons1710(n) {
        return R.onServer(function (p) {
            var C = R.type("crazypants.enderio.entity.EntityWitherSkeleton"), w = R.type("org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge").wrap(p).mcc$world(), all = {};
            for (var i = 0; i < n; i++) { var e = new C(w); e.setPosition(0.5, 149, 4.5); e.onSpawnWithEgg(null); var s = e.getEquipmentInSlot(4), k = s ? String(s.getItem().getUnlocalizedName()) : "-"; all[k] = (all[k] || 0) + 1; }
            return "SKELETONS " + Object.keys(all).sort().map(function (k) { return "[" + k + "]:" + all[k]; }).join(" ");
        });
    }
    /** What the 1.12.2 fluids of a mod are called. */
    function fluids(re) {
        return R.client(function () {
            var out = [], all = R.type("legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry").getRegisteredFluids().values().iterator(), S = R.type("legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack");
            while (all.hasNext()) { var f = all.next(); if (re.test(String(f.getName()))) out.push(f.getName() + "=" + f.getLocalizedName(new S(f, 1000)) + "#" + (f.getColor() & 0xffffff).toString(16)); }
            return "FLUIDS " + out.join(", ");
        });
    }
    /** The names of the items whose id fits, as their tooltips say them. */
    function names(re) {
        return R.client(function () {
            var out = [], it = Java.type(Mc + "core.registries.BuiltInRegistries").ITEM.iterator();
            while (it.hasNext() && out.length < 40) { var i = it.next(), id = String(Java.type(Mc + "core.registries.BuiltInRegistries").ITEM.getKey(i)); if (re.test(id)) out.push(id + "=" + new (Java.type(Mc + "world.item.ItemStack"))(i).getHoverName().getString()); }
            return "NAMES " + out.join(", ");
        });
    }
    /** Puts the blocks whose id fits in a row of pits, for a picture. */
    function pits(re, n) {
        return R.onServer(function (p) {
            var B = Java.type(Mc + "core.registries.BuiltInRegistries").BLOCK, it = B.iterator(), out = [], l = p.serverLevel(), BP = Java.type(Mc + "core.BlockPos");
            while (it.hasNext() && out.length < n) { var b = it.next(), id = String(B.getKey(b)); if (!re.test(id)) continue; l.setBlock(new BP(-4 + 2 * out.length, 148, 3), b.defaultBlockState(), 3); out.push(id); }
            return "PITS " + out.join(" ");
        });
    }
    function types(re) {
        var out = [], it = Java.type(Mc + "core.registries.BuiltInRegistries").ENTITY_TYPE.iterator();
        while (it.hasNext()) { var t = it.next(); if (re.test(String(Java.type(Mc + "core.registries.BuiltInRegistries").ENTITY_TYPE.getKey(t)))) out.push(t); }
        return out.filter(function (t) { var e = t.create(server.overworld()); return e !== null && e instanceof Java.type(Mc + "world.entity.Mob"); });
    }
    function born(t, l, x, z) {
        var e = t.create(l), BP = Java.type(Mc + "core.BlockPos");
        e.moveTo(x, 149, z, 180, 0);
        e.finalizeSpawn(l, l.getCurrentDifficultyAt(BP.containing(x, 149, z)), Java.type(Mc + "world.entity.MobSpawnType").SPAWN_EGG, null);
        return e;
    }
    /** n mobs of each kind whose id fits, spawned like with an egg (never added to the world): what they wear on the head. */
    function spawned(re, n) {
        return R.onServer(function (p) {
            var l = p.serverLevel(), slot = Java.type(Mc + "world.entity.EquipmentSlot").HEAD;
            return "SPAWNED " + types(re).map(function (t) {
                var all = {};
                for (var i = 0; i < n; i++) { var s = born(t, l, 0.5, 4.5).getItemBySlot(slot), k = s.isEmpty() ? "-" : String(Java.type(Mc + "core.registries.BuiltInRegistries").ITEM.getKey(s.getItem())); all[k] = (all[k] || 0) + 1; }
                return String(Java.type(Mc + "core.registries.BuiltInRegistries").ENTITY_TYPE.getKey(t)) + " " + Object.keys(all).sort().map(function (k) { return "[" + k + "]:" + all[k]; }).join(" ");
            }).join(", ");
        });
    }
    /** One of each kind whose id fits, still, in a row before the player. */
    function row2(re, x, z, max) {
        return R.onServer(function (p) {
            var l = p.serverLevel(), names = [];
            types(re).slice(0, max).forEach(function (t, i) { var e = born(t, l, x + 2 * i, z); e.setNoAi(true); e.setInvulnerable(true); e.setPersistenceRequired(); e.setYRot(180); e.yHeadRot = 180; e.yBodyRot = 180; l.addFreshEntity(e); names.push(String(Java.type(Mc + "core.registries.BuiltInRegistries").ENTITY_TYPE.getKey(t))); });
            return "ROW " + names.length + " " + names.join(" ");
        });
    }
    /** An armour stand wearing the first armour piece of each slot whose id fits. */
    function stand(re, x, z) {
        return R.onServer(function (p) {
            var l = p.serverLevel(), ITEM = Java.type(Mc + "core.registries.BuiltInRegistries").ITEM, it = ITEM.iterator(), done = {}, IS = Java.type(Mc + "world.item.ItemStack"), A = Java.type(Mc + "world.item.ArmorItem");
            var e = Java.type(Mc + "world.entity.EntityType").ARMOR_STAND.create(l); e.moveTo(x, 149, z, 180, 0);
            while (it.hasNext()) { var i = it.next(), id = String(ITEM.getKey(i)); if (!re.test(id)) continue; var s = new IS(i), slot = e.getEquipmentSlotForItem(s), n = String(slot.getName()); if (!/head|chest|legs|feet/.test(n) || done[n]) continue; done[n] = id + "=" + s.getHoverName().getString(); e.setItemSlot(slot, s); }
            l.addFreshEntity(e);
            return "STAND " + Object.keys(done).length + " " + Object.keys(done).map(function (k) { return done[k]; }).join(", ");
        });
    }
    /** Zombies and skeletons of the game made as a 1.7.10 mod makes them (new, onSpawnWithEgg, spawnEntityInWorld), the first three with something on the head kept. */
    function oldRow() {
        return R.onServer(function (p) {
            var base = "legacyconnector.v1_7_10.net.minecraft.", w = R.type("org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge").wrap(p).mcc$world(), kept = [];
            for (var i = 0; i < 200 && kept.length < 3; i++) {
                var e = new (R.type(base + "entity.monster." + (kept.length % 2 ? "EntitySkeleton" : "EntityZombie")))(w);
                e.setPosition(-1.5 + 1.5 * kept.length, 149, 4);
                e.onSpawnWithEgg(null);
                var s = e.getEquipmentInSlot(4), m = e.mcc$entity;
                if (!s || !/pumpkin/i.test(String(s.getItem().getUnlocalizedName())) || m.isBaby() || m.isPassenger()) continue;
                w.spawnEntityInWorld(e);
                m.setNoAi(true); m.setInvulnerable(true); m.setPersistenceRequired(); m.moveTo(-1.5 + 1.5 * kept.length, 149, 4, 180, 0); m.setYHeadRot(180); m.setYBodyRot(180);
                kept.push(String(s.getItem().getUnlocalizedName()));
            }
            return "OLDROW " + kept.length + " " + kept.join(" ");
        });
    }
    /** What the chat was sent since the game started, from its log: the harness clears the chat itself after the login. */
    function said(re) {
        var F = Java.type("java.nio.file.Files"), out = [];
        new (Java.type("java.lang.String"))(F.readAllBytes(mc.gameDirectory.toPath().resolve("logs/latest.log")), "UTF-8").split("\n").forEach(function (l) { var i = String(l).indexOf("[CHAT] "); if (i >= 0 && re.test(String(l).substring(i + 7))) out.push(String(l).substring(i + 7).trim()); });
        return "SAID " + out.length + " " + out.join(" / ");
    }
    /** Lets a mod's own once-per-start greeting come again, for the picture: its list of done days is emptied. */
    function greetAgain() {
        return R.client(function () {
            var H = R.type("mekanism.client.HolidayManager").class.getDeclaredField("holidaysNotified"); H.setAccessible(true); H.get(null).clear();
            R.type("mekanism.client.HolidayManager").check(); return "AGAIN";
        });
    }
    /** The Betweenlands' winter in its own dimension. */
    function winter() {
        return R.onServer(function (p) { return "WINTER " + R.type("thebetweenlands.common.world.event.EventWinter").isFroooosty(Bridge.wrap(p.serverLevel())) + " in " + p.serverLevel().dimension().location(); });
    }
    return { ring: ring, ghosts: ghosts, makeGhost: makeGhost, ghost: ghost, today: today, spawned: spawned, stand: stand, show: row2, winter: winter, oldRow: oldRow, said: said, greetAgain: greetAgain, heads: heads, skeletons1710: skeletons1710, fluids: fluids, names: names, pits: pits, celeb: celeb, thread: thread, fireworks: fireworks, stars: stars, chat: chat, skeletons: skeletons, row: row, fog: fog, bar: bar, config: config };
})();
