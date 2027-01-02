package org.kylebeep.legacyconnector.loader.tools;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Members a translated 1.20.x jar asks of a stand-in (a class of {@code legacyconnector/v1_20_*}) that neither the stand-in nor a class above it declares with
 * that descriptor: NoSuchMethodError in the game, which the link check of classes does not see. Only what is certain is reported: a class above the stand-in
 * that the shim index does not describe may declare anything.
 */
final class MissingStandInMembers {
    private static final Set<String> OBJECT_METHODS = Set.of("equals(Ljava/lang/Object;)Z", "hashCode()I", "toString()Ljava/lang/String;",
            "getClass()Ljava/lang/Class;", "notify()V", "notifyAll()V", "wait()V", "wait(J)V", "wait(JI)V", "clone()Ljava/lang/Object;", "finalize()V");

    private MissingStandInMembers() {}

    /** One line per missing member, {@code owner.name descriptor}, sorted. */
    static Set<String> of(Path translated, ShimIndex shim) throws IOException {
        var out = new TreeSet<String>();
        try (ZipFile zip = new ZipFile(translated.toFile())) {
            for (ZipEntry entry : java.util.Collections.list(zip.entries())) {
                if (!entry.getName().endsWith(".class") || entry.getName().startsWith("META-INF/")) continue;
                var node = new ClassNode();
                try (InputStream in = zip.getInputStream(entry)) {
                    new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                }
                for (MethodNode m : node.methods) {
                    for (AbstractInsnNode insn : m.instructions) {
                        if (insn instanceof MethodInsnNode c) check(shim, c.owner, c.name, c.desc, false, out);
                        else if (insn instanceof FieldInsnNode f) check(shim, f.owner, f.name, f.desc, true, out);
                        else if (insn instanceof InvokeDynamicInsnNode d) {
                            for (Object a : d.bsmArgs) {
                                if (a instanceof Handle h) check(shim, h.getOwner(), h.getName(), h.getDesc(), h.getTag() <= org.objectweb.asm.Opcodes.H_PUTSTATIC, out);
                            }
                        }
                    }
                }
            }
        }
        return out;
    }

    private static void check(ShimIndex shim, String owner, String name, String desc, boolean field, Set<String> out) {
        if (!owner.startsWith("legacyconnector/v1_20_") || !shim.contains(owner)) return;
        if (!found(shim, owner, name, desc, field, new HashSet<>())) out.add(owner + "." + name + " " + desc);
    }

    static boolean found(ShimIndex shim, String owner, String name, String desc, boolean field, Set<String> seen) {
        if (owner == null || !seen.add(owner)) return false;
        if (owner.equals("java/lang/Object")) return !field && OBJECT_METHODS.contains(name + desc);
        ClassInfo info = shim.get(owner) != null ? shim.get(owner) : shim.parent(owner);
        if (info == null) return true;
        if (field ? info.fields.containsKey(name + ":" + desc) : info.methods.containsKey(name + desc)) return true;
        if (name.equals("<init>")) return false;
        if (found(shim, info.superName, name, desc, field, seen)) return true;
        for (String i : info.interfaces) if (found(shim, i, name, desc, field, seen)) return true;
        return false;
    }
}
