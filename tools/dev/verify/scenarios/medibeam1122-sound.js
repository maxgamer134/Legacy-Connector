// Helpers of the scenario medibeam1122-sound (#178): what the sound engine is set to, and which sounds it was offered and then really played.
var LCM = (function () {
    var SoundSource = Java.type("net.minecraft.sounds.SoundSource"), Wrapped = Java.type("org.kylebeep.legacyconnector.v1_7_10.client.LegacyAttenuation");
    var Tickable = Java.type("net.minecraft.client.resources.sounds.TickableSoundInstance"), Priority = Java.type("net.neoforged.bus.api.EventPriority");
    var Consumer = Java.type("java.util.function.Consumer"), Bus = Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS;
    var offered = new (Java.type("java.util.concurrent.CopyOnWriteArrayList"))(), active = new (Java.type("java.util.concurrent.ConcurrentHashMap"))();
    var self = {};
    function unwrapped(s) {
        if (!Wrapped.class.isInstance(s)) return s;
        var field = s.getClass().getDeclaredField("inner");
        field.setAccessible(true);
        return field.get(s);
    }
    /** control: a sound the scene plays itself; legacy: the test mod's, tickable or plain. Null for every other sound. */
    function kind(s) {
        var id = String(s.getLocation());
        if (id == "lctestmedibeam:weapon") return "weapon";
        // a positioned sound arrives in the layer's fall-off wrapper, itself a tickable one: what it wraps says which it is
        if (id.indexOf("lctestmedibeam:") == 0) return "legacy-" + (Tickable.class.isInstance(unwrapped(s)) ? "tickable" : "plain");
        if (id == "minecraft:entity.arrow.hit_player") return "control-plain";
        if (id == "minecraft:item.elytra.flying") return "control-tickable";
        return null;
    }
    Bus.addListener(Priority.LOWEST, false, Java.type("net.neoforged.neoforge.client.event.sound.PlaySoundEvent").class, new (Java.extend(Consumer, {
        accept: function (e) { var s = e.getSound(); if (s != null && kind(s) != null) offered.add(s); }
    }))());
    Bus.addListener(Priority.NORMAL, false, Java.type("net.neoforged.neoforge.client.event.ClientTickEvent.Post").class, new (Java.extend(Consumer, {
        accept: function (e) {
            for (var i = 0; i < offered.size(); i++) {
                var s = offered.get(i);
                if (mc.getSoundManager().isActive(s) || mc.getSoundManager().isActive(Wrapped.playing(s))) active.put(kind(s), true);
            }
        }
    }))());
    function set(source, value) { mc.options.getSoundSourceOptionInstance(source).set(java.lang.Double.valueOf(value)); }
    /** The game's own options; the null audio driver of the test games keeps them silent. */
    self.volume = function (value) {
        mc.executeBlocking(function () { set(SoundSource.MASTER, value); set(SoundSource.NEUTRAL, value); set(SoundSource.AMBIENT, value); set(SoundSource.PLAYERS, value); });
        return "volume " + value;
    };
    self.engine = function () {
        var field = mc.getSoundManager().getClass().getDeclaredField("soundEngine");
        field.setAccessible(true);
        var engine = field.get(mc.getSoundManager()), loaded = engine.getClass().getDeclaredField("loaded");
        loaded.setAccessible(true);
        return "ENGINE loaded " + loaded.get(engine) + " master " + mc.options.getSoundSourceVolume(SoundSource.MASTER)
            + " neutral " + mc.options.getSoundSourceVolume(SoundSource.NEUTRAL);
    };
    /** The two vanilla controls, by the game's own SoundManager. */
    self.controls = function () {
        mc.executeBlocking(function () {
            var SE = Java.type("net.minecraft.sounds.SoundEvents");
            mc.getSoundManager().play(Java.type("net.minecraft.client.resources.sounds.SimpleSoundInstance").forUI(SE.ARROW_HIT_PLAYER, 1.0));
            var Elytra = Java.type("net.minecraft.client.resources.sounds.ElytraOnPlayerSoundInstance");
            mc.getSoundManager().play(new Elytra(mc.player));
        });
        return "controls ordered";
    };
    self.played = function (name) { return name + " offered " + offered.stream().anyMatch(function (s) { return kind(s) == name; }) + " active " + active.containsKey(name); };
    /** Whether a sound of this kind is playing now. */
    self.now = function (name) {
        return name + " playing " + offered.stream().anyMatch(function (s) { return kind(s) == name && mc.getSoundManager().isActive(s); });
    };
    return self;
})();
