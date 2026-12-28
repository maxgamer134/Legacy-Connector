package org.kylebeep.legacyconnector.v1_16_5.client;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165;

/**
 * Renderers, layers and client objects a 1.16 mod builds or reaches directly (forward stage A1, 1.16.5 -> 1.17.1), where 1.17+ wants what 1.16 found
 * for itself: the model layer of a minecart, the entity model set and held-item renderer of a layer, the game's block entity item renderer, a provider
 * context without a dispatcher. Also the {@code ClientLevel} and {@code Screen} members 1.17 to 1.20 reshaped, and {@code EntityRenderDispatcher.register}.
 */
public final class Renderers1165 {
    private Renderers1165() {}

    // ------------------------------------------------------------------ constructor arguments

    /** The model layer 1.16's {@code MinecartRenderer(dispatcher)} built its model from. */
    public static ModelLayerLocation minecartLayer() {
        return ModelLayers.MINECART;
    }

    /** An entity renderer context for a layer or renderer 1.16 built without the dispatcher. */
    public static EntityRendererProvider.Context context() {
        return Render1165.entityContext(null);
    }

    public static Minecraft minecraft() {
        return Minecraft.getInstance();
    }

    /** The block entity item renderer 1.19 gave {@code ItemRenderer}'s constructor: the game's. */
    public static BlockEntityWithoutLevelRenderer itemStackRenderer() {
        Minecraft mc = Minecraft.getInstance();
        ItemRenderer game = mc.getItemRenderer();
        if (game != null && game.getBlockEntityRenderer() != null) return game.getBlockEntityRenderer();
        return new BlockEntityWithoutLevelRenderer(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels());
    }

    /** 1.16's {@code BlockModel} took a plain {@code boolean} for ambient occlusion; 1.17 a {@code Boolean} (null: inherit from the parent). */
    public static Boolean boxed(boolean value) {
        return value;
    }

    /** {@code BannerTileEntityRenderer.makeFlag()} (1.16 built the flag part in code): the baked flag of the banner layer. */
    public static ModelPart makeFlag() {
        return Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.BANNER).getChild("flag");
    }

    /** {@code RenderType.getEndPortal(layer)}: 1.17 draws all end portal layers in one shader. */
    public static RenderType endPortal(int layer) {
        return net.minecraft.client.renderer.rendertype.RenderTypes.endPortal();
    }

    // ------------------------------------------------------------------ EntityRenderDispatcher

    private static final Field RENDERERS = Declared.openField(EntityRenderDispatcher.class, "renderers");

    /**
     * 1.16 {@code EntityRendererManager.register(type, renderer)}: the renderer instance. It becomes the type's provider in vanilla's
     * {@code EntityRenderers} (answering the same instance after a reload) and, when the dispatcher has built its renderers already, is put among them.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void register(EntityRenderDispatcher dispatcher, EntityType type, EntityRenderer renderer) {
        legacyconnector.v1_20_1.ForgeApiTailClient1201.registerEntityProvider(type, context -> renderer);
        if (dispatcher == null || RENDERERS == null) return;
        try {
            Map<EntityType<?>, EntityRenderer<?>> now = (Map<EntityType<?>, EntityRenderer<?>>) RENDERERS.get(dispatcher);
            if (now == null || now.isEmpty()) return;
            Map<EntityType<?>, EntityRenderer<?>> copy = new HashMap<>(now);
            copy.put(type, renderer);
            RENDERERS.set(dispatcher, copy);
            org.kylebeep.legacyconnector.client.LiveRenderers.changed(type);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // the provider is registered; the renderer shows after the next resource reload
        }
    }

    // ------------------------------------------------------------------ ClientLevel

    /** 1.16 {@code removeEntity(id)}: 1.17 added the removal reason. */
    public static void removeEntity(ClientLevel level, int id) {
        level.removeEntity(id, Entity.RemovalReason.DISCARDED);
    }

    /** 1.16 {@code getSkyColor(pos, partialTick)}: 1.17 takes the camera position. */
    public static Vec3 getSkyColor(ClientLevel level, BlockPos pos, float partialTick) {
        return level.getSkyColor(Vec3.atCenterOf(pos), partialTick);
    }

    /** 1.16 {@code addPlayer(id, player)}: players are added like any entity since 1.17 (the id is the player's own). */
    public static void addPlayer(ClientLevel level, int id, AbstractClientPlayer player) {
        level.addEntity(player);
    }

    /** 1.16 {@code ClientWorldInfo.getHorizonHeight()}: 1.17 takes the level for its minimum height. */
    public static double getHorizonHeight(ClientLevel.ClientLevelData data) {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null ? data.getHorizonHeight(level) : 63.0D;
    }

    // ------------------------------------------------------------------ Screen

    /** 1.16 {@code Screen.buttons}: the widgets drawn by the screen, 1.17's {@code renderables}. */
    public static List<?> buttons(Screen screen) {
        return screen.renderables;
    }

    /**
     * 1.16 {@code screen.buttons = list}: the screen draws exactly those widgets from then on. 1.16's list only fed drawing ({@code children}, the
     * input side, was its own list, as it still is), so the drawn list takes the elements; 1.17 made it final.
     */
    @SuppressWarnings("unchecked")
    public static void setButtons(Screen screen, List<?> buttons) {
        List<Object> drawn = (List<Object>) (List<?>) screen.renderables;
        if (drawn == buttons) return;
        drawn.clear();
        if (buttons != null) drawn.addAll(buttons);
    }

    /** 1.16 {@code Screen.getNarrationMessage()} answered a string; a component since 1.17. */
    public static String getNarrationMessage(Screen screen) {
        return screen.getNarrationMessage().getString();
    }

    /**
     * Forge 36 {@code Screen.renderWrappedToolTip(pose, lines, x, y, font)}: text lines wrapped to the screen, drawn as the vanilla tooltip at the
     * caller's pose.
     */
    @SuppressWarnings("rawtypes")
    public static void renderWrappedToolTip(Screen screen, com.mojang.blaze3d.vertex.PoseStack pose, List lines, int x, int y, Font font) {
        Render1165.drawHoveringText(pose, lines, x, y, screen.width, screen.height, -1, font);
    }

    /** 1.16 {@code Screen.renderToolTip(pose, lines, x, y, font)} with lines already laid out ({@code IReorderingProcessor}). */
    @SuppressWarnings("unchecked")
    public static void renderToolTip(Screen screen, com.mojang.blaze3d.vertex.PoseStack pose, List<? extends FormattedCharSequence> lines, int x, int y, Font font) {
        if (lines == null || lines.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(mc, mc.renderBuffers().bufferSource());
        g.pose().last().pose().mul(pose.last().pose());
        g.renderTooltip(font, (List<FormattedCharSequence>) lines, x, y);
        g.flush();
    }
}
