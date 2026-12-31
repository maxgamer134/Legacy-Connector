package org.kylebeep.legacyconnector.core.worldgen;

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
 * What the generation code of a translated jar keeps ({@link GenerationState}), as {@link GenerationReader} writes it down and {@link GenerationPlan} reads it.
 * One line per entry point: class, method, {@code free} or {@code turn}, the fields set up by the first call, the places a call needs a
 * copy of, static scratch, randoms that run on, and what is shared with the reason.
 */
public final class GenerationTable {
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
        return answers(jar, code).generators();
    }

    /**
     * @param generators the verdict of every entry point
     * @param judged the blocks and tile entities of the jar
     * @param writes the fields that generators and placed blocks write, with who does; a generator's own as {@code own a/B.c}. The jar alone answers it, so
     *     that two jars can ask each other ({@link GenerationState.Code#writtenBy})
     * @param with by entry point: the other mods it shares a field with, each by one of its classes; a call takes their turns as well
     * @param placed what blocks and tile entities do when they are placed and share, by class and method: such code runs one call at a time ({@link PlacedCode})
     */
    public record Answers(List<GenerationState.Verdict> generators, Map<String, String> placed, Set<String> judged, Map<String, String> writes, Map<String, Set<String>> with) {}

    public static Answers answers(Collection<ClassNode> jar, GenerationState.Code code) {
        return answers(alone(jar, code), code);
    }

    /** What a jar's code says before any other mod is asked about its fields; following the code is nearly all of the work, so it is done once for {@link Answers#writes} and for the answers. */
    static final class Alone {
        private final List<GenerationState.Verdict> generators = new ArrayList<>();
        private List<GenerationState.Verdict> blocks = List.of();
        private final Set<String> judged = new java.util.TreeSet<>();
        private Set<String> changed = Set.of(), elsewhere = Set.of(), maybe;
        /** What generators and placed blocks write ({@link Answers#writes}). */
        Map<String, String> writes = Map.of();
        long steps, generatorSteps;
    }

    static Alone alone(Collection<ClassNode> jar, GenerationState.Code code) {
        Alone all = new Alone();
        List<String[]> entries = entries(jar, code);
        GenerationState state = new GenerationState(jar, code);
        for (ClassNode c : jar) if (state.isPlaced(c.name)) all.judged.add(c.name);
        if (entries.isEmpty() && all.judged.isEmpty()) return all;
        for (String[] e : entries) all.generators.add(state.verdict(e[0], e[1], e[2]));
        all.generatorSteps = state.steps();
        all.changed = state.writtenElsewhere(); // before the blocks are read: what they write is written elsewhere too
        all.blocks = state.placed();
        all.elsewhere = state.readElsewhere();
        all.maybe = state.writtenUnread();
        all.writes = writes(all.generators, all.blocks, all.maybe);
        all.steps = state.steps();
        return all;
    }

    static Answers answers(Alone alone, GenerationState.Code code) {
        List<GenerationState.Verdict> out = new ArrayList<>(alone.generators), blocks = alone.blocks;
        Map<String, String> placed = new TreeMap<>(), writes = alone.writes;
        Set<String> judged = alone.judged, changed = new HashSet<>(alone.changed), elsewhere = new HashSet<>(alone.elsewhere), maybe = alone.maybe;
        if (out.isEmpty() && judged.isEmpty()) return new Answers(out, placed, judged, Map.of(), Map.of());
        Map<String, Set<String>> with = new HashMap<>();
        // by field: who writes it where every generator sees it; by generator class and field: who writes the generator's own
        Map<String, String> written = new HashMap<>(), ownWritten = new HashMap<>(), ownRead = new HashMap<>();
        // one generator's own field, read by another one that knows the first (a static field holds it)
        Map<String, String> ofAnother = new HashMap<>(), readOfAnother = new HashMap<>();
        for (GenerationState.Verdict v : out) {
            for (String field : v.reads()) if (told(field)) readOfAnother.putIfAbsent(field, v.root());
        }
        writes.forEach((field, by) -> {
            if (field.startsWith("own ") && told(field.substring(4))) ofAnother.put(field.substring(4), by);
        });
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
        for (GenerationState.Verdict v : blocks) {
            v.shared().forEach((field, why) -> written.putIfAbsent(field, v.root()));
            for (String field : v.statics()) written.putIfAbsent(field, v.root());
            for (String at : v.once()) written.putIfAbsent(at.substring(Math.max(at.indexOf(' '), at.lastIndexOf('>')) + 1), v.root());
            for (Set<String> read : List.of(v.reads(), v.ownReads(), v.shared().keySet())) for (String field : read) elsewhere.add(bare(field));
        }
        for (List<GenerationState.Verdict> all : List.of(out, blocks)) for (GenerationState.Verdict v : all) {
            changed.addAll(v.shared().keySet());
            changed.addAll(v.statics());
        }
        for (GenerationState.Verdict v : blocks) {
            List<String> why = new ArrayList<>(v.shared().keySet());
            why.addAll(v.statics());
            why.addAll(v.once());
            for (String field : v.reads()) if (written.containsKey(field)) why.add(field);
            if (why.isEmpty()) for (String field : v.reads()) if (!code.writtenBy(field, false).isEmpty()) why.add(field);
            why.addAll(v.running()); // which class of random stands there is only known in the game, and nobody asks for a block
            if (!why.isEmpty()) placed.merge(v.root(), String.join(" ", why), (a, b) -> a + " " + b);
        }
        for (int i = 0; i < out.size(); i++) {
            GenerationState.Verdict v = out.get(i);
            String type = v.root().substring(0, v.root().lastIndexOf('.') + 1);
            Map<String, String> shared = new TreeMap<>(v.shared());
            Set<String> others = new java.util.TreeSet<>();
            for (String field : v.reads()) {
                String by = written.getOrDefault(field, ofAnother.get(field));
                if (by != null) shared.putIfAbsent(field, "written by " + by);
                else if (maybe != null && maybe.contains(field)) shared.putIfAbsent(field, "perhaps written by code that could not be followed");
            }
            for (String field : v.ownReads()) {
                String by = ownWritten.getOrDefault(type + field, written.get(field));
                if (by != null) shared.putIfAbsent(field, "own, written by " + by);
                else if (maybe != null && maybe.contains(field)) shared.putIfAbsent(field, "own, perhaps written by code that could not be followed");
            }
            for (Set<String> scratch : List.of(v.own(), v.statics())) for (String field : scratch) {
                if (elsewhere.contains(bare(field))) shared.putIfAbsent(field, "read by other code of the mod");
            }
            // the first call sets it up; when other code writes it too (a world is loaded, a config read again), several may find it empty and set it up at once
            for (String at : v.once()) {
                String field = at.substring(Math.max(at.indexOf(' '), at.lastIndexOf('>')) + 1);
                boolean inside = !bare(field).equals(field) && elsewhere.contains(bare(field)); // whoever has the collection may empty it
                if (inside || changed.contains(field) || changed.contains(bare(field))) shared.putIfAbsent(field, "set up by the first call, written by other code of the mod");
                else if (maybe != null && (maybe.contains(field) || maybe.contains(bare(field)))) shared.putIfAbsent(field, "set up by the first call, perhaps written by code that could not be followed");
            }
            // the same by another mod's code: an add-on empties what was set up, or reads what the generator left
            for (String at : v.once()) {
                String field = at.substring(Math.max(at.indexOf(' '), at.lastIndexOf('>')) + 1), how = code.touched(bare(field));
                if (how.contains("w") || !bare(field).equals(field) && !how.isEmpty()) {
                    shared.putIfAbsent(field, "set up by the first call, written by the code of another mod");
                    others.addAll(code.touching(bare(field)));
                }
            }
            for (Set<String> scratch : List.of(v.own(), v.statics())) for (String field : scratch) {
                if (!code.touched(bare(field)).contains("r")) continue;
                shared.putIfAbsent(field, "read by the code of another mod");
                others.addAll(code.touching(bare(field)));
            }
            // a field of another mod's class: what that mod's own code does with it is not read here
            for (String at : v.once()) {
                if (foreign(at.substring(at.indexOf(' ') + 1), code, others)) shared.putIfAbsent(at.substring(Math.max(at.indexOf(' '), at.lastIndexOf('>')) + 1), "set up by the first call, in a field of another mod");
            }
            for (Set<String> scratch : List.of(v.own(), v.statics(), v.copies())) for (String at : scratch) {
                if (foreign(at, code, others)) shared.putIfAbsent(at.substring(at.lastIndexOf('>') + 1), "scratch in a field of another mod");
            }
            // the game's fields of a biome (its top block): whoever asks the world for the biome reads what the last call left there
            for (String field : v.own()) {
                String owner = field.substring(0, Math.max(0, field.lastIndexOf('.')));
                if (owner.startsWith("legacyconnector/") && (owner.endsWith("/BiomeGenBase") || owner.endsWith("/Biome"))) shared.putIfAbsent(field, "a biome's, which everybody may read");
            }
            for (String field : v.own()) if (readOfAnother.containsKey(field)) shared.putIfAbsent(field, "own, read by " + readOfAnother.get(field));
            for (String field : v.statics()) if (readOfAnother.containsKey(field)) shared.putIfAbsent(field, "static, read by " + readOfAnother.get(field));
            for (String field : v.own()) if (ownRead.containsKey(type + field)) shared.putIfAbsent(field, "own, read by " + ownRead.get(type + field));
            // what a generator of another mod sets for its chunk: a call beside it would read the value of another one
            for (Set<String> read : List.of(v.reads(), v.ownReads())) for (String field : read) {
                String by = code.writtenBy(field, read == v.ownReads());
                if (by.isEmpty()) continue;
                shared.putIfAbsent(field, "written by another mod's " + by);
                foreign(field, code, others);
                others.addAll(code.writing(field, read == v.ownReads()));
            }
            // what the call shares anyway, in another mod's field
            for (String field : v.shared().keySet()) foreign(field, code, others);
            if (!others.isEmpty()) with.computeIfAbsent(v.root(), k -> new java.util.TreeSet<>()).addAll(others);
            if (shared.size() > v.shared().size()) out.set(i, v.with(shared));
        }
        return new Answers(out, placed, judged, writes, with);
    }

    /** Whether a field says whose it is: the old game's own classes are in everybody's objects, but for a biome. */
    private static boolean told(String field) {
        return !field.startsWith("legacyconnector/") || field.contains("/world/biome/");
    }

    private static Map<String, String> writes(List<GenerationState.Verdict> generators, List<GenerationState.Verdict> blocks, Set<String> maybe) {
        Map<String, String> writes = new TreeMap<>();
        for (List<GenerationState.Verdict> all : List.of(generators, blocks)) for (GenerationState.Verdict v : all) {
            v.shared().forEach((field, why) -> writes.putIfAbsent((why.startsWith("own, ") ? "own " : "") + field, v.root()));
            for (String field : v.statics()) writes.putIfAbsent(field, v.root());
            for (String field : v.own()) writes.putIfAbsent("own " + field, v.root());
            for (String at : v.once()) writes.putIfAbsent((at.startsWith("static ") ? "" : "own ") + at.substring(Math.max(at.indexOf(' '), at.lastIndexOf('>')) + 1), v.root());
        }
        // code that could not be followed: whose object it writes is not known, and the old game's fields are in everybody's objects
        if (maybe != null) for (String field : maybe) if (!field.startsWith("legacyconnector/")) writes.putIfAbsent(field, "code that could not be followed");
        return writes;
    }

    /** Whether a step of the path is a field that another old mod's class declares; the classes go into {@code others}. */
    private static boolean foreign(String path, GenerationState.Code code, Set<String> others) {
        boolean any = false;
        for (String step : path.split(">")) {
            int dot = step.lastIndexOf('.');
            if (dot <= 0 || !code.foreign(step.substring(0, dot))) continue;
            others.add(step.substring(0, dot));
            any = true;
        }
        return any;
    }

    /** The field without what is meant of it. */
    static String bare(String field) {
        for (String of : List.of("[]", "{}", "#seed")) if (field.endsWith(of)) return field.substring(0, field.length() - of.length());
        return field;
    }

    /** The table of a jar, or null when it has no generation code. */
    static String of(Collection<ClassNode> jar, GenerationState.Code code) {
        return text(answers(jar, code));
    }

    static String text(Answers answers) {
        List<GenerationState.Verdict> all = answers.generators();
        if (all.isEmpty()) return null;
        StringBuilder out = new StringBuilder();
        for (GenerationState.Verdict v : all) {
            int dot = v.root().lastIndexOf('.');
            List<String> why = new ArrayList<>();
            v.shared().forEach((field, reason) -> why.add(field + " (" + reason + ")"));
            out.append(v.root(), 0, dot).append('\t').append(v.root(), dot + 1, v.root().length()).append('\t').append(v.free() ? "free" : "turn").append('\t')
                    .append(String.join(";", v.once())).append('\t').append(String.join(";", v.copies())).append('\t').append(String.join(";", v.statics())).append('\t')
                    .append(String.join(";", v.running())).append('\t').append(String.join("; ", why).replace('\t', ' ').replace('\n', ' ')).append('\t')
                    .append(String.join(";", answers.with().getOrDefault(v.root(), Set.of()))).append('\n');
        }
        return out.toString();
    }
}
