import java.nio.file.Path;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordingFile;

/**
 * Call tree of one thread in one time window of a JFR recording: which part of a loading phase costs the time.
 * java tools/dev/perf/JfrTree.java file.jfr 17:06:07 17:06:58 "Render thread" [minPercent=2] [root frame]
 * Several windows of one recording are read in one pass: put more "from to thread percent root" groups behind (root "-" = none).
 * Times are the recording machine's local time. Chains without a branch are drawn on one level; a frame is "class.method".
 */
public final class JfrTree {
    private static final class Node {
        final Map<String, Node> below = new HashMap<>();
        long count;
    }

    private record Window(LocalTime from, LocalTime to, String thread, double percent, String root, Node top) {}

    public static void main(String[] args) throws Exception {
        List<Window> windows = new ArrayList<>();
        for (int i = 1; i + 2 < args.length; i += 5) {
            windows.add(new Window(LocalTime.parse(args[i]), LocalTime.parse(args[i + 1]), args[i + 2],
                    i + 3 < args.length ? Double.parseDouble(args[i + 3]) : 2, i + 4 < args.length && !args[i + 4].equals("-") ? args[i + 4] : null, new Node()));
        }
        ZoneId zone = ZoneId.systemDefault();
        try (RecordingFile file = new RecordingFile(Path.of(args[0]))) {
            while (file.hasMoreEvents()) {
                RecordedEvent e = file.readEvent();
                String type = e.getEventType().getName();
                if (!type.equals("jdk.ExecutionSample") && !type.equals("jdk.NativeMethodSample")) continue;
                LocalTime at = LocalTime.ofInstant(e.getStartTime(), zone);
                var thread = e.getThread("sampledThread");
                if (thread == null || thread.getJavaName() == null || e.getStackTrace() == null) continue;
                List<RecordedFrame> frames = null;
                for (Window w : windows) {
                    if (at.isBefore(w.from) || at.isAfter(w.to) || !thread.getJavaName().contains(w.thread)) continue;
                    if (frames == null) frames = e.getStackTrace().getFrames();
                    Node node = w.top;
                    boolean in = w.root == null;
                    if (in) node.count++;
                    for (int i = frames.size() - 1; i >= 0; i--) {
                        String name = frames.get(i).getMethod().getType().getName() + "." + frames.get(i).getMethod().getName();
                        if (!in) {
                            if (!name.contains(w.root)) continue;
                            in = true;
                            node.count++;
                        }
                        node = node.below.computeIfAbsent(name, k -> new Node());
                        node.count++;
                    }
                }
            }
        }
        for (Window w : windows) {
            System.out.println("## " + w.from + " to " + w.to + ", " + w.thread + (w.root == null ? "" : ", below " + w.root) + ": " + w.top.count + " samples");
            print(w.top, 0, w.top.count, Math.max(1, (long) (w.top.count * w.percent / 100)));
        }
    }

    private static void print(Node node, int depth, long all, long least) {
        node.below.entrySet().stream().filter(e -> e.getValue().count >= least).sorted((a, b) -> Long.compare(b.getValue().count, a.getValue().count)).forEach(e -> {
            Node at = e.getValue();
            StringBuilder line = new StringBuilder(shortened(e.getKey()));
            while (at.below.size() == 1 && at.below.values().iterator().next().count == at.count) {
                var only = at.below.entrySet().iterator().next();
                line.append(" > ").append(shortened(only.getKey()));
                at = only.getValue();
            }
            String text = line.toString();
            if (text.length() > 260) text = text.substring(0, 110) + " ... " + text.substring(text.length() - 145);
            System.out.printf("%s%.1f%% %s%n", " ".repeat(depth), 100.0 * at.count / all, text);
            print(at, depth + 1, all, least);
        });
    }

    /** The class without its package. */
    private static String shortened(String frame) {
        int method = frame.lastIndexOf('.');
        return frame.substring(frame.lastIndexOf('.', method - 1) + 1);
    }
}
