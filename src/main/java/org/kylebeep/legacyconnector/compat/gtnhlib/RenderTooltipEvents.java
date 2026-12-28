package org.kylebeep.legacyconnector.compat.gtnhlib;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;
import legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.core.client.TooltipOnTop;
import org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyText;
import org.kylebeep.legacyconnector.v1_7_10.client.ClientGui;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyFont1710;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * GTNHLib's {@code RenderTooltipEvent}, which GTNH's NEI posts before it draws an item's tooltip: handlers move it, change its colours or font, cancel it, or
 * draw it themselves ({@code alternativeRenderer}). The class belongs to that mod, so it is reached by name; without the mod nothing listens here. Posted
 * from NeoForge's event for the tooltip of a stack, on any screen.
 */
public final class RenderTooltipEvents {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui");
    private static final String NAME = "com.gtnewhorizon.gtnhlib.client.event.RenderTooltipEvent";
    /** 1.7.10's tooltip colours, the same as today's. */
    private static final int BACKGROUND = 0xF0100010, BORDER_START = 0x505000FF, BORDER_END = 0x5028007F;
    /** The depth the game draws tooltips at. */
    private static final float TOOLTIP_Z = 400.0F;

    private static Class<? extends Event> type;
    private static Constructor<?> make;
    private static Field x, y, font, backgroundStart, backgroundEnd, borderStart, borderEnd, alternative;
    /** The event of the tooltip being drawn, until its colours are asked for. */
    private static Event drawn;
    private static boolean posting, failed;

    private RenderTooltipEvents() {}

    public static void register() {
        if (!find()) return;
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, RenderTooltipEvents::before);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, RenderTooltipEvents::colours);
    }

    private static boolean find() {
        try {
            Class<?> c = Class.forName(NAME, false, RenderTooltipEvents.class.getClassLoader());
            if (!Event.class.isAssignableFrom(c)) return false;
            make = c.getConstructor(ItemStack.class, GuiScreen.class, int.class, int.class, int.class, int.class, int.class, int.class, FontRenderer.class);
            x = c.getField("x");
            y = c.getField("y");
            font = c.getField("font");
            backgroundStart = c.getField("backgroundStart");
            backgroundEnd = c.getField("backgroundEnd");
            borderStart = c.getField("borderStart");
            borderEnd = c.getField("borderEnd");
            alternative = c.getField("alternativeRenderer");
            type = c.asSubclass(Event.class);
            return true;
        } catch (ClassNotFoundException e) {
            return false; // the mod is not here
        } catch (ReflectiveOperationException | LinkageError e) {
            LOG.debug("{} is not the event known here: {}", NAME, e.toString());
            return false;
        }
    }

    private static void before(RenderTooltipEvent.Pre e) {
        drawn = null;
        if (failed || posting || e.getItemStack().isEmpty() || e.getComponents().isEmpty() || !MinecraftForge.EVENT_BUS.mcc$hasListeners(type)) return;
        posting = true;
        try {
            FontRenderer own = e.getFont() instanceof LegacyFont1710 f ? f.legacy() : FontRenderer.INSTANCE;
            Event event = (Event) make.newInstance(ItemStack.mcc$wrap(e.getItemStack()), ClientGui.currentLegacyScreen(), BACKGROUND, BACKGROUND,
                    BORDER_START, BORDER_END, e.getX(), e.getY(), own);
            if (MinecraftForge.EVENT_BUS.post(event)) {
                e.setCanceled(true);
                return;
            }
            @SuppressWarnings("unchecked")
            Consumer<List<String>> renderer = (Consumer<List<String>>) alternative.get(event);
            if (renderer != null) {
                e.setCanceled(true);
                draw(e.getGraphics(), renderer, lines(e));
                return;
            }
            e.setX(x.getInt(event));
            e.setY(y.getInt(event));
            FontRenderer wanted = (FontRenderer) font.get(event);
            if (wanted != own) {
                var modern = LegacyFont1710.of(wanted);
                e.setFont(modern != null ? modern : Minecraft.getInstance().font);
            }
            drawn = event;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            failed = true;
            LOG.warn("The tooltip event of a legacy mod failed; it is not sent again", ex);
        } finally {
            posting = false;
        }
    }

    private static void colours(RenderTooltipEvent.Color e) {
        Event event = drawn;
        drawn = null;
        if (event == null) return;
        try {
            // only what a handler changed: a resource pack or another mod may have its own colours
            if (backgroundStart.getInt(event) != BACKGROUND) e.setBackgroundStart(backgroundStart.getInt(event));
            if (backgroundEnd.getInt(event) != BACKGROUND) e.setBackgroundEnd(backgroundEnd.getInt(event));
            if (borderStart.getInt(event) != BORDER_START) e.setBorderStart(borderStart.getInt(event));
            if (borderEnd.getInt(event) != BORDER_END) e.setBorderEnd(borderEnd.getInt(event));
        } catch (IllegalAccessException ex) {
            failed = true;
        }
    }

    /** The mod's own drawing, in front of the screen as a tooltip is. */
    private static void draw(GuiGraphicsExtractor graphics, Consumer<List<String>> renderer, List<String> lines) {
        TooltipOnTop.begin(graphics);
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, TOOLTIP_Z);
        RenderContext.beginGui(graphics);
        try {
            renderer.accept(lines);
        } finally {
            RenderContext.end();
            graphics.pose().popPose();
        }
    }

    private static List<String> lines(RenderTooltipEvent.Pre e) {
        List<String> lines = new ArrayList<>();
        for (var component : e.getComponents()) if (component instanceof ClientTextTooltip line) lines.add(LegacyText.formatted(line.text));
        return lines;
    }
}
