package org.kylebeep.legacyconnector.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.lang.reflect.Array;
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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import org.kylebeep.legacyconnector.core.flags.Flags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Writes what a coremod's classes noted in static fields while they patched Minecraft into the game's copy of these classes: in the original there was one
 * copy, so a mod reads there which patches were made. The loader runs the transformers in a class loader of its own when the mods are translated and lists
 * the changed fields ({@code coremod-state-<mc>.txt} beside the hook list; its {@code CoremodStatics} tells the form of the values). A class gets all of its
 * fields or none.
 */
public final class CoremodStaticState {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/CoreMods");

    private CoremodStaticState() {}

    /** Finds a class of the coremods in the game. */
    @FunctionalInterface
    public interface Classes {
        Class<?> find(String name) throws ClassNotFoundException;
    }

    /** Once the coremod plugins of these Minecraft versions are set up, before their mods are constructed. */
    public static void apply(Predicate<String> versions, Classes classes) {
        String files = Flags.COREMOD_HOOKS.get();
        if (files == null || files.isBlank()) return;
        for (String file : files.split(java.util.regex.Pattern.quote(java.io.File.pathSeparator))) {
            Path hooks = Path.of(file);
            String name = String.valueOf(hooks.getFileName());
            if (!name.startsWith("coremod-hooks-") || !name.endsWith(".txt") || !versions.test(name.substring("coremod-hooks-".length(), name.length() - ".txt".length()))) continue;
            Path state = hooks.resolveSibling(name.replace("coremod-hooks-", "coremod-state-"));
            if (!Files.isRegularFile(state)) continue;
            try {
                List<String> written = write(Files.readAllLines(state, StandardCharsets.UTF_8), classes);
                if (!written.isEmpty()) LOG.info("Coremod classes that noted what they patched: {}", written);
            } catch (IOException e) {
                LOG.warn("{} cannot be read: {}", state.getFileName(), e.toString());
            }
        }
    }

    /** Writes the listed fields; returns the classes that got theirs. */
    static List<String> write(List<String> lines, Classes classes) {
        Map<String, List<String[]>> byClass = new LinkedHashMap<>();
        for (String line : lines) {
            String[] columns = line.split("\t", 4);
            if (columns.length == 4) byClass.computeIfAbsent(columns[0], c -> new ArrayList<>()).add(columns);
        }
        List<String> written = new ArrayList<>();
        byClass.forEach((name, fields) -> {
            try {
                Class<?> type = classes.find(name);
                List<Runnable> writes = new ArrayList<>();
                for (String[] f : fields) writes.add(write(field(type, f[1], f[2]), JsonParser.parseString(f[3]).getAsJsonArray(), type.getClassLoader()));
                writes.forEach(Runnable::run);
                written.add(name);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.debug("What the coremod class {} noted while patching is not carried over: {}", name, e.toString());
            }
        });
        return written;
    }

    private static Field field(Class<?> type, String name, String desc) throws NoSuchFieldException {
        Field found = null;
        for (Field f : type.getDeclaredFields()) {
            if (!f.getName().equals(name) || !Modifier.isStatic(f.getModifiers())) continue;
            // obfuscated classes may have several fields of one name
            if (found == null || f.getType().descriptorString().equals(desc)) found = f;
        }
        if (found == null) throw new NoSuchFieldException(type.getName() + "." + name);
        found.setAccessible(true);
        return found;
    }

    /** The write of one field, made ready: whatever cannot be read or written fails here, before any field of the class has changed. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Runnable write(Field field, JsonArray listed, ClassLoader loader) throws ReflectiveOperationException {
        Object now = field.get(null);
        String kind = listed.get(0).getAsString();
        // others may hold the object itself: it is filled again rather than replaced
        if (now instanceof Collection c && kind.equals("list")) {
            List<Object> values = values(listed, 2, loader);
            return () -> {
                c.clear();
                c.addAll(values);
            };
        }
        if (now instanceof Map m && kind.equals("map")) {
            List<Object> values = values(listed, 2, loader);
            return () -> {
                m.clear();
                for (int i = 0; i + 1 < values.size(); i += 2) m.put(values.get(i), values.get(i + 1));
            };
        }
        Object value = value(listed, loader);
        if (now instanceof AtomicBoolean a && value instanceof AtomicBoolean b) return () -> a.set(b.get());
        if (now instanceof AtomicInteger a && value instanceof AtomicInteger b) return () -> a.set(b.get());
        if (now instanceof AtomicLong a && value instanceof AtomicLong b) return () -> a.set(b.get());
        if (now instanceof AtomicReference a && value instanceof AtomicReference b) return () -> a.set(b.get());
        if (now instanceof AtomicIntegerArray a && value instanceof AtomicIntegerArray b && a.length() == b.length()) {
            return () -> {
                for (int i = 0; i < b.length(); i++) a.set(i, b.get(i));
            };
        }
        if (now instanceof AtomicLongArray a && value instanceof AtomicLongArray b && a.length() == b.length()) {
            return () -> {
                for (int i = 0; i < b.length(); i++) a.set(i, b.get(i));
            };
        }
        if (now instanceof BitSet a && value instanceof BitSet b) {
            return () -> {
                a.clear();
                a.or(b);
            };
        }
        if (now != null && value != null && now.getClass().isArray() && now.getClass() == value.getClass() && Array.getLength(now) == Array.getLength(value)) {
            return () -> System.arraycopy(value, 0, now, 0, Array.getLength(value));
        }
        if (Modifier.isFinal(field.getModifiers())) throw new IllegalAccessException(field + " is final and holds another kind of object");
        if (value == null ? field.getType().isPrimitive() : !field.getType().isPrimitive() && !field.getType().isInstance(value)) {
            throw new IllegalArgumentException(field + " cannot hold " + listed);
        }
        return () -> {
            try {
                field.set(null, value);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        };
    }

    private static List<Object> values(JsonArray listed, int from, ClassLoader loader) throws ReflectiveOperationException {
        List<Object> out = new ArrayList<>();
        for (int i = from; i < listed.size(); i++) out.add(value(listed.get(i).getAsJsonArray(), loader));
        return out;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object value(JsonArray listed, ClassLoader loader) throws ReflectiveOperationException {
        String text = listed.size() > 1 && listed.get(1).isJsonPrimitive() ? listed.get(1).getAsString() : "";
        switch (listed.get(0).getAsString()) {
            case "null": return null;
            case "Z": return Boolean.valueOf(text);
            case "B": return Byte.valueOf(text);
            case "S": return Short.valueOf(text);
            case "C": return (char) Integer.parseInt(text);
            case "I": return Integer.valueOf(text);
            case "J": return Long.valueOf(text);
            case "F": return Float.valueOf(text);
            case "D": return Double.valueOf(text);
            case "T": return text;
            case "E": return Enum.valueOf((Class<? extends Enum>) Class.forName(text, true, loader).asSubclass(Enum.class), listed.get(2).getAsString());
            case "AZ": return new AtomicBoolean(Boolean.parseBoolean(text));
            case "AI": return new AtomicInteger(Integer.parseInt(text));
            case "AJ": return new AtomicLong(Long.parseLong(text));
            case "AR": return new AtomicReference<>(values(listed, 1, loader).get(0));
            case "AI[": {
                var out = new AtomicIntegerArray(listed.size() - 1);
                for (int i = 1; i < listed.size(); i++) out.set(i - 1, Integer.parseInt(listed.get(i).getAsString()));
                return out;
            }
            case "AJ[": {
                var out = new AtomicLongArray(listed.size() - 1);
                for (int i = 1; i < listed.size(); i++) out.set(i - 1, Long.parseLong(listed.get(i).getAsString()));
                return out;
            }
            case "bits": {
                var out = new BitSet();
                for (int i = 1; i < listed.size(); i++) out.set(Integer.parseInt(listed.get(i).getAsString()));
                return out;
            }
            case "[": {
                List<Object> values = values(listed, 2, loader);
                Object out = Array.newInstance(component(text, loader), values.size());
                for (int i = 0; i < values.size(); i++) Array.set(out, i, values.get(i));
                return out;
            }
            case "list": {
                Collection<Object> out = (Collection<Object>) jdk(text);
                out.addAll(values(listed, 2, loader));
                return out;
            }
            case "map": {
                Map<Object, Object> out = (Map<Object, Object>) jdk(text);
                List<Object> values = values(listed, 2, loader);
                for (int i = 0; i + 1 < values.size(); i += 2) out.put(values.get(i), values.get(i + 1));
                return out;
            }
            default: throw new IllegalArgumentException("unknown value " + listed);
        }
    }

    private static Object jdk(String name) throws ReflectiveOperationException {
        if (!name.startsWith("java.util.")) throw new ClassNotFoundException(name);
        return Class.forName(name).getConstructor().newInstance();
    }

    private static Class<?> component(String name, ClassLoader loader) throws ClassNotFoundException {
        return switch (name) {
            case "boolean" -> boolean.class;
            case "byte" -> byte.class;
            case "short" -> short.class;
            case "char" -> char.class;
            case "int" -> int.class;
            case "long" -> long.class;
            case "float" -> float.class;
            case "double" -> double.class;
            default -> Class.forName(name, false, loader);
        };
    }
}
