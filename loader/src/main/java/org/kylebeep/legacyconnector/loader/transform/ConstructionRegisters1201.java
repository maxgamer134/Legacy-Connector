package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A main class attaches its registers one after another ({@code ModItems.REGISTRY.register(bus)}, or {@code ModItems.register(bus)}). One whose class needs
 * something that is absent (an entity class of a library that is not installed) ended the constructor there: everything after it stayed unregistered while the
 * blocks and items before it were in the game and crashed it when they asked for a particle or an effect. Here each attach is contained on its own, and the
 * failure is still counted against the mod. No branch is added: the field read or the call goes behind a lambda.
 */
final class ConstructionRegisters1201 {
    private static final String API = "legacyconnector/v1_20_1/ForgeApi1201";
    private static final String BUS = "Lnet/neoforged/bus/api/IEventBus;";
    private static final String MOD = "Lnet/neoforged/fml/common/Mod;";
    private static final Handle LAMBDA = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;"
            + "Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);

    private ConstructionRegisters1201() {}

    /** @param jarClasses internal names of the jar's own classes; returns the number of attaches contained */
    static int apply(ClassNode node, Set<String> jarClasses) {
        if (node.visibleAnnotations == null || node.visibleAnnotations.stream().noneMatch(a -> a.desc.equals(MOD))) return 0;
        int done = 0;
        List<MethodNode> added = new ArrayList<>();
        for (MethodNode m : node.methods) {
            if (!m.name.equals("<init>")) continue;
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESTATIC) continue;
                AbstractInsnNode bus = real(call.getPrevious());
                if (call.owner.equals(API) && (call.name.equals("registerOnce") || call.name.equals("skipIsolatedRegister"))) {
                    // REGISTRY.register(bus), already a helper call: [GETSTATIC X.REGISTRY, ALOAD bus, INVOKESTATIC helper(register, bus)]
                    if (bus.getOpcode() != Opcodes.ALOAD || !(real(bus.getPrevious()) instanceof FieldInsnNode get) || get.getOpcode() != Opcodes.GETSTATIC
                            || get.owner.equals(node.name)) continue;
                    String name = "lc$register$" + added.size();
                    MethodNode read = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, name, "()Ljava/lang/Object;", null, null);
                    read.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, get.owner, get.name, get.desc));
                    read.instructions.add(new InsnNode(Opcodes.ARETURN));
                    read.maxStack = 1;
                    added.add(read);
                    m.instructions.set(get, new InvokeDynamicInsnNode("get", "()Ljava/util/function/Supplier;", LAMBDA, Type.getType("()Ljava/lang/Object;"),
                            new Handle(Opcodes.H_INVOKESTATIC, node.name, name, "()Ljava/lang/Object;", (node.access & Opcodes.ACC_INTERFACE) != 0),
                            Type.getType("()Ljava/lang/Object;")));
                    m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, API, call.name + "Contained",
                            "(Ljava/util/function/Supplier;" + BUS + ")V", false));
                    done++;
                } else if (call.desc.equals("(" + BUS + ")V") && jarClasses.contains(call.owner) && !call.owner.equals(node.name)) {
                    // ModItems.register(bus): the call itself goes behind the lambda
                    InsnList to = new InsnList();
                    to.add(new InvokeDynamicInsnNode("accept", "()Ljava/util/function/Consumer;", LAMBDA, Type.getType("(Ljava/lang/Object;)V"),
                            new Handle(Opcodes.H_INVOKESTATIC, call.owner, call.name, call.desc, call.itf), Type.getType("(" + BUS + ")V")));
                    to.add(new MethodInsnNode(Opcodes.INVOKESTATIC, API, "registerCallContained", "(" + BUS + "Ljava/util/function/Consumer;)V", false));
                    m.instructions.insertBefore(call, to);
                    m.instructions.remove(call);
                    // the lambda is one more value on the stack
                    m.maxStack++;
                    done++;
                }
            }
        }
        node.methods.addAll(added);
        return done;
    }

    private static AbstractInsnNode real(AbstractInsnNode in) {
        while (in != null && in.getOpcode() < 0) in = in.getPrevious();
        return in;
    }
}
