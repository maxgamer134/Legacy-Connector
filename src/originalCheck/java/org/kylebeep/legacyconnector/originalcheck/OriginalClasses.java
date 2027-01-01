package org.kylebeep.legacyconnector.originalcheck;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.mapping.BetaMappings;
import org.kylebeep.legacyconnector.loader.mapping.McpMappings;
import org.kylebeep.legacyconnector.loader.transform.CoremodHookScan;
import org.kylebeep.legacyconnector.loader.transform.ForgeBinPatches;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/**
 * The classes of an official old client jar under the names the shim uses (obfuscated to SRG to MCP; Beta 1.7.3 by the loader's own table), in a world of their own: a {@code net.minecraft} class
 * comes from that jar or not at all, never from the modern game; libraries (Guava, Gson, ...) are the host's. Everything stays in memory.
 */
final class OriginalClasses extends ClassLoader {
    private final Map<String, byte[]> jar;
    private final Map<String, String> obfuscated = new HashMap<>();
    private final Remapper names;
    private final Path file;
    private final boolean beta;

    /** Forge's own classes (obfuscated names) and the access its files open: class to member to the words; empty for the plain game. */
    private final Map<String, byte[]> forge = new HashMap<>();
    private final Map<String, Map<String, String>> opened = new HashMap<>();

    OriginalClasses(Path clientJar, LegacyVersion version) throws IOException {
        this(clientJar, version, java.util.List.of());
    }

    /** {@code forgeJars}: Forge's universal jar and the launcher's: the game is then the one Forge patched, as mods met it. */
    OriginalClasses(Path clientJar, LegacyVersion version, java.util.List<Path> forgeJars) throws IOException {
        super("original-" + version.id(), OriginalClasses.class.getClassLoader());
        file = clientJar;
        beta = version == LegacyVersion.VB1_7_3;
        if (beta) {
            jar = classesOf(clientJar);
            names = betaNames();
            for (String name : jar.keySet()) obfuscated.put(names.map(name).replace('/', '.'), name);
            return;
        }
        ForgeBinPatches patches = ForgeBinPatches.NONE;
        if (!forgeJars.isEmpty()) {
            Path cache = java.nio.file.Files.createTempDirectory("patches");
            patches = ForgeBinPatches.read(forgeJars.get(0), cache.resolve("patches"));
            if (patches.isEmpty()) throw new IOException("no patches of Forge in " + forgeJars.get(0).getFileName());
        }
        CoremodHookScan.OldClasses old = CoremodHookScan.oldClasses(clientJar, version.id(), patches);
        McpMappings mcp = McpMappings.forVersion(version);
        Remapper srg = old.srg();
        jar = new HashMap<>(old.classes());
        for (Path p : forgeJars) {
            for (var e : classesOf(p).entrySet()) {
                // Forge's jar also has the inner classes its patches add to the game, under obfuscated names without a package
                if (e.getKey().matches("net/minecraftforge/.*|cpw/mods/.*|net/minecraft/launchwrapper/.*|[a-z]+\\$\\w+")) forge.putIfAbsent(e.getKey(), e.getValue());
            }
            access(p, mcp);
        }
        jar.putAll(forge);
        for (String name : jar.keySet()) obfuscated.put(renamed(srg, name).replace('/', '.'), name);
        // two members of one class may have got the same MCP name: the second keeps its SRG name
        Set<String> kept = new HashSet<>();
        for (Map.Entry<String, byte[]> e : jar.entrySet()) {
            Set<String> taken = new HashSet<>();
            new ClassReader(e.getValue()).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
                    String id = srg.mapFieldName(e.getKey(), name, desc);
                    if (!taken.add(mcp.field(id) + desc)) kept.add(id);
                    return null;
                }

                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                    String id = srg.mapMethodName(e.getKey(), name, desc);
                    if (!taken.add(mcp.method(id) + desc)) kept.add(id);
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        names = new Remapper() {
            @Override
            public String map(String name) {
                return renamed(srg, name);
            }

            @Override
            public String mapFieldName(String owner, String name, String desc) {
                String id = above(owner, c -> srg.mapFieldName(c, name, desc), name);
                return kept.contains(id) ? id : mcp.field(id);
            }

            @Override
            public String mapMethodName(String owner, String name, String desc) {
                String id = above(owner, c -> srg.mapMethodName(c, name, desc), name);
                return kept.contains(id) ? id : mcp.method(id);
            }
        };
    }

    /** An inner class Forge's patch added has no name of its own in the table: it goes with the class around it, as FML's own remapper names it. */
    private static String renamed(Remapper srg, String name) {
        String own = srg.map(name);
        int inner = name.lastIndexOf('$');
        return inner > 0 && (own == null || own.equals(name)) ? renamed(srg, name.substring(0, inner)) + name.substring(inner) : own == null ? name : own;
    }

    /** A member of one of Forge's classes has its name from the class of the game above it that has it too. */
    private String above(String owner, java.util.function.UnaryOperator<String> name, String plain) {
        String found = name.apply(owner);
        byte[] b = found.equals(plain) ? forge.get(owner) : null;
        if (b == null) return found;
        ClassReader r = new ClassReader(b);
        if (r.getSuperName() != null) found = above(r.getSuperName(), name, plain);
        for (String i : r.getInterfaces()) if (found.equals(plain)) found = above(i, name, plain);
        return found;
    }

    /** Forge's access transformer files: {@code public-f net.minecraft.block.Block field_149764_J}. */
    private void access(Path forgeJar, McpMappings mcp) throws IOException {
        try (ZipFile zip = new ZipFile(forgeJar.toFile())) {
            for (var e : java.util.Collections.list(zip.entries())) {
                if (!e.getName().endsWith("_at.cfg")) continue;
                try (var in = zip.getInputStream(e)) {
                    for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                        String[] p = line.replaceFirst("#.*", "").trim().split("\\s+");
                        if (p.length < 2) continue;
                        Map<String, String> row = opened.computeIfAbsent(p[1], k -> new HashMap<>());
                        String member = p.length == 2 ? "" : p[2].startsWith("<init>") ? p[2] : p[2].replaceFirst("\\(.*", p[2].startsWith("*") ? "()" : "");
                        row.put(member, p[0]);
                        row.put(mcp.method(member), p[0]);
                        row.put(mcp.field(member), p[0]);
                    }
                }
            }
        }
    }

    private static Map<String, byte[]> classesOf(Path clientJar) throws IOException {
        Map<String, byte[]> out = new HashMap<>();
        try (ZipFile zip = new ZipFile(clientJar.toFile())) {
            for (var e : java.util.Collections.list(zip.entries())) {
                if (!e.getName().endsWith(".class")) continue;
                try (var in = zip.getInputStream(e)) {
                    out.put(e.getName().substring(0, e.getName().length() - 6), in.readAllBytes());
                }
            }
        }
        return out;
    }

    /** Beta has no SRG names: a member is named by its class and its types, as the loader does it for a mod. */
    private static Remapper betaNames() {
        BetaMappings.Names table = BetaMappings.get().side(BetaMappings.Side.CLIENT);
        return new Remapper() {
            @Override
            public String map(String name) {
                return table.classes.getOrDefault(name, name);
            }

            @Override
            public String mapFieldName(String owner, String name, String desc) {
                String named = table.resolveField(owner, name, desc);
                return named == null ? name : named;
            }

            @Override
            public String mapMethodName(String owner, String name, String desc) {
                String named = table.resolveMethod(owner, name, desc);
                return named == null ? name : named;
            }
        };
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        if (!name.startsWith("net.minecraft.") && !forge.containsKey(name.replace('.', '/'))) return super.loadClass(name, resolve);
        synchronized (getClassLoadingLock(name)) {
            Class<?> c = findLoadedClass(name);
            return c != null ? c : findClass(name);
        }
    }

    /** The recipes are read as files. */
    @Override
    public java.net.URL getResource(String name) {
        if (!name.startsWith("assets/")) return super.getResource(name);
        try (ZipFile zip = new ZipFile(file.toFile())) {
            return zip.getEntry(name) == null ? null : java.net.URI.create("jar:" + file.toAbsolutePath().toUri() + "!/" + name).toURL();
        } catch (IOException e) {
            return null;
        }
    }

    /** The game's own texts and tables come from its jar as well. */
    @Override
    public java.io.InputStream getResourceAsStream(String name) {
        // Beta has them at the root of its jar
        if (!name.startsWith("assets/minecraft/") && !(beta && !name.endsWith(".class"))) return super.getResourceAsStream(name);
        try (ZipFile zip = new ZipFile(file.toFile())) {
            ZipEntry e = zip.getEntry(name);
            if (e == null) return null;
            try (var in = zip.getInputStream(e)) {
                return new java.io.ByteArrayInputStream(in.readAllBytes());
            }
        } catch (IOException e) {
            return null;
        }
    }

    private ClassVisitor opener(ClassVisitor next, String name) {
        Map<String, String> rows = opened.getOrDefault(name, Map.of());
        return new ClassVisitor(Opcodes.ASM9, next) {
            @Override
            public void visit(int version, int access, String n, String signature, String above, String[] interfaces) {
                super.visit(version, Access.open(access, rows.get("")), n, signature, above, interfaces);
            }

            @Override
            public void visitInnerClass(String n, String outer, String inner, int access) {
                super.visitInnerClass(n, outer, inner, Access.open(access, opened.getOrDefault(n.replace('/', '.'), Map.of()).get("")));
            }

            @Override
            public FieldVisitor visitField(int access, String n, String desc, String signature, Object value) {
                return super.visitField(Access.open(access, rows.getOrDefault(n, rows.get("*"))), n, desc, signature, value);
            }

            @Override
            public MethodVisitor visitMethod(int access, String n, String desc, String signature, String[] exceptions) {
                return Access.noEnd(super.visitMethod(Access.open(access, rows.getOrDefault(n.equals("<init>") ? n + desc : n, rows.get("*()"))), n, desc, signature, exceptions));
            }
        };
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        String obf = obfuscated.get(name);
        if (obf == null) throw new ClassNotFoundException(name);
        ClassWriter w = new ClassWriter(0);
        new ClassReader(jar.get(obf)).accept(new ClassRemapper(opened.isEmpty() ? w : opener(w, name), names), 0);
        byte[] b = w.toByteArray();
        return defineClass(name, b, 0, b.length);
    }
}
