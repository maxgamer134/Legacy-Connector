// The reactor stabiliser of an old mod (Draconic Evolution, 1.7.10): its glowing parts are display lists drawn with GL lighting off, the others lists with lighting on,
// all turned by the way the block faces. Loaded by unlit-list1710.txt.
var LISTS = (function () {
    var want = {facing: 2, glow: 0}, kept = {}, fault = '', BP = Java.type('net.minecraft.core.BlockPos'), at = new BP(0, 150, 0), name = 'none';
    var tile = function () { var b = mc.level.getBlockEntity(at); return b == null ? null : b.legacy(); };
    // the tile turns its wheels and sets its glow in its own tick: before every frame they get the values to look at, standing still
    Java.type('net.neoforged.neoforge.common.NeoForge').EVENT_BUS.addListener(Java.type('net.neoforged.bus.api.EventPriority').LOWEST, false,
        Java.type('net.neoforged.neoforge.client.event.RenderFrameEvent$Pre').class, function (e) {
            try {
                var t = mc.level == null ? null : tile();
                if (t == null) return;
                t.coreRotation = 0; t.ringRotation = 0; t.coreSpeed = 0; t.ringSpeed = 0; t.facingDirection = want.facing; t.modelIllumination = want.glow;
            } catch (x) { fault = ' fault ' + x; }
        });
    var mean = function (p, of) {
        var c = 0, n = 0;
        for (var i = 0; i < p.length; i++) if (of(i)) { c += (p[i] & 255) + (p[i] >> 8 & 255) + (p[i] >> 16 & 255); n++; }
        return [n, n ? c / n / 3 : 0];
    };
    return {
        place: function () {
            server.executeBlocking(function () {
                var R = Java.type('net.minecraft.core.registries.BuiltInRegistries').BLOCK;
                R.keySet().forEach(function (k) { if (k.getNamespace() == 'draconicevolution' && /reactorstabili[sz]er$/.test(k.getPath())) name = k.getPath(); });
                if (name != 'none') server.overworld().setBlock(at, R.get(Java.type('net.minecraft.resources.ResourceLocation').fromNamespaceAndPath('draconicevolution', name)).defaultBlockState(), 3);
            });
            return 'placed ' + name;
        },
        there: function () { var t = tile(); return t == null ? 'NO TILE' : 'tile ' + t.getClass().getSimpleName() + fault; },
        set: function (facing, glow) { want.facing = facing; want.glow = glow; return 'set ' + facing + ' ' + glow; },
        keep: function (what) {
            var r = ['none'];
            mc.executeBlocking(function () {
                var image = Java.type('net.minecraft.client.Screenshot').takeScreenshot(mc.getMainRenderTarget());
                try { kept[what] = image.getPixelsRGBA(); } finally { image.close(); }
                r[0] = 'kept ' + what + ' picture ' + Java.type('java.util.Arrays').hashCode(kept[what]) + fault;
            });
            return r[0];
        },
        // the same side of the model, once upright and once upside down: the points the glow changes are the unlit lists
        glow: function (up, down) {
            var g = function (k) { var on = kept[k + 'on'], dark = kept[k + 'off']; return mean(on, function (i) { return on[i] != dark[i]; }); }, a = g(up), b = g(down);
            return 'glow ' + (b[1] / a[1]).toFixed(2) + ' of the upright one, ' + a[0] + ' and ' + b[0] + ' points, ' + a[1].toFixed(1) + ' and ' + b[1].toFixed(1);
        }
    };
})();
