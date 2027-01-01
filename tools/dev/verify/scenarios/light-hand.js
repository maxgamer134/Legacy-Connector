// A light a suit draws around the arm and the block the game puts into the hand after it, in numbers. Loaded by the light-hand scenes.
// 1.7.10 drew the suit's light first and the held block after it: where both lie, the block covers the light or is hidden behind it, and a mixture of the two is never seen.
// The same view four times: with a white and with a black block, without the light and with it. Where the light is there and the white block differs from both
// "nothing of the block" (the picture with the black one) and "the block alone" (the picture without the light), the block was drawn first and the light over it.
var HAND = (function () {
    var kept = {}, far = function (a, b) { return Math.max(Math.abs((a & 255) - (b & 255)), Math.abs((a >> 8 & 255) - (b >> 8 & 255)), Math.abs((a >> 16 & 255) - (b >> 16 & 255))); };
    // the arms sway with the player's age: every picture is taken at the same one
    Java.type('net.neoforged.neoforge.common.NeoForge').EVENT_BUS.addListener(Java.type('net.neoforged.neoforge.client.event.RenderFrameEvent$Pre').class,
        function (e) { if (mc.player) mc.player.tickCount = 1000; });
    // an old renderer that draws a light and then has the game draw an item behind it, in one call, as a pedestal or a stand does: RenderItem asks for the buffers the same way
    var stand = {block: null, light: false, error: 'none', drawn: 0};
    Java.type('net.neoforged.neoforge.common.NeoForge').EVENT_BUS.addListener(Java.type('net.neoforged.neoforge.client.event.RenderLivingEvent$Post').class, function (e) {
        if (!stand.block || e.getEntity() != mc.player) return;
        var C = Java.type('org.kylebeep.legacyconnector.v1_7_10.client.RenderContext'), pose = e.getPoseStack(), none = Java.type('net.minecraft.client.renderer.texture.OverlayTexture').NO_OVERLAY;
        C.beginWorld(pose, e.getMultiBufferSource(), e.getPackedLight(), none);
        try {
            if (stand.light) {
                var t = Java.type('legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator').instance;
                C.bindTexture(Java.type('net.minecraft.resources.ResourceLocation').parse('minecraft:textures/block/white_concrete.png'));
                C.setBlend(true); C.setBlendFunc(770, 1); C.setDepthWrite(false); C.setLighting(false); // added light: the kind a collecting mod draws last
                t.startDrawingQuads(); t.setColorRGBA(20, 50, 80, 255); // added to the white block it stays under full white
                t.addVertexWithUV(0.5, 1.0, 0.9, 0, 1); t.addVertexWithUV(1.3, 1.0, 0.9, 1, 1); t.addVertexWithUV(1.3, 1.4, 0.9, 1, 0); t.addVertexWithUV(0.5, 1.4, 0.9, 0, 0);
                t.draw(); C.setDepthWrite(true); C.setBlendFunc(770, 771); C.setBlend(false); C.setLighting(true);
            }
            pose.pushPose(); pose.translate(1.3, 1.2, 0.0); pose.scale(1.6, 1.6, 1.6);
            mc.getItemRenderer().renderStatic(stand.block, Java.type('net.minecraft.world.item.ItemDisplayContext').FIXED, e.getPackedLight(), none, pose, C.buffers(), mc.level, 0);
            pose.popPose(); stand.drawn++;
        } catch (x) { stand.error = '' + x; } finally { C.end(); }
    });
    return {
        stand: function (block, light) {
            var I = Java.type('net.minecraft.world.item.Items');
            stand.light = light; stand.drawn = 0;
            stand.block = block == 'none' ? null : new (Java.type('net.minecraft.world.item.ItemStack'))(block == 'white' ? I.WHITE_CONCRETE : I.BLACK_CONCRETE);
            return 'stand ' + block + ' ' + light;
        },
        standing: function () { return 'drawn ' + (stand.drawn > 0) + ' error ' + stand.error; },
        camera: function () {
            mc.options.setCameraType(Java.type('net.minecraft.client.CameraType').THIRD_PERSON_FRONT); mc.options.hideGui = true; mc.options.fov().set(30); return 'camera';
        },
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
