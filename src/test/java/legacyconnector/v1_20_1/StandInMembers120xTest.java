package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/**
 * A stand-in has Forge 1.20.1's shape; a NeoForge 20.x mod that reaches it under NeoForge's name was compiled against NeoForge's, which differs in places
 * ({@code NetworkEvent.getSource()} answers the Context, not a Supplier of it: NoSuchMethodError on every packet). Each member those classes had in NeoForge
 * ({@code neoforge20-standin-members.txt}, written by tools/gen_neo20_standin_members.py) is on the stand-in, has a call row, or is listed as open.
 */
class StandInMembers120xTest {
    private static final Path RESOURCES = Path.of("loader", "src", "test", "resources");
    private static final Path FORWARD = Path.of("loader", "src", "main", "resources", "legacyconnector", "forward");
    private final Map<String, ClassNode> classes = new HashMap<>();

    @Test
    void everyMemberOfNeoForgesClassIsAnsweredOrListedAsOpen() throws IOException {
        Set<String> rows = rows();
        Set<String> open = new HashSet<>();
        for (String[] f : lines(RESOURCES.resolve("neoforge20-standin-members-open.txt"))) open.add(f[0] + "\t" + f[1] + "\t" + f[2]);
        var missing = new ArrayList<String>();
        var stale = new HashSet<>(open);
        for (String[] f : lines(RESOURCES.resolve("neoforge20-standin-members.txt"))) {
            String key = f[0] + "\t" + f[2] + "\t" + f[3];
            String member = f[2] + f[3];
            boolean method = f[1].equals("method");
            if (has(f[0], method, f[2], f[3], f[4].equals("static"), new HashSet<>()) || rows.contains(f[0] + "." + member) || rows.contains("*." + member)
                    || f[0].contains("/event/") && rows.contains("@event." + member)) {
                continue;
            }
            stale.remove(key);
            if (!open.contains(key)) missing.add(key);
        }
        assertEquals(List.of(), missing.stream().sorted().toList(), "members neither on the stand-in, in a row nor listed as open");
        assertEquals(Set.of(), stale, "listed as open but answered now: take them off the list");
    }

    private static List<String[]> lines(Path file) throws IOException {
        return Files.readAllLines(file).stream().filter(l -> !l.isBlank() && !l.startsWith("#")).map(l -> l.split("\t")).toList();
    }

    /** "owner.name(desc)ret" of every call row, as the transformer looks one up. */
    private static Set<String> rows() throws IOException {
        var out = new HashSet<String>();
        try (Stream<Path> files = Files.walk(FORWARD)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String name = file.getFileName().toString();
                if (name.equals("forge-call-rewrites.tsv")) {
                    for (String[] f : lines(file)) out.add(f[0]);
                } else if (name.equals("mc-calls.tsv") || name.equals("mc-members.tsv")) {
                    for (String[] f : lines(file)) if (f.length > 2) out.add(f[0] + "." + f[1] + f[2].replaceFirst("@.*", ""));
                }
            }
        }
        return out;
    }

    /** Forge 1.20.1 answered a supplier of the context, NeoForge 20.2 the context: one name, both descriptors. */
    @Test
    void thePacketEventsSourceAnswersForgesDescriptorAndNeoForges202() throws Exception {
        String event = "legacyconnector/v1_20_1/net/minecraftforge/network/NetworkEvent";
        for (String result : new String[] {"Ljava/util/function/Supplier;", "L" + event + "$Context;"}) {
            for (String owner : new String[] {event, event + "$ClientCustomPayloadEvent", event + "$LoginPayloadEvent"}) {
                assertTrue(has(owner, true, "getSource", "()" + result, false, new HashSet<>()), owner + " " + result);
            }
        }
    }

    /** Whether the class or one above it declares the member as the mod's instruction needs it. */
    private boolean has(String owner, boolean method, String name, String desc, boolean isStatic, Set<String> seen) throws IOException {
        if (owner == null || !seen.add(owner)) return false;
        ClassNode node = read(owner);
        if (node == null) return false;
        if (method ? node.methods.stream().anyMatch(m -> m.name.equals(name) && m.desc.equals(desc) && isStatic == ((m.access & Opcodes.ACC_STATIC) != 0))
                : node.fields.stream().anyMatch(x -> x.name.equals(name) && x.desc.equals(desc) && isStatic == ((x.access & Opcodes.ACC_STATIC) != 0))) {
            return true;
        }
        if (name.equals("<init>")) return false;
        if (has(node.superName, method, name, desc, isStatic, seen)) return true;
        for (String i : node.interfaces) if (has(i, method, name, desc, isStatic, seen)) return true;
        return false;
    }

    private ClassNode read(String name) throws IOException {
        if (classes.containsKey(name)) return classes.get(name);
        ClassNode node = null;
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(name + ".class")) {
            if (in != null) {
                node = new ClassNode();
                new ClassReader(in).accept(node, ClassReader.SKIP_CODE);
            }
        }
        classes.put(name, node);
        return node;
    }
}
