// A light a suit draws around the arm and the block the game puts into the hand after it, in numbers. Loaded by the light-hand scenes.
// 1.7.10 drew the suit's light first and the held block after it: where both lie, the block covers the light or is hidden behind it, and a mixture of the two is never seen.
// The same view four times: with a white and with a black block, without the light and with it. Where the light is there and the white block differs from both
// "nothing of the block" (the picture with the black one) and "the block alone" (the picture without the light), the block was drawn first and the light over it.
var HAND = (function () {
    var kept = {}, far = function (a, b) { return Math.max(Math.abs((a & 255) - (b & 255)), Math.abs((a >> 8 & 255) - (b >> 8 & 255)), Math.abs((a >> 16 & 255) - (b >> 16 & 255))); };
    // the arms sway with the age of who is seen: every picture is taken at the same one
    Java.type('net.neoforged.neoforge.common.NeoForge').EVENT_BUS.addListener(Java.type('net.neoforged.neoforge.client.event.RenderFrameEvent$Pre').class,
        function (e) { if (!mc.level) return; var all = mc.level.entitiesForRendering().iterator(); while (all.hasNext()) all.next().tickCount = 1000; });
    return {
        camera: function () {
            mc.options.setCameraType(Java.type('net.minecraft.client.CameraType').THIRD_PERSON_FRONT); mc.options.hideGui = true; mc.options.fov().set(30); return 'camera';
        },
        // an armour stand or a mob, seen by the player who stands before it
        figure: function () { mc.options.setCameraType(Java.type('net.minecraft.client.CameraType').FIRST_PERSON); mc.options.hideGui = true; mc.options.fov().set(30); return 'figure'; },
        keep: function (name) {
            var r = [null];
            mc.executeBlocking(function () {
                var image = Java.type('net.minecraft.client.Screenshot').takeScreenshot(mc.getMainRenderTarget());
                try { kept[name] = image.getPixelsRGBA(); r[0] = 'kept ' + name; } catch (e) { r[0] = 'error ' + e; } finally { image.close(); }
            });
            return r[0];
        },
        judge: function () {
            var w = kept.white, b = kept.black, lw = kept.lightwhite, lb = kept.lightblack, block = 0, light = 0, covered = 0, hidden = 0, mixed = 0;
            for (var i = 0; i < w.length; i++) {
                if (far(b[i], lb[i]) > 12) light++;
                if (far(w[i], b[i]) < 60) continue;
                block++;
                var same = far(lw[i], w[i]) <= 6, none = far(lw[i], lb[i]) <= 6;
                if (same) covered++; else if (none) hidden++; else mixed++;
            }
            return 'block ' + block + ' light ' + light + ' block alone ' + covered + ' block hidden ' + hidden + ' mixed ' + mixed;
        }
    };
})();
