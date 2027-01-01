package org.kylebeep.legacyconnector.compat.jade;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.ITooltip;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;

/**
 * What of the lines Waila's providers gave goes on Jade's lines, the same for every Waila. Waila's own provider came first: it put the name in the
 * list of the head and the mod's name in that of the tail, and the mods' providers got these lists, so they could change its lines or write around them.
 * Jade has both lines already. A list still holding Waila's own line leaves Jade's as it is; one that has another line instead changes Jade's.
 */
final class WailaLines {
    private WailaLines() {}

    /** What becomes of Jade's line: lines above it, another text in its place ({@code null}: it stays, or goes when {@code gone}), lines below. */
    record Plan(List<String> above, String instead, boolean gone, List<String> below) {}

    /** {@code own}: what Waila itself had put in the list, the line Jade has too first; the others Jade does not show. */
    static Plan plan(List<String> lines, List<String> own) {
        return plan(lines, own, false);
    }

    /** {@code other}: Jade took the block for another thing than Waila, so Waila's own line takes the place of Jade's too. */
    static Plan plan(List<String> lines, List<String> own, boolean other) {
        List<String> rest = new ArrayList<>(lines);
        if (own.isEmpty()) return new Plan(List.of(), null, false, rest);
        for (String more : own.subList(1, own.size())) rest.remove(more);
        int at = rest.indexOf(own.get(0));
        if (at >= 0) return new Plan(rest.subList(0, at), other ? own.get(0) : null, false, rest.subList(at + 1, rest.size()));
        rest.removeIf(line -> line == null || line.isEmpty());
        if (rest.isEmpty()) return new Plan(List.of(), null, true, List.of());
        return new Plan(List.of(), rest.get(0), false, rest.subList(1, rest.size()));
    }

    /** Puts the lines on the tooltip. {@code line} adds one line at the end of the tooltip it is given; {@code tag} is Jade's line. */
    static void put(ITooltip tooltip, ResourceLocation tag, boolean keepTag, Plan plan, BiConsumer<ITooltip, String> line) {
        put(tooltip, tag, keepTag, plan, line, () -> IElementHelper.get().tooltip());
    }

    /** {@code keepTag}: whether the text in the place of Jade's line counts as that line for whatever looks for it later. */
    static void put(ITooltip tooltip, ResourceLocation tag, boolean keepTag, Plan plan, BiConsumer<ITooltip, String> line, Supplier<ITooltip> scratch) {
        int at = lineOf(tooltip, tag);
        if (at < 0) { // the player has it switched off
            add(tooltip, plan.above(), line);
            if (plan.instead() != null) line.accept(tooltip, plan.instead());
            add(tooltip, plan.below(), line);
            return;
        }
        add(tooltip, plan.below(), line);
        if (plan.gone()) {
            tooltip.remove(tag);
        } else if (plan.instead() != null) {
            List<List<IElement>> now = rows(List.of(plan.instead()), line, scratch);
            if (keepTag) for (var row : now) for (IElement element : row) element.tag(tag);
            if (now.isEmpty()) tooltip.remove(tag);
            else tooltip.replace(tag, before -> now);
        }
        if (plan.above().isEmpty()) return;
        for (var row : rows(plan.above(), line, scratch)) tooltip.add(at++, row);
    }

    private static void add(ITooltip tooltip, List<String> lines, BiConsumer<ITooltip, String> line) {
        for (String text : lines) if (text != null && !text.isEmpty()) line.accept(tooltip, text);
    }

    private static List<List<IElement>> rows(List<String> lines, BiConsumer<ITooltip, String> line, Supplier<ITooltip> scratch) {
        ITooltip made = scratch.get();
        add(made, lines, line);
        List<List<IElement>> rows = new ArrayList<>();
        for (int i = 0; i < made.size(); i++) rows.add(row(made, i));
        return rows;
    }

    private static List<IElement> row(ITooltip tooltip, int line) {
        List<IElement> row = new ArrayList<>();
        for (IElement.Align align : IElement.Align.VALUES) row.addAll(tooltip.get(line, align));
        return row;
    }

    /** The line that has an element of the tag, -1 without one. */
    static int lineOf(ITooltip tooltip, ResourceLocation tag) {
        for (int i = 0; i < tooltip.size(); i++) for (IElement element : row(tooltip, i)) if (tag.equals(element.getTag())) return i;
        return -1;
    }

    /** Right after Jade's name (-10100), which the head may change. */
    static final int HEAD = -10099;
    /** After Jade's mod name (9999), which the tail may change. */
    static final int TAIL = 10000;
}
