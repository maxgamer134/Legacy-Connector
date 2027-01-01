// What Armored Arms 1.12.2 has chosen to draw over the bare arm (scenario hand-event1122-sleeves).
function sleeves() {
    return R.client(function () {
        function why(t) {
            while (t.getCause() != null) t = t.getCause();
            return t + " at " + Java.from(t.getStackTrace()).slice(0, 6).join(" < ");
        }
        function call(o, name, args) {
            for (var c = o.getClass(); c != null; c = c.getSuperclass()) {
                var ms = Java.from(c.getDeclaredMethods());
                for (var i = 0; i < ms.length; i++) {
                    if (ms[i].getName() != name || ms[i].getParameterCount() != args.length || ms[i].isBridge()) continue;
                    ms[i].setAccessible(true);
                    try { ms[i].invoke(o, Java.to(args, "java.lang.Object[]")); return "ok"; } catch (e) { return why(e); }
                }
            }
            return "no " + name;
        }
        var pipeline = R.type("com.artur114.armoredarms.main.ArmoredArms").ARMORED_ARMS.pipeline(), engine = R.field(pipeline, "engine");
        var out = "pipeline " + pipeline.getClass().getSimpleName(), layers = R.field(engine, "sortedLayers"), armor = null;
        for (var i = 0; i < layers.size(); i++) if (layers.get(i).getClass().getSimpleName() == "ArmRenderLayerArmor") armor = layers.get(i);
        if (armor == null) return out + " no armour layer of " + layers.size();
        var model = R.field(armor, "model"), killed = R.field(armor, "killingArmor");
        out += " render " + R.field(armor, "render") + " off " + R.field(armor, "deactivated") + " model " + (model ? model.getClass().getSimpleName() : "none") + " given up " + killed;
        if (killed.size() > 0) {
            killed.clear();
            out += " | tick: " + call(armor, "tryTick", [engine]) + " | render: " + call(armor, "tryRender", [engine, R.type("com.artur114.armoredarms.core.api.EnumHandSideAA").RIGHT]);
        }
        return out;
    });
}
