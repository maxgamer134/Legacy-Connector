package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.slf4j.LoggerFactory;

/**
 * A legacy mod that REPLACED the player renderer ({@code RenderingRegistry.registerEntityRenderingHandler(EntityPlayer.class, new MyRenderPlayer())}, a
 * {@code RenderPlayer} subclass: player-model and render add-ons) draws every player itself in 1.7.10. The modern player renderer knows nothing of the
 * registration, so the mod's renderer never ran. This draws the player with the registered renderer, at the camera-relative position 1.7.10 passed, and
 * the caller cancels the modern draw; when the renderer throws the modern player is drawn instead (and the renderer is dropped after repeated failures).
 *
 * <p>A subclass that keeps the stock player model only adds to the player (DragonAPI's {@code CustomPlayerRenderer} draws a glow over some
 * players and is vanilla for everyone else). Drawing the player through the legacy model would lose what the game's renderer has and 1.7.10
 * had not: the 64x64 skin (the legacy model maps a 64x32 one, so every box showed the wrong part of the skin), slim arms, the skin's outer
 * layers, held items, capes and the other mods' layers. For such a renderer the game draws the player and the legacy renderer runs after it
 * for its additions only ({@link RenderPlayer#mcc$additionsOnly}). A renderer with a model of its own (player-model mods) still replaces the draw.
 */
public final class LegacyPlayerRendererOverride {
    private static final int MAX_FAILURES = 5;
    private static int failures;
    private static boolean logged;

    private LegacyPlayerRendererOverride() {}

    /** The renderer a mod registered for players, or null (vanilla's own, none, or one that failed repeatedly). */
    public static Render registered() {
        if (failures >= MAX_FAILURES) return null;
        return orRemodelled(resolveRenderer(legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer.class,
                RenderManager.instance::registeredRenderer));
    }

    /**
     * The renderer a mod registered for this player's legacy class or any {@code EntityPlayer} superclass of it
     * (e.g. a no-op renderer registered for a camera/view dummy player subclass).
     */
    public static Render registered(Player player) {
        if (failures >= MAX_FAILURES) return null;
        if (player != null && EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer legacy) {
            return orRemodelled(resolveRenderer(legacy.getClass(), RenderManager.instance::registeredRenderer));
        }
        return registered();
    }

    /**
     * With no other renderer registered: the game's own, when a mod's class transformer gave it a model of its own (Render Player API's model, which its bases
     * pose: a crawling or climbing player), as 1.7.10 then drew every player with that one.
     */
    private static Render orRemodelled(Render registered) {
        if (registered != null) return registered;
        RenderPlayer own = RenderManager.instance.mcc$playerRenderer();
        return own.mcc$stockModel() ? null : own;
    }

    static Render resolveRenderer(Class<?> legacyClass, java.util.function.Function<Class<?>, Render> lookup) {
        for (Class<?> c = legacyClass; c != null && legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class.isAssignableFrom(c); c = c.getSuperclass()) {
            Render r = lookup.apply(c);
            if (r != null && !(r instanceof RenderPlayer && r.getClass() == RenderPlayer.class)) return r;
        }
        return null;
    }

    private static int boundFailures;

    /**
     * Draws a player whose legacy model parts a {@code RenderPlayerEvent.Pre} handler replaced with its own ({@link RenderPlayer#mcc$partsReplaced}: a
     * player-model mod binds the player's custom model to the renderer's biped that way) through that renderer, as 1.7.10 drew every player: the
     * modern model has none of those parts. The caller posted the pre event and posts the post event; the renderer does not post them again
     * ({@link RenderPlayer#mcc$inRenderPlayerEvent} is set). Only for the world pose ({@code at[3]} set); returns whether it was drawn (false: the
     * game draws the player).
     */
    public static boolean drawBound(RenderPlayer renderer, Player player, float partial, PoseStack pose, MultiBufferSource buffers, int light, double[] at) {
        return drawBound(renderer, player, partial, pose, buffers, light, at, false);
    }

    /**
     * Draws a player for add-ons of the 1.3 to 1.4.7 player renderer hook API that take over a step of the drawing ({@code RenderPlayerHooks}): through the legacy
     * renderer when they gave it a model of their own, for their additions only while it has the stock one (see the class comment).
     */
    public static boolean drawHooked(RenderPlayer renderer, Player player, float partial, PoseStack pose, MultiBufferSource buffers, int light, double[] at) {
        return drawBound(renderer, player, partial, pose, buffers, light, at, renderer.mcc$stockModel());
    }

    private static boolean drawBound(RenderPlayer renderer, Player player, float partial, PoseStack pose, MultiBufferSource buffers, int light, double[] at,
            boolean additions) {
        if (at.length < 4 || at[3] == 0 || boundFailures >= MAX_FAILURES) return false;
        if (!(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer legacy)) return false;
        var cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        var origin = RenderEvents1710.legacyOrigin(partial);
        LegacyEntityRenderer.updateRenderManager(origin, player);
        pose.pushPose();
        pose.last().pose().identity();
        pose.last().normal().identity();
        RenderEvents1710.toOrigin(pose, origin, cam);
        var held = org.kylebeep.legacyconnector.core.client.CarriedPoses.held(pose);
        if (held != null) held.left().put(pose); // the matrix as the RenderPlayerEvent.Pre handlers left it
        // the hurt flash: 1.7.10 drew the model again tinted red, the modern overlay tints the one draw
        RenderContext.beginWorld(pose, buffers, light, net.minecraft.client.renderer.entity.LivingEntityRenderer.getOverlayCoords(player, 0.0F));
        int previousPass = legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.mcc$swapRenderPass(0);
        try {
            RenderPlayer.mcc$additionsOnly = additions;
            renderer.doRender(legacy, at[0] + cam.x - origin.x, at[1] + besideTheGames(additions, player, at) + legacy.yOffset + legacy.mcc$gameOffset() + cam.y - origin.y, at[2] + cam.z - origin.z, Mth.lerp(partial, player.yRotO, player.getYRot()), partial);
            return !additions;
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            if (boundFailures++ < 2) LoggerFactory.getLogger("LegacyConnector/Render").warn("Drawing a player with the model parts a mod bound failed; the modern player is drawn", e);
            return false;
        } finally {
            RenderPlayer.mcc$additionsOnly = false;
            legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.mcc$set$renderPass(previousPass);
            RenderContext.end();
            pose.popPose();
        }
    }

    /**
     * Additions belong to the player the game draws, and it draws the client's own crouching player lower than 1.7.10 did. (The other players' 2/16 the
     * legacy renderer takes off itself.)
     */
    private static double besideTheGames(boolean additions, Player player, double[] at) {
        return additions && player instanceof net.minecraft.client.player.LocalPlayer ? at[4] : 0;
    }

    /**
     * Draws the player through the registered renderer. {@code at} is the camera-relative position of the modern pose (index 3 set when it is the world
     * pose: the inventory preview and other GUI draws keep the modern renderer). Returns whether the mod's renderer drew it.
     */
    public static boolean draw(Player player, float partial, PoseStack pose, MultiBufferSource buffers, int light, double[] at) {
        if (at.length < 4 || at[3] == 0) return false;
        Render renderer = registered(player);
        if (renderer == null) return false;
        if (!(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer legacy)) return false;
        boolean additions = renderer instanceof RenderPlayer rp && rp.mcc$stockModel();
        var cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        var origin = RenderEvents1710.legacyOrigin(partial);
        LegacyEntityRenderer.updateRenderManager(origin, player);
        pose.pushPose();
        // the legacy renderer translates by the position from the origin itself
        pose.last().pose().identity();
        pose.last().normal().identity();
        RenderEvents1710.toOrigin(pose, origin, cam);
        RenderContext.beginWorld(pose, buffers, light, OverlayTexture.NO_OVERLAY);
        RenderPlayer.mcc$additionsOnly = additions;
        int previousPass = legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.mcc$swapRenderPass(0); // renderEntities' pass 0
        try {
            double y = at[1] + besideTheGames(additions, player, at) + legacy.yOffset + legacy.mcc$gameOffset() + cam.y - origin.y;
            renderer.doRender(legacy, at[0] + cam.x - origin.x, y, at[2] + cam.z - origin.z, Mth.lerp(partial, player.yRotO, player.getYRot()), partial);
            failures = 0;
            if (!logged) {
                logged = true;
                LoggerFactory.getLogger("LegacyConnector/Render").info(additions
                        ? "The legacy renderer {} a mod registered for EntityPlayer keeps the player model: the game draws players, the renderer adds to them"
                        : "Players are drawn by the legacy renderer {} a mod registered for EntityPlayer", renderer.getClass().getName());
            }
            return !additions;
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            if (failures++ < 2) LoggerFactory.getLogger("LegacyConnector/Render").warn("The player renderer {} a mod registered failed; the modern player is drawn instead", renderer.getClass().getName(), e);
            return false;
        } finally {
            legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.mcc$set$renderPass(previousPass);
            RenderPlayer.mcc$additionsOnly = false;
            RenderContext.end();
            pose.popPose();
        }
    }
}
