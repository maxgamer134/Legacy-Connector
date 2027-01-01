package org.kylebeep.legacyconnector.client.gl;

import java.util.List;

/** The text of {@code logs/legacyconnector-opengl-crash.txt}. */
final class GlCrashText {
    private static final int CALLS = 200;

    private GlCrashText() {}

    /** Null when the last start left nothing to tell. {@code found}: the messages it had written by then; its own file is written anew by this start. */
    static String of(GlCrash.Found crash, GlTrail.Left left, List<String> card, List<String> found) {
        boolean calls = left != null && !left.calls().isEmpty();
        if (crash == null && !calls) return null;
        StringBuilder b = new StringBuilder();
        if (crash != null) b.append("The last start of the game ended inside the graphics driver: ").append(crash.library()).append(crash.offset()).append('\n');
        else b.append("The last start with the OpenGL log on did not end in order, and Java wrote no crash in a graphics driver: the game hung, was ended from outside or failed elsewhere.\n");
        for (String c : card) b.append(c).append('\n');
        if (crash != null && !crash.javaFrames().isEmpty()) {
            b.append("\nJava calls of that moment, the last one first:\n");
            for (String f : crash.javaFrames()) b.append("  at ").append(f).append('\n');
        }
        if (found.stream().anyMatch(l -> !l.isBlank())) {
            b.append("\nWhat the OpenGL log held by then:\n");
            for (String l : found) b.append(l).append('\n');
        }
        if (!calls) {
            return b.append("\nThe OpenGL log was off, so the last calls are not known. To keep them: log.opengl = true in config/legacyconnector.properties, then do the same again.\n").toString();
        }
        List<GlTrail.Call> all = left.calls();
        b.append("\nThe last OpenGL calls of the drawing thread, the last one at the end (only the kinds of call that draw, bind or change memory):\n");
        for (GlTrail.Call c : all.subList(Math.max(0, all.size() - CALLS), all.size())) b.append("  ").append(c.text()).append('\n');
        return b.toString();
    }
}
