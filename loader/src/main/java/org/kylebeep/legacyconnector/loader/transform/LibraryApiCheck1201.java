package org.kylebeep.legacyconnector.loader.transform;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Offline link check of a mod jar's (1.20.1 or an older version of its pipeline) references into one library against the installed NATIVE 1.21.1 build, before translation: a reference is
 * unresolved when the class is gone (after the {@code mc-classes}/{@code lib-classes} renames of the jar's own version) or the method is not declared on the class or a native supertype
 * (unless a table row handles it: call, member rename). Fields and descriptors that name Forge classes (renamed later) are not judged, so the answer errs
 * towards "resolved". Used by {@code SideBySidePlanner} to decide that a code-only library runs as its own 1.20.1 copy.
 */
public final class LibraryApiCheck1201 {
    private LibraryApiCheck1201() {}

    private static final int CAP = 40;

    /**
     * @param source the Minecraft version the jar was made for: its tables hold the bridges of that version's library API, and up to 1.16.5 its names are MCP's
     * @param owner  picks the references to judge (the library's classes, under the library's own names)
     * @return up to 40 descriptions ({@code class a/B}, {@code method a/B.m(desc)}) of references into those classes that the native build does not have
     */
    public static Set<String> unresolved(Path jar, String source, Predicate<String> owner) {
        Set<String> out = new TreeSet<>();
        Mc1201Tables t = Mc1201Tables.forSource(source);
        Mcp1165Names names = Mcp1165Names.of(source);
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements() && out.size() < CAP; ) {
                var e = en.nextElement();
                if (!e.getName().endsWith(".class") || e.getName().startsWith("META-INF/")) continue;
                byte[] bytes = zip.getInputStream(e).readAllBytes();
                try {
                    if (names != null) bytes = names.renameClass(bytes);
                    new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                        @Override
                        public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                            return new MethodVisitor(Opcodes.ASM9) {
                                @Override
                                public void visitMethodInsn(int op, String o, String n, String d, boolean itf) {
                                    judge(t, owner, o, n, d, out);
                                }

                                @Override
                                public void visitTypeInsn(int op, String type) {
                                    judge(t, owner, type, null, null, out);
                                }

                                @Override
                                public void visitFieldInsn(int op, String o, String n, String d) {
                                    judge(t, owner, o, null, null, out);
                                }
                            };
                        }
                    }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                } catch (RuntimeException ignored) {
                    // an unparsable class is the translator's to report
                }
            }
        } catch (IOException ignored) {
            // unreadable jar: FML reports it
        }
        return out;
    }

    private static void judge(Mc1201Tables t, Predicate<String> ownerFilter, String owner, String name, String desc, Set<String> out) {
        if (owner == null || owner.startsWith("[") || out.size() >= CAP || !ownerFilter.test(owner)) return;
        String cls = t.classes.getOrDefault(owner, owner);
        if (cls.startsWith("org/kylebeep/legacyconnector/")) return; // a row names a class of the layer for it
        NativeClasses1201.Info info = NativeClasses1201.info(cls);
        if (info == null) {
            if (Boolean.FALSE.equals(NativeClasses1201.presence(cls))) out.add("class " + owner);
            return; // inside a nested jar: members are not read
        }
        if (name == null || desc == null || desc.contains("net/minecraftforge/")) return;
        if (hasRow(t, owner, name)) return;
        String newName = t.renamedMember(owner, name, desc);
        String newDesc = renameDesc(t, desc);
        if (declared(cls, newName + newDesc, 0)) return;
        out.add("method " + owner + "." + name + desc);
    }

    private static boolean hasRow(Mc1201Tables t, String owner, String name) {
        String prefix = owner + "." + name + "(";
        for (String k : t.calls.keySet()) if (k.startsWith(prefix)) return true;
        return false;
    }

    /**
     * True when the class or a supertype declares the method, or when a supertype is unknown (a Minecraft class): nothing is proven missing then. A JDK
     * supertype ({@code Object}, {@code Enum}, {@code Record}, a collection interface...) is asked through reflection: {@code ordinal()} on a library enum or
     * {@code hashCode()} on a library interface resolves there.
     */
    public static boolean declared(String cls, String methodWithDesc, int depth) {
        NativeClasses1201.Info info = NativeClasses1201.info(cls);
        if (info == null) return true;
        if (info.methods().contains(methodWithDesc)) return true;
        if (depth > 8) return true;
        for (String s : info.supers()) {
            if (s.startsWith("java/") || s.startsWith("javax/")) {
                if (jdkDeclares(s, methodWithDesc)) return true;
                continue;
            }
            if (declared(s, methodWithDesc, depth + 1)) return true;
        }
        return false;
    }

    /** Whether a JDK class (or its supertypes) has the method; true when the class cannot be read (nothing proven missing). */
    static boolean jdkDeclares(String cls, String methodWithDesc) {
        Class<?> c;
        try {
            c = Class.forName(cls.replace('/', '.'), false, ClassLoader.getPlatformClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return true;
        }
        for (java.lang.reflect.Method m : c.getMethods()) if ((m.getName() + org.objectweb.asm.Type.getMethodDescriptor(m)).equals(methodWithDesc)) return true;
        for (Class<?> k = c; k != null; k = k.getSuperclass()) { // protected members (Object.clone, Enum.finalize...)
            for (java.lang.reflect.Method m : k.getDeclaredMethods()) {
                if (!java.lang.reflect.Modifier.isPrivate(m.getModifiers()) && (m.getName() + org.objectweb.asm.Type.getMethodDescriptor(m)).equals(methodWithDesc)) return true;
            }
        }
        // an interface inherits Object's public methods without declaring them
        return c.isInterface() && !"java/lang/Object".equals(cls) && jdkDeclares("java/lang/Object", methodWithDesc);
    }

    private static String renameDesc(Mc1201Tables t, String desc) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < desc.length()) {
            char c = desc.charAt(i);
            if (c == 'L') {
                int semi = desc.indexOf(';', i);
                String n = desc.substring(i + 1, semi);
                sb.append('L').append(t.classes.getOrDefault(n, n)).append(';');
                i = semi + 1;
            } else {
                sb.append(c);
                i++;
            }
        }
        return sb.toString();
    }

    /** Whether the jars of this Minecraft version are written with MCP's names of the game's classes (Forge up to 1.16.5). */
    public static boolean hasOldNames(String source) {
        return Mcp1165Names.of(source) != null;
    }
}
