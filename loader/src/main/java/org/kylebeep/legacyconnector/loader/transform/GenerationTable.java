package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * What the generation code of a translated jar keeps ({@link GenerationState}), as a file in that jar: the running game reads it to decide which generators may
 * run beside each other. One line per entry point: class, method, {@code free} or {@code turn}, the fields set up by the first call, the places a call needs a
 * copy of, static scratch, randoms that run on, and what is shared with the reason.
 */
public final class GenerationTable {
    public static final String RESOURCE = "META-INF/legacyconnector/generation-state.tsv";

    private GenerationTable() {}

    /** The game's types a generation entry point belongs to, by simple name, with the entry points each has. */
    private static final Map<String, Set<String>> ENTRIES = Map.of(
            "IWorldGenerator", Set.of("generate"),
            "IChunkProvider", Set.of("provideChunk", "populate"),
            "IChunkGenerator", Set.of("generateChunk", "populate"),
            "Feature", Set.of("place"),
            "WorldCarver", Set.of("carve"),
            "SurfaceBuilder", Set.of("apply"),
            "BiomeGenBase", Set.of("decorate", "genTerrainBlocks"),
            "Biome", Set.of("decorate", "genTerrainBlocks"),
            "StructureComponent", Set.of("addComponentParts"));

    /** Whether a class of the layer is followed like the jar's: the old game's own generators, which mods build on. */
    public static boolean followed(String name) {
        return name.startsWith("legacyconnector/") && name.contains("/world/gen/") && !name.endsWith("/ChunkProviderServer");
    }

    private static final Map<String, java.util.Optional<ClassNode>> GAME = new java.util.concurrent.ConcurrentHashMap<>();

    /** The classes outside a jar in the middle of its translation. */
    static GenerationState.Code game(Hierarchy hierarchy) {
        return new GenerationState.Code() {
            @Override
            public ClassNode get(String name) {
                return !followed(name) ? null : GAME.computeIfAbsent(name, n -> {
                    byte[] bytes = RuntimeReads.bytes(n + ".class");
                    if (bytes == null) return java.util.Optional.empty();
                    ClassNode c = new ClassNode();
                    new org.objectweb.asm.ClassReader(bytes).accept(c, org.objectweb.asm.ClassReader.SKIP_DEBUG | org.objectweb.asm.ClassReader.SKIP_FRAMES);
                    return java.util.Optional.of(c);
                }).orElse(null);
            }

            @Override
            public List<String> parents(String name) {
                var info = hierarchy.find(name);
                if (info == null) return null;
                List<String> out = new ArrayList<>(info.interfaces);
                if (info.superName != null) out.add(0, info.superName);
                return out;
            }
        };
    }

    /** The entry points of a jar's classes: class, method and descriptor. */
    public static List<String[]> entries(Collection<ClassNode> jar, GenerationState.Code code) {
        Map<String, ClassNode> own = new HashMap<>();
        for (ClassNode c : jar) own.put(c.name, c);
        List<String[]> out = new ArrayList<>();
        for (ClassNode c : jar) {
            if ((c.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE)) != 0) continue;
            Set<String> wanted = new HashSet<>(), seen = new HashSet<>();
            List<String> up = new ArrayList<>(List.of(c.name));
            for (int i = 0; i < up.size(); i++) {
                String n = up.get(i);
                wanted.addAll(ENTRIES.getOrDefault(own.containsKey(n) ? "" : n.substring(n.lastIndexOf('/') + 1), Set.of()));
                ClassNode o = own.get(n);
                List<String> parents = new ArrayList<>();
                if (o != null) {
                    if (o.superName != null) parents.add(o.superName);
                    parents.addAll(o.interfaces);
                } else if (code.parents(n) != null) parents.addAll(code.parents(n));
                for (String p : parents) if (seen.add(p)) up.add(p);
            }
            if (wanted.isEmpty()) continue;
            Set<String> had = new HashSet<>();
            for (String n : up) {
                ClassNode o = own.get(n);
                if (o == null) continue;
                for (MethodNode m : o.methods) {
                    if (!wanted.contains(m.name) || (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_BRIDGE)) != 0) continue;
                    if (had.add(m.name + m.desc)) out.add(new String[] {c.name, m.name, m.desc});
                }
            }
        }
        return out;
    }

    /**
     * The verdict of every entry point. A field one entry only reads and another writes is shared for the reader too: it would see another chunk's value, or half
     * of one. What a call leaves in a field for other code of the mod to read is no scratch either: a call with a copy would leave it there.
     */
    public static List<GenerationState.Verdict> verdicts(Collection<ClassNode> jar, GenerationState.Code code) {
        List<String[]> entries = entries(jar, code);
        List<GenerationState.Verdict> out = new ArrayList<>();
        if (entries.isEmpty()) return out;
        GenerationState state = new GenerationState(jar, code);
        for (String[] e : entries) out.add(state.verdict(e[0], e[1], e[2]));
        Set<String> elsewhere = state.readElsewhere();
        // by field: who writes it where every generator sees it; by generator class and field: who writes the generator's own
        Map<String, String> written = new HashMap<>(), ownWritten = new HashMap<>(), ownRead = new HashMap<>();
        for (GenerationState.Verdict v : out) {
            String type = v.root().substring(0, v.root().lastIndexOf('.') + 1);
            v.shared().forEach((field, why) -> {
                if (!why.startsWith("own, ")) written.putIfAbsent(field, v.root());
                ownWritten.putIfAbsent(type + field, v.root());
            });
            for (String field : v.statics()) written.putIfAbsent(field, v.root());
            for (String field : v.own()) ownWritten.putIfAbsent(type + field, v.root());
            for (String field : v.ownReads()) ownRead.putIfAbsent(type + field, v.root());
            for (String at : v.once()) {
                String field = at.substring(Math.max(at.indexOf(' '), at.lastIndexOf('>')) + 1);
                if (at.startsWith("static ")) written.putIfAbsent(field, v.root());
                else ownWritten.putIfAbsent(type + field, v.root());
            }
        }
        for (int i = 0; i < out.size(); i++) {
            GenerationState.Verdict v = out.get(i);
            String type = v.root().substring(0, v.root().lastIndexOf('.') + 1);
            Map<String, String> shared = new TreeMap<>(v.shared());
            for (String field : v.reads()) if (written.containsKey(field)) shared.putIfAbsent(field, "written by " + written.get(field));
            for (String field : v.ownReads()) {
                String by = ownWritten.getOrDefault(type + field, written.get(field));
                if (by != null) shared.putIfAbsent(field, "own, written by " + by);
            }
            for (Set<String> scratch : List.of(v.own(), v.statics())) for (String field : scratch) {
                String bare = field.endsWith("[]") || field.endsWith("{}") ? field.substring(0, field.length() - 2) : field;
                if (elsewhere.contains(bare)) shared.putIfAbsent(field, "read by other code of the mod");
            }
            for (String field : v.own()) if (ownRead.containsKey(type + field)) shared.putIfAbsent(field, "own, read by " + ownRead.get(type + field));
            if (shared.size() > v.shared().size()) out.set(i, v.with(shared));
        }
        return out;
    }

    /** The file, or null for a jar without generation code. */
    public static String of(Collection<ClassNode> jar, GenerationState.Code code) {
        List<GenerationState.Verdict> all = verdicts(jar, code);
        if (all.isEmpty()) return null;
        StringBuilder out = new StringBuilder();
        for (GenerationState.Verdict v : all) {
            int dot = v.root().lastIndexOf('.');
            List<String> why = new ArrayList<>();
            v.shared().forEach((field, reason) -> why.add(field + " (" + reason + ")"));
            out.append(v.root(), 0, dot).append('\t').append(v.root(), dot + 1, v.root().length()).append('\t').append(v.free() ? "free" : "turn").append('\t')
                    .append(String.join(";", v.once())).append('\t').append(String.join(";", v.copies())).append('\t').append(String.join(";", v.statics())).append('\t')
                    .append(String.join(";", v.running())).append('\t').append(String.join("; ", why).replace('\t', ' ').replace('\n', ' ')).append('\n');
        }
        return out.toString();
    }
}
