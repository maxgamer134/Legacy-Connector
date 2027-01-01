package org.kylebeep.legacyconnector.compat.jade;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.SpecialChars;
import org.kylebeep.legacyconnector.compat.top.TopNode;

/**
 * The lines each mod gave Waila for one look. A 1.12.2 mod may describe a block to Waila and to The One Probe; with both installed each had its own box. Here
 * both are Jade's one box, so what a mod said to both in the same words is shown once. A text that differs in anything but its colours stays.
 */
final class WailaSaid1122 {
    private record Line(Set<String> mods, String text) {}

    private final List<Line> lines = new ArrayList<>();

    /** What a provider of {@code mods} made of the list it got. */
    void add(Set<String> mods, List<String> before, List<String> after) {
        if (mods.isEmpty()) return;
        List<String> more = new ArrayList<>(after);
        for (String line : before) more.remove(line);
        for (String line : more) lines.add(new Line(mods, line));
    }

    /** Those of the lines that are on the screen, in the words the player reads. */
    WailaSaid1122 shown(List<String> screen) {
        List<String> left = new ArrayList<>(screen);
        WailaSaid1122 shown = new WailaSaid1122();
        for (Line line : lines) {
            if (!left.remove(line.text())) continue;
            String words = words(line.text());
            if (words != null) shown.lines.add(new Line(line.mods(), words));
        }
        return shown;
    }

    /** The words of a line without colours and Waila's marks; null for an empty one and for one that has something drawn in it. */
    static String words(String line) {
        if (line == null || line.contains(SpecialChars.RENDER) || SpecialChars.patternIcon.matcher(line).find()) return null;
        String words = line.replace(SpecialChars.WailaSplitter, " ");
        words = SpecialChars.patternWaila.matcher(words).replaceAll(" ");
        words = SpecialChars.patternMinecraft.matcher(words).replaceAll("").replaceAll("\\s+", " ").strip();
        return words.isEmpty() ? null : words;
    }

    /**
     * A part of The One Probe's box that {@code mods} wrote, without the lines one of them gave Waila too; null when nothing is left. Each line of Waila's
     * answers for one. {@code text}: what a node says, null for one that is more than text. A row stays whole or goes whole.
     */
    TopNode without(TopNode part, Set<String> mods, Function<TopNode, String> text) {
        if (!(part instanceof TopNode.Layout l)) return takes(mods, text.apply(part)) ? null : part;
        if (!l.vertical()) return takes(mods, row(l, text)) ? null : part;
        List<TopNode> left = new ArrayList<>();
        boolean fewer = false;
        for (TopNode child : l.children()) {
            TopNode kept = without(child, mods, text);
            fewer |= kept != child;
            if (kept != null) left.add(kept);
        }
        if (!fewer) return part;
        return left.isEmpty() ? null : new TopNode.Layout(true, l.spacing(), l.alignment(), l.border(), left);
    }

    /** What stands in a row of nothing but texts, else null. */
    private static String row(TopNode.Layout row, Function<TopNode, String> text) {
        StringBuilder all = new StringBuilder();
        for (TopNode child : row.children()) {
            String one = child instanceof TopNode.Layout l ? l.vertical() && l.children().size() > 1 ? null : row(l, text) : text.apply(child);
            if (one == null) return null;
            all.append(' ').append(one);
        }
        return all.toString();
    }

    private boolean takes(Set<String> mods, String text) {
        String words = words(text);
        if (words == null) return false;
        for (Line line : lines) {
            if (!line.text().equals(words) || Collections.disjoint(line.mods(), mods)) continue;
            lines.remove(line);
            return true;
        }
        return false;
    }
}
