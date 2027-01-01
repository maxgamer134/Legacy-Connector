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
        // beside the body and inside the field (a ball, 0.2 of the picture's height in radius around 0.6 of it), the mean of many pictures: what it adds to a black wall.
        // One picture in five ticks: the mod moves its pattern by ticks, and only over 300 of them is the mean steady (38.0 within 0.3; over 140 ticks it scatters by 3).
        gather: function (what, pictures) {
            var all = [0, 0, 0], n = 0, last = -5, E = Java.type('net.neoforged.neoforge.client.event.RenderFrameEvent$Post'), B = Java.type('net.neoforged.neoforge.common.NeoForge').EVENT_BUS;
            kept[what] = null;
            B.addListener(Java.type('net.neoforged.bus.api.EventPriority').LOWEST, false, E.class, function (e) {
                if (n >= pictures || mc.player == null || Math.abs(mc.player.tickCount - last) < 5) return;
                last = mc.player.tickCount;
                var t = mc.getMainRenderTarget(), image = Java.type('net.minecraft.client.Screenshot').takeScreenshot(t);
                try { for (var i = -2; i <= 2; i++) { var c = mean(image, t.width / 2 + t.height * 0.12 | 0, t.height * (0.53 + i * 0.03) | 0); for (var k = 0; k < 3; k++) all[k] += c[k] / 5; } }
                finally { image.close(); }
                if (++n == pictures) kept[what] = all.map(function (v) { return v / n; });
            });
            return 'gathering ' + what;
        },
        gathered: function (what) { return kept[what] ? 'gathered ' + what : 'not yet'; },
        // The mod draws the ball twice, with the picture moving at two speeds, and the old game showed its near side only: each time picture * colour * strength is added.
        // The picture of 1.7.10 is opaque and grey, 126.7 of 255 in the mean.
        field: function (what, colour, strength) {
            var add = kept[what].map(function (v, i) { return v - kept.bare[i]; }), one = colour.map(function (c) { return 2 * 126.7 * strength * c / 255; });
            return what + ' adds ' + add.map(function (v) { return v.toFixed(1); }).join(',') + ' wanted ' + one.map(function (v) { return v.toFixed(1); }).join(',') + ' off ' + off(add, one);
        },
        // the colour most of the changed points have, against the picture without the thing
        picture: function () {
            return ui(function () {
                var image = Java.type('net.minecraft.client.Screenshot').takeScreenshot(mc.getMainRenderTarget());
                try { SEE.bare = image.getPixelsRGBA(); SEE.wide = image.getWidth(); } finally { image.close(); }
                return 'picture ' + SEE.bare.length;
            });
        },
        changed: function (what) {
            return ui(function () {
                var image = Java.type('net.minecraft.client.Screenshot').takeScreenshot(mc.getMainRenderTarget()), now;
                try { now = image.getPixelsRGBA(); } finally { image.close(); }
                var count = {}, best = 0, top = null, all = 0;
                for (var i = 0; i < now.length; i++) if (now[i] != SEE.bare[i]) {
                    var key = now[i] + ':' + SEE.bare[i], c = count[key] = (count[key] || 0) + 1;
                    all++;
                    if (c > best) { best = c; top = [now[i], SEE.bare[i]]; }
                }
                if (!top) return what + ' changed 0';
                var rgb = function (p) { return [p & 255, p >> 8 & 255, p >> 16 & 255]; };
                kept[what] = rgb(top[0]); kept[what + 'under'] = rgb(top[1]);
                return what + ' changed ' + all + ' most ' + best + ' ' + say(kept[what]) + ' over ' + say(kept[what + 'under']);
            });
        },
        over: function (what, colour, strength) {
            var want = kept[what + 'under'].map(function (v, i) { return v + strength * (colour[i] - v); });
            return what + ' is ' + say(kept[what]) + ' wanted ' + say(want) + ' off ' + off(kept[what], want);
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
