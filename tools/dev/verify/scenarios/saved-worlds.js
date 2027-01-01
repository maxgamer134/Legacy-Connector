// What a world saved: helpers of the *-reopened scenarios. load(...)(mc) answers an object; everything it notes is kept in a file beside the world, since a restart forgets scripts.
(function (mc) {
    var T = Java.type, Files = T("java.nio.file.Files"), H = {}, log = T("org.slf4j.LoggerFactory").getLogger("SavedWorlds");
    var Str = T("java.lang.String"), Array = T("java.lang.reflect.Array");
    function server() { return mc.getSingleplayerServer(); }
    function folder(world) { return mc.gameDirectory.toPath().resolve("saves").resolve(world); }
    function onServer(f) {
        var out = ["none"], s = server();
        s.executeBlocking(function () { try { out[0] = "" + f(s); } catch (e) { out[0] = "failed " + e; log.warn("server", e); } });
        return out[0];
    }
    // the seed and the dimensions of level.dat, each with its generator and its biome source
    H.file = function (world, name) {
        var tag = T("net.minecraft.nbt.NbtIo").readCompressed(folder(world).resolve(name || "level.dat"), T("net.minecraft.nbt.NbtAccounter").unlimitedHeap()).getCompound("Data");
        if (!tag.contains("WorldGenSettings")) return "NO SETTINGS";
        var gen = tag.getCompound("WorldGenSettings"), dims = gen.getCompound("dimensions"), rows = [];
        for each (var key in dims.getAllKeys()) {
            var g = dims.getCompound(key).getCompound("generator");
            rows.push(key + "=" + g.getString("type") + "/" + g.getCompound("biome_source").getString("type"));
        }
        rows.sort();
        return "seed " + gen.getLong("seed") + " " + rows.length + " dimensions " + rows.join(" ");
    };
    // every running dimension: its generator, its biome source, and how high its land is at some places
    H.live = function () {
        return onServer(function (s) {
            var rows = [], types = T("net.minecraft.world.level.levelgen.Heightmap$Types");
            for each (var l in s.getAllLevels()) {
                var g = l.getChunkSource().getGenerator(), real = g;
                if (/WorldTypeGenerator|Seeded|CodeDimension/.test(g.getClass().getName())) real = g.forSeed(l.getSeed());
                var land = [];
                for (var i = 0; i < 6; i++) land.push(g.getBaseHeight(i * 611 - 1500, 900 - i * 377, types.WORLD_SURFACE_WG, l, l.getChunkSource().randomState()));
                rows.push(l.dimension().location() + "=" + real.getClass().getSimpleName() + "/" + real.getBiomeSource().getClass().getSimpleName() + "/" + land.join(","));
            }
            rows.sort();
            return "seed " + s.overworld().getSeed() + " " + rows.join(" ");
        });
    };
    H.keep = function (world) {
        var live = H.live();
        log.info("KEEP {} {}", world, live);
        Files.writeString(folder(world).resolve("saved-worlds.txt"), live);
        return "kept " + live.split(" ").length;
    };
    H.same = function (world) {
        var before = Files.readString(folder(world).resolve("saved-worlds.txt")), now = H.live();
        log.info("NOW {} {}", world, now);
        if (("" + before) == ("" + now)) return "same";
        var a = ("" + before).split(" "), b = ("" + now).split(" "), out = [];
        for (var i = 0; i < Math.max(a.length, b.length); i++) if (a[i] != b[i]) out.push(a[i] + " is " + b[i]);
        return "different: " + out.join("; ");
    };
    H.save = function () { return onServer(function (s) { return "saved " + s.saveEverything(true, true, true); }); };
    H.leave = function () {
        mc.execute(function () {
            var G = T("net.minecraft.client.gui.screens.GenericMessageScreen"), C = T("net.minecraft.network.chat.Component"), S = T("net.minecraft.client.gui.screens.TitleScreen");
            mc.level.disconnect();
            mc.disconnect(new G(C.translatable("menu.savingLevel")));
            mc.setScreen(new S());
        });
        return "left";
    };
    H.open = function (world) { mc.execute(function () { mc.createWorldOpenFlows().openWorld(world, function () {}); }); return "opening"; };
    // "in", or the screen that stands in the way
    H.where = function () { return mc.player != null && mc.level != null && mc.screen == null ? "in" : mc.screen == null ? "no" : "" + mc.screen.getClass().getSimpleName(); };
    // a copy of a world as the fault left it: level.dat, and the one before it, without the world's settings
    H.damage = function (world, copy) {
        var from = folder(world), to = folder(copy), all = Files.walk(from), n = 0;
        for each (var p in all.toArray()) {
            var q = to.resolve(from.relativize(p).toString());
            if (Files.isDirectory(p)) Files.createDirectories(q); else if (p.getFileName().toString() != "session.lock") { Files.copy(p, q); n++; }
        }
        for each (var name in ["level.dat", "level.dat_old"]) {
            var f = to.resolve(name);
            if (!Files.exists(f)) continue;
            var N = T("net.minecraft.nbt.NbtIo"), tag = N.readCompressed(f, T("net.minecraft.nbt.NbtAccounter").unlimitedHeap());
            tag.getCompound("Data").remove("WorldGenSettings");
            N.writeCompressed(tag, f);
        }
        return "copied " + (n > 0) + " " + H.file(copy);
    };
    return H;
})
