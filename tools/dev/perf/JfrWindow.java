import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedStackTrace;
import jdk.jfr.consumer.RecordingFile;

/**
 * CPU samples of one time window of a JFR recording, by inclusive method (every method on the stack counts once per sample), for one
 * thread group. Complements JfrLayer (whole recording, layer frames only) when one phase of a run matters, e.g. one level of
 * tools/dev/chunkgen-bench.sh: java tools/dev/perf/JfrWindow.java file.jfr 10:44:49 10:45:33 [worker|server|all] [topN] [frameFilter]
 * Times are local wall-clock times as in the game log. frameFilter (optional): only samples with a frame whose "class.method" contains it.
 */
public final class JfrWindow {
    public static void main(String[] args) throws Exception {
        Path file = Path.of(args[0]);
        LocalTime from = LocalTime.parse(args[1]), to = LocalTime.parse(args[2]);
        String group = args.length > 3 ? args[3] : "worker";
        int top = args.length > 4 ? Integer.parseInt(args[4]) : 60;
        String filter = args.length > 5 ? args[5] : null;
        Map<String, Long> inclusive = new HashMap<>(), self = new HashMap<>(), modFrame = new HashMap<>();
        long total = 0;
        ZoneId zone = ZoneId.systemDefault();
        try (RecordingFile rf = new RecordingFile(file)) {
            while (rf.hasMoreEvents()) {
                RecordedEvent e = rf.readEvent();
                if (!e.getEventType().getName().equals("jdk.ExecutionSample")) continue;
                Instant t = e.getStartTime();
                LocalTime lt = LocalTime.ofInstant(t, zone);
                if (lt.isBefore(from) || lt.isAfter(to)) continue;
                var thread = e.getThread("sampledThread");
                String tn = thread == null ? null : thread.getJavaName();
                if (!group.equals("all") && !group.equals(groupOf(tn))) continue;
                RecordedStackTrace st = e.getStackTrace();
                if (st == null) continue;
                List<String> names = new ArrayList<>();
                for (RecordedFrame f : st.getFrames()) names.add(f.getMethod().getType().getName() + "." + f.getMethod().getName());
                if (filter != null && names.stream().noneMatch(n -> n.contains(filter))) continue;
                total++;
                if (!names.isEmpty()) self.merge(names.get(0), 1L, Long::sum);
                Set<String> seen = new HashSet<>(names);
                for (String n : seen) inclusive.merge(n, 1L, Long::sum);
                for (String n : names) {
                    if (!n.startsWith("java.") && !n.startsWith("jdk.") && !n.startsWith("net.minecraft.") && !n.startsWith("net.neoforged.")
                            && !n.startsWith("legacyconnector.") && !n.startsWith("org.kylebeep.") && !n.startsWith("com.mojang.")
                            && !n.startsWith("it.unimi.") && !n.startsWith("sun.") && !n.startsWith("com.google.")) {
                        modFrame.merge(n, 1L, Long::sum);
                        break;
                    }
                }
            }
        }
        System.out.println("samples " + total + " (" + group + ", " + from + " - " + to + (filter == null ? "" : ", frames containing " + filter) + ")");
        print("inclusive", inclusive, total, top);
        print("self", self, total, top / 2);
        print("innermost mod frame (first frame outside the JDK, the game and the layer)", modFrame, total, top / 2);
    }

    static String groupOf(String t) {
        if (t == null) return "other";
        if (t.equals("Server thread")) return "server";
        if (t.startsWith("Worker-") || t.startsWith("ForkJoin") || t.contains("C2ME")) return "worker";
        return "other";
    }

    static void print(String title, Map<String, Long> m, long total, int top) {
        System.out.println("## " + title);
        m.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(top)
                .forEach(e -> System.out.printf("  %5.1f%% %7d  %s%n", 100.0 * e.getValue() / Math.max(1, total), e.getValue(), e.getKey()));
    }
}
