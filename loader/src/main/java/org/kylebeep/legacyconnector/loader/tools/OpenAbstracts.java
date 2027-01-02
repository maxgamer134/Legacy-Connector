package org.kylebeep.legacyconnector.loader.tools;

import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.io.IOException;
import java.io.InputStream;
import java.lang.invoke.LambdaMetafactory;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Concrete classes of a translated jar that leave an abstract method of a supertype open: the game's interface changed shape since the jar was built, and the
 * first call is an {@code AbstractMethodError} that no reference check sees. Only methods declared outside the jar are listed (a mod's own abstract methods
 * were already like that in the original).
 */
public final class OpenAbstracts {
    private OpenAbstracts() {
    }

    /**
     * {@code own}: the class files of the jar. {@code others}: the class files of anything else (the game, the layer, libraries) by internal name, null when
     * there is none. A class with a supertype neither side knows is left out (an implementation could come from there). One line per class and method,
     * {@code "mod/Class does not implement owner.name(desc)"}, sorted.
     */
    public static List<String> find(Collection<byte[]> own, Function<String, ClassInfo> others) {
        Map<String, ClassInfo> mine = new HashMap<>();
        for (byte[] b : own) {
            ClassInfo info = read(b);
            mine.put(info.name, info);
        }
        List<String> out = new ArrayList<>();
        for (ClassInfo cls : mine.values()) {
            if ((cls.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE)) != 0) continue;
            Set<ClassInfo> supers = new LinkedHashSet<>();
            ArrayDeque<String> todo = new ArrayDeque<>();
            todo.add(cls.name);
            Set<String> seen = new HashSet<>();
            boolean unknown = false;
            while (!todo.isEmpty()) {
                String name = todo.poll();
                if (!seen.add(name)) continue;
                ClassInfo info = mine.containsKey(name) ? mine.get(name) : others.apply(name);
                if (info == null) {
                    unknown = true;
                    break;
                }
                supers.add(info);
                if (info.superName != null) todo.add(info.superName);
                todo.addAll(info.interfaces);
            }
            if (unknown) continue;
            // an implementation anywhere in the hierarchy counts: which of two the JVM picks is not this check's question
            Set<String> implemented = new HashSet<>();
            for (ClassInfo s : supers) {
                s.methods.forEach((key, access) -> {
                    if ((access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) == 0) implemented.add(key);
                });
            }
            for (ClassInfo s : supers) {
                if (mine.containsKey(s.name)) continue;
                s.methods.forEach((key, access) -> {
                    if ((access & Opcodes.ACC_ABSTRACT) != 0 && implemented.add(key)) {
                        int at = key.indexOf('(');
                        out.add(cls.name + " does not implement " + s.name + "." + key.substring(0, at) + key.substring(at));
                    }
                });
            }
        }
        for (byte[] b : own) lambdas(b, mine, others, out);
        out.sort(null);
        return out;
    }

    /**
     * Lambdas and method references: the class made at run time implements exactly the descriptor the call site names, so an interface of the game whose
     * method changed shape is left open by it just as by a written class.
     */
    private static void lambdas(byte[] bytes, Map<String, ClassInfo> mine, Function<String, ClassInfo> others, List<String> out) {
        ClassReader reader = new ClassReader(bytes);
        String owner = reader.getClassName();
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitInvokeDynamicInsn(String sam, String siteDesc, Handle bsm, Object... args) {
                        if (!"java/lang/invoke/LambdaMetafactory".equals(bsm.getOwner()) || args.length < 3 || !(args[0] instanceof Type type)) return;
                        Type made = Type.getReturnType(siteDesc);
                        if (made.getSort() != Type.OBJECT || mine.containsKey(made.getInternalName())) return;
                        Set<String> implemented = new HashSet<>();
                        implemented.add(sam + type.getDescriptor());
                        if (bsm.getName().equals("altMetafactory") && args[3] instanceof Integer flags) {
                            int at = 4;
                            if ((flags & LambdaMetafactory.FLAG_MARKERS) != 0) at += 1 + (Integer) args[at];
                            if ((flags & LambdaMetafactory.FLAG_BRIDGES) != 0) {
                                for (int i = 1; i <= (Integer) args[at]; i++) implemented.add(sam + ((Type) args[at + i]).getDescriptor());
                            }
                        }
                        Map<String, String> open = new LinkedHashMap<>();   // abstract methods of the interface no default answers, with their declarer
                        Set<String> defaults = new HashSet<>();
                        ArrayDeque<String> todo = new ArrayDeque<>(List.of(made.getInternalName()));
                        Set<String> seen = new HashSet<>();
                        while (!todo.isEmpty()) {
                            ClassInfo info = others.apply(todo.peek());
                            if (!seen.add(todo.poll())) continue;
                            if (info == null) return;
                            if (info.name.equals("java/lang/Object")) continue;
                            info.methods.forEach((key, a) -> {
                                if ((a & Opcodes.ACC_ABSTRACT) != 0) open.putIfAbsent(key, info.name);
                                else if ((a & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) == 0) defaults.add(key);
                            });
                            todo.addAll(info.interfaces);
                        }
                        open.forEach((key, declarer) -> {
                            if (implemented.contains(key) || defaults.contains(key) || OBJECT.contains(key)) return;
                            out.add(owner + " lambda does not implement " + declarer + "." + key);
                        });
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }

    private static final Set<String> OBJECT = Set.of("equals(Ljava/lang/Object;)Z", "hashCode()I", "toString()Ljava/lang/String;");

    /** Class files on a class loader, read once each. */
    public static Function<String, ClassInfo> classpath(ClassLoader loader, Map<String, ClassInfo> known) {
        Map<String, ClassInfo> cache = new HashMap<>();
        return name -> {
            ClassInfo hit = known.get(name);
            if (hit != null) return hit;
            if (cache.containsKey(name)) return cache.get(name);
            ClassInfo info = null;
            try (InputStream in = loader.getResourceAsStream(name + ".class")) {
                if (in != null) info = read(in.readAllBytes());
            } catch (IOException | RuntimeException ignored) {
                // unreadable: unknown
            }
            cache.put(name, info);
            return info;
        };
    }

    static ClassInfo read(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        ClassInfo info = new ClassInfo(reader.getClassName(), reader.getSuperName(), List.of(reader.getInterfaces()), reader.getAccess());
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                info.methods.put(name + desc, access);
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return info;
    }
}
