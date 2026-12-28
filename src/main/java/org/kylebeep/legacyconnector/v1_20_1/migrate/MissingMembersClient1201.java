package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import org.joml.Matrix4f;

/** Client-side counterpart of {@link MissingMembers1201} (kept apart so a server never loads client classes). */
public final class MissingMembersClient1201 {
    private MissingMembersClient1201() {
    }

    /** 1.20.1 {@code MenuScreens.getScreenFactory(type, minecraft, id, title)}: the screen constructor registered for the menu type. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Optional screenFactory(MenuType type, Minecraft minecraft, int id, Component title) {
        return MenuScreens.getScreenFactory(type);
    }

    /**
     * 1.20.1 {@code LevelRenderer.renderClouds(pose, projection, partialTick, x, y, z)}: the pose stack already carried the view, which 1.21.1 takes as a
     * separate matrix.
     */
    public static void renderClouds(LevelRenderer renderer, PoseStack pose, Matrix4f projection, float partialTick, double x, double y, double z) {
        LevelPose1201.renderClouds(renderer, pose, projection, partialTick, x, y, z);
    }

    /** 1.20.1 {@code ClientPacketListener.onDisconnect(reason)}. */
    public static void onDisconnect(ClientPacketListener listener, Component reason) {
        listener.onDisconnect(new DisconnectionDetails(reason));
    }

    /**
     * 1.20.1 {@code GameRenderer.renderLevel(partialTick, finishNanos, pose)}: draws the level for the current camera. 1.21.1 takes the frame's delta tracker
     * and builds its own pose stack (the caller's was a fresh one too).
     */
    public static void renderLevel(GameRenderer renderer, float partialTick, long finishNanos, PoseStack pose) {
        org.kylebeep.legacyconnector.client.NestedLevelRender.wholeFrame(renderer, Minecraft.getInstance().getDeltaTracker());
    }

    /** 1.20.1 {@code RenderType.asOptional()}: the render type itself, wrapped (its cached self-optional). */
    public static Optional<net.minecraft.client.renderer.rendertype.RenderType> renderTypeOptional(net.minecraft.client.renderer.rendertype.RenderType type) {
        return Optional.of(type);
    }

    /** 1.20.1 {@code MapRenderer.getOrCreateMapInstance(int id, data)}: maps are keyed by a {@code MapId} since 1.20.5. */
    public static net.minecraft.client.renderer.MapRenderer.MapInstance mapInstance(net.minecraft.client.renderer.MapRenderer renderer, int id, net.minecraft.world.level.saveddata.maps.MapItemSavedData data) {
        return renderer.getOrCreateMapInstance(new net.minecraft.world.level.saveddata.maps.MapId(id), data);
    }

    /**
     * Forge 1.20.1 {@code DimensionSpecialEffects.renderSky(level, ticks, partialTick, poseStack, camera, projection, foggy, fogSetup)}: NeoForge 1.21.1 takes the
     * model-view matrix in place of the stack (the stack's current pose, as {@code MiscCompat.renderSky} hands it to the level renderer).
     */
    public static boolean effectsRenderSky(net.neoforged.neoforge.client.extensions.IDimensionSpecialEffectsExtension effects, net.minecraft.client.multiplayer.ClientLevel level,
            int ticks, float partialTick, com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.Camera camera, org.joml.Matrix4f projection, boolean foggy, Runnable fogSetup) {
        return effects.renderSky(level, ticks, partialTick, pose.last().pose(), camera, projection, foggy, fogSetup);
    }

    /**
     * Forge 1.20.1 {@code DimensionSpecialEffects.renderClouds(level, ticks, partialTick, poseStack, camX, camY, camZ, projection)}: NeoForge 1.21.1 also takes the
     * model-view matrix, which 1.20.1 carried in the stack: the stack's pose becomes the model view and the stack starts clean, as 1.21.1's level renderer passes them.
     */
    public static boolean effectsRenderClouds(net.neoforged.neoforge.client.extensions.IDimensionSpecialEffectsExtension effects, net.minecraft.client.multiplayer.ClientLevel level,
            int ticks, float partialTick, com.mojang.blaze3d.vertex.PoseStack pose, double camX, double camY, double camZ, org.joml.Matrix4f projection) {
        return effects.renderClouds(level, ticks, partialTick, new com.mojang.blaze3d.vertex.PoseStack(), camX, camY, camZ,
                new org.joml.Matrix4f(LevelPose1201.whole(pose.last().pose())), projection);
    }

    /** {@link #effectsRenderSky} called on the class (an {@code invokevirtual} of {@code DimensionSpecialEffects}). */
    public static boolean effectsRenderSky(legacyconnector.v1_21_1.net.minecraft.client.renderer.DimensionSpecialEffects effects, net.minecraft.client.multiplayer.ClientLevel level, int ticks,
            float partialTick, com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.Camera camera, org.joml.Matrix4f projection, boolean foggy, Runnable fogSetup) {
        return effectsRenderSky((net.neoforged.neoforge.client.extensions.IDimensionSpecialEffectsExtension) effects, level, ticks, partialTick, pose, camera, projection, foggy, fogSetup);
    }

    /** {@link #effectsRenderClouds} called on the class (an {@code invokevirtual} of {@code DimensionSpecialEffects}). */
    public static boolean effectsRenderClouds(legacyconnector.v1_21_1.net.minecraft.client.renderer.DimensionSpecialEffects effects, net.minecraft.client.multiplayer.ClientLevel level, int ticks,
            float partialTick, com.mojang.blaze3d.vertex.PoseStack pose, double camX, double camY, double camZ, org.joml.Matrix4f projection) {
        return effectsRenderClouds((net.neoforged.neoforge.client.extensions.IDimensionSpecialEffectsExtension) effects, level, ticks, partialTick, pose, camX, camY, camZ, projection);
    }
}
