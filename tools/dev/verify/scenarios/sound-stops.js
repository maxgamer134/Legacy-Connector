// Only the master slider is up: the test client starts with every slider at 0, so a sound put under another slider is not heard.
// What the sound engine's sources really do, tick by tick: for sounds a mod stops before their file is read (#705).
var SS = (function () {
    var engineField, channelsField, sourceField;
    function field(type, name) { var f = type.getDeclaredField(name); f.setAccessible(true); return f; }
    var o = { want: "", clicks: {}, at: null, sliders: {}, tick: 0, over: 0, longest: 0, most: 0, story: [], last: "" };
    // refuses without OpenAL's silent backend; the engine starts nothing at a master volume of 0
    o.volume = function () {
        if (String(Java.type("java.lang.System").getenv("ALSOFT_DRIVERS")) != "null") return "refused: not the silent sound backend";
        mc.options.getSoundSourceOptionInstance(Java.type("net.minecraft.sounds.SoundSource").MASTER).set(Java.type("java.lang.Double").valueOf(0.01));
        return "volume set";
    };
    // the names of the sounds whose source plays right now, whether the engine still counts them or not
    o.playing = function () {
        var m = mc.getSoundManager(), out = [];
        engineField = engineField || field(m.getClass(), "soundEngine");
        var engine = engineField.get(m);
        channelsField = channelsField || field(engine.getClass(), "instanceToChannel");
        Java.from(channelsField.get(engine).entrySet().toArray()).forEach(function (e) {
            var name = String(e.getKey().getLocation());
            o.sliders[name] = String(e.getKey().getSource());
            if (name.indexOf(o.want) != 0) return;
            sourceField = sourceField || field(e.getValue().getClass(), "channel");
            var source = sourceField.get(e.getValue());
            if (source != null && source.playing()) out.push(name);
        });
        return out.sort();
    };
    o.watch = function (want) {
        o.want = want;
        Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Java.type("net.neoforged.bus.api.EventPriority").LOWEST, false,
            Java.type("net.neoforged.neoforge.client.event.ClientTickEvent$Post").class, new (Java.type("java.util.function.Consumer"))(function (ev) {
                try { o.step(); } catch (e) { log.info("SOUNDS failed " + e); }
            }));
        return "watching " + want;
    };
    o.step = function () {
        o.tick++;
        if (o.clicks[o.tick]) {
            var hit = new (Java.type("net.minecraft.world.phys.BlockHitResult"))(Java.type("net.minecraft.world.phys.Vec3").atCenterOf(o.at), Java.type("net.minecraft.core.Direction").UP, o.at, false);
            mc.gameMode.useItemOn(mc.player, Java.type("net.minecraft.world.InteractionHand").MAIN_HAND, hit);
        }
        var now = o.playing();
        o.over = now.length > 1 ? o.over + 1 : 0;
        o.longest = Math.max(o.longest, o.over);
        o.most = Math.max(o.most, now.length);
        var line = (o.clicks[o.tick] ? "click, " : "") + "[" + now.join(" ") + "]";
        if (line != o.last) { o.last = line; o.story.push(o.tick + ": " + line); }
    };
    // `count` clicks on the block, `apart` ticks between two, with every sound file unread again (the engine keeps read files)
    o.round = function (x, y, z, count, apart) {
        mc.getSoundManager().reload();
        o.at = new (Java.type("net.minecraft.core.BlockPos"))(x, y, z);
        o.clicks = {}; o.tick = 0; o.over = 0; o.longest = 0; o.most = 0; o.story = []; o.last = "";
        for (var i = 0; i < count; i++) o.clicks[20 + i * apart] = true;
        return "round of " + count;
    };
    // the source of a sound just stopped may still be read as playing in the tick of the next one: more than one tick together is a second sound
    o.say = function (title) {
        var now = o.playing(), r = title + ": together for " + (o.longest > 1 ? o.longest + " ticks, " + o.most + " at most" : "0 ticks") + ", now " + now.length + " [" + now.join(" ") + "]";
        log.info("SOUNDS " + r + " | " + o.story.join("; "));
        return r;
    };
    return o;
})();
