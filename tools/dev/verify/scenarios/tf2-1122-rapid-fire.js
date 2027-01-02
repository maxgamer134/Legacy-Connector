// Records every client tick what TF2 Stuff's held gun does while the attack key is down (scenario tf2-1122-rapid-fire, #184).
var RAPID = (function () {
    var S = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122"), E = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122");
    var caps = R.type("rafradek.TF2weapons.TF2weapons"), Item = R.type("rafradek.TF2weapons.item.ItemFromData");
    var self = { on: false }, lines, logged, last, ticks, shots, undrawn, reloads;
    self.give = function (name) {
        return R.onServer(function (p) { p.getInventory().setItem(0, S.toModern(Item.getNewStack(name))); return "gave " + name; });
    };
    self.start = function () { lines = []; logged = false; last = null; ticks = shots = undrawn = reloads = 0; self.on = true; return "recording"; };
    function sample() {
        var st = S.view(mc.player.getMainHandItem()), d = st.getCapability(caps.WEAPONS_DATA_CAP, null), c = E.wrap(mc.player).getCapability(caps.WEAPONS_CAP, null);
        if (d == null) return;
        var now = { active: d.active, clip: st.getItem().getClip(st), reload: c.reloadCool > 0, state: c.state, cool: d.fire1Cool };
        ticks++;
        if (last != null) {
            // Once the clip is empty a held trigger loads a shell and fires it in the same tick (the clip reads 0 before and after), so a shot
            // also shows as the mod's fire cooldown being set again.
            var fired = now.clip < last.clip || now.cool > last.cool;
            if (fired) shots++;
            if (last.active == 2 && now.active != 2) undrawn++;
            if (now.reload && !last.reload) reloads++;
            if (fired || now.active != last.active || now.reload != last.reload || now.state != last.state || now.clip > last.clip)
                lines.push("t" + ticks + " active " + last.active + ">" + now.active + " clip " + last.clip + ">" + now.clip + " reload " + now.reload + " state " + last.state + ">" + now.state + " cool " + now.cool);
        }
        last = now;
    }
    Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Java.type("net.neoforged.bus.api.EventPriority").NORMAL, false,
        Java.type("net.neoforged.neoforge.client.event.ClientTickEvent.Post").class, new (Java.extend(Java.type("java.util.function.Consumer"), {
            accept: function (e) { if (self.on && mc.player != null) try { sample(); } catch (x) { self.on = false; lines.push("ERROR " + x); } }
        }))());
    /** Ends the recording; every change goes to the log, the answer says how often the weapon was put away. */
    self.stop = function () {
        self.on = false;
        if (!logged) lines.forEach(function (l) { log.info("RAPID " + l); }); // an expect line asks again until it matches
        logged = true;
        return "RAPID undrawn " + undrawn + " errors " + lines.filter(function (l) { return l.indexOf("ERROR") == 0; }).length + " shots " + shots + " reloads " + reloads + " ticks " + ticks;
    };
    return self;
})();
