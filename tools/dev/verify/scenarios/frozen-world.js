// Counters for the scenarios frozen-world*: what the layer runs itself in place of a part of the old world tick, in a world held by /tick freeze.
// Every counter sits on an object of the old API, as a mod's own class would (Java.extend), or on a mod's own particle.
var FW = (function () {
    var BR = "org.kylebeep.legacyconnector.", L7 = "legacyconnector.v1_7_10.net.minecraft.", L12 = "legacyconnector.v1_12_2.net.minecraft.";
    var Sup = Java.type("java.util.function.Supplier"), Int = Java.type("java.util.concurrent.atomic.AtomicInteger");
    var self = { n: {}, fx7: [], fx12: [] }, marks = {}, frames = null;

    function onServer(f) {
        return server.submit(new Sup({ get: function () { try { return f(server.overworld()); } catch (e) { return "error " + e; } } })).get();
    }
    function field(o, name) {
        for (var c = o.getClass(); c != null; c = c.getSuperclass()) {
            try { var f = c.getDeclaredField(name); f.setAccessible(true); return f; } catch (e) { /* the superclass has it */ }
        }
        throw "no field " + name + " in " + o.getClass().getName();
    }
    function counter(name) { var n = new Int(); self.n[name] = n; return n; }
    var W7 = Java.type(L7 + "world.World"), W12 = Java.type(BR + "v1_12_2.bridge.WorldBridge1122");
    var world7 = function () { return W7.mcc$wrap(mc.level); }, world12 = function () { return W12.wrap(mc.level); };

    /** One particle of each version in front of the player; they live long. */
    self.particles = function (make7, make12) {
        var e7 = Java.type(L7 + "client.Minecraft").getMinecraft().effectRenderer, e12 = Java.type(L12 + "client.Minecraft").getMinecraft().effectRenderer;
        var p7 = make7(world7()), p12 = make12(world12());
        field(p7, "particleMaxAge").setInt(p7, 100000);
        field(p12, "particleMaxAge").setInt(p12, 100000);
        e7.addEffect(p7); e12.addEffect(p12);
        self.fx7.push(p7); self.fx12.push(p12);
        return "particles " + p7.getClass().getSimpleName() + " " + p12.getClass().getSimpleName();
    };
    /** Adds particles of the 1.12.2 mod that live for one tick only. */
    self.brief = function (makes) {
        var e = Java.type(L12 + "client.Minecraft").getMinecraft().effectRenderer;
        makes.forEach(function (make) { e.addEffect(make(world12())); });
        return "added " + makes.length;
    };
    /** The same for the 1.7.10 mod. */
    self.brief7 = function (makes) {
        var e = Java.type(L7 + "client.Minecraft").getMinecraft().effectRenderer;
        mc.executeBlocking(function () { makes.forEach(function (make) { e.addEffect(make(world7())); }); });
        return "added " + makes.length;
    };
    self.held7 = function (name) {
        var e = Java.type(L7 + "client.Minecraft").getMinecraft().effectRenderer, n = 0;
        mc.executeBlocking(function () { Java.from(field(e, "fxLayers").get(e)).forEach(function (l) { l.forEach(function (p) { if (p.getClass().getSimpleName() == name) n++; }); }); });
        return "held " + n;
    };
    /** How many particles of a class the 1.12.2 engine holds. */
    self.held = function (name) {
        var e = Java.type(L12 + "client.Minecraft").getMinecraft().effectRenderer, n = 0;
        mc.executeBlocking(function () { field(e, "particles").get(e).forEach(function (p) { if (p.getClass().getSimpleName() == name) n++; }); });
        return "held " + n;
    };
    /** Fresh bolts with an update of their own; 1.7.10's list drops one after 200 ticks, so with hold the world is frozen in the tick that places them. */
    self.bolts = function (hold) {
        var a = counter("bolt 1.7.10"), b = counter("bolt 1.12.2");
        var B7 = Java.extend(Java.type(L7 + "entity.effect.EntityLightningBolt")), B12 = Java.extend(Java.type(L12 + "entity.effect.EntityLightningBolt"));
        return onServer(function (l) {
            var w7 = W7.mcc$wrap(l), w12 = W12.wrap(l);
            var one = w7.addWeatherEffect(new B7(w7, 0.5, 149, 40.5) { onUpdate: function () { a.incrementAndGet(); } });
            var two = w12.addWeatherEffect(new B12(w12, 4.5, 149, 40.5, true) { onUpdate: function () { b.incrementAndGet(); } });
            if (hold) server.tickRateManager().setFrozen(true);
            return "bolts " + one + " " + two;
        });
    };
    /** The old villages count their own ticks. */
    self.villages = function () {
        return onServer(function (l) {
            var v7 = W7.mcc$wrap(l).getVillageCollection(), v12 = W12.wrap(l).getVillageCollection();
            var f7 = field(v7, "tickCounter"), f12 = field(v12, "tickCounter");
            self.n["villages 1.7.10"] = { get: function () { return f7.getInt(v7); } };
            self.n["villages 1.12.2"] = { get: function () { return f12.getInt(v12); } };
            return "villages";
        });
    };
    /** The dimensions' own code: 1.12.2's onWorldUpdateEntities on the server, both versions' updateWeather on the client. */
    self.providers = function () {
        var u = counter("dimension update 1.12.2"), w7 = counter("client weather 1.7.10"), w12 = counter("client weather 1.12.2");
        var P7 = Java.extend(Java.type(L7 + "world.WorldProviderSurface")), P12 = Java.extend(Java.type(L12 + "world.WorldProviderSurface"));
        var World12 = Java.type(L12 + "world.World");
        var said = onServer(function (l) {
            var w = W12.wrap(l), p = new P12() { onWorldUpdateEntities: function () { u.incrementAndGet(); } };
            p.setWorld(w); World12.mcc$set$provider(w, p);
            return "providers";
        });
        var seven = new P7() { updateWeather: function () { w7.incrementAndGet(); } }, twelve = new P12() { updateWeather: function () { w12.incrementAndGet(); } };
        // a class made by a script stands in the old game's package, where the layer looks for no weather of a mod: tell it there is one
        var own = Java.type(BR + "v1_7_10.bridge.EventBridge1710").class.getDeclaredField("OWN_WEATHER"); own.setAccessible(true);
        Java.type("java.lang.reflect.Array").setBoolean(own.get(null).get(seven.getClass()), 0, true);
        var T = Java.type(BR + "v1_12_2.dimension.DimensionTime1122").class, over = T.getDeclaredField("OVERRIDES"), legacy = T.getDeclaredField("LEGACY");
        over.setAccessible(true); legacy.setAccessible(true);
        Java.type("java.lang.reflect.Array").setBoolean(over.get(null).get(twelve.getClass()), 2, true);
        legacy.get(null).put(mc.level.dimension(), true);
        var c7 = world7(), c12 = world12();
        seven.registerWorld(c7); field(c7, "mcc$provider").set(c7, seven);
        twelve.setWorld(c12); World12.mcc$set$provider(c12, twelve);
        return said;
    };
    /** Textures drawn by code: 1.4.7's TextureFX and Beta's DynamicTexture, on the tile of lapis lazuli, which the scene does not show. */
    self.textures = function () {
        var a = counter("texture 1.4.7"), b = counter("texture Beta");
        var F = Java.extend(Java.type("legacyconnector.v1_6_4.net.minecraft.client.renderer.texturefx.TextureFX"));
        var D = Java.extend(Java.type("legacyconnector.vb1_7_3.net.minecraft.client.render.texture.DynamicTexture"));
        Java.type(BR + "v1_6_4.bridge.Animations147").register(new F(144) { onTick: function () { a.incrementAndGet(); } });
        Java.type(BR + "vb1_7_3.AnimationsB173").add(new D(144) { tick: function () { b.incrementAndGet(); } });
        return "textures";
    };
    /** The part of a tick that 1.12.2's Timer and Forge 1.20.1 answer, least and most over the drawn frames. */
    self.frames = function (on) {
        if (!on) { var r = frames; return "frames " + (r.n > 5) + " " + r.lo.toFixed(2) + " " + r.hi.toFixed(2) + " entity " + r.entity; }
        frames = { n: 0, lo: 9, hi: -9, entity: true, stand: Java.type("net.minecraft.world.entity.EntityType").ARMOR_STAND.create(mc.level) };
        return "frames counted";
    };
    var T12 = Java.type(L12 + "util.Timer"), F20 = Java.type("legacyconnector.v1_20_1.net.minecraftforge.client.MinecraftForgeClient");
    var C15 = Java.type(BR + "v1_15_2.migrate.Client1152");
    var timer = Java.type(L12 + "client.Minecraft").getMinecraft().timer;
    Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Java.type("net.neoforged.bus.api.EventPriority").NORMAL, false,
        Java.type("net.neoforged.neoforge.client.event.RenderFrameEvent.Post").class, new (Java.extend(Java.type("java.util.function.Consumer"), {
            accept: function (e) {
                if (frames == null) return;
                [T12.mcc$get$renderPartialTicks(timer), F20.getPartialTick()].forEach(function (v) { frames.lo = Math.min(frames.lo, v); frames.hi = Math.max(frames.hi, v); });
                frames.entity = frames.entity && C15.entityFrame(frames.stand) === 1.0
                    && C15.entityFrame(mc.player) === mc.getTimer().getGameTimeDeltaPartialTick(true);
                frames.n++;
            }
        }))());

    function now() {
        var out = {};
        for (var k in self.n) out[k] = Number(self.n[k].get());
        self.fx7.forEach(function (p, i) { out["particle 1.7.10 " + i] = field(p, "particleAge").getInt(p); });
        self.fx12.forEach(function (p, i) { out["particle 1.12.2 " + i] = field(p, "particleAge").getInt(p); });
        return out;
    }
    self.mark = function (name) { marks[name] = now(); return "marked " + name + " " + JSON.stringify(marks[name]); };
    /** What each counter gained since the mark: all between the least and the most asked for, or the ones that did not. */
    self.gained = function (name, least, most) {
        var was = marks[name], is = now(), all = 0, bad = [];
        for (var k in is) { all++; var d = is[k] - was[k]; if (d < least || d > most) bad.push(k + " +" + d); }
        return "GAINED " + all + " counters, " + (bad.length ? "not " + least + ".." + most + ": " + bad.join(", ") : "all " + least + ".." + most);
    };
    return self;
})();
