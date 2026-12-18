package org.kylepitcock.legacyconnector.loader.transform.compat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.kylepitcock.legacyconnector.loader.LibraryBridges;
import org.kylepitcock.legacyconnector.loader.transform.LibraryApiCheck1201;
import org.kylepitcock.legacyconnector.loader.transform.NativeClasses1201;
import org.kylepitcock.legacyconnector.loader.transform.TranslationDeps;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * WTHIT (an API: block/entity tooltips) finds its plugins through {@code waila_plugins.json} / {@code wthit_plugins.json} in every mod file and runs their
 * initializers at load-complete. A translated 1.20.1 jar's plugin is written against the 1.20.1 WTHIT API (WTHIT 8), and the first plugin that uses
 * something the native 1.21.1 WTHIT no longer has stops the whole game in load-complete. With the native WTHIT installed, each plugin of a translated
 * jar is judged on its own: its entry points and the jar's classes they reach that use the WTHIT API ({@code mcp/mobius/waila/}) are link-checked against
 * the native WTHIT (translated classes, final names). A plugin with a reference the native WTHIT lacks is left out of the manifest (that mod loses its
 * WTHIT tooltips, nothing else); the others stay and keep their tooltips. A manifest that cannot be read is left out whole, as before.
 */
public final class WthitPlugins1201 {
    private static final Set<String> MANIFESTS = Set.of("waila_plugins.json", "wthit_plugins.json");
    private static final String API = "mcp/mobius/waila/";
    /** Bound on the classes followed from one plugin (a plugin's providers are a handful of classes). */
    private static final int MAX_CLASSES = 400;

    private WthitPlugins1201() {}

    /** The plugins left out of the manifests, as {@code id (first missing reference)}; empty when none. */
    public record Outcome(List<String> dropped, int kept) {
        public boolean changed() {
            return !dropped.isEmpty();
        }
    }

    /** Removes the plugins that do not link against the native WTHIT, when it is installed. */
    public static Outcome dropFailingPlugins(Map<String, byte[]> resources, Map<String, byte[]> classes) {
        List<String> dropped = new ArrayList<>();
        int kept = 0;
        if (MANIFESTS.stream().noneMatch(resources::containsKey)) return new Outcome(dropped, 0);
        boolean nativeHost = LibraryBridges.installedModernIds().contains("wthit");
        if (TranslationDeps.active()) TranslationDeps.record("native-modid", "wthit", () -> String.valueOf(nativeHost));
        if (!nativeHost) return new Outcome(dropped, 0);
        for (String manifest : MANIFESTS) {
            byte[] data = resources.get(manifest);
            if (data == null) continue;
            JsonObject root;
            try {
                JsonElement parsed = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
                root = parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
            } catch (RuntimeException e) {
                root = null;
            }
            if (root == null) {
                resources.remove(manifest);
                dropped.add(manifest + " (unreadable)");
                continue;
            }
            JsonObject out = new JsonObject();
            for (Map.Entry<String, JsonElement> plugin : root.entrySet()) {
                List<String> entryPoints = entryPoints(plugin.getValue());
                String missing = entryPoints.isEmpty() ? "no entry point" : firstMissing(entryPoints, classes);
                if (missing == null) {
                    out.add(plugin.getKey(), plugin.getValue());
                    kept++;
                } else {
                    dropped.add(plugin.getKey() + " (" + missing + ")");
                }
            }
            if (out.size() == root.size()) continue;
            if (out.size() == 0) resources.remove(manifest);
            else resources.put(manifest, out.toString().getBytes(StandardCharsets.UTF_8));
        }
        return new Outcome(dropped, kept);
    }

    /** The class names a plugin entry starts from: {@code initializer}, or every value of {@code entrypoints} (WTHIT 8 and the newer form). */
    static List<String> entryPoints(JsonElement entry) {
        List<String> out = new ArrayList<>();
        if (entry == null) return out;
        if (entry.isJsonPrimitive()) {
            out.add(entry.getAsString());
            return out;
        }
        if (!entry.isJsonObject()) return out;
        JsonObject o = entry.getAsJsonObject();
        if (o.has("initializer") && o.get("initializer").isJsonPrimitive()) out.add(o.get("initializer").getAsString());
        if (o.has("entrypoints") && o.get("entrypoints").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("entrypoints").entrySet()) {
                if (e.getValue().isJsonPrimitive()) out.add(e.getValue().getAsString());
            }
        }
        return out;
    }

    /**
     * The first reference into the WTHIT API that the native WTHIT lacks, from the entry points and the jar's classes they reach that use that API; null
     * when all link. An entry point the jar does not hold is a missing reference too (WTHIT would fail to load it).
     */
    static String firstMissing(List<String> entryPoints, Map<String, byte[]> classes) {
        Deque<String> todo = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        for (String e : entryPoints) {
            String name = e.replace('.', '/');
            if (!classes.containsKey(name + ".class")) return "class " + name + " not in the jar";
            if (seen.add(name)) todo.add(name);
        }
        String[] missing = new String[1];
        while (!todo.isEmpty() && missing[0] == null && seen.size() <= MAX_CLASSES) {
            String cls = todo.poll();
            byte[] bytes = classes.get(cls + ".class");
            if (bytes == null) continue;
            Set<String> refs = new HashSet<>();
            try {
                new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public void visit(int version, int access, String name, String sig, String superName, String[] interfaces) {
                        if (superName != null) checkClass(superName);
                        if (interfaces != null) for (String i : interfaces) checkClass(i);
                    }

                    @Override
                    public FieldVisitor visitField(int access, String name, String desc, String sig, Object value) {
                        checkDesc(desc);
                        return null;
                    }

                    @Override
                    public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                        checkDesc(desc);
                        return new MethodVisitor(Opcodes.ASM9) {
                            @Override
                            public void visitMethodInsn(int op, String owner, String n, String d, boolean itf) {
                                if (checkClass(owner) && owner.startsWith(API) && !LibraryApiCheck1201.declared(owner, n + d, 0)) {
                                    note("method " + owner + "." + n + d);
                                }
                                checkDesc(d);
                            }

                            @Override
                            public void visitFieldInsn(int op, String owner, String n, String d) {
                                checkClass(owner);
                                checkDesc(d);
                            }

                            @Override
                            public void visitTypeInsn(int op, String type) {
                                checkClass(type);
                            }

                            @Override
                            public void visitLdcInsn(Object value) {
                                if (value instanceof Type t && t.getSort() == Type.OBJECT) checkClass(t.getInternalName());
                            }
                        };
                    }

                    private void checkDesc(String desc) {
                        if (desc == null || desc.indexOf('L') < 0) return;
                        for (int i = desc.indexOf('L'); i >= 0; i = desc.indexOf('L', i + 1)) {
                            int end = desc.indexOf(';', i);
                            if (end < 0) return;
                            String name = desc.substring(i + 1, end);
                            if (name.startsWith(API) || classes.containsKey(name + ".class")) checkClass(name);
                            i = end;
                        }
                    }

                    /** Follows the jar's classes, judges WTHIT API classes; true when the class itself is not proven missing. */
                    private boolean checkClass(String name) {
                        if (name == null) return true;
                        while (name.startsWith("[")) name = name.substring(1);
                        if (name.startsWith("L") && name.endsWith(";")) name = name.substring(1, name.length() - 1);
                        if (name.startsWith(API)) {
                            if (Boolean.FALSE.equals(NativeClasses1201.presence(name))) {
                                note("class " + name);
                                return false;
                            }
                            return true;
                        }
                        if (classes.containsKey(name + ".class")) refs.add(name);
                        return true;
                    }

                    private void note(String what) {
                        if (missing[0] == null) missing[0] = what;
                    }
                }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            } catch (RuntimeException e) {
                continue; // an unparsable class is the translator's to report
            }
            for (String r : refs) {
                if (seen.contains(r)) continue;
                byte[] b = classes.get(r + ".class");
                // only the jar's classes that use the WTHIT API can fail to link against it
                if (b != null && usesApi(b)) {
                    seen.add(r);
                    todo.add(r);
                }
            }
        }
        return missing[0];
    }

    private static boolean usesApi(byte[] classBytes) {
        return new String(classBytes, StandardCharsets.ISO_8859_1).contains(API);
    }
}
