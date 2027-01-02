package org.kylebeep.legacyconnector.core;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.kylebeep.legacyconnector.core.event.ReflectiveEventBus;

/** What {@link ServerLagLog} says beside its tree of methods: whose code the samples were in, and what there is more of than when the session began. */
final class ServerLoad {
    private static final int MOST = 6;
    /** How Mixin names what a mod adds to a class of the game: {@code handler$abc000$modid$method}. */
    private static final Pattern MIXIN_METHOD = Pattern.compile("[a-zA-Z]+\\$[a-z]{3}\\d{3}\\$([a-z][a-z0-9_-]*)\\$.*");
    private static final String LAYER = "legacyconnector";

    private ServerLoad() {}

    /** The module names of the installed mods, translated ones too, without the game, the loader and this layer. */
    static Set<String> modModules() {
        Set<String> out = new java.util.HashSet<>();
        for (var file : net.neoforged.fml.ModList.get().getModFiles()) out.add(file.moduleName());
        out.removeAll(Set.of("minecraft", "neoforge", LAYER));
        return out;
    }

    /** Samples counted by the frame of a mod, of the layer and of the game nearest to where the thread was. */
    static final class Shares {
        private final Set<String> mods;
        private final Map<String, Integer> byMod = new HashMap<>(), modCode = new HashMap<>(), layerCode = new HashMap<>(), gameCode = new HashMap<>();
        private int total;

        Shares(Set<String> modModules) {
            mods = modModules;
        }

        void add(StackTraceElement[] stack) {
            if (stack.length == 0) return;
            total++;
            String mod = null, modFrame = null, layerFrame = null, gameFrame = null;
            for (StackTraceElement f : stack) {
                String owner = owner(f);
                if (owner == null) continue;
                if (owner.equals(LAYER)) {
                    if (layerFrame == null) layerFrame = method(f);
                } else if (owner.equals("minecraft")) {
                    if (gameFrame == null) gameFrame = method(f);
                } else if (mod == null) {
                    mod = owner;
                    modFrame = owner + "/" + method(f);
                }
                if (mod != null && layerFrame != null && gameFrame != null) break;
            }
            byMod.merge(mod == null ? "no mod" : mod, 1, Integer::sum);
            if (modFrame != null) modCode.merge(modFrame, 1, Integer::sum);
            if (layerFrame != null) layerCode.merge(layerFrame, 1, Integer::sum);
            if (gameFrame != null) gameCode.merge(gameFrame, 1, Integer::sum);
        }

        /** The mod a frame belongs to, {@code legacyconnector} or {@code minecraft}; null for Java and libraries. */
        private String owner(StackTraceElement f) {
            String name = f.getClassName(), module = f.getModuleName();
            if (LAYER.equals(module) || name.startsWith("org.kylebeep.legacyconnector.") || name.startsWith("legacyconnector.")) return LAYER;
            if (module != null && mods.contains(module)) return module;
            if (!name.startsWith("net.minecraft.") && !name.startsWith("net.neoforged.neoforge.")) return null;
            Matcher m = MIXIN_METHOD.matcher(f.getMethodName());
            return m.matches() && !m.group(1).equals("neoforge") ? m.group(1) : "minecraft";
        }

        private static String method(StackTraceElement f) {
            return f.getClassName() + "." + f.getMethodName();
        }

        String text() {
            StringBuilder out = new StringBuilder();
            line(out, "by mod (the mod's code nearest to where the thread was)", byMod);
            line(out, "in the mods", modCode);
            line(out, "in the layer", layerCode);
            line(out, "in the game", gameCode);
            return out.toString();
        }

        private void line(StringBuilder out, String what, Map<String, Integer> counts) {
            if (counts.isEmpty()) return;
            out.append("\n  ").append(what).append(": ");
            String sep = "";
            for (var e : most(counts, MOST)) {
                out.append(sep).append(e.getKey()).append(' ').append(Math.round(100.0 * e.getValue() / total)).append('%');
                sep = ", ";
            }
        }
    }

    static List<Map.Entry<String, Integer>> most(Map<String, Integer> counts, int most) {
        List<Map.Entry<String, Integer>> all = new ArrayList<>(counts.entrySet());
        all.sort(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()));
        return all.subList(0, Math.min(most, all.size()));
    }

    /** What one level holds; {@code still} are the entities per type in chunks that do not tick entities: they neither move, fall nor despawn. */
    record Level(int entities, int blockEntities, int chunks, Map<String, Integer> types, Map<String, Integer> still) {
        static final Level NONE = new Level(0, 0, 0, Map.of(), Map.of());

        int allStill() {
            return still.values().stream().mapToInt(Integer::intValue).sum();
        }
    }

    /** What the server holds at one moment. */
    record Counts(Map<String, Level> levels, int handlers, long heapMb, long gcMs) {
        /** On the server thread only. */
        static Counts of(MinecraftServer server) {
            Map<String, Level> levels = new TreeMap<>();
            for (ServerLevel level : server.getAllLevels()) {
                Map<String, Integer> types = new HashMap<>(), still = new HashMap<>();
                int entities = 0, blockEntities = 0;
                for (var entity : level.getAllEntities()) {
                    entities++;
                    String type = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
                    // thousands of falling blocks say little without what falls
                    if (entity instanceof net.minecraft.world.entity.item.FallingBlockEntity falling)
                        type += " of " + BuiltInRegistries.BLOCK.getKey(falling.getBlockState().getBlock());
                    types.merge(type, 1, Integer::sum);
                    if (!level.isPositionEntityTicking(entity.blockPosition())) still.merge(type, 1, Integer::sum);
                }
                for (var holder : level.getChunkSource().chunkMap.getChunks()) {
                    var chunk = holder.getTickingChunk();
                    if (chunk != null) blockEntities += chunk.getBlockEntities().size();
                }
                levels.put(level.dimension().location().toString(), new Level(entities, blockEntities, level.getChunkSource().getLoadedChunksCount(), types, still));
            }
            Runtime rt = Runtime.getRuntime();
            long gc = 0;
            for (GarbageCollectorMXBean b : ManagementFactory.getGarbageCollectorMXBeans()) gc += Math.max(0, b.getCollectionTime());
            return new Counts(levels, ReflectiveEventBus.handlers(t -> true).size(), (rt.totalMemory() - rt.freeMemory()) >> 20, gc);
        }

        /** One line per level that holds something, each number with the one of the session's start behind it. */
        String text(Counts start) {
            StringBuilder out = new StringBuilder("\n  counts now").append(start == null ? "" : " (at the start of the session)").append(':');
            for (var e : levels.entrySet()) {
                Level now = e.getValue(), then = start == null ? null : start.levels.getOrDefault(e.getKey(), Level.NONE);
                if (now.entities == 0 && now.chunks == 0) continue;
                out.append("\n    ").append(e.getKey()).append(": ").append(pair(now.entities, then == null ? -1 : then.entities)).append(" entities (").append(now.allStill()).append(" in chunks that do not tick them), ")
                        .append(pair(now.blockEntities, then == null ? -1 : then.blockEntities)).append(" block entities in ticking chunks, ")
                        .append(pair(now.chunks, then == null ? -1 : then.chunks)).append(" loaded chunks");
                String sep = "; most: ";
                for (var t : most(now.types, MOST)) {
                    out.append(sep).append(t.getKey()).append(' ').append(pair(t.getValue(), then == null ? -1 : then.types.getOrDefault(t.getKey(), 0)));
                    sep = ", ";
                }
            }
            out.append("\n    legacy event handlers ").append(pair(handlers, start == null ? -1 : start.handlers));
            out.append(", heap in use ").append(pair(heapMb, start == null ? -1 : start.heapMb)).append(" MB");
            out.append(", garbage collection so far ").append(gcMs).append(" ms");
            return out.toString();
        }

        private static String pair(long now, long then) {
            return then < 0 ? Long.toString(now) : now + " (" + then + ")";
        }
    }
}
