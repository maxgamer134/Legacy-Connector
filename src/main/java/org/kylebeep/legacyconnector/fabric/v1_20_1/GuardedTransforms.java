package org.kylebeep.legacyconnector.fabric.v1_20_1;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.util.Textifier;
import org.objectweb.asm.util.TraceMethodVisitor;
import org.slf4j.LoggerFactory;

/**
 * A class transformation a Fabric mod hands to Fabric-ASM was written for its release's bytecode: on 1.21.1 it can miss the instruction it looks for and
 * throw, and the library runs it while Mixin applies to the class, so the class does not load and with it every mod that touches it (porting_lib's edit
 * of Player.attack took Create out). The layer wraps each one: one that throws is undone, and the class stays as it was. What the edit gave is lost.
 */
public final class GuardedTransforms {
    private GuardedTransforms() {}

    public static Consumer<ClassNode> guard(Consumer<ClassNode> transform) {
        return node -> apply(transform, node);
    }

    private static void apply(Consumer<ClassNode> transform, ClassNode node) {
        ClassNode before = new ClassNode();
        node.accept(before);
        Map<MethodNode, AbstractInsnNode[]> insns = new IdentityHashMap<>();
        for (MethodNode m : node.methods) insns.put(m, m.instructions.toArray());
        try {
            transform.accept(node);
        } catch (RuntimeException | LinkageError | AssertionError e) {
            restore(node, before, insns);
            LoggerFactory.getLogger("LegacyConnector/Fabric").warn("A mod's edit of {} does not fit this version and was undone; what it changed there does "
                    + "not work ({}: {})", node.name, transform.getClass().getName(), e.toString());
        }
    }

    /**
     * The methods and fields as they were, in the same objects: Mixin is working on the node and holds on to a method's instruction list (and places in it),
     * so a list replaced here took everything Mixin added to it later (the field initializers and hooks of {@code Player}'s constructor).
     */
    private static void restore(ClassNode node, ClassNode before, Map<MethodNode, AbstractInsnNode[]> insns) {
        node.access = before.access;
        node.superName = before.superName;
        node.interfaces = before.interfaces;
        Set<String> methods = new HashSet<>();
        for (MethodNode old : before.methods) methods.add(old.name + old.desc);
        node.methods.removeIf(m -> !methods.contains(m.name + m.desc));
        for (MethodNode old : before.methods) {
            MethodNode now = node.methods.stream().filter(m -> m.name.equals(old.name) && m.desc.equals(old.desc)).findFirst().orElse(null);
            if (now == null) {
                node.methods.add(old);
                continue;
            }
            now.access = old.access;
            now.maxStack = old.maxStack;
            now.maxLocals = old.maxLocals;
            AbstractInsnNode[] original = insns.get(now);
            if (original != null && text(original).equals(text(old.instructions.toArray()))) {
                // its own instructions, put back where the edit moved or added some; the copy's try blocks would name the copy's labels
                if (!Arrays.equals(original, now.instructions.toArray())) {
                    for (AbstractInsnNode in : now.instructions.toArray()) now.instructions.remove(in);
                    for (AbstractInsnNode in : original) now.instructions.add(in);
                }
                continue;
            }
            for (AbstractInsnNode in : now.instructions.toArray()) now.instructions.remove(in);
            now.instructions.add(old.instructions);
            now.tryCatchBlocks.clear();
            now.tryCatchBlocks.addAll(old.tryCatchBlocks);
            now.localVariables = old.localVariables;
        }
        Set<String> fields = new HashSet<>();
        for (FieldNode old : before.fields) fields.add(old.name + old.desc);
        node.fields.removeIf(f -> !fields.contains(f.name + f.desc));
    }

    /** The instructions as text, to see whether the edit changed one in place. */
    private static String text(AbstractInsnNode[] instructions) {
        Textifier printer = new Textifier();
        TraceMethodVisitor trace = new TraceMethodVisitor(printer);
        for (AbstractInsnNode in : instructions) in.accept(trace);
        StringWriter out = new StringWriter();
        printer.print(new PrintWriter(out));
        return out.toString();
    }
}
