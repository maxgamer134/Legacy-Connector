package org.kylebeep.legacyconnector.core.worldgen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * The fields of other mods that a jar's code reads and writes. An add-on may empty what the mod it belongs to set up once, or read what that mod's generator left
 * in a field: neither shows in the mod's own jar.
 */
final class FieldUse extends ClassVisitor {
    private static final List<String> NO_MOD = List.of("java/", "javax/", "net/minecraft/", "net/neoforged/", "legacyconnector/", "org/kylebeep/", "com/mojang/", "com/google/", "org/lwjgl/", "it/unimi/",
            "org/apache/", "io/netty/");

    private record Use(String owner, String name, boolean writes, boolean isStatic) {}

    private final Map<String, String> parents = new HashMap<>();
    private final Map<String, Set<String>> declared = new HashMap<>();
    private final Set<Use> uses = new HashSet<>();
    private Set<String> fields;

    FieldUse() {
        super(Opcodes.ASM9);
    }

    /** One class of the jar after the other. */
    void read(byte[] bytes) {
        new ClassReader(bytes).accept(this, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }

    @Override
    public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
        parents.put(name, superName);
        declared.put(name, fields = new HashSet<>());
    }

    @Override
    public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
        fields.add(name);
        return null;
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
        return new MethodVisitor(Opcodes.ASM9) {
            @Override
            public void visitFieldInsn(int opcode, String owner, String field, String type) {
                uses.add(new Use(owner, field, opcode == Opcodes.PUTFIELD || opcode == Opcodes.PUTSTATIC, opcode == Opcodes.GETSTATIC || opcode == Opcodes.PUTSTATIC));
            }
        };
    }

    /**
     * By class and field ({@code a/B.c}): {@code r}, {@code w} or {@code rw}. A field a class of the jar inherits is one of the first class outside. Of the old
     * game's own classes only what everybody shares counts, and only who writes it: static fields and a biome's.
     */
    Map<String, String> others() {
        Map<String, String> out = new TreeMap<>();
        for (Use u : uses) {
            String owner = u.owner;
            for (int steps = 0; owner != null && declared.containsKey(owner) && steps < 100; steps++) owner = declared.get(owner).contains(u.name) ? null : parents.get(owner);
            if (owner == null || owner.startsWith("[") || declared.containsKey(owner)) continue;
            boolean mod = true;
            for (String no : NO_MOD) if (owner.startsWith(no)) mod = false;
            if (owner.startsWith("legacyconnector/")) mod = u.writes && (u.isStatic || owner.contains("/world/biome/"));
            if (mod) out.merge(owner + "." + u.name, u.writes ? "w" : "r", FieldUse::both);
        }
        return out;
    }

    /** Both uses in one word. */
    static String both(String a, String b) {
        boolean reads = a.contains("r") || b.contains("r"), writes = a.contains("w") || b.contains("w");
        return (reads ? "r" : "") + (writes ? "w" : "");
    }

    /** The uses of many jars by the field's name and then by the class it is asked of. */
    static final class Index {
        private final Map<String, Map<String, String>> byName = new HashMap<>();

        void add(Map<String, String> uses) {
            uses.forEach((field, how) -> {
                int dot = field.lastIndexOf('.');
                byName.computeIfAbsent(field.substring(dot + 1), k -> new HashMap<>()).merge(field.substring(0, dot), how, FieldUse::both);
            });
        }

        /** What is done with a field, also in the name of a class that inherits it. */
        String of(String field, java.util.function.Function<String, List<String>> parents) {
            int dot = field.lastIndexOf('.');
            if (dot < 0) return ""; // what is in an argument: no field, nobody else can name it
            String declaring = field.substring(0, dot), out = "";
            for (var e : byName.getOrDefault(field.substring(dot + 1), Map.of()).entrySet()) {
                List<String> up = new ArrayList<>(List.of(e.getKey()));
                Set<String> seen = new HashSet<>(up);
                for (int i = 0; i < up.size(); i++) {
                    if (up.get(i).equals(declaring)) {
                        out = both(out, e.getValue());
                        break;
                    }
                    List<String> more = parents.apply(up.get(i));
                    if (more != null) for (String p : more) if (seen.add(p)) up.add(p);
                }
            }
            return out;
        }
    }
}
