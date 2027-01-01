// for thrown1122-portals.txt: where the ball is, on the server
var TP = {
    was: null,
    entity: function () {
        var types = Java.type("net.minecraft.core.registries.BuiltInRegistries").ENTITY_TYPE, levels = server.getAllLevels().iterator();
        while (levels.hasNext()) {
            var all = levels.next().getAllEntities().iterator();
            while (all.hasNext()) {
                var e = all.next();
                if (String(types.getKey(e.getType())) === "botania:vine_ball") return e;
            }
        }
        return null;
    },
    ball: function () {
        var e = TP.entity();
        return e === null ? "no ball" : "BALL " + e.level().dimension().location() + " " + e.getX().toFixed(1) + " " + e.getY().toFixed(1) + " " + e.getZ().toFixed(1);
    },
    place: function () {
        var e = TP.entity();
        return e === null ? null : [e.getX(), e.getY(), e.getZ()];
    },
    moved: function () {
        var e = TP.entity();
        if (e === null || TP.was === null) return "no ball";
        var x = e.getX() - TP.was[0], y = e.getY() - TP.was[1], z = e.getZ() - TP.was[2];
        return "MOVED " + Math.sqrt(x * x + y * y + z * z).toFixed(1) + " as " + Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122").wrap(e).getClass().getName();
    },
    gateway: function (x, y, z) {
        // a block entity is there for the server's own thread only
        return String(server.submit(new (Java.type("java.util.function.Supplier"))({get: function () {
            var b = server.overworld().getBlockEntity(new (Java.type("net.minecraft.core.BlockPos"))(x, y, z));
            if (b === null) return "no gateway";
            var at = b.saveWithoutMetadata(server.registryAccess()).getIntArray("exit_portal");
            return "GATEWAY " + at[0] + " " + at[1] + " " + at[2];
        }})).get());
    }
};
