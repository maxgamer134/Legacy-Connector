package org.kylebeep.legacyconnector.fabric.v1_20_1;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;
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
        try {
            transform.accept(node);
        } catch (RuntimeException | LinkageError | AssertionError e) {
            restore(node, before);
            LoggerFactory.getLogger("LegacyConnector/Fabric").warn("A mod's edit of {} does not fit this version and was undone; what it changed there does "
                    + "not work ({}: {})", node.name, transform.getClass().getName(), e.toString());
        }
    }

    /** The methods and fields as they were, in the same objects: Mixin is working on the node. */
    static void restore(ClassNode node, ClassNode before) {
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
            now.instructions = old.instructions;
            now.tryCatchBlocks = old.tryCatchBlocks;
            now.localVariables = old.localVariables;
            now.maxStack = old.maxStack;
            now.maxLocals = old.maxLocals;
        }
        Set<String> fields = new HashSet<>();
        for (FieldNode old : before.fields) fields.add(old.name + old.desc);
        node.fields.removeIf(f -> !fields.contains(f.name + f.desc));
    }
}
