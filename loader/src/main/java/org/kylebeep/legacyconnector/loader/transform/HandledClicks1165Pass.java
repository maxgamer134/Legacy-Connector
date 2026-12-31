package org.kylebeep.legacyconnector.loader.transform;

import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forge 36 (1.16.5) and older posted {@code MouseClickedEvent.Post} and {@code MouseReleasedEvent.Post} only when neither the {@code Pre} event nor the
 * screen had handled the click. The later event always comes and says so ({@code wasClickHandled}): a method that takes one of them returns at once for a
 * handled click. Not only annotated methods: a listener may be a lambda or a method reference. Runs after the class renames.
 */
final class HandledClicks1165Pass {
    private static final String SCREEN = "net/neoforged/neoforge/client/event/ScreenEvent";
    private static final String HELPER = "org/kylebeep/legacyconnector/v1_16_5/client/ClientEvents1165";
    private static final Set<String> EVENTS = Set.of(SCREEN, SCREEN + "$MouseButtonPressed", SCREEN + "$MouseButtonPressed$Post",
            SCREEN + "$MouseButtonReleased", SCREEN + "$MouseButtonReleased$Post");

    private HandledClicks1165Pass() {}

    static int apply(ClassNode node) {
        int changed = 0;
        for (MethodNode method : node.methods) {
            if (method.name.startsWith("<") || !method.desc.endsWith(")V") || method.instructions.size() == 0) continue;
            int slot = (method.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
            for (Type argument : Type.getArgumentTypes(method.desc)) {
                if (argument.getSort() == Type.OBJECT && EVENTS.contains(argument.getInternalName())) {
                    guard(method, slot);
                    changed++;
                    break;
                }
                slot += argument.getSize();
            }
        }
        return changed;
    }

    private static void guard(MethodNode method, int slot) {
        LabelNode start = new LabelNode();
        InsnList guard = new InsnList();
        guard.add(new VarInsnNode(Opcodes.ALOAD, slot));
        guard.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "clickHandled", "(Ljava/lang/Object;)Z", false));
        guard.add(new JumpInsnNode(Opcodes.IFEQ, start));
        guard.add(new InsnNode(Opcodes.RETURN));
        guard.add(start);
        guard.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        guard.add(new InsnNode(Opcodes.NOP)); // the method's first instruction may have a frame of its own
        method.instructions.insert(guard);
        method.maxStack = Math.max(method.maxStack, 1);
    }
}
