package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SequencedMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.PanoramaRenderer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.resources.ResourceLocation;

/** Client-side 1.20.1 members that 1.21.1 reshaped, ATM 9 gap round 8 (rows in {@code mc-calls.tsv}); apart from the common helpers so a server never loads them. */
public final class Round8ClientCompat {
    private Round8ClientCompat() {
    }

    /** {@code Sheets.armorTrimsSheet()}: the non-decal sheet ({@code armorTrimsSheet(boolean decal)} now). */
    public static RenderType armorTrimsSheet() {
        return Sheets.armorTrimsSheet(false);
    }

    /** {@code PanoramaRenderer.render(partialTick, alpha)}: the size and the graphics context come from the window now. */
    public static void panoramaRender(PanoramaRenderer renderer, float partialTick, float alpha) {
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        renderer.render(g, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), alpha, partialTick);
        g.flush();
    }

    /** {@code new RenderBuffers()}: the buffer count is a parameter now (one section builder pool entry per worker). */
    /**
     * 1.20.1's {@code new StrayClothingLayer(parent, models)}: 1.21.1 folded it into {@code SkeletonClothingLayer}, which takes the layer and the overlay
     * texture; these are the stray's own (as vanilla's {@code StrayRenderer} passes them).
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static net.minecraft.client.renderer.entity.layers.SkeletonClothingLayer strayClothingLayer(net.minecraft.client.renderer.entity.RenderLayerParent parent,
            net.minecraft.client.model.geom.EntityModelSet models) {
        return new net.minecraft.client.renderer.entity.layers.SkeletonClothingLayer(parent, models,
                net.minecraft.client.model.geom.ModelLayers.STRAY_OUTER_LAYER, ResourceLocation.withDefaultNamespace("textures/entity/skeleton/stray_overlay.png"));
    }

    public static RenderBuffers newRenderBuffers() {
        return new RenderBuffers(Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)));
    }

    /**
     * {@code new MultiBufferSource.BufferSource(fallback, layerBuilders)} and the {@code super(...)} call of a mod's subclass of it (Patchouli's ghost buffers):
     * 1.21.1 takes byte buffers. APPROXIMATION: the old builders only supplied memory, so the fallback is a fresh buffer.
     */
    public static ByteBufferBuilder fallbackBuffer(CompatBufferBuilder ignored) {
        return new CollectedBuffer(256);
    }

    /** The layer map of the constructor above: one byte buffer of the layer's own size per render type, in the map's order. */
    public static SequencedMap<RenderType, ByteBufferBuilder> layerBuffers(Map<RenderType, ?> layers) {
        SequencedMap<RenderType, ByteBufferBuilder> out = new LinkedHashMap<>();
        if (layers != null) for (RenderType type : layers.keySet()) out.put(type, new CollectedBuffer(type.bufferSize()));
        return out;
    }

    /**
     * {@code SkinManager.registerTexture(texture, type)}: registers a downloading texture under the hash of the url and answers its location at once (the old
     * synchronous contract); 1.21.1 only offers the asynchronous, cached profile lookup.
     */
    public static ResourceLocation registerTexture(SkinManager manager, MinecraftProfileTexture texture, MinecraftProfileTexture.Type type) {
        return LegacySkins.registerTexture(manager, texture, type, null); // as in 1.20.1: the same name and file as the form that tells a callback
    }

    /** {@code User.getGameProfile()}: the profile is made from the id and the name (the textures are fetched through the session service anyway). */
    public static com.mojang.authlib.GameProfile userProfile(net.minecraft.client.User user) {
        return new com.mojang.authlib.GameProfile(user.getProfileId(), user.getName());
    }

    /** {@code Lighting.setupLevel(Matrix4f)}: the light directions of the level are fixed now. */
    public static void setupLevelLighting(org.joml.Matrix4f ignored) {
        com.mojang.blaze3d.platform.Lighting.setupLevel();
    }

    /** {@code MobEffectTextureManager.get(MobEffect)}: keyed by holder now. */
    public static net.minecraft.client.renderer.texture.TextureAtlasSprite effectSprite(net.minecraft.client.resources.MobEffectTextureManager manager,
            net.minecraft.world.effect.MobEffect effect) {
        return manager.get(HolderCompat.holder(effect));
    }
}
