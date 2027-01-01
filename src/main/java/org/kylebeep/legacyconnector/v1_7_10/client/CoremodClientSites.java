package org.kylebeep.legacyconnector.v1_7_10.client;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * The client places of {@link CoremodSites} that are a NeoForge event on the modern game (generic: the hooks come from the list the loader made of
 * what legacy coremods put into Minecraft's own classes). Nothing is registered without a listed hook.
 */
public final class CoremodClientSites {
    private static boolean started;
    private static boolean factoriesAsked;

    private CoremodClientSites() {}

    public static void register(IEventBus gameBus) {
        if (CoremodSites.Client.MOVEMENT_INPUT.listed()) gameBus.addListener(CoremodClientSites::onMovementInput);
        if (CoremodSites.Client.FOG_COLOR_HOOK.listed()) gameBus.addListener(CoremodClientSites::onFogColor);
        if (CoremodSites.Client.CAMERA_END.listed() || CoremodSites.Client.CAMERA_START.listed()) gameBus.addListener(CoremodClientSites::onCameraAngles);
        if (CoremodSites.Client.USE_CLICK.listed()) {
            gameBus.addListener((InputEvent.InteractionKeyMappingTriggered e) -> {
                // 1.7.10's rightClickMouse, first thing: true drops the click
                if (e.isUseItem() && CoremodSites.Client.USE_CLICK.active() && CoremodSites.Client.USE_CLICK.cancels()) {
                    e.setSwingHand(false);
                    e.setCanceled(true);
                }
            });
        }
        if (CoremodSites.Client.FIRST_PERSON_ARM.listed() || CoremodSites.Client.FIRST_PERSON_ARM_DRAWS.listed() || CoremodSites.Client.FIRST_PERSON_ARM_END.listed()
                || CoremodSites.Client.FIRST_PERSON_ARM_START.listed())
            gameBus.addListener(net.neoforged.bus.api.EventPriority.LOW, CoremodClientSites::onRenderArm);
        if (CoremodSites.Client.GAME_STARTED.listed()) {
            gameBus.addListener((ClientTickEvent.Post e) -> {
                // 1.7.10's startGame, last thing: the first tick on which the mods' classes can be called
                if (started || !CoremodSites.Client.GAME_STARTED.active()) return;
                started = true;
                CoremodSites.Client.GAME_STARTED.fire();
            });
        }
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.Client.GUI_FACTORY.listed()) {
            gameBus.addListener((ClientTickEvent.Post e) -> {
                // the first tick on which the mods' classes can be called
                if (factoriesAsked || !org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.Client.GUI_FACTORY.active()) return;
                factoriesAsked = true;
                LegacyConfigScreens.registerAnswered();
            });
        }
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.Client.WORLD_ENTITIES.listed()) gameBus.addListener(CoremodClientSites::onEntityPass);
        if (CoremodSites.Client.BOW_FULL_DRAW.listed() || CoremodSites.Client.BOW_HALF_DRAW.listed()) wrapBowPull();
        if (CoremodSites.Client.CONTAINER_KEY.listed()) {
            gameBus.addListener((ScreenEvent.KeyPressed.Post e) -> {
                // 1.7.10's keyTyped took the character and the key in one call; a key press has no character yet
                if (e.getScreen() instanceof AbstractContainerScreen<?> && CoremodSites.Client.CONTAINER_KEY.active()) {
                    CoremodSites.Client.CONTAINER_KEY.fire((char) 0, KeyCodes.fromGlfw(e.getKeyCode()));
                }
            });
        }
    }

    /**
     * {@link CoremodSites.Client#BOW_FULL_DRAW} / {@link CoremodSites.Client#BOW_HALF_DRAW}: the bow's {@code pull} property (registered by vanilla, or
     * by a mod before) wrapped, through the registration a mod would use; for a player drawing the bow its value goes through
     * {@link CoremodSites.Client#bowPull}.
     */
    private static void wrapBowPull() {
        var id = net.minecraft.resources.ResourceLocation.withDefaultNamespace("pull");
        var original = net.minecraft.client.renderer.item.ItemProperties.getProperty(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOW), id);
        if (original == null) return;
        net.minecraft.client.renderer.item.ItemProperties.register(net.minecraft.world.item.Items.BOW, id, (stack, level, entity, seed) -> {
            float pull = original.call(stack, level, entity, seed);
            if (!(entity instanceof net.minecraft.world.entity.player.Player player) || player.getUseItem() != stack) return pull;
            return CoremodSites.Client.bowPull(pull, stack.getUseDuration(player) - player.getUseItemRemainingTicks(), player);
        });
    }

    /**
     * {@link CoremodSites.Client#FIRST_PERSON_ARM}: the main arm of the local player, drawn by the hook in the legacy render context at the arm's pose.
     * {@link CoremodSites.Client#FIRST_PERSON_ARM_DRAWS} may leave the game's arm out; with {@link CoremodSites.Client#FIRST_PERSON_ARM_END} the game's arm
     * is drawn here (the event stands where the game draws it) so that the end hooks come after it, as in 1.7.10. The game's arm is drawn through the
     * renderer's own method, which posts the event again: that inner event is left to the game ({@link #drawingArm}).
     */
    private static void onRenderArm(net.neoforged.neoforge.client.event.RenderArmEvent e) {
        var player = e.getPlayer();
        if (drawingArm || e.isCanceled() || handFailures > 5 || player != net.minecraft.client.Minecraft.getInstance().player || e.getArm() != player.getMainArm()
                || !(CoremodSites.Client.FIRST_PERSON_ARM.active() || CoremodSites.Client.FIRST_PERSON_ARM_DRAWS.active() || CoremodSites.Client.FIRST_PERSON_ARM_END.active()
                        || CoremodSites.Client.FIRST_PERSON_ARM_START.active() || org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.active()))
            return;
        if (!(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer legacy)) return;
        var renderer = legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager.instance.mcc$playerRenderer();
        RenderContext.beginWorld(callerStack(e.getPoseStack()), e.getMultiBufferSource(), e.getPackedLight(), net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        RenderContext.push();
        var armPose = RenderContext.pose().last();
        armPose.pose().set(e.getPoseStack().last().pose());
        armPose.normal().set(e.getPoseStack().last().normal());
        RenderContext.bindModernSkin(player.getSkin().texture()); // renderItemInFirstPerson bound the skin before renderFirstPersonArm; legacy boxes are 64x32
        try {
            if (CoremodSites.Client.FIRST_PERSON_ARM.active() && CoremodSites.Client.FIRST_PERSON_ARM.cancels(renderer, legacy)) {
                e.setCanceled(true);
                return;
            }
            if (CoremodSites.Client.FIRST_PERSON_ARM_START.active()) CoremodSites.Client.FIRST_PERSON_ARM_START.fire(renderer, legacy);
            boolean draws = !CoremodSites.Client.FIRST_PERSON_ARM_DRAWS.active() || !CoremodSites.Client.FIRST_PERSON_ARM_DRAWS.vetoes(renderer, legacy);
            // a hook that moved the matrix and leaves the arm to the game (a gun's recoil) moved the game's arm
            e.getPoseStack().last().pose().set(RenderContext.pose().last().pose());
            e.getPoseStack().last().normal().set(RenderContext.pose().last().normal());
            // a hook that put its own parts in the model's arm: the arm is drawn through them (the legacy renderer's 1.7.10 arm)
            // or an add-on of the old player renderer hook API that draws the arm
            boolean legacyArm = draws && renderer != null && e.getArm() == net.minecraft.world.entity.HumanoidArm.RIGHT
                    && (legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer.mcc$partsReplaced(renderer.modelBipedMain)
                            || org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.takesHand(renderer));
            if (!CoremodSites.Client.FIRST_PERSON_ARM_END.active() && !legacyArm) {
                if (!draws) e.setCanceled(true);
                return;
            }
            e.setCanceled(true);
            if (!legacyArm && renderer != null && renderer.modelBipedMain != null) {
                // 1.7.10's renderFirstPersonArm posed the player model (onGround 0, all angles 0) between its head and its tail: an end hook copies
                // the model's arm into a suit's arm, and the model otherwise holds the pose of its last third-person use
                renderer.modelBipedMain.onGround = 0.0F;
                renderer.modelBipedMain.setRotationAngles(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F, legacy);
            }
            if (legacyArm) {
                drawingArm = true; // the renderer's own arm is the game's when the model has its stock parts, and posts this event again
                try {
                    renderer.renderFirstPersonArm(legacy);
                } finally {
                    drawingArm = false;
                }
            } else if (draws && net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player)
                    instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer arm) {
                drawingArm = true;
                try {
                    if (e.getArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) arm.renderRightHand(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), player);
                    else arm.renderLeftHand(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), player);
                } finally {
                    drawingArm = false;
                }
                // a modern mod poses the arm inside the game's own method (Palladium's animations): what the end hooks draw over the arm (a suit) goes with it
                followArm(e.getPoseStack(), RenderContext.pose());
            }
            if (CoremodSites.Client.FIRST_PERSON_ARM_END.active()) CoremodSites.Client.FIRST_PERSON_ARM_END.fire(renderer, legacy);
        } catch (RuntimeException | LinkageError ex) {
            if (handFailures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods").warn("A coremod hook failed (first person arm)", ex);
        } finally {
            RenderContext.endModernSkin();
            RenderContext.end();
        }
    }

    /** The hooks' matrix becomes the one the game's arm was drawn with. */
    static void followArm(com.mojang.blaze3d.vertex.PoseStack arm, com.mojang.blaze3d.vertex.PoseStack hooks) {
        hooks.last().pose().set(arm.last().pose());
        hooks.last().normal().set(arm.last().normal());
    }

    /**
     * A stack holding the matrix below the arm's: 1.7.10's renderItemInFirstPerson pushed once before it placed the arm, so a hook that pops and pushes
     * again draws at the camera (Fisk's Superheroes draws a suit's heads-up display so). The legacy context never pops below the matrix it was begun
     * with, so it begins with that one and the arm's is pushed on top.
     */
    static com.mojang.blaze3d.vertex.PoseStack callerStack(com.mojang.blaze3d.vertex.PoseStack arm) {
        var below = new com.mojang.blaze3d.vertex.PoseStack();
        boolean nested = !arm.clear();
        var pose = new org.joml.Matrix4f(arm.last().pose());
        var normal = new org.joml.Matrix3f(arm.last().normal());
        if (nested) arm.popPose();
        below.last().pose().set(arm.last().pose());
        below.last().normal().set(arm.last().normal());
        if (nested) {
            arm.pushPose();
            arm.last().pose().set(pose);
            arm.last().normal().set(normal);
        }
        return below;
    }

    private static int handFailures;
    /** While {@link #onRenderArm} draws the game's arm (render thread only). */
    private static boolean drawingArm;
    /** While a render hook is asked as for a remote player: the legacy {@code Minecraft.thePlayer} answers null. */
    public static volatile boolean hideLocalPlayer;

    /** {@link CoremodSites.Client#HAND_ITEMS_END}: the legacy drawing code gets the legacy render context at the camera. */
    public static void handItemsEnd(float partialTick, com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        if (!(CoremodSites.Client.HAND_ITEMS_END.active() || CoremodSites.Client.HAND_RENDERED.active()) || handFailures > 5) return;
        var mc = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        if (mc == null || mc.entityRenderer == null) return;
        RenderContext.beginWorld(pose, buffers, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        try {
            CoremodSites.Client.HAND_ITEMS_END.fire(mc.entityRenderer.itemRenderer, partialTick);
            if (CoremodSites.Client.HAND_RENDERED.active()) CoremodSites.Client.HAND_RENDERED.fire(partialTick, 0);
        } catch (RuntimeException | LinkageError e) {
            if (handFailures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods").warn("A coremod hook failed (first person items)", e);
        } finally {
            RenderContext.end();
        }
    }

    /** The world-space places drawn from {@code RenderLevelStageEvent}: hooks that ran at the start of the particle pass. */
    static void onEntityPass(net.neoforged.neoforge.client.event.RenderLevelStageEvent e) {
        // 1.7.10 called renderEntities twice a frame: pass 0 after the opaque blocks, pass 1 after the translucent ones
        var stage = e.getStage();
        int pass = stage == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS ? 0
                : stage == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS ? 1 : -1;
        if (pass < 0 || handFailures > 5) return;
        var site = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.Client.WORLD_ENTITIES;
        if (!site.active()) return;
        var game = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        if (game == null || !(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$renderViewEntity(game)
                instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase viewer)) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        var cam = e.getCamera().getPosition();
        var origin = RenderEvents1710.legacyOrigin(e.getCamera(), partial);
        RenderEvents1710.renderPosition(origin);
        var buffers = net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource();
        var pose = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.stagePose(e.getModelViewMatrix());
        RenderEvents1710.toOrigin(pose, origin, cam);
        var frustum = new legacyconnector.v1_7_10.net.minecraft.client.renderer.culling.Frustrum();
        frustum.setPosition(origin.x, origin.y, origin.z);
        int previous = legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.mcc$swapRenderPass(pass);
        RenderContext.beginWorld(pose, buffers, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        try {
            site.fire(game.renderGlobal, viewer, frustum, partial); // the game draws its entities whatever a hook answers
        } catch (RuntimeException | LinkageError ex) {
            if (handFailures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods").warn("A coremod hook failed (before the entities)", ex);
        } finally {
            RenderContext.end();
            legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.mcc$set$renderPass(previous);
            buffers.endBatch();
        }
    }

    /** {@link CoremodSites.Client#BEFORE_PARTICLES}. */
    public static void worldStage(net.neoforged.neoforge.client.event.RenderLevelStageEvent e) {
        if (!CoremodSites.Client.BEFORE_PARTICLES.active() || handFailures > 5) return;
        var buffers = net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource();
        var pose = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.stagePose(e.getModelViewMatrix());
        RenderEvents1710.toOrigin(pose, RenderEvents1710.legacyOrigin(e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false)), e.getCamera().getPosition());
        RenderContext.beginWorld(pose, buffers, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        try {
            CoremodSites.Client.BEFORE_PARTICLES.fire(e.getPartialTick().getGameTimeDeltaPartialTick(false));
        } catch (RuntimeException | LinkageError ex) {
            if (handFailures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods").warn("A coremod hook failed (before the particles)", ex);
        } finally {
            RenderContext.end();
            buffers.endBatch();
        }
    }

    /** {@link CoremodSites.Client#SCREEN_OVERLAYS}. */
    public static void screenOverlays(com.mojang.blaze3d.vertex.PoseStack pose) {
        if (!CoremodSites.Client.SCREEN_OVERLAYS.active() || handFailures > 5) return;
        var mc = net.minecraft.client.Minecraft.getInstance();
        var buffers = mc.renderBuffers().bufferSource();
        RenderContext.beginWorld(pose, buffers, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        try {
            CoremodSites.Client.SCREEN_OVERLAYS.fire(mc.getTimer().getGameTimeDeltaPartialTick(false));
        } catch (RuntimeException | LinkageError ex) {
            if (handFailures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods").warn("A coremod hook failed (screen overlays)", ex);
        } finally {
            RenderContext.end();
            buffers.endBatch();
        }
    }

    /** {@link CoremodSites.Client#PLAYER_TRANSLATION}: the legacy drawing code moves and scales the pose of the player model before it is rotated. */
    public static void playerTranslation(net.minecraft.world.entity.player.Player player, com.mojang.blaze3d.vertex.PoseStack pose) {
        if (!CoremodSites.Client.PLAYER_TRANSLATION.active() || handFailures > 5) return;
        RenderContext.beginWorld(pose, net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource(), net.minecraft.client.renderer.LightTexture.FULL_BRIGHT,
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        // 1.7.10 drew the local player relative to the camera and its hooks branch on "is this the local player" (and then ignore the position they are
        // given); the modern game draws every player at its feet like a remote one, so the hook is asked as for a remote player
        hideLocalPlayer = true;
        try {
            CoremodSites.Client.PLAYER_TRANSLATION.fire(null, EntityBridge.wrap(player), 0.0, 0.0, 0.0);
        } catch (RuntimeException | LinkageError ex) {
            if (handFailures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods").warn("A coremod hook failed (player render translation)", ex);
        } finally {
            hideLocalPlayer = false;
            RenderContext.end();
        }
    }

    /** {@link CoremodSites.Client#LIVING_PLACED}: the legacy drawing code scales or moves the pose of a living entity the game's own renderer draws. */
    public static void livingPlaced(net.minecraft.world.entity.LivingEntity living, com.mojang.blaze3d.vertex.PoseStack pose) {
        if (!CoremodSites.Client.LIVING_PLACED.active()) return;
        RenderContext.beginWorld(pose, net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource(), net.minecraft.client.renderer.LightTexture.FULL_BRIGHT,
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        try {
            CoremodSites.Client.LIVING_PLACED.fire(EntityBridge.wrap(living));
        } finally {
            RenderContext.end();
        }
    }

    /** {@link CoremodSites.Client#ROTATE_CORPSE}: the legacy drawing code rotates the pose of the player model. */
    public static void rotateCorpse(net.minecraft.world.entity.player.Player player, com.mojang.blaze3d.vertex.PoseStack pose, float partialTick) {
        if (!CoremodSites.Client.ROTATE_CORPSE.active() || handFailures > 5) return;
        RenderContext.beginWorld(pose, net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource(), net.minecraft.client.renderer.LightTexture.FULL_BRIGHT,
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        try {
            CoremodSites.Client.ROTATE_CORPSE.fire(EntityBridge.wrap(player), partialTick);
        } catch (RuntimeException | LinkageError ex) {
            if (handFailures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods").warn("A coremod hook failed (player model rotations)", ex);
        } finally {
            RenderContext.end();
        }
    }

    private static void onFogColor(net.neoforged.neoforge.client.event.ViewportEvent.ComputeFogColor e) {
        net.minecraft.world.level.Level level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return;
        net.minecraft.world.phys.Vec3 fog = CoremodSites.Client.colorHook(CoremodSites.Client.FOG_COLOR_HOOK, level);
        if (fog == null) return;
        e.setRed((float) fog.x);
        e.setGreen((float) fog.y);
        e.setBlue((float) fog.z);
    }

    private static final org.joml.Vector3f EULER = new org.joml.Vector3f();
    private static int cameraFailures;

    /**
     * {@link CoremodSites.Client#CAMERA_END}: the rotations the hook draws are taken as roll, yaw and pitch of the camera.
     * {@link CoremodSites.Client#CAMERA_START}: the rotation the hook draws comes before the camera's own (1.7.10 view = hook turn x pitch x yaw), so it
     * is composed with the camera's angles exactly and the result split back into roll, pitch and yaw ({@link #turnView}).
     */
    private static void onCameraAngles(net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles e) {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (cameraFailures > 5 || e.getCamera().getEntity() != player || player == null || player.isSpectator()) return;
        if (CoremodSites.Client.CAMERA_END.active()) {
            var legacy = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
            var renderer = legacy == null ? null : legacy.entityRenderer;
            org.joml.Matrix4f m = drawnTurn(() -> CoremodSites.Client.CAMERA_END.fire((float) e.getPartialTick(), renderer), "camera orientation");
            if (m != null) {
                m.getEulerAnglesZYX(EULER);
                e.setRoll(e.getRoll() + (float) Math.toDegrees(EULER.z));
                e.setYaw(e.getYaw() + (float) Math.toDegrees(EULER.y));
                e.setPitch(e.getPitch() + (float) Math.toDegrees(EULER.x));
            }
        }
        if (CoremodSites.Client.CAMERA_START.active()) {
            var mc = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
            if (mc == null || mc.entityRenderer == null) return;
            org.joml.Matrix4f m = drawnTurn(() -> CoremodSites.Client.CAMERA_START.fire(mc.entityRenderer, (float) e.getPartialTick()), "camera orientation (start)");
            if (m != null) {
                float[] angles = turnView(new org.joml.Matrix3f(m), e.getRoll(), e.getPitch(), e.getYaw(), seenFromTheFront());
                e.setRoll(angles[0]);
                e.setPitch(angles[1]);
                e.setYaw(angles[2]);
            }
        }
    }

    /**
     * {@link CoremodSites.Client#PROJECTION_TURN} and {@link CoremodSites.Client#VIEW_SHIFT}: the transform the site's hooks draw with GL calls, or null
     * when they draw none (or fail). Captured in the model view mode whatever mode legacy code left set (between frames a mod's renderer may leave the
     * projection mode, which would send the calls to the emulated legacy projection instead); the mode is put back after.
     */

    public static org.joml.Matrix4f drawnBy(CoremodSites.Site site, float partialTick) {
        return site.listed() && site.active() ? drawn(() -> site.fire(partialTick)) : null;
    }

    /** What a hook draws with GL calls into the view transform, as a matrix to multiply in; null for nothing. */
    public static org.joml.Matrix4f drawn(Runnable hook) {
        if (cameraFailures > 5) return null;
        com.mojang.blaze3d.vertex.PoseStack scratch = new com.mojang.blaze3d.vertex.PoseStack();
        int mode = RenderContext.modelViewMode();
        RenderContext.beginWorld(scratch, null, 0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        try {
            hook.run();
            org.joml.Matrix4f m = scratch.last().pose();
            return (m.properties() & org.joml.Matrix4fc.PROPERTY_IDENTITY) != 0 || m.equals(new org.joml.Matrix4f(), 1.0E-6F) ? null : new org.joml.Matrix4f(m);
        } catch (RuntimeException | LinkageError ex) {
            if (cameraFailures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods").warn("A coremod hook failed (view transform)", ex);
            return null;
        } finally {
            RenderContext.end();
            RenderContext.restoreMatrixMode(mode);
        }
    }

    /** The turn a camera hook draws with GL calls (in the model view mode, as {@link #drawnBy}), or null when it drew none (or failed). */
    private static org.joml.Matrix4f drawnTurn(Runnable hook, String what) {
        com.mojang.blaze3d.vertex.PoseStack scratch = new com.mojang.blaze3d.vertex.PoseStack();
        int mode = RenderContext.modelViewMode();
        RenderContext.beginWorld(scratch, null, 0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        try {
            hook.run();
            org.joml.Matrix4f m = scratch.last().pose();
            if (m.m00() == 1.0F && m.m11() == 1.0F && m.m22() == 1.0F && m.m01() == 0.0F && m.m02() == 0.0F && m.m12() == 0.0F) return null;
            return m;
        } catch (RuntimeException | LinkageError ex) {
            if (cameraFailures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods").warn("A coremod hook failed (" + what + ")", ex);
            return null;
        } finally {
            RenderContext.end();
            RenderContext.restoreMatrixMode(mode);
        }
    }

    /** Whether the game turns the camera round after the camera event (yaw + 180, pitch and roll the other way): the third person view from the front. */
    static boolean seenFromTheFront() {
        return net.minecraft.client.Minecraft.getInstance().options.getCameraType().isMirrored();
    }

    /**
     * {@link #turnView(org.joml.Matrix3f, float, float, float)} for angles the game still turns round ({@link #seenFromTheFront}). 1.7.10 drew the hook's turn
     * in front of that half turn as well, so it belongs to the view that is seen: put before the angles as they come, a bank to the left was one to the right.
     */
    static float[] turnView(org.joml.Matrix3f turn, float roll, float pitch, float yaw, boolean front) {
        if (!front) return turnView(turn, roll, pitch, yaw);
        float[] seen = turnView(turn, -roll, -pitch, yaw + 180.0F);
        return new float[] {-seen[0], -seen[1], seen[2] - 180.0F};
    }

    /**
     * A view-space turn {@code turn} put in front of the camera's rotation, as roll, pitch and yaw in degrees. The view of 1.21.1 (and 1.7.10's GL order) is
     * Rz(roll) Rx(pitch) Ry(yaw + 180); {@code turn x} that is split again into the same three factors. Scale in the hook's matrix is dropped.
     */
    static float[] turnView(org.joml.Matrix3f turn, float roll, float pitch, float yaw) {
        org.joml.Matrix3d rotation = new org.joml.Matrix3d().set(turn.getNormalizedRotation(new org.joml.Quaterniond()));
        // the camera's own roll is part of orientCamera, so it comes after the hook's turn (fold's roll would come before it)
        float[] angles = LegacyCameraAngles.fold(rotation.rotateZ(Math.toRadians(roll)), 0.0F, pitch, yaw);
        // keep the yaw next to the camera's (the camera interpolates it; a jump of 360 is no turn)
        angles[2] = yaw + net.minecraft.util.Mth.wrapDegrees(angles[2] - yaw);
        return angles;
    }

    /** EntityPlayerSP.onLivingUpdate right after the keyboard was read: hooks see (and may change) the player's movement input. */
    private static void onMovementInput(MovementInputUpdateEvent e) {
        if (!(e.getEntity() instanceof LocalPlayer local) || local.isSpectator() || !CoremodSites.Client.MOVEMENT_INPUT.active()) return;
        if (!(EntityBridge.wrap(local) instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP view)) return;
        var in = e.getInput();
        var legacy = view.movementInput;
        legacy.moveForward = in.forwardImpulse;
        legacy.moveStrafe = in.leftImpulse;
        legacy.jump = in.jumping;
        legacy.sneak = in.shiftKeyDown;
        CoremodSites.Client.MOVEMENT_INPUT.fire(view, legacy);
        // a hook that held the player back or took a key away
        if (legacy.moveForward != in.forwardImpulse) in.forwardImpulse = legacy.moveForward;
        if (legacy.moveStrafe != in.leftImpulse) in.leftImpulse = legacy.moveStrafe;
        if (legacy.jump != in.jumping) in.jumping = legacy.jump;
        if (legacy.sneak != in.shiftKeyDown) in.shiftKeyDown = legacy.sneak;
    }
}
