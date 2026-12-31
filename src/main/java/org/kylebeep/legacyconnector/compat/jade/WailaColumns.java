package org.kylebeep.legacyconnector.compat.jade;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.SpecialChars;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec2;
import snownee.jade.api.ui.Element;

/**
 * Waila's columns ({@code Tooltip} of 1.7.10): {@link SpecialChars#TAB} starts the next one, which is as far right in every line, and
 * {@link SpecialChars#ALIGNRIGHT} and {@link SpecialChars#ALIGNCENTER} move the rest of a column's text to its end or middle.
 */
final class WailaColumns {
    private static final int SPACING = 8;
    private static final Pattern ALIGN = Pattern.compile("(?i)" + SpecialChars.ALIGNRIGHT + "|" + SpecialChars.ALIGNCENTER);

    /** Text, {@code gap} pixels after the one before it. */
    record Piece(int gap, String text) {}

    private final ToIntFunction<String> width;
    private final List<Integer> widths = new ArrayList<>(List.of(0)), starts = new ArrayList<>(List.of(0));

    /** Null when no line has a mark for it: such lines need no measuring. */
    static WailaColumns of(List<String> lines, ToIntFunction<String> width) {
        return marked(lines) ? new WailaColumns(lines, width) : null;
    }

    static boolean marked(List<String> lines) {
        for (String line : lines) if (line != null && (SpecialChars.patternTab.matcher(line).find() || ALIGN.matcher(line).find())) return true;
        return false;
    }

    private WailaColumns(List<String> lines, ToIntFunction<String> width) {
        this.width = width;
        int widest = 0;
        for (String line : lines) {
            if (line == null) continue;
            String[] parts = SpecialChars.patternTab.split(line);
            for (int i = 0; parts.length > 1 && i < parts.length; i++) {
                if (i == widths.size()) widths.add(0);
                widths.set(i, Math.max(widths.get(i), width.applyAsInt(parts[i])));
            }
            widest = Math.max(widest, width.applyAsInt(line) + SPACING * (parts.length - 1));
        }
        if (widths.size() == 1) widths.set(0, widest);
        for (int i = 1; i < widths.size(); i++) starts.add(starts.get(i - 1) + widths.get(i - 1) + SPACING);
    }

    List<Piece> of(String line) {
        List<Piece> out = new ArrayList<>();
        String[] parts = SpecialChars.patternTab.split(line);
        int end = 0;
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            int x = i < starts.size() ? starts.get(i) : end, column = i < widths.size() ? widths.get(i) : 0, from = 0;
            var align = ALIGN.matcher(part);
            while (from < part.length()) {
                boolean marked = align.find(from) && align.start() == from;
                int text = from;
                if (marked) {
                    int free = column - width.applyAsInt(part.substring(from));
                    x += align.group().equalsIgnoreCase(SpecialChars.ALIGNRIGHT) ? free : free / 2;
                    text = align.end();
                }
                int to = align.find(text) ? align.start() : part.length();
                String run = part.substring(text, to);
                if (!run.isEmpty()) {
                    out.add(new Piece(Math.max(0, x - end), run));
                    end = Math.max(x, end) + width.applyAsInt(run);
                    x = end;
                }
                from = to;
            }
        }
        return out;
    }

    /** Room between two texts. */
    static final class Gap extends Element {
        private final int width;

        Gap(int width) {
            this.width = width;
        }

        @Override
        public Vec2 getSize() {
            return new Vec2(width, 0);
        }

        @Override
        public void render(GuiGraphics graphics, float x, float y, float maxX, float maxY) {
        }
    }
}
