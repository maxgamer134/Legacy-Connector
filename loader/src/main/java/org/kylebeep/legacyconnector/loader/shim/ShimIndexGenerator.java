package org.kylebeep.legacyconnector.loader.shim;

import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Build-time tool: {@code ShimIndexGenerator <output file> <classes dir>...}.
 * Indexes every class below {@code legacyconnector/} (the relocated legacy API surface), and the interfaces the 1.13.2 to 1.20.1 translation adds to a
 * mod's classes (bridge rows {@code mark:} and {@code self:}): the soft link must know their members and parents, or every inherited method that is
 * missing from a class carrying one counts as "perhaps the interface's" and is neither replaced nor reported. The same goes for the layer's own types
 * a shim class extends or implements: with one of them missing here, no member the shim class lacks was linked to a facade, stubbed or reported.
 */
public final class ShimIndexGenerator {
    public static final String SHIM_ROOT = "legacyconnector/";

    private ShimIndexGenerator() {}

    public static void main(String[] args) throws IOException {
        Path output = Path.of(args[0]);
        Map<String, ClassInfo> classes = new HashMap<>();
        for (int i = 1; i < args.length; i++) {
            Path root = Path.of(args[i]);
            if (!Files.isDirectory(root)) continue;
            try (Stream<Path> walk = Files.walk(root)) {
                for (Path p : (Iterable<Path>) walk::iterator) {
                    String rel = root.relativize(p).toString().replace('\\', '/');
                    if (!rel.startsWith(SHIM_ROOT) || !rel.endsWith(".class")) continue;
                    try (InputStream in = Files.newInputStream(p)) {
                        ClassInfo info = read(new ClassReader(in));
                        classes.put(info.name, info);
                    }
                }
            }
        }
        List<String> violations = checkPhantomFieldAccess(classes, args);
        if (!violations.isEmpty()) {
            violations.forEach(v -> System.err.println("phantom field access: " + v));
            throw new IllegalStateException(violations.size() + " shim method(s) access phantom legacy fields directly; use the mcc$ accessors");
        }
        addLayerTypes(classes, org.kylebeep.legacyconnector.loader.transform.Mc1201Tables.markerInterfaces(), args);
        Map<String, ClassInfo> parents = gameParents(classes, Path.of(System.getProperty("shimIndex.classpath")));
        Files.createDirectories(output.getParent());
        try (Writer w = Files.newBufferedWriter(output, StandardCharsets.UTF_8)) {
            new ShimIndex(classes, parents, places(args, "v1_7_10", SHARED_PLACES), places(args, "v1_12_2", SHARED_PLACES_1122)).write(w);
        }
        System.out.println("Indexed " + classes.size() + " shim classes, " + parents.size() + " game and library classes above them -> " + output);
        // what the layer does with the shim (liveness of methods and fields), for the translation-time audit; the whole runtime is read, not just the shim
        List<byte[]> all = new ArrayList<>();
        for (int i = 1; i < args.length; i++) {
            Path root = Path.of(args[i]);
            if (!Files.isDirectory(root)) continue;
            try (Stream<Path> walk = Files.walk(root)) {
                for (Path p : (Iterable<Path>) walk::iterator) if (p.toString().endsWith(".class")) all.add(Files.readAllBytes(p));
            }
        }
        ShimLiveness live = ShimLivenessGenerator.analyze(all);
        try (Writer w = Files.newBufferedWriter(output.resolveSibling("shim-liveness.txt"), StandardCharsets.UTF_8)) {
            live.write(w);
        }
        System.out.println("Liveness: " + live.methodTier.size() + " methods reached, " + live.stubs.size() + " stubs, " + live.fieldWrite.size() + " fields written");
    }

    /** Places of 1.12.2's that serve both versions. */
    private static final List<String> SHARED_PLACES = List.of("v1_12_2/client/CoremodLightmap1122.class", "v1_12_2/client/CoremodClientTicks1122.class");
    /**
     * Places of 1.7.10's that serve both versions: a handler of a 1.12.2 mixin is only taken out of a mixin on the layer's own class for a place listed as
     * 1.12.2's, and that class's method may be empty or never called by the game. {@code CoremodPlacesInIndexTest} compares the list with the places' values.
     */
    static final List<String> SHARED_PLACES_1122 = List.of("v1_7_10/bridge/CoremodSitesJoin.class", "v1_7_10/bridge/CoremodSitesHeads.class",
            "v1_7_10/bridge/CoremodSitesHeads$Client.class");

    private static final java.util.regex.Pattern PLACE = java.util.regex.Pattern.compile("=?((?:net/minecraft(?:forge)?|cpw/mods/fml)/[\\w/$]+\\.[\\w<>$]+\\([^)]*\\)[^#]+#.+)");
    private static final java.util.regex.Pattern METHOD = java.util.regex.Pattern.compile("(?:net/minecraft(?:forge)?|cpw/mods/fml)/[\\w/$]+\\.[\\w<>$]+\\([^)]*\\)[^#]+");

    /**
     * The 1.7.10 place keys the runtime's classes name (string constants; the compiler has joined their parts), without the mark of an exact one. The keys at the
     * start of a method that {@code CoremodHookIndex.heads} makes of the method's name are put together here as they are there.
     */
    private static java.util.Set<String> places(String[] args, String version, List<String> shared) throws IOException {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (int i = 1; i < args.length; i++) {
            Path layer = Path.of(args[i]).resolve("org/kylebeep/legacyconnector"), root = layer.resolve(version);
            for (String s : shared) {
                Path type = layer.resolve(s);
                if (Files.isRegularFile(type)) places(Files.readAllBytes(type), out);
            }
            if (!Files.isDirectory(root)) continue;
            try (Stream<Path> walk = Files.walk(root)) {
                for (Path p : (Iterable<Path>) walk::iterator) if (p.toString().endsWith(".class")) places(Files.readAllBytes(p), out);
            }
        }
        return out;
    }

    static void places(byte[] type, java.util.Set<String> out) {
        new ClassReader(type).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                return new MethodVisitor(Opcodes.ASM9) {
                    private static final String ASKED = "org/kylebeep/legacyconnector/v1_12_2/bridge/CoremodAsked1122";
                    private final List<String> methods = new ArrayList<>();
                    private String method, before, last;

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                        // the start and the end of one method, and of the methods of that name of every class in a package
                        if (owner.equals(ASKED + "$Method") && name.equals("<init>")) {
                            for (String m : methods) {
                                out.add(m + "#head");
                                out.add(m + "#tail");
                            }
                            methods.clear();
                        } else if (owner.endsWith("/v1_12_2/bridge/CoremodSitesWhole1122$Whole") && name.equals("<init>")) {
                            for (String m : methods) for (String place : List.of("#head", "#head-cancel", "#head-result", "#tail")) out.add(m + place);
                            methods.clear();
                        } else if (owner.equals(ASKED) && name.equals("family") && before != null) {
                            out.add(before + "*." + last + "#head");
                            out.add(before + "*." + last + "#tail");
                        }
                        if (!name.equals("heads") || !desc.startsWith("(Ljava/lang/String;") || method == null) return;
                        out.add(method + "#head");
                        out.add(method + "#head-cancel");
                        method = null;
                    }

                    @Override
                    public void visitLdcInsn(Object value) {
                        if (!(value instanceof String s) || s.indexOf('\n') >= 0) return;
                        before = last;
                        last = s;
                        var m = PLACE.matcher(s);
                        if (m.matches()) out.add(m.group(1));
                        else if (METHOD.matcher(s).matches()) {
                            method = s;
                            methods.add(s);
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }

    /**
     * The marker interfaces, the layer's own parents of the shim classes, and the layer's own types above all of them; one that is in no classes folder is
     * a wrong table row or a class that cannot load.
     */
    private static void addLayerTypes(Map<String, ClassInfo> classes, java.util.Set<String> markers, String[] args) throws IOException {
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(markers);
        for (ClassInfo shim : classes.values()) addParents(todo, shim);
        List<String> absent = new ArrayList<>();
        while (!todo.isEmpty()) {
            String name = todo.poll();
            if (!name.startsWith("org/kylebeep/legacyconnector/") || classes.containsKey(name)) continue;
            Path file = null;
            for (int i = 1; i < args.length && file == null; i++) {
                Path p = Path.of(args[i]).resolve(name + ".class");
                if (Files.isRegularFile(p)) file = p;
            }
            if (file == null) {
                absent.add(name);
                continue;
            }
            try (InputStream in = Files.newInputStream(file)) {
                ClassInfo info = read(new ClassReader(in));
                classes.put(info.name, info);
                addParents(todo, info);
            }
        }
        if (!absent.isEmpty()) throw new IllegalStateException("layer type(s) named by a bridge row or a shim class but not compiled: " + absent);
    }

    /** Whether a mod of 1.12.2 and older can name the class (the 1.13.2 to 1.20.1 translation links against the game itself, and nobody names an anonymous class). */
    public static boolean linkedByOldMods(String name) {
        return name.startsWith(SHIM_ROOT) && !name.startsWith(SHIM_ROOT + "v1_20_1/") && !name.matches(".*\\$\\d.*");
    }

    /** The classes of the game and its libraries above the shim classes, up to the JDK's. {@code classpath}: a file with one jar or folder per line. */
    private static Map<String, ClassInfo> gameParents(Map<String, ClassInfo> classes, Path classpath) throws IOException {
        List<java.net.URL> places = new ArrayList<>();
        for (String line : Files.readAllLines(classpath, StandardCharsets.UTF_8)) if (!line.isBlank()) places.add(Path.of(line).toUri().toURL());
        Map<String, ClassInfo> out = new HashMap<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        java.util.Set<String> absent = new java.util.TreeSet<>();
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>();
        for (String name : classes.keySet()) if (linkedByOldMods(name)) todo.add(name);
        ClassLoader jdk = ClassLoader.getPlatformClassLoader();
        try (var libraries = new java.net.URLClassLoader(places.toArray(java.net.URL[]::new), null)) {
            while (!todo.isEmpty()) {
                String name = todo.poll();
                if (!seen.add(name) || jdk.getResource(name + ".class") != null) continue;
                ClassInfo info = classes.get(name);
                if (info == null) {
                    try (InputStream in = libraries.getResourceAsStream(name + ".class")) {
                        if (in == null) {
                            absent.add(name);
                            continue;
                        }
                        info = read(new ClassReader(in));
                    }
                    out.put(name, info);
                }
                addParents(todo, info);
            }
        }
        if (!absent.isEmpty()) throw new IllegalStateException("parents of shim classes that are not on the class path: " + absent);
        return out;
    }

    private static void addParents(java.util.Collection<String> to, ClassInfo info) {
        if (info.superName != null) to.add(info.superName);
        to.addAll(info.interfaces);
    }

    /**
     * Phantom fields are legacy fields the loader redirects to {@code mcc$get$/mcc$set$} accessors in mod code. Shim
     * code is compiled normally, so a direct access there would read a dead field: reject it at build time.
     */
    private static List<String> checkPhantomFieldAccess(Map<String, ClassInfo> classes, String[] args) throws IOException {
        List<String> out = new ArrayList<>();
        for (int i = 1; i < args.length; i++) {
            Path root = Path.of(args[i]);
            if (!Files.isDirectory(root)) continue;
            try (Stream<Path> walk = Files.walk(root)) {
                for (Path p : (Iterable<Path>) walk::iterator) {
                    if (!p.toString().endsWith(".class")) continue;
                    ClassReader reader;
                    try (InputStream in = Files.newInputStream(p)) {
                        reader = new ClassReader(in);
                    }
                    String self = reader.getClassName();
                    reader.accept(new ClassVisitor(Opcodes.ASM9) {
                        @Override
                        public MethodVisitor visitMethod(int access, String mname, String mdesc, String sig, String[] ex) {
                            // the accessors themselves may obviously not be checked against themselves
                            if (mname.startsWith(ShimIndex.GETTER_PREFIX) || mname.startsWith(ShimIndex.SETTER_PREFIX)) return null;
                            return new MethodVisitor(Opcodes.ASM9) {
                                @Override
                                public void visitFieldInsn(int opcode, String owner, String fname, String fdesc) {
                                    // the declaring class may set the value its phantom field shows to reflection (Tessellator.instance)
                                    if (opcode == Opcodes.PUTSTATIC && mname.equals("<clinit>") && owner.equals(self)) return;
                                    for (ClassInfo c = classes.get(owner); c != null; c = classes.get(c.superName)) {
                                        if (c.methods.keySet().stream().anyMatch(k -> k.startsWith(ShimIndex.GETTER_PREFIX + fname + "("))) {
                                            out.add(self + "." + mname + " -> " + owner + "." + fname);
                                            return;
                                        }
                                        if (c.hasField(fname, fdesc) && !c.name.equals(owner)) break;
                                    }
                                }
                            };
                        }
                    }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                }
            }
        }
        return out;
    }

    /**
     * The classes below {@code prefix} (an internal-name prefix such as {@code org/kylebeep/legacyconnector/}) in a compiled classes folder, in the
     * shim index's form: for the offline link check, which judges the layer's own classes by their members (see SoftLink1201#layerIndex).
     */
    public static ShimIndex index(Path root, String prefix) throws IOException {
        Map<String, ClassInfo> classes = new HashMap<>();
        if (!Files.isDirectory(root)) return new ShimIndex(classes);
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path p : (Iterable<Path>) walk::iterator) {
                String rel = root.relativize(p).toString().replace('\\', '/');
                if (!rel.startsWith(prefix) || !rel.endsWith(".class")) continue;
                try (InputStream in = Files.newInputStream(p)) {
                    ClassInfo info = read(new ClassReader(in));
                    classes.put(info.name, info);
                }
            }
        }
        return new ShimIndex(classes);
    }

    public static ClassInfo read(ClassReader reader) {
        ClassInfo[] holder = new ClassInfo[1];
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                holder[0] = new ClassInfo(name, superName, interfaces == null ? List.of() : new ArrayList<>(List.of(interfaces)), access);
            }

            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                if ((access & Opcodes.ACC_SYNTHETIC) == 0) holder[0].fields.put(name + ":" + descriptor, access);
                return null;
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                // Bridge methods are kept: legacy code compiled against erased signatures links to them.
                holder[0].methods.put(name + descriptor, access);
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return holder[0];
    }
}
