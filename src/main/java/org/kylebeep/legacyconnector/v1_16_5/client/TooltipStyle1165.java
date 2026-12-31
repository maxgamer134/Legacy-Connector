package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.datafixers.util.Either;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.core.WorldLocal;

/**
 * Forge 36's tooltip maximum width and colours over NeoForge 21.1's tooltip events.
 * <ul>
 *   <li>{@code GuiUtils.drawHoveringText(..., maxTextWidth, background, borderStart, borderEnd, font)}: the call's width is the starting maximum width of
 *       NeoForge's {@code RenderTooltipEvent.GatherComponents} (where 1.21.1 wraps, with Forge 36's own wrapping rule), and its colours are the starting
 *       and original colours of {@code RenderTooltipEvent.Color} ({@link #originalBackground} and the border forms answer them, as Forge 36's
 *       {@code getOriginal*} did); listeners change them as Forge 36's could ({@link #drawing}).</li>
 *   <li>{@code RenderTooltipEvent.Pre.getMaxWidth()} answers the width the tooltip was wrapped with (-1: no limit). Forge 36 posted {@code Pre} before
 *       wrapping and wrapped with the width its listeners left; NeoForge wraps first. A width a {@code Pre} listener sets is applied in the same frame:
 *       the game's tooltip code ({@code GuiGraphicsTooltipStyle1165Mixin}) takes the tooltip wrapped again from the elements the gathering ended
 *       with ({@link #afterPre}).</li>
 * </ul>
 * Nothing is listened to before a 1.16 mod draws a tooltip or reads a tooltip event's width or colours.
 */
public final class TooltipStyle1165 {
    private static final ThreadLocal<Drawing> DRAWING = new ThreadLocal<>();
    /** The last gathering's final elements and width, until the game's tooltip code takes its result ({@link #gathered}). */
    private static final WorldLocal<Gathering> PENDING = new WorldLocal<>(null, true);
    /** The gathering whose result the tooltip being drawn is. */
    private static final WorldLocal<Gathering> CURRENT = new WorldLocal<>(null, true);
    /** A {@code Pre} listener's {@code setMaxWidth}: the event and the width. */
    private static final WorldLocal<Request> REQUESTED = new WorldLocal<>(null, true);
    /** The components wrapped again after {@code Pre}, for the rest of the drawing. */
    private static final WorldLocal<List<ClientTooltipComponent>> REWRAPPED = new WorldLocal<>(null, true);
    private static volatile boolean installed;

    /** A {@code drawHoveringText} call's maximum width (-1: none) and colours ({@code colours} false: the event's own). */
    public record Drawing(int maxWidth, boolean colours, int background, int borderStart, int borderEnd) {
    }

    record Gathering(ItemStack stack, List<Either<FormattedText, TooltipComponent>> elements, int maxWidth, int screenWidth, List<ClientTooltipComponent> result) {
        Gathering withResult(List<ClientTooltipComponent> components) {
            return new Gathering(stack, elements, maxWidth, screenWidth, components);
        }
    }

    private record Request(RenderTooltipEvent.Pre event, int width) {
    }

    private TooltipStyle1165() {
    }

    public static boolean installed() {
        return installed;
    }

    static synchronized void install() {
        if (installed) return;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderTooltipEvent.GatherComponents.class, TooltipStyle1165::startGathering);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RenderTooltipEvent.GatherComponents.class, TooltipStyle1165::endGathering);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderTooltipEvent.Color.class, TooltipStyle1165::startColour);
        installed = true;
    }

    /** Runs {@code draw} with the call's width and colours as the tooltip events' starting values. */
    public static void drawing(Drawing drawing, Runnable draw) {
        install();
        Drawing outer = DRAWING.get();
        DRAWING.set(drawing);
        try {
            draw.run();
        } finally {
            if (outer == null) DRAWING.remove();
            else DRAWING.set(outer);
        }
    }

    // ---- the gathering (NeoForge wraps there) ---------------------------------------------------------------------------------------------------

    private static void startGathering(RenderTooltipEvent.GatherComponents event) {
        Drawing d = DRAWING.get();
        if (d != null && d.maxWidth() > 0) event.setMaxWidth(d.maxWidth());
    }

    private static void endGathering(RenderTooltipEvent.GatherComponents event) {
        if (event.isCanceled()) {
            PENDING.remove();
            return;
        }
        PENDING.setIfCurrent(PENDING.generation(), new Gathering(event.getItemStack(), List.copyOf(event.getTooltipElements()), event.getMaxWidth(), event.getScreenWidth(), null));
    }

    /** The game's tooltip code got {@code components} from the gathering just posted: the tooltip it draws next is that one. */
    public static List<ClientTooltipComponent> gathered(List<ClientTooltipComponent> components) {
        if (!installed) return components;
        long started = CURRENT.generation();
        Gathering g = PENDING.get();
        PENDING.remove();
        CURRENT.setIfCurrent(started, g == null ? null : g.withResult(components));
        return components;
    }

    // ---- Pre: Forge 36's max width ----------------------------------------------------------------------------------------------------------------

    /** {@code RenderTooltipEvent.Pre.getMaxWidth()}: the width a listener set, else the width the tooltip was wrapped with, else -1 (no limit). */
    public static int maxWidth(RenderTooltipEvent.Pre event) {
        install();
        Request r = REQUESTED.get();
        if (r != null && r.event() == event) return r.width();
        Gathering g = CURRENT.get();
        return g != null && same(event.getComponents(), g.result()) ? g.maxWidth() : -1;
    }

    /** Whether an event's components (NeoForge hands out an unmodifiable view) are the gathered list. */
    static boolean same(List<ClientTooltipComponent> seen, List<ClientTooltipComponent> gathered) {
        if (seen == gathered) return true;
        if (seen == null || gathered == null || seen.size() != gathered.size()) return false;
        for (int i = 0; i < seen.size(); i++) if (seen.get(i) != gathered.get(i)) return false;
        return true;
    }

    /** {@code RenderTooltipEvent.Pre.setMaxWidth(width)}: the tooltip is wrapped again with it before it is measured and drawn ({@link #afterPre}). */
    public static void setMaxWidth(RenderTooltipEvent.Pre event, int width) {
        install();
        REQUESTED.set(new Request(event, width));
    }

    /**
     * After {@code Pre} was posted for {@code components}: when a listener set a width other than the one the tooltip was wrapped with, the tooltip
     * wrapped again with it (taken by {@link #components} for the rest of the drawing).
     */
    public static void afterPre(RenderTooltipEvent.Pre pre, List<ClientTooltipComponent> components, int mouseX) {
        if (!installed) return;
        long started = REWRAPPED.generation();
        Request r = REQUESTED.get();
        REQUESTED.remove();
        REWRAPPED.remove();
        if (r == null || r.event() != pre || pre.isCanceled()) return;
        Gathering g = CURRENT.get();
        if (g == null || g.result() != components || r.width() == g.maxWidth()) return;
        REWRAPPED.setIfCurrent(started, wrap(g.elements(), pre.getFont(), mouseX, g.screenWidth(), r.width()));
    }

    /** The components the tooltip is drawn with from {@code Pre} on. */
    public static List<ClientTooltipComponent> components(List<ClientTooltipComponent> components) {
        if (!installed) return components;
        List<ClientTooltipComponent> rewrapped = REWRAPPED.get();
        REWRAPPED.remove();
        return rewrapped != null ? rewrapped : components;
    }

    /** The tooltip is drawn (or was cancelled): nothing of it is kept. */
    public static void done() {
        if (!installed) return;
        CURRENT.remove();
        REQUESTED.remove();
        REWRAPPED.remove();
    }

    /**
     * NeoForge's wrapping step ({@code ClientHooks.gatherTooltipComponentsFromElements}) with another maximum width: a tooltip too wide for the screen at
     * the mouse wraps to the space beside it, and one wider than {@code maxWidth} (when above 0) wraps to it; Forge 36 wrapped by the same rule.
     */
    static List<ClientTooltipComponent> wrap(List<Either<FormattedText, TooltipComponent>> elements, Font font, int mouseX, int screenWidth, int maxWidth) {
        int width = 0;
        for (Either<FormattedText, TooltipComponent> e : elements) width = Math.max(width, e.map(font::width, c -> 0));
        boolean needsWrap = false;
        int tooltipX = mouseX + 12;
        if (tooltipX + width + 4 > screenWidth) {
            tooltipX = mouseX - 16 - width;
            if (tooltipX < 4) {
                width = mouseX > screenWidth / 2 ? mouseX - 12 - 8 : screenWidth - 16 - mouseX;
                needsWrap = true;
            }
        }
        if (maxWidth > 0 && width > maxWidth) {
            width = maxWidth;
            needsWrap = true;
        }
        int w = width;
        List<ClientTooltipComponent> out = new ArrayList<>();
        for (Either<FormattedText, TooltipComponent> e : elements) {
            if (needsWrap) {
                e.map(text -> splitLine(text, font, w), c -> Stream.of(ClientTooltipComponent.create(c))).forEach(out::add);
            } else {
                out.add(e.map(text -> ClientTooltipComponent.create(text instanceof Component c ? c.getVisualOrderText() : Language.getInstance().getVisualOrder(text)),
                        ClientTooltipComponent::create));
            }
        }
        return List.copyOf(out);
    }

    private static Stream<ClientTooltipComponent> splitLine(FormattedText text, Font font, int maxWidth) {
        if (text instanceof Component component && component.getString().isEmpty()) return Stream.of(ClientTooltipComponent.create(component.getVisualOrderText()));
        return font.split(text, maxWidth).stream().map(ClientTooltipComponent::create);
    }

    // ---- Color: the call's colours ----------------------------------------------------------------------------------------------------------------

    private static void startColour(RenderTooltipEvent.Color event) {
        Drawing d = DRAWING.get();
        if (d == null || !d.colours()) return;
        event.setBackground(d.background());
        event.setBorderStart(d.borderStart());
        event.setBorderEnd(d.borderEnd());
    }

    /** {@code RenderTooltipEvent.Color.getOriginalBackground()}: the drawing call's background, else the event's original (its top colour). */
    public static int originalBackground(RenderTooltipEvent.Color event) {
        Drawing d = DRAWING.get();
        return d != null && d.colours() ? d.background() : event.getOriginalBackgroundStart();
    }

    /** {@code RenderTooltipEvent.Color.getOriginalBorderStart()}. */
    public static int originalBorderStart(RenderTooltipEvent.Color event) {
        Drawing d = DRAWING.get();
        return d != null && d.colours() ? d.borderStart() : event.getOriginalBorderStart();
    }

    /** {@code RenderTooltipEvent.Color.getOriginalBorderEnd()}. */
    public static int originalBorderEnd(RenderTooltipEvent.Color event) {
        Drawing d = DRAWING.get();
        return d != null && d.colours() ? d.borderEnd() : event.getOriginalBorderEnd();
    }
}
