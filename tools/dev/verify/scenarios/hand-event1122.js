// Measures what a 1.12.2 mod draws in RenderSpecificHandEvent (Epic Fight's body in first person): scenario real1122-epic-fight-hand.
var HAND = (function () {
    var RC = Java.type("org.kylebeep.legacyconnector.v1_7_10.client.RenderContext"), Neo = Java.type("net.neoforged.neoforge.client.event.RenderHandEvent");
    var Models = R.type("maninthehouse.epicfight.client.model.ClientModels"), Engine = R.type("maninthehouse.epicfight.client.ClientEngine");
    var FP = R.type("maninthehouse.epicfight.client.renderer.FirstPersonRenderer"), V4 = Java.type("org.joml.Vector4f"), M4 = Java.type("org.joml.Matrix4f");
    var RS = Java.type("com.mojang.blaze3d.systems.RenderSystem"), own = null;
    var self = { mode: "off", last: "none" };
    function n(v) { return Number(v).toFixed(2); }
    function row(m) { return ["m00", "m01", "m02", "m10", "m11", "m12", "m20", "m21", "m22", "m30", "m31", "m32"].map(function (k) { return n(m[k]); }).join(","); }
    function measure(e) {
        var p = Engine.INSTANCE.getPlayerData(), arm = p.getEntityModel(Models.LOGICAL_CLIENT).getArmature(), j = arm.getJointTransforms();
        var mesh = R.field(Models.LOGICAL_CLIENT.ENTITY_BIPED_FIRST_PERSON, "mesh"), pos = R.field(mesh, "positionList");
        var mvp = new M4(RS.getProjectionMatrix()).mul(RS.getModelViewMatrix()).mul(e.getPoseStack().last().pose());
        var lo = [9, 9, 9], hi = [-9, -9, -9];
        for (var i = 0; i < pos.length; i++) { lo[i % 3] = Math.min(lo[i % 3], pos[i]); hi[i % 3] = Math.max(hi[i % 3], pos[i]); }
        var ahead = mvp.transform(new V4(0, 0, -1, 1));
        return "vertices " + R.field(mesh, "vertexCount") + " indices " + R.field(mesh, "indexCount") + " box " + lo.map(n) + ".." + hi.map(n) + " joints " + j.length + " root " + row(j[0]) + " head " + row(j[9])
            + " ahead " + n(ahead.x) + "," + n(ahead.y) + "," + n(ahead.z) + "," + n(ahead.w) + " cull " + RC.cull();
    }
    /** How many vertices of the body are on the screen where the mod puts it: its own skinning and FirstPersonRenderer.render's rotation and translation. */
    function visible(e) {
        var p = Engine.INSTANCE.getPlayerData(), j = p.getEntityModel(Models.LOGICAL_CLIENT).getArmature().getJointTransforms();
        var mesh = R.field(Models.LOGICAL_CLIENT.ENTITY_BIPED_FIRST_PERSON, "mesh");
        var pos = R.field(mesh, "positionList"), counts = R.field(mesh, "weightCountList"), weights = R.field(mesh, "weightList"), ids = R.field(mesh, "jointIdList");
        var pitch = mc.player.getXRot(), down = pitch > 0 ? pitch / 90 : 0, play = p.getClientAnimator().getPlayer().getPlay(), action = R.type("maninthehouse.epicfight.animation.types.ActionAnimation").class.isInstance(play);
        var h = j[9], hz = h.m12 * mc.player.getEyeHeight() + h.m32, r0 = action ? 0 : j[0].m32, back = Math.min(hz - r0, 0); // render's own offset for the head
        if (hz > j[0].m32) back += j[0].m32 - hz;
        var m = new M4(RS.getProjectionMatrix()).mul(RS.getModelViewMatrix()).mul(e.getPoseStack().last().pose()).rotateX(pitch * Math.PI / 180)
            .translate(0, -mc.player.getEyeHeight() - 0.1 - 0.2 * down, 0.1 + 0.7 * down - back);
        var on = 0, w = 0, v = new V4();
        for (var i = 0; i < counts.length; i++) {
            var x = pos[i * 3], y = pos[i * 3 + 1], z = pos[i * 3 + 2], sx = 0, sy = 0, sz = 0;
            for (var k = 0; k < counts[i]; k++, w++) {
                var b = j[ids[w]], f = weights[w];
                sx += f * (b.m00 * x + b.m10 * y + b.m20 * z + b.m30);
                sy += f * (b.m01 * x + b.m11 * y + b.m21 * z + b.m31);
                sz += f * (b.m02 * x + b.m12 * y + b.m22 * z + b.m32);
            }
            m.transform(v.set(sx, sy, sz, 1));
            if (v.w > 0.05 && Math.abs(v.x) < v.w && Math.abs(v.y) < v.w) on++;
        }
        if (on > self.most) { self.most = on; }
        self.frames++;
        return "on screen " + on + (action ? " action " : " idle ") + play.getClass().getSimpleName();
    }
    self.most = 0;
    self.frames = 0;
    self.reset = function () { self.most = 0; self.frames = 0; return "reset"; };
    Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Java.type("net.neoforged.bus.api.EventPriority").HIGHEST, false, Neo.class,
        new (Java.extend(Java.type("java.util.function.Consumer"), { accept: function (e) {
            if (self.mode == "off" || String(e.getHand()) != "MAIN_HAND") return;
            try {
                if (self.mode == "ahead") {
                    if (own == null) own = new FP();
                    RC.beginWorld(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), Java.type("net.minecraft.client.renderer.texture.OverlayTexture").NO_OVERLAY);
                    try {
                        RC.setCull(true); // as the bridge has it
                        Java.type("legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager").translate(0.0, 0.4, -2.0);
                        own.render(Java.type("legacyconnector.v1_12_2.net.minecraft.client.Minecraft").mcc$get$player(Java.type("legacyconnector.v1_12_2.net.minecraft.client.Minecraft").getMinecraft()),
                            Engine.INSTANCE.getPlayerData(), null, e.getPartialTick());
                    } finally { RC.end(); }
                    e.setCanceled(true);
                }
                self.last = measure(e) + " " + visible(e);
            } catch (x) { self.last = "ERROR " + x; self.frames = -1000000; }
        } }))());
    return self;
})();
