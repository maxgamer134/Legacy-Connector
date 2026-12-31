package org.kylebeep.legacyconnector.loader.transform;

import com.google.gson.JsonArray;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.atomic.AtomicReference;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What a coremod's classes noted in static fields while they patched Minecraft's classes. In both 1.7.10 and 1.12.2 a mod and its coremod share one copy of
 * these classes (FML's {@code ModClassLoader.loadClass} asks the {@code LaunchClassLoader}, which defines each class once), so a mod reads there which
 * patches its transformer made. Here the transformers run in a class loader of their own while the mods are translated, and the game has a second copy of
 * the classes, whose fields would say that nothing was patched. The fields that changed during the scan are listed for the run time
 * ({@code coremod-state-<mc>.txt}, {@code class TAB field TAB descriptor TAB value}), which writes them into the game's copy once the coremod plugins are up.
 *
 * <p>Only what the transformers changed is listed, not what the classes set up by themselves (the game's copy does that too): {@link #mark} makes each class
 * say when it is initialised. Values: primitives, strings, enum constants, arrays, atomics and the JDK's collections of these. A class with a changed field
 * of another kind is left as the game has it, all of it: half of its state could contradict the other half.
 *
 * <p>Known limit: what a transformer notes about other mods' classes is not carried, they are patched after the list is written.
 */
final class CoremodStatics {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    private static final String LOADER = "net/minecraft/launchwrapper/LaunchClassLoader";
    /** The most values one field may hold: a mapping table is no note about a patch. */
    private static final int MOST = 4096;
    /** Mark of a value that cannot be listed; what follows tells whether it became another one. */
    private static final String OTHER = "?";
    private static final List<String> LIBRARIES = List.of("org/objectweb/", "org/spongepowered/", "org/apache/", "com/google/", "scala/", "kotlin/", "io/netty/", "gnu/trove/");

    /** Each class of the coremods that has been initialised: its static fields as they were then, or before the scan. */
    private final Map<Class<?>, Map<String, String>> before = new LinkedHashMap<>();

    /** The class with a call at the end of its static initialiser that tells {@link #initialised}; the same bytes when it has no static field that can change. */
    static byte[] mark(byte[] bytes) {
        try {
            ClassReader reader = new ClassReader(bytes);
            String name = reader.getClassName();
            if ((reader.getAccess() & Opcodes.ACC_INTERFACE) != 0 || (reader.readShort(6) & 0xFFFF) < Opcodes.V1_5 || LIBRARIES.stream().anyMatch(name::startsWith)) return bytes;
            ClassNode node = new ClassNode();
            reader.accept(node, 0);
            if (node.fields.stream().noneMatch(CoremodStatics::canChange)) return bytes;
            MethodNode init = null;
            for (MethodNode m : node.methods) if (m.name.equals("<clinit>")) init = m;
            if (init == null) {
                init = new MethodNode(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
                init.instructions.add(new InsnNode(Opcodes.RETURN));
                node.methods.add(init);
            }
            for (AbstractInsnNode insn : init.instructions.toArray()) {
                if (insn.getOpcode() != Opcodes.RETURN) continue;
                InsnList told = new InsnList();
                told.add(new LdcInsnNode(Type.getObjectType(name)));
                told.add(new MethodInsnNode(Opcodes.INVOKESTATIC, LOADER, "mcc$initialised", "(Ljava/lang/Class;)V", false));
                init.instructions.insertBefore(insn, told);
            }
            init.maxStack++;
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            return writer.toByteArray();
        } catch (RuntimeException e) {
            return bytes; // the class loader will say what is wrong with it
        }
    }

    private static boolean canChange(FieldNode f) {
        if ((f.access & Opcodes.ACC_STATIC) == 0 || (f.access & Opcodes.ACC_SYNTHETIC) != 0) return false;
        return (f.access & Opcodes.ACC_FINAL) == 0 || f.desc.length() > 1 && !f.desc.equals("Ljava/lang/String;");
    }

    /** A class of the coremods is initialised: its fields hold what it gave them itself. */
    synchronized void initialised(Class<?> type) {
        before.put(type, read(type));
    }

    /** The coremods are loaded and about to be shown Minecraft's classes: what they changed until now, the game's copy does itself when it is set up. */
    synchronized void begin() {
        before.replaceAll((type, old) -> read(type));
    }

    /** The fields that hold another value than before, a line for each. */
    synchronized List<String> changed() {
        List<String> out = new ArrayList<>(), left = new ArrayList<>();
        before.forEach((type, old) -> {
            if (old.isEmpty()) return; // it could not be asked then: what it holds now says nothing
            Map<String, String> now = read(type);
            List<String> lines = new ArrayList<>();
            boolean other = false;
            for (var e : now.entrySet()) {
                if (e.getValue().equals(old.get(e.getKey()))) continue;
                other |= e.getValue().startsWith(OTHER);
                lines.add(type.getName() + "\t" + e.getKey() + "\t" + e.getValue());
            }
            if (other) left.add(type.getName());
            else out.addAll(lines);
        });
        if (!left.isEmpty()) LOG.debug("Legacy Connector: coremod classes that hold more than plain values after patching, the game's copy keeps its own: {}", left);
        return out;
    }

    /** Writes the list of what changed since {@link #begin}; without any the file goes. */
    void write(Path file) throws IOException {
        List<String> lines = changed();
        if (lines.isEmpty()) {
            Files.deleteIfExists(file);
            return;
        }
        Files.createDirectories(file.getParent());
        Files.writeString(file, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        LOG.info("Legacy Connector: coremod classes noted something in {} static field(s) while they patched Minecraft; the game's copy of them gets it", lines.size());
    }

    /** Field name and descriptor -> value, for the static fields that can change; empty when the class cannot be asked. */
    private static Map<String, String> read(Class<?> type) {
        Map<String, String> out = new TreeMap<>();
        try {
            for (Field f : type.getDeclaredFields()) {
                int access = f.getModifiers();
                if (!Modifier.isStatic(access) || f.isSynthetic() || Modifier.isFinal(access) && (f.getType().isPrimitive() || f.getType() == String.class)) continue;
                f.setAccessible(true);
                Object value = f.get(null);
                JsonArray listed = listed(value, 0, new int[] {MOST});
                out.put(f.getName() + "\t" + Type.getDescriptor(f.getType()), listed == null ? other(value) : listed.toString());
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return Map.of();
        }
        return out;
    }

    private static String other(Object value) {
        int size = -1;
        try {
            size = value instanceof Collection<?> c ? c.size() : value instanceof Map<?, ?> m ? m.size() : -1;
        } catch (RuntimeException e) {
            // a collection of the mod's own that cannot say
        }
        return OTHER + System.identityHashCode(value) + ":" + size;
    }

    private static JsonArray of(String kind, String... text) {
        JsonArray out = new JsonArray();
        out.add(kind);
        for (String t : text) out.add(t);
        return out;
    }

    /** A value as {@code [kind, ...]} (the run time's {@code CoremodStaticState} reads it), or null for one that cannot be listed. */
    private static JsonArray listed(Object v, int depth, int[] left) {
        if (--left[0] < 0 || depth > 4) return null;
        if (v == null) return of("null");
        if (v instanceof Boolean) return of("Z", v.toString());
        if (v instanceof Byte) return of("B", v.toString());
        if (v instanceof Short) return of("S", v.toString());
        if (v instanceof Character c) return of("C", Integer.toString(c));
        if (v instanceof Integer) return of("I", v.toString());
        if (v instanceof Long) return of("J", v.toString());
        if (v instanceof Float) return of("F", v.toString());
        if (v instanceof Double) return of("D", v.toString());
        if (v instanceof String s) return of("T", s);
        if (v instanceof Enum<?> e) return of("E", e.getDeclaringClass().getName(), e.name());
        if (v instanceof AtomicBoolean) return of("AZ", v.toString());
        if (v instanceof AtomicInteger) return of("AI", v.toString());
        if (v instanceof AtomicLong) return of("AJ", v.toString());
        if (v instanceof AtomicReference<?> r) return of("AR", List.of(java.util.Optional.ofNullable(r.get())), depth, left);
        if (v instanceof AtomicIntegerArray a) {
            if ((left[0] -= a.length()) < 0) return null;
            JsonArray out = of("AI[");
            for (int i = 0; i < a.length(); i++) out.add(Integer.toString(a.get(i)));
            return out;
        }
        if (v instanceof AtomicLongArray a) {
            if ((left[0] -= a.length()) < 0) return null;
            JsonArray out = of("AJ[");
            for (int i = 0; i < a.length(); i++) out.add(Long.toString(a.get(i)));
            return out;
        }
        if (v instanceof BitSet b) {
            if ((left[0] -= b.cardinality()) < 0) return null;
            JsonArray out = of("bits");
            b.stream().forEach(i -> out.add(Integer.toString(i)));
            return out;
        }
        if (v.getClass().isArray()) {
            int length = java.lang.reflect.Array.getLength(v);
            if (length > left[0]) return null;
            List<java.util.Optional<?>> values = new ArrayList<>(length);
            for (int i = 0; i < length; i++) values.add(java.util.Optional.ofNullable(java.lang.reflect.Array.get(v, i)));
            return of("[", v.getClass().getComponentType().getName(), values, depth, left);
        }
        if (!v.getClass().getName().startsWith("java.util.") || depth > 0 && !canBeMade(v.getClass())) return null;
        try {
            List<java.util.Optional<?>> values = new ArrayList<>();
            if (v instanceof Collection<?> c) {
                if (c.size() > left[0]) return null;
                for (Object o : c) values.add(java.util.Optional.ofNullable(o));
                return of("list", v.getClass().getName(), values, depth, left);
            }
            if (v instanceof Map<?, ?> m) {
                if (m.size() > left[0] / 2) return null;
                m.forEach((k, o) -> {
                    values.add(java.util.Optional.ofNullable(k));
                    values.add(java.util.Optional.ofNullable(o));
                });
                return of("map", v.getClass().getName(), values, depth, left);
            }
        } catch (RuntimeException e) {
            // changed by another thread while it is read
        }
        return null;
    }

    private static boolean canBeMade(Class<?> type) {
        try {
            return Modifier.isPublic(type.getModifiers()) && Modifier.isPublic(type.getConstructor().getModifiers());
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static JsonArray of(String kind, List<? extends java.util.Optional<?>> values, int depth, int[] left) {
        return with(of(kind), values, depth, left);
    }

    private static JsonArray of(String kind, String type, List<? extends java.util.Optional<?>> values, int depth, int[] left) {
        return with(of(kind, type), values, depth, left);
    }

    private static JsonArray with(JsonArray out, List<? extends java.util.Optional<?>> values, int depth, int[] left) {
        for (var value : values) {
            JsonArray one = listed(value.orElse(null), depth + 1, left);
            if (one == null) return null;
            out.add(one);
        }
        return out;
    }
}
