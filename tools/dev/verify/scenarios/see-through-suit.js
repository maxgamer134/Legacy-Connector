// What a half see-through suit looks like over the player, in numbers. Loaded by the see-through-* scenes.
// The face is measured in the middle of the picture, seen from the front before a red wall: the skin alone (none), the suit's picture opaque (full) and half see-through
// (half), a second layer alone (light) and both half see-through (both). Blending is a mean of two colours, so half and both can be worked out from the other three,
// also through stained glass. "hole" is what the same suit gives without the skin under it: the wall shows.
var SEE = (function () {
    var A = 128 / 255, kept = {}, Color = Java.type('java.lang.Integer');
    var ui = function (f) { var r = [null]; mc.executeBlocking(function () { try { r[0] = f(); } catch (e) { r[0] = 'error ' + e; } }); return r[0]; };
    var mean = function (image, cx, cy) {
        var c = [0, 0, 0], n = 0;
        for (var x = cx - 3; x < cx + 3; x++) for (var y = cy - 3; y < cy + 3; y++) {
            var p = image.getPixelRGBA(x, y);
            c[0] += p & 255; c[1] += p >> 8 & 255; c[2] += p >> 16 & 255; n++;
        }
        return [c[0] / n, c[1] / n, c[2] / n];
    };
    var mix = function (under, over) { return under.map(function (v, i) { return v + A * (over[i] - v); }); };
    var off = function (a, b) { return Math.round(Math.max(Math.abs(a[0] - b[0]), Math.abs(a[1] - b[1]), Math.abs(a[2] - b[2]))); };
    var say = function (c) { return c.map(function (v) { return Math.round(v); }).join(','); };
    return {
        source: function () { return 'source ' + mc.renderBuffers().bufferSource().getClass().getSimpleName(); },
        camera: function () { mc.options.setCameraType(Java.type('net.minecraft.client.CameraType').THIRD_PERSON_FRONT); mc.options.hideGui = true; return 'camera'; },
        keep: function (place, what) {
            return ui(function () {
                var t = mc.getMainRenderTarget(), image = Java.type('net.minecraft.client.Screenshot').takeScreenshot(t);
                try {
                    kept[place + what] = mean(image, t.width / 2 | 0, t.height / 2 | 0);
                    kept[place + what + 'wall'] = mean(image, t.width / 2 + t.height / 4 | 0, t.height / 2 | 0);
                } finally { image.close(); }
                return 'kept ' + place + ' ' + what + ' ' + say(kept[place + what]);
            });
        },
        judge: function (place) {
            var k = function (w) { return kept[place + w]; }, half = mix(k('none'), k('full')), both = mix(half, k('light'));
            var hole = mix(k('nonewall'), k('full'));
            return place + ' half ' + say(k('half')) + ' wanted ' + say(half) + ' hole ' + say(hole) + ' both ' + say(k('both')) + ' wanted ' + say(both)
                + ' apart ' + off(half, hole) + ' off ' + off(k('half'), half) + ' ' + off(k('both'), both);
        },
        // the time of a frame, in the middle of many
        time: function (frames) {
            var P = 'net.neoforged.neoforge.client.event.RenderFrameEvent$', B = Java.type('net.neoforged.neoforge.common.NeoForge').EVENT_BUS, EP = Java.type('net.neoforged.bus.api.EventPriority');
            var began = 0, all = [], S = Java.type('java.lang.System');
            SEE.times = all;
            B.addListener(EP.HIGHEST, false, Java.type(P + 'Pre').class, function (e) { began = S.nanoTime(); });
            B.addListener(EP.LOWEST, false, Java.type(P + 'Post').class, function (e) { if (began && all.length < frames) all.push((S.nanoTime() - began) / 1e6); });
            return 'timing';
        },
        timed: function () { var a = SEE.times.slice().sort(function (x, y) { return x - y; }); return 'frames ' + a.length + ' middle ' + a[a.length >> 1].toFixed(2) + ' ms, slow ' + a[a.length * 0.9 | 0].toFixed(2) + ' ms'; }
    };
})();
