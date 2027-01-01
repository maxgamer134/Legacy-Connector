// Every TF2 Stuff weapon, one after the other, against a still villager (scenarios rm-tf2-weapons*). One line per weapon in the log: TFW ...
var TFW = (function () {
    var S = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122");
    var caps = R.type("rafradek.TF2weapons.TF2weapons"), Item = R.type("rafradek.TF2weapons.item.ItemFromData");
    var self = { on: false }, cur = null;
    function run(c) { server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c); }
    self.begin = function (name) {
        R.onServer(function (p) { p.getInventory().clearContent(); return 1; });
        run("kill @e[type=!minecraft:player]"); run("kill @e[type=minecraft:item]");
        run('summon minecraft:villager 0.5 149 3.5 {NoAI:1b,Silent:1b,PersistenceRequired:1b,attributes:[{id:"minecraft:generic.max_health",base:1024}],Health:1024f,Tags:["dummy"]}');
        var r = R.onServer(function (p) {
            p.setHealth(p.getMaxHealth());
            var st = Item.getNewStack(name);
            p.getInventory().setItem(0, S.toModern(st));
            return "given " + name;
        });
        cur = { name: name, shots: 0, last: null, ents: {}, err: null, ticks: 0 };
        return r;
    };
    function dummy() {
        var l = server.overworld().getEntitiesOfClass(Java.type("net.minecraft.world.entity.npc.Villager").class, new (Java.type("net.minecraft.world.phys.AABB"))(-8, 140, -8, 8, 165, 12));
        return l.size() ? l.get(0) : null;
    }
    function sample() {
        if (cur == null) return;
        cur.ticks++;
        var it = mc.level.entitiesForRendering().iterator();
        while (it.hasNext()) {
            var e = it.next(); if (e === mc.player) continue;
            var t = String(e.getType().getDescriptionId()).replace("entity.", "");
            var l = e.getClass().getSimpleName(); try { if (e.legacy) l = e.legacy().getClass().getSimpleName(); } catch (x) {}
            if (t.indexOf("villager") < 0) cur.ents[l] = (cur.ents[l] || {}); if (t.indexOf("villager") < 0) cur.ents[l][e.getId()] = 1;
        }
        var st = S.view(mc.player.getMainHandItem()), d = st.getCapability(caps.WEAPONS_DATA_CAP, null);
        if (d == null) return;
        var clip = st.getItem().getClip ? st.getItem().getClip(st) : -1;
        if (cur.last != null && clip < cur.last) cur.shots += cur.last - clip;
        cur.last = clip;
    }
    Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Java.type("net.neoforged.bus.api.EventPriority").NORMAL, false,
        Java.type("net.neoforged.neoforge.client.event.ClientTickEvent.Post").class, new (Java.extend(Java.type("java.util.function.Consumer"), {
            accept: function (e) { if (self.on && mc.player != null) try { sample(); } catch (x) { self.on = false; cur.err = "" + x; } }
        }))());
    self.start = function () { self.on = true; var d = dummy(); cur.h0 = d == null ? -1 : d.getHealth(); return "start"; };
    self.end = function () {
        self.on = false;
        var d = dummy(), dmg = d == null ? "gone" : Math.round((cur.h0 - d.getHealth()) * 100) / 100;
        var st = mc.player.getMainHandItem(), held = st.isEmpty() ? "EMPTY" : String(st.getHoverName().getString());
        var ents = Object.keys(cur.ents).map(function (k) { return k + "x" + Object.keys(cur.ents[k]).length; }).join(",");
        var line = "TFW " + cur.name + " | " + held + " | shots " + cur.shots + " clipnow " + cur.last + " | dmg " + dmg + " | " + ents + (cur.err ? " | ERR " + cur.err : "");
        log.info(line);
        return line;
    };
    return self;
})();
