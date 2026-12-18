package org.kylepitcock.legacyconnector.loader.transform;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resource locations with empty path segments in a mod's model files ({@code "mod:/blocks/x"}, {@code "mod:block//x"}). Forge 1.19.2/1.20.1 served a
 * mod jar's resources through a path file system, which collapsed the empty segment: the texture {@code textures//blocks/x.png} was the file
 * {@code textures/blocks/x.png}. 1.21.1 refuses a path with an empty segment, so the block drew the missing texture. Such strings in
 * {@code assets/<ns>/models/**.json} are written without the empty segments, which names the same file.
 */
final class ModelPaths1201 {
    private ModelPaths1201() {}

    private static final Pattern STRING = Pattern.compile("\"((?:[a-z0-9_.-]+:)?[a-z0-9_./-]*)\"");

    static boolean isModel(String entry) {
        return entry.startsWith("assets/") && entry.endsWith(".json") && entry.indexOf("/models/") > 0;
    }

    /** The model JSON with empty path segments removed from its resource locations; the same text when there are none. */
    static String normalize(String json) {
        if (json.indexOf(":/") < 0 && json.indexOf("//") < 0) return json;
        Matcher m = STRING.matcher(json);
        StringBuilder out = new StringBuilder();
        boolean changed = false;
        while (m.find()) {
            String s = m.group(1);
            String fixed = fix(s);
            if (!fixed.equals(s)) changed = true;
            m.appendReplacement(out, Matcher.quoteReplacement("\"" + fixed + "\""));
        }
        m.appendTail(out);
        return changed ? out.toString() : json;
    }

    static String fix(String location) {
        int colon = location.indexOf(':');
        String ns = colon < 0 ? "" : location.substring(0, colon + 1);
        String path = location.substring(colon + 1);
        if (path.indexOf("//") < 0 && !(colon >= 0 && path.startsWith("/"))) return location;
        String collapsed = path.replaceAll("/{2,}", "/");
        if (colon >= 0 && collapsed.startsWith("/")) collapsed = collapsed.substring(1);
        if (collapsed.isEmpty()) return location;
        return ns + collapsed;
    }
}
