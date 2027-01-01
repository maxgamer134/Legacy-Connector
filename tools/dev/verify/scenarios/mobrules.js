// Measures how a mob of an old mod moves and is hurt (scenarios original-mobs-* and mobrules-*): a server tick listener writes down every mob with a tag, and the
// same few numbers are taken from what it wrote and from what the original server's own mob did (original_world.py "watch", expected.json).
// Loaded with: js load(String(mc.gameDirectory.toPath().resolve("../../tools/dev/verify/scenarios/mobrules.js")...
var M = (function () {
    var V = Java.type("net.minecraft.world.phys.Vec3"), R = Java.type("net.minecraft.core.registries.BuiltInRegistries"), A = Java.type("net.minecraft.world.entity.ai.attributes.Attributes");
    var Sup = Java.type("java.util.function.Supplier"), Consumer = Java.type("java.util.function.Consumer");
    var log = {}, floor = 150, original = null, climbing = null;

    /** Puts the mob back to the bottom, at rest, each time it has come up to six blocks: by chance one way up is off by a sixth, the mean of ten by a twentieth. */
    function climb(name, times) {
        log[name] = [];
        climbing = { name: name, left: times, begun: false };
        return "CLIMBS " + times;
    }
    function sink() {
        if (climbing === null) return;
        var s = log[climbing.name];
        if (climbing.begun && s[s.length - 1].y < floor + 6) return;
        if (climbing.left === 0) { climbing = null; return; }
        climbing.begun = true;
        climbing.left--;
        var e = find("m_" + climbing.name);
        e.setPos(e.getX(), floor + 0.2, e.getZ());
        e.setDeltaMovement(V.ZERO);
    }

    function onServer(f) {
        return server.submit(new Sup({ get: function () { try { return f(server.getPlayerList().getPlayers().get(0), server.overworld()); } catch (e) { return "error " + e; } } })).get();
    }
    function find(tag) {
        var it = server.overworld().getAllEntities().iterator();
        while (it.hasNext()) { var e = it.next(); if (e.getTags().contains(tag)) return e; }
        throw "no mob " + tag;
    }
    function note(e) {
        var v = e.getDeltaMovement();
        return { t: server.getTickCount(), y: e.getY(), z: e.getZ(), vy: v.y, air: e.getAirSupply(), health: e.getHealth(), ground: e.onGround() ? 1 : 0 };
    }
    Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Java.type("net.neoforged.bus.api.EventPriority").LOWEST, false,
        Java.type("net.neoforged.neoforge.event.tick.ServerTickEvent$Post").class, new Consumer({ accept: function () {
            sink();
            var it = server.overworld().getAllEntities().iterator();
            while (it.hasNext()) {
                var e = it.next(), tags = e.getTags().iterator();
                while (tags.hasNext()) { var tag = String(tags.next()); if (tag.indexOf("m_") === 0) (log[tag.substring(2)] = log[tag.substring(2)] || []).push(note(e)); }
            }
        } }));

    /** The numbers of a watch, from samples of either game; `ground` is the height the mobs stand at there. */
    var take = {
        drop: function (s) { return first(s).health - s[s.length - 1].health; },
        /** `full`: the health it began with, as its first burn can come before the first look at it. */
        burn: function (s, ground, full) { return (full || first(s).health) - s[s.length - 1].health; },
        /** Hearts lost in 20 ticks once the air is gone. */
        drown: function (s) {
            var hurt = s.filter(function (e) { return e.health < s[0].health; }), a = hurt[0], b = hurt[hurt.length - 1];
            return (a.health - b.health) / Math.round((b.t - a.t) / 20);
        },
        /** The air of the first sample that has more than the one before. */
        refill: function (s) {
            for (var i = 1; i < s.length; i++) if (s[i].air > s[i - 1].air + 1 && s[i - 1].air < 200 && s[i].air !== 0) return s[i].air;
            return s[0].air;
        },
        /**
         * Blocks a tick on the way up from two to six blocks over the ground, over all the ways up in the samples (`climb` makes more of them). A way ends when it
         * comes to six: a mob that floats is thrown up at a wall and dives under six again, which is no part of the way up.
         */
        rise: function (s, ground) {
            var way = 0, ticks = 0, a = null;
            s.forEach(function (e) {
                if (e.y < ground + 1) a = null;
                if (a === null && e.y > ground + 2 && e.y < ground + 3) a = e;
                else if (a !== null && a !== 0 && e.y >= ground + 6) { way += e.y - a.y; ticks += e.t - a.t; a = 0; }
            });
            return way / ticks;
        },
        /** Where it floats, over the ground: the middle of the last half of the samples. */
        "float": function (s, ground) {
            var half = s.slice(Math.floor(s.length / 2)), sum = 0;
            half.forEach(function (e) { sum += e.y; });
            return sum / half.length - ground;
        }
    };
    function first(s) { return s[0]; }
    function expected() {
        if (original === null) {
            var Files = Java.type("java.nio.file.Files"), saves = mc.gameDirectory.toPath().resolve("saves"), it = Files.list(saves).iterator();
            while (it.hasNext()) { var p = it.next().resolve("expected.json"); if (Files.exists(p)) original = JSON.parse(String(Files.readString(p))).watched; }
        }
        return original;
    }
    function number(kind, name) { return take[kind](log[name], floor); }
    /** A number of ours beside the original server's: "SAME" when they are at most `off` apart. */
    function compare(kind, name, off) {
        var ours = number(kind, name), theirs = take[kind](expected()[name], 4, expected().drop[0].health);
        return (Math.abs(ours - theirs) <= off ? "SAME " : "DIFFERENT ") + kind + " ours " + ours.toFixed(3) + " original " + theirs.toFixed(3) + " samples " + log[name].length + "/" + expected()[name].length;
    }
    /** A number of ours beside one read in the bytecode. */
    function measure(kind, name, wanted, off) {
        var ours = number(kind, name);
        return (Math.abs(ours - wanted) <= off ? "SAME " : "DIFFERENT ") + kind + " ours " + ours.toFixed(3) + " bytecode " + wanted;
    }
    function seat(off, wanted) {
        return onServer(function () {
            var ours = find("m_rider").getY() - find("m_mount").getY(), theirs = wanted;
            if (wanted === undefined) { var x = expected(), r = x.rider[x.rider.length - 1], m = x.mount[x.mount.length - 1]; theirs = r.y - m.y; }
            return (Math.abs(ours - theirs) <= off ? "SAME" : "DIFFERENT") + " seat ours " + ours.toFixed(3) + " wanted " + theirs.toFixed(3);
        });
    }
    function summon(type, tag, x, y, z) {
        return onServer(function (p, l) {
            var found = null;
            R.ENTITY_TYPE.keySet().forEach(function (k) { if (found === null && String(k).toLowerCase().replace(/[^a-z0-9:]/g, "").indexOf(type) >= 0) found = R.ENTITY_TYPE.get(k); });
            var e = found.create(l);
            e.moveTo(x, y, z, 0, 0);
            e.addTag("m_" + tag);
            l.addFreshEntity(e);
            return "SUMMONED " + R.ENTITY_TYPE.getKey(found) + " " + e.getBbWidth() + "x" + e.getBbHeight() + " health " + e.getHealth();
        });
    }
    /** A blow of the player's, one block to the south: the motion the mob has right after it. */
    function hit(e, p, vy, ground) {
        p.moveTo(e.getX(), e.getY(), e.getZ() + 2);
        e.setHealth(e.getMaxHealth());
        e.invulnerableTime = 0;
        e.setOnGround(ground);
        e.setDeltaMovement(new V(0, vy, 0));
        e.hurt(p.level().damageSources().playerAttack(p), 1.0);
        return e.getDeltaMovement();
    }
    function blows(tag) {
        return onServer(function (p) {
            var e = find("m_" + tag), back = p.position(), stand = hit(e, p, 0, true), fall = hit(e, p, -0.5, false);
            var out = "BLOW ground " + stand.z.toFixed(2) + "/" + stand.y.toFixed(2) + " air " + fall.z.toFixed(2) + "/" + fall.y.toFixed(2), resist = e.getAttribute(A.KNOCKBACK_RESISTANCE);
            var before = resist.getBaseValue(), full = 0, none = 0, part = 0;
            resist.setBaseValue(0.5);
            for (var i = 0; i < 100; i++) { var z = Math.abs(hit(e, p, 0, true).z); if (z < 0.001) none++; else if (Math.abs(z - 0.4) < 0.001) full++; else part++; }
            resist.setBaseValue(before);
            e.setDeltaMovement(V.ZERO);
            p.moveTo(back.x, back.y, back.z);
            return out + " resisting half " + (full > 25 && none > 25 ? "or nothing" : full + "/" + none) + " weakened " + part;
        });
    }
    /** How much of a blow of ten gets through twenty points of armour. */
    function armour(tag) {
        return onServer(function (p) {
            var e = find("m_" + tag), a = e.getAttribute(A.ARMOR), before = a.getBaseValue(), back = p.position();
            a.setBaseValue(20);
            e.setHealth(e.getMaxHealth());
            e.invulnerableTime = 0;
            e.hurt(p.level().damageSources().playerAttack(p), 10.0);
            a.setBaseValue(before);
            return "ARMOUR " + (e.getMaxHealth() - e.getHealth()).toFixed(2);
        });
    }
    function clear(tag) { log[tag] = []; return "cleared"; }
    function jump(tag) { clear(tag); return onServer(function () { var e = find("m_" + tag); e.setDeltaMovement(V.ZERO); e.getJumpControl().jump(); return "JUMPS from " + e.getY(); }); }
    function apex(tag) { var top = 0; log[tag].forEach(function (e) { top = Math.max(top, e.y - floor); }); return "APEX " + top.toFixed(2); }
    /** The fastest way down between two heights, in blocks a tick. */
    function fastest(tag, low, high) {
        var s = log[tag], most = 0;
        for (var i = 1; i < s.length; i++) if (s[i].y > floor + low && s[i - 1].y < floor + high) most = Math.max(most, (s[i - 1].y - s[i].y) / (s[i].t - s[i - 1].t));
        return "DOWN " + most.toFixed(2);
    }
    function go(tag, x, z) { return onServer(function () { return "GOES " + find("m_" + tag).getNavigation().moveTo(x, floor, z, 1.0); }); }
    /** Whether the mob stood on the ground beyond the line z at some time: when it has come to where it was sent it may walk back. */
    function beyond(tag, z) {
        var s = log[tag].filter(function (e) { return e.z < z && e.ground === 1 && e.y - floor < 0.01; });
        return s.length > 0 ? "BEYOND after " + (s[0].t - log[tag][0].t) + " ticks" : "NOT BEYOND, " + where(tag);
    }
    function where(tag) { return onServer(function () { var e = find("m_" + tag); return "AT x" + e.getX().toFixed(1) + " y" + (e.getY() - floor).toFixed(1) + " z" + e.getZ().toFixed(1); }); }
    return { onServer: onServer, find: find, climb: climb, compare: compare, measure: measure, seat: seat, summon: summon, blows: blows, armour: armour, jump: jump, apex: apex, fastest: fastest, go: go,
        where: where, beyond: beyond, clear: clear, log: log };
})();
