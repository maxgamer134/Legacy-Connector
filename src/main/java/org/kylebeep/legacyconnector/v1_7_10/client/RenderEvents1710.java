package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.DrawBlockHighlightEvent;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderWorldLastEvent;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * World-render events for legacy mods: {@link RenderWorldLastEvent} once the level is drawn (overlays draw in world space
 * relative to the camera, as 1.7.10 code did with {@code RenderManager.renderPosX}) and {@link DrawBlockHighlightEvent}.
 */
public final class RenderEvents1710 {
    private RenderEvents1710() {}

    public static void register() {
        org.kylebeep.legacyconnector.client.WorldLastDepth.listens(() -> MinecraftForge.EVENT_BUS.mcc$hasListeners(RenderWorldLastEvent.class));
        NeoForge.EVENT_BUS.addListener(RenderEvents1710::onStage);
        NeoForge.EVENT_BUS.addListener(RenderEvents1710::onHighlight);
        NeoForge.EVENT_BUS.addListener(RenderEvents1710::onEntityHighlight);
        HostedOutline.register(org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.class::isInstance);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) ->
                legacyconnector.v1_7_10.net.minecraft.client.shader.ShaderGroup.mcc$newFrame());
        // legacy code reads the movement keys as plain fields of thePlayer.movementInput: mirror them before the client tick handlers run
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.client.event.ClientTickEvent.Pre e) -> {
            var local = Minecraft.getInstance().player;
            if (local != null && EntityBridge.wrap(local) instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP sp) {
                sp.mcc$unpinEye();
                sp.mcc$syncInput();
            }
        });
        // before the coremod hooks, which stood behind the read
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, RenderEvents1710::onInput);
    }

    private static boolean inputFailed;

    private static void onInput(net.neoforged.neoforge.client.event.MovementInputUpdateEvent e) {
        if (inputFailed || !(e.getEntity() instanceof net.minecraft.client.player.LocalPlayer local)
                || !(EntityBridge.wrap(local) instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP sp)) return;
        try {
            sp.mcc$steer(e.getInput(), local.isMovingSlowly(), (float) local.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.SNEAKING_SPEED));
        } catch (RuntimeException | LinkageError ex) {
            inputFailed = true;
            org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("The movement input {} failed; the game's keys count again", sp.movementInput.getClass().getName(), ex);
        }
    }

    private static void onStage(RenderLevelStageEvent e) {
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            LegacyDimensionEffects.lowerSky(e);
            legacyconnector.v1_7_10.net.minecraft.client.renderer.ActiveRenderInfo.mcc$update(e.getCamera().getYRot(), e.getCamera().getXRot());
            var window = Minecraft.getInstance().getWindow();
            legacyconnector.v1_7_10.net.minecraft.client.renderer.ActiveRenderInfo.mcc$updateMatrices(
                    e.getModelViewMatrix(), e.getProjectionMatrix(), window.getWidth(), window.getHeight());
            legacyconnector.v1_7_10.net.minecraft.util.Timer.mcc$frame(e.getPartialTick().getGameTimeDeltaPartialTick(false));
            legacyconnector.v1_7_10.net.minecraft.client.Minecraft.debugFPS = Minecraft.getInstance().getFps();
            // the drawing origin, as 1.7.10 cached it every frame: legacy code draws world-space things relative to these (Fisk's
            // Heroes' tentacles, beams and trails were drawn as far from the player as the player is from the world origin)
            var cam = e.getCamera().getPosition();
            pinEye(e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
            var origin = legacyOrigin(e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
            LegacyEntityRenderer.updateRenderManager(origin, null);
            renderPosition(origin);
            // 1.7.10 unprojected the middle of the screen: where the camera is from the origin
            legacyconnector.v1_7_10.net.minecraft.client.renderer.ActiveRenderInfo.objectX = (float) (cam.x - origin.x);
            legacyconnector.v1_7_10.net.minecraft.client.renderer.ActiveRenderInfo.objectY = (float) (cam.y - origin.y);
            legacyconnector.v1_7_10.net.minecraft.client.renderer.ActiveRenderInfo.objectZ = (float) (cam.z - origin.z);
            LegacyBlockEntityRenderer.startFrame();
        }
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES && CoremodSites.Client.BEFORE_PARTICLES.listed()) CoremodClientSites.worldStage(e);
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        try {
            worldLast(e);
        } finally {
            runPostChain(e.getPartialTick().getGameTimeDeltaPartialTick(false));
        }
    }

    /**
     * The post-processing chain legacy code put on {@code EntityRenderer.theShaderGroup} (often by writing the field directly):
     * 1.7.10 ran it over the finished world every frame. It runs after the world and RenderWorldLastEvent,
     * as there; the first-person hand, which 1.7.10 drew before the chain, is drawn after it here.
     */
    private static void runPostChain(float partialTicks) {
        var legacy = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        var renderer = legacy == null ? null : legacy.entityRenderer;
        var group = renderer == null ? null : renderer.getShaderGroup();
        if (group == null) return;
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
        com.mojang.blaze3d.systems.RenderSystem.resetTextureMatrix();
        try {
            group.loadShaderGroup(partialTicks);
        } finally {
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
            com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        }
    }

    private static void worldLast(RenderLevelStageEvent e) {
        if (!MinecraftForge.EVENT_BUS.mcc$hasListeners(RenderWorldLastEvent.class)) {
            unpinEye();
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        var cam = e.getCamera().getPosition();
        var origin = legacyOrigin(e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
        renderPosition(origin);
        var buffers = mc.renderBuffers().bufferSource();
        // Camera-relative and turned to the camera: at this stage neither the pose stack nor RenderSystem's model-view matrix
        // holds the camera rotation (only the event's model-view does), so everything legacy code drew here was unrotated
        // (Thaumcraft's particles and beams appeared turned by the camera's pitch and yaw, away from where they belong).
        var pose = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.stagePose(e.getModelViewMatrix());
        toOrigin(pose, origin, cam);
        RenderContext.beginWorld(pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        RenderContext.disableLightmap();
        // renderWorld switched GL_CULL_FACE on again before it posted this event. Glow shells built of many see-through boxes count on it: with both
        // sides of each box drawn they came out twice as strong, a solid tube that hid the beams' cores
        RenderContext.setCull(true);
        RenderContext.setFog(false); // and GL_FOG off (after the translucent blocks, and again after clouds seen from above): beams and outlines keep their colour far away
        org.kylebeep.legacyconnector.client.WorldLastDepth.draw(() -> {
            try {
                MinecraftForge.EVENT_BUS.post(new RenderWorldLastEvent(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().renderGlobal,
                        e.getPartialTick().getGameTimeDeltaPartialTick(false)));
            } catch (RuntimeException | LinkageError ex) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("A RenderWorldLastEvent handler failed: {}", ex.toString());
            }
        }, () -> {
            try {
                RenderContext.end();
                buffers.endBatch();
            } finally {
                unpinEye();
            }
        });
    }

    /**
     * 1.7.10's two copies of the drawing origin, RenderManager's and the block entity dispatcher's. They were always the same point; a handler takes either (one
     * that took the dispatcher's was off by the camera's distance in third person while only the first followed {@link #legacyOrigin}).
     */
    public static void renderPosition(net.minecraft.world.phys.Vec3 at) {
        RenderManager.renderPosX = at.x;
        RenderManager.renderPosY = at.y;
        RenderManager.renderPosZ = at.z;
        legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.staticPlayerX = at.x;
        legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.staticPlayerY = at.y;
        legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.staticPlayerZ = at.z;
    }

    /**
     * Where 1.7.10's world drawing had its origin: the viewing player's interpolated position (its posY is the eye), also in third person,
     * where the camera stands behind it. Handlers that offset by the player's position instead of RenderManager's (most of them) drew
     * everything shifted by the camera's distance in F5. In first person this is the camera, less what a mod's size change lifted it ({@link #lift}).
     * The place handed to a renderer, RenderManager's and the tile entity dispatcher's positions, the particles' and the pose all start here. Another view
     * entity's posY is not its eye: its yOffset is not the client player's 1.62, and orientCamera lifted the view by the difference.
     */
    public static net.minecraft.world.phys.Vec3 legacyOrigin(net.minecraft.client.Camera camera, float partial) {
        var cam = camera.getPosition();
        var local = Minecraft.getInstance().player;
        var viewer = camera.getEntity();
        if (viewer == null) return cam;
        if (viewer != local) {
            var legacy = EntityBridge.wrap(viewer);
            return new net.minecraft.world.phys.Vec3(net.minecraft.util.Mth.lerp(partial, viewer.xOld, viewer.getX()),
                    net.minecraft.util.Mth.lerp(partial, viewer.yOld, viewer.getY()) + (legacy == null ? 0.0 : legacy.mcc$yShift()),
                    net.minecraft.util.Mth.lerp(partial, viewer.zOld, viewer.getZ()));
        }
        return clientPlayerOrigin(cam, camera.isDetached(), lift, new net.minecraft.world.phys.Vec3(net.minecraft.util.Mth.lerp(partial, local.xo, local.getX()),
                net.minecraft.util.Mth.lerp(partial, local.yo, local.getY()), net.minecraft.util.Mth.lerp(partial, local.zo, local.getZ())), local.getEyeHeight() - appliedChange(local));
    }

    /** {@link #legacyOrigin} while the client's own player is the view entity: {@code feet} is its interpolated place, {@code eye} its height without a mod's change. */
    static net.minecraft.world.phys.Vec3 clientPlayerOrigin(net.minecraft.world.phys.Vec3 camera, boolean thirdPerson, double lifted, net.minecraft.world.phys.Vec3 feet, double eye) {
        if (thirdPerson) return feet.add(0.0, eye, 0.0);
        return lifted == 0.0 ? camera : camera.subtract(0.0, lifted, 0.0);
    }

    /** {@link #legacyOrigin(net.minecraft.client.Camera, float)} of the frame being drawn. */
    public static net.minecraft.world.phys.Vec3 legacyOrigin(float partial) {
        return legacyOrigin(Minecraft.getInstance().gameRenderer.getMainCamera(), partial);
    }

    /**
     * How far the origin is from the camera for something drawn {@code at} from the camera, when that is where {@code place} is in the world; nothing for any other
     * draw (a menu's model), which 1.7.10 had at 0, 0, 0.
     */
    public static net.minecraft.world.phys.Vec3 worldShift(net.minecraft.world.phys.Vec3 at, net.minecraft.world.phys.Vec3 place, net.minecraft.world.phys.Vec3 origin,
            net.minecraft.world.phys.Vec3 camera) {
        return at.distanceToSqr(place.subtract(camera)) < 1.0E-4 ? origin.subtract(camera) : net.minecraft.world.phys.Vec3.ZERO;
    }

    /** {@link #worldShift(net.minecraft.world.phys.Vec3, net.minecraft.world.phys.Vec3, net.minecraft.world.phys.Vec3, net.minecraft.world.phys.Vec3)} in the frame being drawn. */
    public static net.minecraft.world.phys.Vec3 worldShift(net.minecraft.world.phys.Vec3 at, net.minecraft.world.phys.Vec3 place, float partial) {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        return worldShift(at, place, legacyOrigin(camera, partial), camera.getPosition());
    }

    /** Moves a pose that starts at the camera to the origin. */
    public static void toOrigin(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.world.phys.Vec3 origin, net.minecraft.world.phys.Vec3 camera) {
        if (origin != camera) pose.translate(origin.x - camera.x, origin.y - camera.y, origin.z - camera.z);
    }

    /**
     * How far a mod lifted this frame's first person camera: its {@code eyeHeight} change, which the modern eye holds, plus the {@code yOffset} of its
     * renderer. 1.7.10 moved only the view by these; posY and the drawing origin stayed 1.62 above the feet, and the mod adds the change to them itself, so an
     * origin at the lifted eye counted it twice (a giant suit's beams left above its head).
     */
    private static double lift;

    private static double appliedChange(net.minecraft.client.player.LocalPlayer local) {
        return EntityBridge.wrap(local) instanceof EntityPlayer p ? p.mcc$appliedEyeChange() : 0.0;
    }

    /**
     * The local player's legacy posY at the camera's real eye for this frame's world render (EntityPlayerSP.mcc$pinEye): in first person the
     * camera's own smoothed eye height, otherwise the player's, both without a mod's {@link #lift}. One place for every legacy renderer that works from the player's posY.
     */
    private static void pinEye(net.minecraft.client.Camera camera, float partial) {
        var local = Minecraft.getInstance().player;
        lift = 0.0;
        if (local == null || !(EntityBridge.wrap(local) instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP sp)) return;
        double applied = sp.mcc$appliedEyeChange();
        boolean ownEye = camera.getEntity() == local && !camera.isDetached();
        double held = ownEye ? LegacyRendererOverrides.heldEyeChange(camera, local, partial) : applied;
        lift = held + LegacyRendererOverrides.cameraRaise(local, held);
        double eye = ownEye
                ? camera.getPosition().y - net.minecraft.util.Mth.lerp(partial, local.yOld, local.getY()) - lift
                : local.getEyeHeight() - applied;
        if (eye > 0.05 && eye < 4.0) sp.mcc$pinEye(eye);
    }

    /** Back to 1.7.10's fixed eye level for game logic (also before every client tick, in case a frame ended early). */
    static void unpinEye() {
        var local = Minecraft.getInstance().player;
        if (local != null && EntityBridge.wrap(local) instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP sp) sp.mcc$unpinEye();
    }

    private static void onHighlight(RenderHighlightEvent.Block e) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getBlockState(e.getTarget().getBlockPos()).getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter b
                && b.hidesOutline(level, e.getTarget().getBlockPos())) {
            e.setCanceled(true); // an aura node is targetable but has no outline, as in 1.7.10
        }
        if (postHighlight(e)) e.setCanceled(true);
    }

    /** Forge posted the event for an entity under the crosshair too (a mod draws its own box on a part or a frame); there is no outline to cancel then. */
    private static void onEntityHighlight(RenderHighlightEvent.Entity e) {
        if (!Minecraft.getInstance().options.hideGui) postHighlight(e);
    }

    /** True when a handler cancelled. */
    private static boolean postHighlight(RenderHighlightEvent e) {
        if (!MinecraftForge.EVENT_BUS.mcc$hasListeners(DrawBlockHighlightEvent.class) || Minecraft.getInstance().player == null) return false;
        MovingObjectPosition target = LegacyHits.of(e.getTarget());
        if (target == null) return false;
        EntityPlayer player = (EntityPlayer) EntityBridge.wrap(Minecraft.getInstance().player);
        ItemStack held = ItemStack.mcc$wrap(Minecraft.getInstance().player.getMainHandItem());
        var legacy = new DrawBlockHighlightEvent(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().renderGlobal, player, target, 0, held,
                Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        // Handlers draw in world space relative to the camera (Thaumcraft's goggles show the aspects of a jar or crucible
        // over it): without a render context their drawing went nowhere.
        var cam = e.getCamera().getPosition();
        var origin = legacyOrigin(e.getCamera(), e.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        renderPosition(origin);
        // The last block entity's batch is usually still pending here. A handler changes the real GL state first (Thermal Dynamics' cover and
        // servo previews switch the depth mask off) and its first draw then flushed that batch under it: strongboxes turned see-through (#311)
        if (e.getMultiBufferSource() instanceof net.minecraft.client.renderer.MultiBufferSource.BufferSource pending) pending.endLastBatch();
        var pose = e.getPoseStack();
        pose.pushPose();
        toOrigin(pose, origin, cam);
        RenderContext.beginWorld(pose, e.getMultiBufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        RenderContext.startHighlightEvent();
        try {
            return MinecraftForge.EVENT_BUS.post(legacy);
        } catch (RuntimeException | LinkageError ex) {
            RenderContext.failed();
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("A DrawBlockHighlightEvent handler failed: {}", ex.toString());
        } finally {
            RenderContext.end();
            pose.popPose();
        }
        return false;
    }
}
