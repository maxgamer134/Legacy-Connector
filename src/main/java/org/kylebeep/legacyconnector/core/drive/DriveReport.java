package org.kylebeep.legacyconnector.core.drive;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.kylebeep.legacyconnector.core.degraded.Gaps;

/** What the driver found: the exceptions of its steps, each once with a count, and how much of each mod's marked code has run. No game types. */
public final class DriveReport {
    private static final String[] NOT_A_MOD = {"java.", "javax.", "jdk.", "sun.", "com.mojang.", "net.minecraft.", "net.neoforged.", "cpw.",
            "org.spongepowered.", "io.netty.", "it.unimi.", "com.google.", "org.slf4j.", "org.apache.", "org.openjdk.", "com.llamalad7."};
    private static final String[] OURS = {"org.kylebeep.legacyconnector.", "legacyconnector."};
    private static final String DRIVER = "org.kylebeep.legacyconnector.core.drive.";

    private static final class Failure {
        final String line;
        int count;

        Failure(String line) {
            this.line = line;
        }
    }

    /** A mod's own crash command and the like say so; a bare stack (no data) of a tool that keeps everything in data fails in the original too. */
    private static final java.util.regex.Pattern NOT_A_FINDING = java.util.regex.Pattern.compile(
            "(?i)forcefully crash|intentional|on purpose|deliberate|debug crash|manual(ly)?[ -](triggered )?crash|crash command"
                    // a command that declares players and asks Brigadier for a player itself: the original throws the same
                    + "|is defined as EntitySelector, not class"
                    // an effect of a mod that takes whoever has it for a player, given to an animal: the original throws the same
                    + "|animal\\.\\w+ cannot be cast to class net\\.minecraft\\.(world\\.entity\\.player\\.|server\\.level\\.ServerPlayer)"
                    + "|(getTagCompound|stackTagCompound)(\\(\\))?\"? is null");
    /** Words of a command that ends, stalls or rewrites a server. */
    private static final java.util.regex.Pattern HARMFUL = java.util.regex.Pattern.compile(
            "(?i).*(generat|pregen|reload|stop|shutdown|delete|reset|purge|crash|restart|profil|freeze|stress|benchmark).*"
                    + "|(.*[_-])?(kill|hang|lag|halt)(all.*|[_-].*)?");

    private final Map<String, Failure> failures = new LinkedHashMap<>();
    private int setAside;

    /** Of one kind of check: how often it was made and which subjects showed no effect. */
    private static final class Check {
        int tried;
        final Map<String, String> flagged = new LinkedHashMap<>();
    }

    private static final int LEAST_TO_JUDGE = 4, LINES_PER_CHECK = 40;
    private final Map<String, Check> checks = new TreeMap<>();

    /**
     * A step that should change something was looked at: {@code nothing} is what did not happen, or null when it had its effect. A subject counts
     * once. These are suspects, never failures.
     */
    public void observed(String check, String mod, String object, String nothing) {
        Check c = checks.computeIfAbsent(check.replace(' ', '_'), k -> new Check());
        c.tried++;
        if (nothing != null) c.flagged.putIfAbsent(mod + " " + object, nothing);
    }

    /** Per kind how many were flagged, then the flagged ones; a kind that flags most of its subjects says nothing about them. */
    public List<String> noEffectLines() {
        List<String> out = new ArrayList<>();
        checks.forEach((name, c) -> {
            boolean wrong = c.tried >= LEAST_TO_JUDGE && c.flagged.size() * 2 > c.tried;
            out.add("DRIVE CHECK " + name + ": " + c.flagged.size() + " of " + c.tried + " flagged"
                    + (wrong ? ", left out: most are, so the check is wrong and not the mods" : ""));
            if (!wrong) c.flagged.entrySet().stream().limit(LINES_PER_CHECK)
                    .forEach(f -> out.add("DRIVE NOEFFECT " + f.getKey() + " " + name + ": " + f.getValue()));
        });
        return out;
    }

    /** A mod's delayed or ticking code that writes to its block after the block went, without looking: the original does the same. */
    private static final java.util.regex.Pattern BLOCK_GONE = java.util.regex.Pattern.compile(
            "Cannot set property .* as it does not exist in Block\\{minecraft:air\\}");
    private final Map<String, String> setAsideTicks = new LinkedHashMap<>();

    /**
     * Notes an exception that a tick of the game threw. The line to log, or null when the same one was seen before: a failure, or set aside with
     * its text when it is the mod's own mistake of writing to a block that is gone.
     */
    public String ticked(String mod, String object, String step, Throwable t) {
        Throwable root = root(t);
        if (root.getMessage() == null || !BLOCK_GONE.matcher(root.getMessage()).find()) return failed(mod, object, step, t);
        setAside++;
        String frame = "";
        for (StackTraceElement f : root.getStackTrace()) {
            // past the layer's stand-in for the call, the mod's own line
            if (ofMod(f.getClassName())) {
                frame = ", mod " + shown(f);
                break;
            }
        }
        String line = "DRIVE set aside " + mod + " " + object + " " + step + ": " + root.getClass().getName() + " (" + root.getMessage() + ")" + frame;
        return setAsideTicks.putIfAbsent(root.getMessage() + frame, line) == null ? line : null;
    }

    public List<String> setAsideLines() {
        return new ArrayList<>(setAsideTicks.values());
    }

    private static Throwable root(Throwable t) {
        Throwable root = t;
        for (int i = 0; i < 20 && root.getCause() != null && root.getCause() != root; i++) root = root.getCause();
        return root;
    }

    static boolean harmfulWord(String word) {
        return HARMFUL.matcher(word).matches();
    }

    public int setAside() {
        return setAside;
    }

    /** Notes one exception; the line to log, or null when the same one was seen before. */
    public String failed(String mod, String object, String step, Throwable t) {
        Throwable root = root(t);
        if (root.getMessage() != null && NOT_A_FINDING.matcher(root.getMessage()).find()) {
            setAside++;
            return null;
        }
        String modFrame = null, ourFrame = null;
        for (StackTraceElement f : root.getStackTrace()) {
            String c = f.getClassName();
            if (modFrame == null && ofMod(c)) modFrame = shown(f);
            if (ourFrame == null && ofOurs(c)) ourFrame = shown(f);
            if (modFrame != null && ourFrame != null) break;
        }
        StackTraceElement[] stack = root.getStackTrace();
        String top = stack.length == 0 ? "no stack" : shown(stack[0]);
        String key = root.getClass().getName() + "|" + modFrame + "|" + ourFrame + "|" + top;
        Failure seen = failures.get(key);
        if (seen != null) {
            seen.count++;
            return null;
        }
        String message = String.valueOf(root.getMessage()).replace('\n', ' ');
        if (message.length() > 160) message = message.substring(0, 160) + "...";
        String line = "DRIVE FAILED " + mod + " " + object + " " + step + ": " + root.getClass().getName() + " (" + message + "), at " + top
                + (modFrame == null ? "" : ", mod " + modFrame) + (ourFrame == null ? "" : ", layer " + ourFrame);
        Failure failure = new Failure(line);
        failure.count = 1;
        failures.put(key, failure);
        return line;
    }

    static boolean ofOurs(String cls) {
        for (String p : OURS) if (cls.startsWith(p)) return !cls.startsWith(DRIVER);
        return false;
    }

    static boolean ofMod(String cls) {
        for (String p : NOT_A_MOD) if (cls.startsWith(p)) return false;
        for (String p : OURS) if (cls.startsWith(p)) return false;
        return true;
    }

    private static String shown(StackTraceElement f) {
        return f.getClassName() + "." + f.getMethodName() + ":" + f.getLineNumber();
    }

    public int failureCount() {
        return failures.size();
    }

    public List<String> failureLines() {
        List<String> out = new ArrayList<>();
        for (Failure f : failures.values()) out.add(f.line + " (x" + f.count + ")");
        return out;
    }

    /** Per mod how many marked methods had run before and have now, and the override names that most often still have not. */
    public static List<String> tried(Map<String, Integer> marked, Gaps.Result before, Gaps.Result after) {
        Map<String, Integer> untriedBefore = perMod(before), untriedAfter = perMod(after);
        List<String> out = new ArrayList<>();
        out.add("marked methods that ran: " + before.reached() + " before, " + after.reached() + " after, of " + after.marked());
        marked.forEach((mod, all) -> {
            int now = all - untriedAfter.getOrDefault(mod, 0), was = all - untriedBefore.getOrDefault(mod, 0);
            out.add("  " + mod + ": " + now + " of " + all + " tried (" + (all == 0 ? 0 : 100 * now / all) + "%), " + was + " before the drive");
        });
        Map<String, Integer> names = new TreeMap<>();
        for (Gaps.Hook h : after.notTried()) {
            names.merge(label(h), 1, Integer::sum);
        }
        out.add("most frequent not tried: " + names.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder()))
                .limit(30).map(e -> e.getKey() + " " + e.getValue()).collect(java.util.stream.Collectors.joining(", ")));
        out.addAll(untriedNames(after.notTried()));
        return out;
    }

    /** Longest line the CI's trimmed log keeps whole, its stamp included, is 300 characters. */
    private static final int NAMES_PER_LINE = 160;

    /** Every name not tried, per mod, the most frequent first, in lines short enough to be read from a trimmed log. */
    static List<String> untriedNames(List<Gaps.Hook> notTried) {
        Map<String, Map<String, Integer>> mods = new TreeMap<>();
        for (Gaps.Hook h : notTried) mods.computeIfAbsent(h.mod(), k -> new TreeMap<>()).merge(label(h), 1, Integer::sum);
        List<String> out = new ArrayList<>();
        mods.forEach((mod, names) -> {
            StringBuilder line = new StringBuilder();
            for (var e : names.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder())).toList()) {
                if (line.length() > NAMES_PER_LINE) {
                    out.add("untried " + mod + ": " + line);
                    line.setLength(0);
                }
                line.append(line.isEmpty() ? "" : ", ").append(e.getKey()).append(' ').append(e.getValue());
            }
            if (!line.isEmpty()) out.add("untried " + mod + ": " + line);
        });
        return out;
    }

    /** What a hook is called in a count: the method's name, or for a callback or listener its kind and what it waits for. */
    private static String label(Gaps.Hook h) {
        return h.kind().equals("override") || h.kind().equals("stale") ? h.name() : h.kind() + " " + h.detail().substring(h.detail().lastIndexOf('/') + 1);
    }

    private static Map<String, Integer> perMod(Gaps.Result r) {
        Map<String, Integer> out = new TreeMap<>();
        for (Gaps.Hook h : r.notTried()) out.merge(h.mod(), 1, Integer::sum);
        return out;
    }
}
