// What a chunk is built of and looks like: HOOKS.quads(x, y, z), HOOKS.colour(dx, dy), HOOKS.loaded(ids)
var HOOKS = (function () {
    var J = function (n) { return Java.type(n); }, BP = J("net.minecraft.core.BlockPos"), DIR = J("net.minecraft.core.Direction").values();
    var DATA = J("net.neoforged.neoforge.client.model.data.ModelData").EMPTY, RANDOM = J("net.minecraft.util.RandomSource");
    function onClient(f) { var r = "not run"; mc.executeBlocking(function () { try { r = f(); } catch (e) { r = "error " + e; } }); return r; }
    function count(model, state) {
        var n = 0;
        model.getRenderTypes(state, RANDOM.create(1), DATA).forEach(function (type) {
            n += model.getQuads(state, null, RANDOM.create(1), DATA, type).size();
            for (var i = 0; i < 6; i++) n += model.getQuads(state, DIR[i], RANDOM.create(1), DATA, type).size();
        });
        return n;
    }
    /** The faces the chunk builder is given for the block there, and those of its own model. */
    function quads(x, y, z) {
        return onClient(function () {
            var at = new BP(x, y, z), state = mc.level.getBlockState(at), own = mc.getBlockRenderer().getBlockModel(state);
            var drawn = J("org.kylebeep.legacyconnector.v1_12_2.client.MeshReplaced1122").of(own, mc.level, at, state);
            return "drawn " + (count(drawn, state) | 0) + " own " + (count(own, state) | 0);
        });
    }
    /** More faces than its own model has: a model drew something besides. A block handed on in two layers counts twice as well. */
    function more(x, y, z) { var t = quads(x, y, z), m = /^drawn (\d+) own (\d+)$/.exec(t); return m ? (+m[1] > +m[2] ? "more: " : "no more: ") + t : t; }
    /** The mean colour of 9 by 9 pixels that far from the middle of the picture, in hundredths of its height. */
    function rgb(dx, dy) {
        var i = J("net.minecraft.client.Screenshot").takeScreenshot(mc.getMainRenderTarget());
        try {
            var w = i.getWidth(), h = i.getHeight(), cx = (w / 2 + dx * h / 100) | 0, cy = (h / 2 + dy * h / 100) | 0, c = [0, 0, 0];
            for (var x = -4; x <= 4; x++) for (var y = -4; y <= 4; y++) { var p = i.getPixelRGBA(cx + x, cy + y); c[0] += p & 255; c[1] += p >> 8 & 255; c[2] += p >> 16 & 255; }
            return c.map(function (v) { return (v / 81) | 0; });
        } finally { i.close(); }
    }
    function colour(dx, dy) {
        return onClient(function () {
            var c = rgb(dx, dy), r = c[0], g = c[1], b = c[2];
            var name = r + g + b < 40 ? "black" : r - b > 50 && g - b > 30 && r + g > 300 ? "yellow" : r - b > 50 ? "orange" : b - r > 25 ? "blue" : Math.abs(r - b) < 20 && Math.abs(r - g) < 20 ? "grey" : "other";
            return name + " " + c.join(" ");
        });
    }
    /** Earth on a stone floor: brown has clearly more red than blue, stone as much of both. */
    function brown(dx, dy) { return onClient(function () { var c = rgb(dx, dy), d = c[0] - c[2]; return (d > 25 ? "brown " : Math.abs(d) < 12 ? "grey " : "other ") + c.join(" "); }); }
    function loaded(ids) { var L = J("legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader"); return ids.map(function (i) { return i + " " + L.isModLoaded(i); }).join(", "); }
    return { quads: quads, more: more, colour: colour, brown: brown, loaded: loaded, onClient: onClient };
})();
