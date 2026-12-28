package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Optional;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineLabel;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementWidget;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Client-side helpers of gap round 11 (1.20.1 mods on 1.21.1). Reached from {@code mc-calls.tsv} and {@code mc-fields.tsv}. */
public final class Round11ClientCompat {
    private Round11ClientCompat() {}

    /** {@code ConfirmLinkScreen.confirmLinkNow(url, lastScreen, trusted)}: the screen comes first in 1.21.1. */
    public static void confirmLinkNow(String url, Screen lastScreen, boolean trusted) {
        ConfirmLinkScreen.confirmLinkNow(lastScreen, url, trusted);
    }

    public static void confirmLinkNow(String url, Screen lastScreen) {
        ConfirmLinkScreen.confirmLinkNow(lastScreen, url, true);
    }

    public static Button.OnPress confirmLink(String url, Screen lastScreen, boolean trusted) {
        return ConfirmLinkScreen.confirmLink(lastScreen, url, trusted);
    }

    public static Button.OnPress confirmLink(String url, Screen lastScreen) {
        return ConfirmLinkScreen.confirmLink(lastScreen, url, true);
    }

    /** A delta tracker answering one fixed partial tick (1.21.1's {@code Gui.renderSlot} takes the tracker, 1.20.1's the float). */
    private static DeltaTracker tracker(float partial) {
        return new DeltaTracker() {
            @Override
            public float getGameTimeDeltaTicks() {
                return partial;
            }

            @Override
            public float getGameTimeDeltaPartialTick(boolean runsNormally) {
                return partial;
            }

            @Override
            public float getRealtimeDeltaTicks() {
                return partial;
            }
        };
    }

    /** {@code Gui.renderSlot(graphics, x, y, partialTick, player, stack, seed)}: private in 1.21.1 (access transformer) with a delta tracker. */
    public static void guiRenderSlot(Gui gui, GuiGraphicsExtractor graphics, int x, int y, float partialTick, Player player, ItemStack stack, int seed) {
        gui.extractSlot(graphics, x, y, tracker(partialTick), player, stack, seed);
    }

    /** A formatted text as one component (styles kept), for the label builder that takes components only. */
    private static Component component(FormattedText text) {
        if (text instanceof Component c) return c;
        MutableComponent out = Component.empty();
        text.visit((style, s) -> {
            out.append(Component.literal(s).withStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    /** {@code MultiLineLabel.create(font, text, maxWidth, maxRows)}. */
    public static MultiLineLabel multiLineLabel(Font font, FormattedText text, int maxWidth, int maxRows) {
        return MultiLineLabel.create(font, maxWidth, maxRows, component(text));
    }

    /** {@code ModelPart.Cube.compile(pose, buffer, light, overlay, r, g, b, a)}: one packed colour in 1.21.1. */
    public static void cubeCompile(ModelPart.Cube cube, PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, float r, float g, float b, float a) {
        cube.compile(pose, buffer, light, overlay, ARGB.ARGB32.colorFromFloat(a, r, g, b));
    }

    /** {@code EditBox.moveCursorTo(pos)} (1.20.1): the selection keeps its other end when the box's {@code shiftPressed} is set ({@link EditBoxShift1201}). */
    public static void moveCursorTo(EditBox box, int pos) {
        box.moveCursorTo(pos, EditBoxShift1201.shiftPressed(box));
    }

    private static AdvancementNode node(AdvancementHolder holder) {
        var connection = Minecraft.getInstance().getConnection();
        return connection == null ? null : connection.getAdvancements().getTree().get(holder);
    }

    /** {@code BookViewScreen.bookAccess} (a mixin's shadow of it, through {@code mc-calls.tsv}): the screen's book as a {@code LegacyBookAccess}. */
    public static org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyBookAccess bookOf(net.minecraft.client.gui.screens.inventory.BookViewScreen screen) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyBookAccess.wrap(screen.bookAccess);
    }

    /**
     * {@code BookViewScreen.loadPages(tag, consumer)} (1.20.1, removed with the book components): each page string of the tag's {@code pages} list, or its
     * filtered text from {@code filtered_pages} when the client filters text, in order; as the 1.20.1 method did.
     */
    public static void loadBookPages(net.minecraft.nbt.CompoundTag tag, java.util.function.Consumer<String> consumer) {
        net.minecraft.nbt.ListTag pages = org.kylebeep.legacyconnector.core.OldNbt.list(tag, "pages", net.minecraft.nbt.Tag.TAG_STRING).copy();
        java.util.function.IntFunction<String> page;
        if (Minecraft.getInstance().isTextFilteringEnabled() && org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "filtered_pages", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            net.minecraft.nbt.CompoundTag filtered = tag.getCompoundOrEmpty("filtered_pages");
            page = i -> {
                String key = String.valueOf(i);
                return filtered.contains(key) ? filtered.getStringOr(key, "") : org.kylebeep.legacyconnector.core.OldNbt.string(pages, i);
            };
        } else {
            page = pages::getString;
        }
        for (int i = 0; i < pages.size(); i++) consumer.accept(page.apply(i));
    }

    /** {@code AdvancementsScreen.getAdvancementWidget(advancement)}: the screen is keyed by tree nodes now; null when the advancement is not in the client tree. */
    public static AdvancementWidget advancementWidget(AdvancementsScreen screen, AdvancementHolder holder) {
        AdvancementNode n = node(holder);
        return n == null ? null : screen.getAdvancementWidget(n);
    }

    /** {@code ClientAdvancements.Listener.onUpdateAdvancementProgress(advancement, progress)}. */
    public static void advancementProgress(ClientAdvancements.Listener listener, AdvancementHolder holder, AdvancementProgress progress) {
        AdvancementNode n = node(holder);
        if (n != null) listener.onUpdateAdvancementProgress(n, progress);
    }

    /** {@code BeaconRenderer.renderBeaconBeam(..., float[] colours, ...)}: the colour is one packed int in 1.21.1. */
    public static void beaconBeam(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, net.minecraft.resources.Identifier texture,
            float partialTick, float textureScale, long gameTime, int yOffset, int height, float[] colors, float beamRadius, float glowRadius) {
        int color = net.minecraft.util.ARGB.ARGB32.color(255, (int) (colors[0] * 255F), (int) (colors[1] * 255F), (int) (colors[2] * 255F));
        net.minecraft.client.renderer.blockentity.BeaconRenderer.renderBeaconBeam(pose, buffers, texture, partialTick, textureScale, gameTime, yOffset, height, color,
                beamRadius, glowRadius);
    }

    /**
     * {@code MultiBufferSource.BufferSource.builder}: the shared builder of 1.20.1 is the shared byte buffer of 1.21.1 (wrapped, writes go to that buffer);
     * the same object on every read, as 1.20.1 had one (a subclass compares the builder it ends with it, {@link BufferSourceState1201}).
     */
    public static CompatBufferBuilder bufferSourceBuilder(net.minecraft.client.renderer.MultiBufferSource.BufferSource source) {
        return BufferSourceState1201.sharedBuilder(source);
    }

    /** {@code Options.renderFpsChart} / {@code renderDebugCharts}: the debug overlay keeps these flags now (the profiler chart is 1.20.1's {@code renderDebugCharts}). */
    public static boolean getRenderFpsChart(net.minecraft.client.Options options) {
        var overlay = org.kylebeep.legacyconnector.core.client.DebugScreen.overlay();
        return overlay != null && overlay.showFpsCharts();
    }

    public static void setRenderFpsChart(net.minecraft.client.Options options, boolean show) {
        var overlay = org.kylebeep.legacyconnector.core.client.DebugScreen.overlay();
        if (overlay != null && overlay.showFpsCharts() != show) overlay.toggleFpsCharts();
    }

    public static boolean getRenderDebugCharts(net.minecraft.client.Options options) {
        var overlay = org.kylebeep.legacyconnector.core.client.DebugScreen.overlay();
        return overlay != null && overlay.showProfilerChart();
    }

    public static void setRenderDebugCharts(net.minecraft.client.Options options, boolean show) {
        var overlay = org.kylebeep.legacyconnector.core.client.DebugScreen.overlay();
        if (overlay != null && overlay.showProfilerChart() != show) overlay.toggleProfilerChart();
    }
}
