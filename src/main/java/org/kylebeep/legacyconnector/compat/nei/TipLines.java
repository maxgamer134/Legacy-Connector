package org.kylebeep.legacyconnector.compat.nei;

import com.mojang.datafixers.util.Either;
import java.awt.Dimension;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import legacyconnector.v1_7_10.codechicken.lib.gui.GuiDraw;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * Tooltip lines that a mod draws itself (rows of items, tanks). CodeChickenLib's tooltips had them as a text that names a handler,
 * {@code "\u00a7x" + GuiDraw.getTipLineId(handler)}, good for the tooltip drawn next. The game's tooltips and the recipe viewers' get the handler as a
 * component of its own here; else the player would read the code. The handlers are those of the layer's GuiDraw and of a real CodeChickenLib's.
 */
public final class TipLines {
    /** Colour codes may stand before it: tooltips are greyed line by line. */
    private static final Pattern LINE = Pattern.compile("(?:\u00a7[0-9a-fk-or])*\u00a7x(\\d+)(?:\u00a7[hr])*");

    private TipLines() {
    }

    public record Line(GuiDraw.ITooltipLineHandler handler) implements TooltipComponent {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterClientTooltipComponentFactoriesEvent e) -> e.register(Line.class, Drawn::new));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(EventPriority.LOW, TipLines::gather);
    }

    private static void gather(RenderTooltipEvent.GatherComponents event) {
        var elements = event.getTooltipElements();
        boolean any = false;
        for (int i = 0; i < elements.size(); i++) {
            var text = elements.get(i).left();
            var handler = text.isEmpty() ? null : handler(text.get().getString());
            if (handler == null) continue;
            elements.set(i, Either.right(new Line(handler)));
            any = true;
        }
        if (any) drawn();
    }

    /** The lines for a viewer that takes them drawn. */
    public static List<ClientTooltipComponent> components(List<String> lines) {
        List<ClientTooltipComponent> out = new java.util.ArrayList<>(lines.size());
        boolean any = false;
        for (String line : lines) {
            var handler = handler(line);
            any |= handler != null;
            out.add(handler != null ? new Drawn(new Line(handler)) : ClientTooltipComponent.create(Component.literal(line).getVisualOrderText()));
        }
        if (any) drawn();
        return out;
    }

    /** The handler the line names, null for a text or a handler that is gone. */
    public static GuiDraw.ITooltipLineHandler handler(String line) {
        if (line == null || line.indexOf("\u00a7x") < 0) return null;
        Matcher m = LINE.matcher(line);
        if (!m.matches() || m.group(1).length() > 6) return null;
        int id = Integer.parseInt(m.group(1));
        List<?> real = Real.handlers();
        if (real != null && id < real.size()) return real.get(id) instanceof GuiDraw.ITooltipLineHandler own ? own : Real.of(real.get(id));
        return GuiDraw.getTipLine(id);
    }

    /** A tooltip has been made: the next one names its handlers anew. */
    public static void drawn() {
        GuiDraw.mcc$clearTipLines();
        List<?> real = Real.handlers();
        if (real != null) real.clear();
    }

    /** The GuiDraw of a real CodeChickenLib, whose list nothing else hands out. */
    private static final class Real {
        private static final Field LIST = find();

        private static Field find() {
            try {
                Class<?> draw = Class.forName("codechicken.lib.gui.GuiDraw", false, TipLines.class.getClassLoader());
                Field f = draw.getDeclaredField("tipLineHandlers");
                f.setAccessible(true);
                return f;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return null;
            }
        }

        static List<?> handlers() {
            try {
                return LIST == null ? null : (List<?>) LIST.get(null);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return null;
            }
        }

        static GuiDraw.ITooltipLineHandler of(Object handler) {
            if (handler == null) return null;
            try {
                Class<?> type = Class.forName("codechicken.lib.gui.GuiDraw$ITooltipLineHandler", false, handler.getClass().getClassLoader());
                Method size = type.getMethod("getSize"), draw = type.getMethod("draw", int.class, int.class);
                return new GuiDraw.ITooltipLineHandler() {
                    @Override
                    public Dimension getSize() {
                        return (Dimension) call(size, handler);
                    }

                    @Override
                    public void draw(int x, int y) {
                        call(draw, handler, x, y);
                    }
                };
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return null;
            }
        }

        private static Object call(Method m, Object on, Object... args) {
            try {
                return m.invoke(on, args);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e.getCause() == null ? e : e.getCause());
            }
        }
    }

    private static final java.util.Set<Class<?>> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static final class Drawn implements ClientTooltipComponent {
        private final GuiDraw.ITooltipLineHandler handler;
        private Dimension size;

        Drawn(Line line) {
            handler = line.handler();
            try {
                size = handler.getSize();
            } catch (RuntimeException | LinkageError e) {
                failed(e);
            }
            if (size == null) size = new Dimension();
        }

        private void failed(Throwable e) {
            if (FAILED.add(handler.getClass())) org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("A tooltip line of {} failed: {}", handler.getClass().getName(), e.toString());
        }

        @Override
        public int getHeight() {
            return size.height;
        }

        @Override
        public int getWidth(Font font) {
            return size.width;
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
            RenderContext.beginGui(graphics);
            try {
                handler.draw(x, y);
            } catch (RuntimeException | LinkageError e) {
                RenderContext.failed();
                failed(e);
            } finally {
                RenderContext.end();
            }
        }
    }
}
