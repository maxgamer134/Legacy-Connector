package legacyconnector.v1_7_10.net.minecraft.profiler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 1.7.10 profiler, reached through {@code World.theProfiler}, {@code MinecraftServer.theProfiler} and
 * {@code Minecraft.mcProfiler}. It records the sections mods push once a mod sets {@link #profilingEnabled}; it is kept apart from the modern
 * profiler, so the game's own sections are not in it and a mod that ends too many cannot unbalance the game's.
 */
public class Profiler {
    /** Shared instance behind every legacy profiler field. */
    public static final Profiler INSTANCE = new Profiler();

    public final List sectionList = new ArrayList();
    public final List timestampList = new ArrayList();
    public boolean profilingEnabled;
    public String profilingSection = "";
    public final Map profilingMap = new HashMap();

    /** One line of the profiler's results: how much of its parent and of the whole tick a section took (1.7.10 {@code Profiler.Result}). */
    public static final class Result implements Comparable<Result> {
        public double field_76332_a;
        public double field_76330_b;
        public String field_76331_c;

        public Result(String name, double parentPercent, double totalPercent) {
            this.field_76331_c = name;
            this.field_76332_a = parentPercent;
            this.field_76330_b = totalPercent;
        }

        @Override
        public int compareTo(Result other) {
            if (other.field_76332_a < field_76332_a) return -1;
            return other.field_76332_a > field_76332_a ? 1 : other.field_76331_c.compareTo(field_76331_c);
        }

        /** The colour the profiler pie draws the section in, from its name. */
        public int func_76329_a() {
            return (field_76331_c.hashCode() & 11184810) + 4473924;
        }
    }

    private static final org.apache.logging.log4j.Logger logger = org.apache.logging.log4j.LogManager.getLogger();

    /**
     * Every legacy profiler field is this one object, where 1.7.10 had one for the client and one for the server: one thread is recorded, the one that
     * cleared the profiler last (1.7.10's way to begin), else the first that pushes a section.
     */
    private java.lang.ref.WeakReference<Thread> mcc$recorded;

    private boolean mcc$ignored() {
        Thread now = Thread.currentThread(), recorded = mcc$recorded == null ? null : mcc$recorded.get();
        if (recorded == null || !recorded.isAlive()) mcc$recorded = new java.lang.ref.WeakReference<>(recorded = now);
        return recorded != now;
    }

    public synchronized void clearProfiling() {
        profilingMap.clear();
        profilingSection = "";
        sectionList.clear();
        timestampList.clear();
        mcc$recorded = new java.lang.ref.WeakReference<>(Thread.currentThread());
    }

    public void startSection(String name) {
        if (profilingEnabled) mcc$start(name);
    }

    private synchronized void mcc$start(String name) {
        if (mcc$ignored()) return;
        if (profilingSection.length() > 0) profilingSection = profilingSection + ".";
        profilingSection = profilingSection + name;
        sectionList.add(profilingSection);
        timestampList.add(Long.valueOf(System.nanoTime()));
    }

    /** 1.7.10 threw when more sections ended than had begun; a mod may switch the profiler on inside a section here, so such an end is passed over. */
    public void endSection() {
        if (profilingEnabled) mcc$end();
    }

    private synchronized void mcc$end() {
        if (mcc$ignored() || timestampList.isEmpty() || sectionList.isEmpty()) return;
        long now = System.nanoTime();
        long began = ((Long) timestampList.remove(timestampList.size() - 1)).longValue();
        sectionList.remove(sectionList.size() - 1);
        long took = now - began;
        Long before = (Long) profilingMap.get(profilingSection);
        profilingMap.put(profilingSection, Long.valueOf(before == null ? took : before.longValue() + took));
        if (took > 100000000L) logger.warn("Something's taking too long! '" + profilingSection + "' took aprox " + took / 1000000.0D + " ms");
        profilingSection = sectionList.isEmpty() ? "" : (String) sectionList.get(sectionList.size() - 1);
    }

    public void endStartSection(String name) {
        endSection();
        startSection(name);
    }

    /** The share of {@code section}'s time each of its direct parts took, the rest as "unspecified", after the section's own line, whose name ends with a dot; null while the profiler is off, as in 1.7.10. */
    public synchronized List getProfilingData(String section) {
        if (!profilingEnabled) return null;
        long root = profilingMap.get("root") instanceof Long l ? l : 0L;
        long whole = profilingMap.get(section) instanceof Long l ? l : -1L;
        List<Result> out = new ArrayList<>();
        if (section.length() > 0) section = section + ".";
        long sum = 0L;
        for (Object key : profilingMap.keySet()) if (mcc$directPart((String) key, section)) sum += ((Long) profilingMap.get(key)).longValue();
        float parts = sum;
        if (sum < whole) sum = whole;
        if (root < sum) root = sum;
        for (Object key : profilingMap.keySet()) {
            String name = (String) key;
            if (!mcc$directPart(name, section)) continue;
            long took = ((Long) profilingMap.get(name)).longValue();
            out.add(new Result(name.substring(section.length()), took * 100.0D / sum, took * 100.0D / root));
        }
        for (Object entry : profilingMap.entrySet()) {
            // what was read fades, so that the next reading follows the present
            Map.Entry<Object, Object> e = (Map.Entry<Object, Object>) entry;
            e.setValue(Long.valueOf(((Long) e.getValue()).longValue() * 999L / 1000L));
        }
        if (sum > parts) out.add(new Result("unspecified", (sum - parts) * 100.0D / sum, (sum - parts) * 100.0D / root));
        java.util.Collections.sort(out);
        out.add(0, new Result(section, 100.0D, sum * 100.0D / root));
        return out;
    }

    private static boolean mcc$directPart(String name, String section) {
        return name.length() > section.length() && name.startsWith(section) && name.indexOf(".", section.length() + 1) < 0;
    }

    public String getNameOfLastSection() {
        return sectionList.isEmpty() ? "[UNKNOWN]" : (String) sectionList.get(sectionList.size() - 1);
    }
}
