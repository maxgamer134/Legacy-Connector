package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.tooltip.BelowOrAboveWidgetTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.MenuTooltipPositioner;

/**
 * Client-side members of 1.20.1 game classes whose shape changed in 1.21.1 (mc-calls.tsv rows of the 2026-12-15 member audit). Client only: every
 * method names client classes.
 */
public final class Members1201ClientCompat {
    private Members1201ClientCompat() {}

    /**
     * A mod's accessor of {@code ModelManager.bakedRegistry}, which 1.20.1 keyed by plain {@code ResourceLocation} (side-loaded models by their location):
     * a view keyed that way that writes through to the 1.21.1 map keyed by {@code ModelResourceLocation} (standalone models for plain locations).
     */
    public static java.util.Map<?, ?> bakedRegistry(net.minecraft.client.resources.model.ModelManager manager) {
        return ModelMapView1201.of(manager.bakedRegistry);
    }

    /** A read of 1.20.1's {@code AbstractWidget.tooltip} field (a {@code Tooltip}; 1.21.1 keeps it in a private holder): the widget's tooltip, or null. */
    public static Tooltip tooltip(AbstractWidget widget) {
        return widget.getTooltip();
    }

    /**
     * 1.20.1's {@code AbstractWidget.createTooltipPositioner()} (1.21.1 moved it, private, into the tooltip holder): below or above the widget when it
     * was reached with the keyboard, else next to the mouse.
     */
    public static ClientTooltipPositioner createTooltipPositioner(AbstractWidget widget) {
        return !widget.isHovered() && widget.isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard()
                ? new BelowOrAboveWidgetTooltipPositioner(widget.getRectangle())
                : new MenuTooltipPositioner(widget.getRectangle());
    }
    /**
     * 1.20.1's own {@code AbstractWidget.updateTooltip()} (a mod override's {@code super.updateTooltip()}): hands the widget's tooltip to the screen while
     * it is hovered, or focused by keyboard. 1.21.1's {@code render} already did that for this frame; setting the same tooltip again shows it once. The
     * widget's tooltip delay is not applied on this path (1.21.1 keeps it private in the holder; the default is none).
     */
    public static void updateTooltip(AbstractWidget widget) {
        Tooltip tooltip = widget.getTooltip();
        if (tooltip == null) return;
        Minecraft mc = Minecraft.getInstance();
        boolean shown = widget.isHovered() || widget.isFocused() && mc.getLastInputType().isKeyboard();
        if (shown && mc.screen != null) mc.screen.setTooltipForNextRenderPass(tooltip, createTooltipPositioner(widget), widget.isFocused());
    }

    // ---- Forge client members NeoForge 1.21.1 changed, and widget counters that became timestamps (ATM8 soft-link survey) ----------------------

    /**
     * Forge's {@code KeyMappingLookup.get(key)}: the active key mapping bound to that key. NeoForge 1.21.1 answers every active one ({@code getAll}); the
     * first is the one Forge's lookup found (both walk the same per-modifier lists in the same order). Null when none.
     */
    public static net.minecraft.client.KeyMapping keyMappingGet(net.neoforged.neoforge.client.settings.KeyMappingLookup lookup,
            com.mojang.blaze3d.platform.InputConstants.Key key) {
        java.util.List<net.minecraft.client.KeyMapping> all = lookup.getAll(key);
        return all.isEmpty() ? null : all.get(0);
    }

    /** Forge's {@code IClientFluidTypeExtensions.getTextures()}: the still, flowing and overlay textures that are set (Forge's default, which NeoForge dropped). */
    public static java.util.stream.Stream<net.minecraft.resources.Identifier> fluidTextures(
            net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions ext) {
        return java.util.stream.Stream.of(ext.getStillTexture(), ext.getFlowingTexture(), ext.getOverlayTexture()).filter(java.util.Objects::nonNull);
    }

    /**
     * Forge's {@code ForgeHooksClient.getFluidSprites(level, pos, fluidState)}: the still, flowing and overlay sprites of the fluid at that place from the
     * block atlas, as Forge built them (the overlay is null when the fluid has none).
     */
    public static net.minecraft.client.renderer.texture.TextureAtlasSprite[] fluidSprites(net.minecraft.client.renderer.block.BlockAndTintGetter level,
            net.minecraft.core.BlockPos pos, net.minecraft.world.level.material.FluidState state) {
        var props = net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions.of(state);
        var atlas = Minecraft.getInstance().getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS);
        net.minecraft.resources.Identifier overlay = props.getOverlayTexture(state, level, pos);
        return new net.minecraft.client.renderer.texture.TextureAtlasSprite[]{
                atlas.apply(props.getStillTexture(state, level, pos)),
                atlas.apply(props.getFlowingTexture(state, level, pos)),
                overlay == null ? null : atlas.apply(overlay)};
    }

    private static final java.util.Map<Class<?>, java.lang.reflect.Field> FOCUSED_TIME = new java.util.concurrent.ConcurrentHashMap<>();

    private static java.lang.reflect.Field focusedTime(Object box) {
        return FOCUSED_TIME.computeIfAbsent(box instanceof net.minecraft.client.gui.components.EditBox
                ? net.minecraft.client.gui.components.EditBox.class : net.minecraft.client.gui.components.MultiLineEditBox.class, c -> {
            try {
                java.lang.reflect.Field f = c.getDeclaredField("focusedTime");
                org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.setAccessible(f, true);
                return f;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        });
    }

    /**
     * The 1.20.1 text boxes' {@code frame} (ticks since the box gained focus; the cursor shows while {@code frame / 6 % 2 == 0}). 1.21.1 keeps the time
     * of focus in milliseconds ({@code focusedTime}) and blinks every 300 ms, the same six ticks, so the count is the time since then in ticks. A mod
     * drawing its own cursor from it blinks in step with the box again (the soft link answered 0: a cursor that never blinked).
     */
    public static int editBoxFrame(Object box) {
        java.lang.reflect.Field f = box == null ? null : focusedTime(box);
        if (f == null) return 0;
        try {
            return (int) Math.max(0, (net.minecraft.util.Util.getMillis() - f.getLong(box)) / 50L);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    /** A write of {@code frame}: the time of focus moved so that the count reads the value written (a mod resetting the blink writes 0). */
    public static void setEditBoxFrame(Object box, int frame) {
        java.lang.reflect.Field f = box == null ? null : focusedTime(box);
        if (f == null) return;
        try {
            f.setLong(box, net.minecraft.util.Util.getMillis() - frame * 50L);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // the box keeps its blink
        }
    }

    /**
     * 1.20.1 {@code ArrowRenderer.vertex(pose, normal, consumer, x, y, z, u, v, normalX, normalZ, normalY, light)}, which custom arrow renderers call for
     * each corner of their quads: 1.21.1 takes the pose entry instead of the two matrices. The vertex is written as 1.20.1 wrote it: white, the arrow
     * texture's coordinates, no overlay, the light, and the normal through the normal matrix (normalised).
     */
    public static void arrowVertex(net.minecraft.client.renderer.entity.ArrowRenderer<?> renderer, org.joml.Matrix4f pose, org.joml.Matrix3f normal,
            com.mojang.blaze3d.vertex.VertexConsumer consumer, int x, int y, int z, float u, float v, int normalX, int normalZ, int normalY, int light) {
        org.joml.Vector3f n = normal.transform(new org.joml.Vector3f(normalX, normalY, normalZ));
        if (n.lengthSquared() > 0) n.normalize();
        consumer.addVertex(pose, x, y, z).setColor(255, 255, 255, 255).setUv(u, v)
                .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(n.x(), n.y(), n.z());
    }
}
