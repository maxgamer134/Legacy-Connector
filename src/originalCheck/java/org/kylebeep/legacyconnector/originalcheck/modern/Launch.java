package org.kylebeep.legacyconnector.originalcheck.modern;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.kylebeep.legacyconnector.originalcheck.Access;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Starts a program of this check beside the official files of Forge's own installer, without its launcher. What the launcher does to a class is done
 * here: the access Forge opens (its access transformer), the type a capability token answers, and what Forge's own launch plugins change (events, extensible
 * enums, object holders), which are the plugins themselves, called without the launcher. Nothing else is changed.
 *
 * <p>{@code Launch <file with one jar or folder per line> <main class> [arguments]}</p>
 */
public final class Launch extends URLClassLoader {
    private static final String TOKEN = "net/minecraftforge/common/capabilities/CapabilityToken";
    /** Class to "name descriptor" ("" the class itself, "*" every field, "*()" every method) to the words of Forge's file. */
    private final Map<String, Map<String, String>> opened = new TreeMap<>();

    private Launch(URL[] files) throws IOException {
        super("original", files, ClassLoader.getPlatformClassLoader());
        for (URL file : java.util.Collections.list(findResources("META-INF/accesstransformer.cfg"))) {
            try (var in = file.openStream()) {
                for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    String[] p = line.replaceFirst("#.*", "").trim().split("\\s+");
                    if (p.length < 2) continue;
                    String member = p.length == 2 ? "" : p[2].startsWith("*") || !p[2].contains("(") ? p[2] : p[2].replaceFirst("\\(", " (");
                    opened.computeIfAbsent(p[1].replace('.', '/'), k -> new TreeMap<>()).put(member, p[0]);
                }
            }
        }
    }

    public static void main(String[] args) throws Throwable {
        List<URL> files = new ArrayList<>();
        for (String line : Files.readAllLines(Path.of(args[0]))) if (!line.isBlank()) files.add(Path.of(line.trim()).toUri().toURL());
        Launch loader = new Launch(files.toArray(new URL[0]));
        Thread.currentThread().setContextClassLoader(loader);
        Class.forName(args[1], true, loader).getMethod("main", String[].class).invoke(null, (Object) java.util.Arrays.copyOfRange(args, 2, args.length));
    }

    /** The plugins take and give classes as this program's ASM has them, so that library is here once. */
    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        return name.startsWith("org.objectweb.asm.") ? Launch.class.getClassLoader().loadClass(name) : super.loadClass(name, resolve);
    }

    private interface Plugin {
        /** ClassWriter's flags, 0 for a class left as it is. */
        int change(ClassNode node, Type type) throws ReflectiveOperationException;
    }

    private static final int FRAMES = 2, SIMPLE = 256;
    private List<Plugin> plugins;

    private synchronized List<Plugin> plugins() throws ReflectiveOperationException {
        if (plugins != null) return plugins;
        List<Plugin> found = new ArrayList<>();
        plugins = List.of(); // their own classes stay as they are
        Class<?> engine = loadClass("net.minecraftforge.eventbus.EventBusEngine");
        Object events = engine.isEnum() ? engine.getEnumConstants()[0] : engine.getConstructor().newInstance();
        Method handles = engine.getMethod("handlesClass", Type.class), change = engine.getMethod("processClass", ClassNode.class, Type.class);
        found.add((node, type) -> (boolean) handles.invoke(events, type) ? (int) change.invoke(events, node, type) : 0);
        Class<?> service = loadClass("cpw.mods.modlauncher.serviceapi.ILaunchPluginService"), phase = loadClass("cpw.mods.modlauncher.serviceapi.ILaunchPluginService$Phase");
        Object after = phase.getField("AFTER").get(null);
        Method asks = service.getMethod("handlesClass", Type.class, boolean.class), does = service.getMethod("processClassWithFlags", phase, ClassNode.class, Type.class, String.class);
        int services = 0;
        for (String name : new String[] {"net.minecraftforge.fml.common.asm.RuntimeEnumExtender", "net.minecraftforge.fml.common.asm.ObjectHolderDefinalize",
                "net.minecraftforge.common.asm.RuntimeEnumExtender", "net.minecraftforge.common.asm.ObjectHolderDefinalize", "net.minecraftforge.common.asm.CapabilityInjectDefinalize"}) {
            if (findResource(name.replace('.', '/') + ".class") == null) continue; // the other version's place
            Object plugin = loadClass(name).getConstructor().newInstance();
            found.add((node, type) -> ((java.util.Collection<?>) asks.invoke(plugin, type, false)).contains(after) ? (int) does.invoke(plugin, after, node, type, "classloading") : 0);
            services++;
        }
        if (services < 2) throw new ClassNotFoundException("Forge's launch plugins: " + services);
        return plugins = found;
    }

    private byte[] plugged(String name, byte[] b) throws IOException {
        if (!name.startsWith("net/minecraft")) return b;
        ClassNode node = new ClassNode();
        new ClassReader(b).accept(node, 0);
        int flags = 0;
        Set<String> own = new HashSet<>();
        for (var f : node.fields) if ((f.access & Opcodes.ACC_SYNTHETIC) == 0) own.add(f.name);
        // members of the client only are not there on a server, as Forge's distribution cleaner leaves them out
        if (node.methods.removeIf(m -> clientOnly(m.visibleAnnotations)) | node.fields.removeIf(f -> clientOnly(f.visibleAnnotations))) flags |= SIMPLE;
        flags |= clientInterfaces(node);
        if (!name.startsWith("net/minecraftforge/eventbus/")) {
            try {
                for (Plugin p : plugins()) flags |= p.change(node, Type.getObjectType(name));
            } catch (ReflectiveOperationException e) {
                throw new IOException("Forge's launch plugins failed on " + name, e);
            }
        }
        // Forge gives the fields that hold the game's own blocks, items and the like (Blocks.STONE) their value from the registry: it takes away that they are
        // final and hides them from reflection. Here they are to be seen, marked as what no static field is otherwise: transient
        for (var f : node.fields) {
            if ((f.access & Opcodes.ACC_SYNTHETIC) == 0 || !own.contains(f.name)) continue;
            f.access = f.access & ~Opcodes.ACC_SYNTHETIC | Opcodes.ACC_TRANSIENT;
            flags |= SIMPLE;
        }
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode i : m.instructions.toArray()) {
                // the bus is built without asking for the running launcher; the call hands back its own object
                if (i instanceof MethodInsnNode call && call.name.equals("useModLauncher") && call.owner.startsWith("net/minecraftforge/eventbus/")) {
                    m.instructions.remove(i);
                    flags |= SIMPLE;
                }
                // a call that was given up in there left the list of an event locked, and every later event waited for it; only one thread asks here
                if (i instanceof MethodInsnNode call && call.owner.equals("java/util/concurrent/Semaphore") && call.desc.equals("()V") && name.startsWith("net/minecraftforge/eventbus/ListenerList")
                        && (call.name.equals("acquireUninterruptibly") || call.name.equals("release"))) {
                    m.instructions.set(i, new org.objectweb.asm.tree.InsnNode(Opcodes.POP));
                    flags |= SIMPLE;
                }
            }
        }
        if (flags == 0) return b;
        ClassWriter w = new ClassWriter((flags & FRAMES) != 0 ? ClassWriter.COMPUTE_FRAMES : ClassWriter.COMPUTE_MAXS) {
            @Override
            protected String getCommonSuperClass(String one, String two) {
                Set<String> over = new HashSet<>();
                for (String c = one; c != null; c = above(c)) over.add(c);
                for (String c = two; c != null; c = above(c)) if (over.contains(c)) return c;
                return "java/lang/Object";
            }
        };
        node.accept(w);
        return w.toByteArray();
    }

    /** An interface only the client has is named in the annotation, which then does not speak of the class itself. */
    private static int clientInterfaces(ClassNode node) {
        if (node.visibleAnnotations == null) return 0;
        List<AnnotationNode> all = new ArrayList<>(node.visibleAnnotations);
        for (AnnotationNode a : node.visibleAnnotations) {
            if (a.desc.equals("Lnet/minecraftforge/api/distmarker/OnlyIns;") && a.values != null && a.values.get(1) instanceof List<?> many) {
                for (Object one : many) all.add((AnnotationNode) one);
            }
        }
        boolean gone = false;
        for (AnnotationNode a : all) {
            if (!clientOnly(List.of(a))) continue;
            int at = a.values.indexOf("_interface");
            if (at >= 0 && a.values.get(at + 1) instanceof Type type) gone |= node.interfaces.remove(type.getInternalName());
        }
        if (gone) node.signature = null; // it names them too
        return gone ? SIMPLE : 0;
    }

    private static boolean clientOnly(List<AnnotationNode> annotations) {
        if (annotations == null) return false;
        for (AnnotationNode a : annotations) {
            if (a.desc.equals("Lnet/minecraftforge/api/distmarker/OnlyIn;") && a.values != null && a.values.get(1) instanceof String[] side && side[1].equals("CLIENT")) return true;
        }
        return false;
    }

    /** The class above, read from its file and not loaded; an interface counts as an object. */
    private String above(String name) {
        if (name.equals("java/lang/Object")) return null;
        try (var in = getResourceAsStream(name + ".class")) {
            if (in == null) return "java/lang/Object";
            ClassReader r = new ClassReader(in.readAllBytes());
            return (r.getAccess() & Opcodes.ACC_INTERFACE) != 0 || r.getSuperName() == null ? "java/lang/Object" : r.getSuperName();
        } catch (IOException e) {
            return "java/lang/Object";
        }
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        String path = name.replace('.', '/');
        URL file = findResource(path + ".class");
        if (file == null) throw new ClassNotFoundException(name);
        try (var in = file.openStream()) {
            byte[] b = plugged(path, change(path, in.readAllBytes()));
            int dot = name.lastIndexOf('.');
            if (dot > 0 && getDefinedPackage(name.substring(0, dot)) == null) definePackage(name.substring(0, dot), null, null, null, null, null, null, null);
            return defineClass(name, b, 0, b.length);
        } catch (IOException e) {
            throw new ClassNotFoundException(name, e);
        }
    }

    private byte[] change(String name, byte[] b) {
        Map<String, String> rows = opened.getOrDefault(name, Map.of());
        ClassReader reader = new ClassReader(b);
        boolean token = TOKEN.equals(reader.getSuperName());
        // the access of an inner class stands in the classes around it as well
        if (rows.isEmpty() && !token && !name.startsWith("net/minecraft/")) return b;
        ClassWriter w = new ClassWriter(reader, 0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, w) {
            private final Set<String> had = new HashSet<>();

            @Override
            public void visit(int version, int access, String n, String signature, String above, String[] interfaces) {
                super.visit(version, Access.open(access, rows.get("")), n, signature, above, interfaces);
                if (token && signature != null) {
                    String type = signature.replaceFirst(".*CapabilityToken<L([^<;]+).*", "$1");
                    MethodVisitor m = visitMethod(Opcodes.ACC_PUBLIC, "getType", "()Ljava/lang/String;", null, null);
                    m.visitCode();
                    m.visitLdcInsn(type);
                    m.visitInsn(Opcodes.ARETURN);
                    m.visitMaxs(1, 1);
                    m.visitEnd();
                }
            }

            @Override
            public void visitInnerClass(String n, String outer, String inner, int access) {
                super.visitInnerClass(n, outer, inner, Access.open(access, opened.getOrDefault(n, Map.of()).get("")));
            }

            @Override
            public FieldVisitor visitField(int access, String n, String desc, String signature, Object value) {
                return super.visitField(Access.open(access, rows.getOrDefault(n, rows.get("*"))), n, desc, signature, value);
            }

            @Override
            public MethodVisitor visitMethod(int access, String n, String desc, String signature, String[] exceptions) {
                if (token && !had.add(n + desc)) return null;
                return Access.noEnd(super.visitMethod(Access.open(access, rows.getOrDefault(n + " " + desc, rows.get("*()"))), n, desc, signature, exceptions));
            }
        }, 0);
        return w.toByteArray();
    }
}
