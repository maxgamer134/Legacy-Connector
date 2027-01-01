package org.kylebeep.legacyconnector.client.gl;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * A graphics driver that fails ends the game without a crash report: only Java's {@code hs_err_pid<n>.log} is left in the game folder. This reads
 * the driver's file name and the Java calls of the thread out of it, nothing else: the file also holds the command line (with the session's token),
 * the environment and the user's folders, so it never goes into a report itself.
 */
final class GlCrash {
    /** The OpenGL drivers' own libraries: AMD and ATI, NVIDIA, Intel (Windows), Mesa and its loaders (Linux), Apple. */
    private static final Pattern DRIVER = Pattern.compile("(?i)^(?:ati[og]\\w*|atig\\w*|amd(?:xx|xc|vlk|ihk)\\w*|nvogl\\w*|nvwgf\\w*|libnvidia-\\w+|libGLX?_\\w+|ig\\w*icd\\d*|igxelp\\w*|opengl32"
            + "|(?:radeonsi|r600|r300|iris|crocus|i915|i965|nouveau|swrast|zink|kms_swrast)_dri|libgallium\\S*|libLLVM\\S*|AppleMetalOpenGLRenderer|GLEngine|libE?GL|libGLX|libGLdispatch|AMDRadeon\\w*|GLDriver)$");
    private static final Pattern FRAME = Pattern.compile("^# C\\s+\\[([^\\]+]+?)(\\+0x[0-9a-fA-F]+)?\\]");
    private static final int JAVA_FRAMES = 24;

    private GlCrash() {}

    record Found(String library, String offset, List<String> javaFrames, long time) {}

    /** The library name without path, version and ending: {@code libGLX_nvidia.so.0} is {@code libGLX_nvidia}. */
    static boolean isDriver(String library) {
        String n = library.substring(Math.max(library.lastIndexOf('/'), library.lastIndexOf('\\')) + 1);
        return DRIVER.matcher(n.replaceFirst("(?i)(\\.dll|\\.so(\\.\\d+)*|\\.dylib)$", "")).matches();
    }

    /** The newest crash in a graphics driver that Java wrote down after {@code since}, or null. */
    static Found newest(Path gameDir, long since) throws IOException {
        List<Path> logs;
        try (Stream<Path> s = Files.list(gameDir)) {
            logs = s.filter(p -> p.getFileName().toString().matches("hs_err_pid\\d+\\.log")).filter(p -> time(p) >= since)
                    .sorted(Comparator.comparingLong(GlCrash::time).reversed()).limit(5).toList();
        }
        for (Path p : logs) {
            Found f = parse(new String(Files.readAllBytes(p), StandardCharsets.UTF_8), time(p));
            if (f != null) return f;
        }
        return null;
    }

    private static long time(Path p) {
        try {
            return Files.getLastModifiedTime(p).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }

    static Found parse(String text, long time) {
        String library = null, offset = "";
        List<String> frames = new ArrayList<>();
        boolean inFrames = false;
        for (String line : text.split("\\R")) {
            if (library == null) {
                Matcher m = FRAME.matcher(line);
                if (m.find()) {
                    if (!isDriver(m.group(1))) return null;
                    library = m.group(1).substring(Math.max(m.group(1).lastIndexOf('/'), m.group(1).lastIndexOf('\\')) + 1);
                    offset = m.group(2) == null ? "" : m.group(2);
                }
                continue;
            }
            if (line.startsWith("Java frames:")) inFrames = true;
            else if (inFrames && line.isBlank()) break;
            else if (inFrames && line.length() > 3 && "jJAbv".indexOf(line.charAt(0)) >= 0 && frames.size() < JAVA_FRAMES) frames.add(frame(line));
        }
        return library == null ? null : new Found(library, offset, frames, time);
    }

    /** {@code J 9 c2 org.x.Y.z(I)V java.base@21 (5 bytes) @ 0x... [0x...]}: the method only, without sizes and addresses. */
    static String frame(String line) {
        Matcher m = Pattern.compile("([\\w$/.]+\\.[\\w$<>]+\\([^)]*\\)\\S*)").matcher(line);
        return m.find() ? m.group(1) : line.substring(1).replaceAll("0x[0-9a-fA-F]+", "").trim().toLowerCase(Locale.ROOT).startsWith("~") ? "(Java's own code)" : "(unnamed)";
    }
}
