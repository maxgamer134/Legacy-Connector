package org.kylebeep.legacyconnector.core.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyContainerScreen1122;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyScreen1122;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyContainerScreen;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyHostedScreen;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyScreen;

/**
 * Up to 1.12.2 a tooltip was drawn with the depth test off: it covered the screen however far to the front its parts were moved. Now it is drawn at depth
 * 400 with the test on, and what a legacy screen drew nearer (Thaumcraft's aspect icons at 500) showed through every tooltip over it, JEI's too (#721).
 * What a legacy screen has drawn so far no longer counts when a tooltip begins.
 *
 * <p>A recipe viewer draws the tooltip of its own item list with the game's part of a container screen, and the legacy {@code drawScreen} goes on after it: what
 * that draws covered the tooltip whatever its depth (the parchment of Thaumcraft's research table). {@link Later} keeps such a tooltip until the screen is done.
 */
public final class TooltipOnTop {
    private TooltipOnTop() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, (RenderTooltipEvent.Pre e) -> {
            if (Later.keeps(e) || e.isCanceled()) return;
            if (legacy(Minecraft.getInstance().screen)) begin(e.getGraphics());
        });
    }

    /** What was drawn so far no longer covers what comes next. */
    public static void begin(net.minecraft.client.gui.GuiGraphicsExtractor graphics) {
        graphics.flush();
        boolean writes = org.lwjgl.opengl.GL11.glGetBoolean(org.lwjgl.opengl.GL11.GL_DEPTH_WRITEMASK);
        RenderSystem.depthMask(true); // a cleared buffer needs it, and a legacy screen may have left it off
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.depthMask(writes);
    }

    /** The tooltips other mods ask for between the game's part of a container screen and the end of the legacy one's. */
    public static final class Later {
        private record Tooltip(net.minecraft.world.item.ItemStack stack, net.minecraft.client.gui.Font font,
                java.util.List<net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent> lines, int x, int y,
                net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner positioner, org.joml.Matrix4f pose) {}

        private static Later open;
        private static Tooltip drawing;
        private final java.util.List<Tooltip> kept = new java.util.ArrayList<>();

        /** From here on tooltips wait (the legacy foreground layer, with its own tooltips, is drawn). */
        public void begin() {
            open = this;
        }

        /** The game's part is drawn: a tooltip of the legacy screen's own is drawn when it asks. */
        public void end() {
            if (open == this) open = null;
        }

        /** The legacy screen is drawn: now the tooltips that waited. */
        public void draw(net.minecraft.client.gui.GuiGraphicsExtractor graphics) {
            end();
            if (kept.isEmpty()) return;
            var tooltips = java.util.List.copyOf(kept);
            kept.clear();
            var before = graphics.tooltipStack;
            for (Tooltip t : tooltips) {
                graphics.pose().pushPose();
                graphics.pose().last().pose().set(t.pose);
                graphics.tooltipStack = t.stack;
                drawing = t;
                try {
                    graphics.renderTooltipInternal(t.font, t.lines, t.x, t.y, t.positioner);
                } finally {
                    drawing = null;
                    graphics.tooltipStack = before;
                    graphics.pose().popPose();
                }
            }
        }

        /** True when the tooltip waits. One that waited comes by again: the listeners have had their say, and what they decided then counts. */
        static boolean keeps(RenderTooltipEvent.Pre e) {
            if (drawing != null) {
                e.setCanceled(false);
                e.setX(drawing.x);
                e.setY(drawing.y);
                e.setFont(drawing.font);
                return false;
            }
            if (open == null || e.isCanceled()) return false;
            open.kept.add(new Tooltip(e.getItemStack(), e.getFont(), java.util.List.copyOf(e.getComponents()), e.getX(), e.getY(), e.getTooltipPositioner(),
                    new org.joml.Matrix4f(e.getGraphics().pose().last().pose())));
            e.setCanceled(true);
            return true;
        }
    }

    private static boolean legacy(Screen s) {
        return s instanceof LegacyContainerScreen || s instanceof LegacyScreen || s instanceof LegacyHostedScreen
                || s instanceof LegacyContainerScreen1122 || s instanceof LegacyScreen1122;
    }
}
