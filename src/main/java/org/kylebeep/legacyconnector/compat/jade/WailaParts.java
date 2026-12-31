package org.kylebeep.legacyconnector.compat.jade;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.SpecialChars;

/**
 * What the providers gave for one look. Waila 1.7.10 ({@code WailaTickHandler.tickClient}) asked for the head, the body and the tail, put the three lists into
 * one and made one {@code Tooltip} of it, so its columns stand in the same place in all three.
 */
final class WailaParts {
    /** The head stands at Jade's name and the tail at its mod name, the only two lines both have. */
    enum Part { HEAD, BODY, TAIL }

    /** {@code lines}: null when no provider was asked; {@code own}: what Waila itself had put in the list, the line Jade has too first. */
    record Given(List<String> lines, List<String> own) {
        static final Given NOTHING = new Given(null, List.of());
    }

    private final Map<Part, Given> given = new EnumMap<>(Part.class);
    private final WailaColumns columns;

    /** {@code own}: Waila's own lines of a part, asked only for a part without providers when columns have to be measured. A part that fails costs only its own lines. */
    WailaParts(Function<Part, Given> ask, Function<Part, List<String>> own, ToIntFunction<String> width) {
        boolean marked = false;
        for (Part part : Part.values()) {
            Given gave;
            try {
                gave = ask.apply(part);
            } catch (RuntimeException | LinkageError e) {
                gave = Given.NOTHING;
            }
            given.put(part, gave);
            marked |= gave.lines() != null && WailaColumns.marked(gave.lines());
        }
        columns = marked ? WailaColumns.of(shown(own), text -> width(text, width)) : null;
    }

    /** Every line that is on the screen: Waila's own second ones (the ids) Jade does not show. */
    private List<String> shown(Function<Part, List<String>> own) {
        List<String> all = new ArrayList<>();
        given.forEach((part, gave) -> {
            List<String> first = gave.lines() == null ? own.apply(part) : gave.own(), lines = new ArrayList<>(gave.lines() == null ? first : gave.lines());
            if (!first.isEmpty()) for (String hidden : first.subList(1, first.size())) lines.remove(hidden);
            all.addAll(lines);
        });
        return all;
    }

    /** A mod's renderer that fails to measure gets no room, as where it is drawn. */
    private static int width(String text, ToIntFunction<String> width) {
        try {
            return width.applyAsInt(text);
        } catch (RuntimeException | LinkageError e) {
            return width.applyAsInt(SpecialChars.patternRender.matcher(text).replaceAll(""));
        }
    }

    Given of(Part part) {
        return given.get(part);
    }

    /** Null when no line has a mark for them. */
    WailaColumns columns() {
        return columns;
    }
}
