package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Casts and type tests against Forge's ICapabilityProvider go through the layer, which answers for the game objects Forge made providers. */
class ProviderCasts1201Test {
    @Test
    void castAndInstanceofOfTheProviderFacadeBecomeLayerCalls() {
        ClassNode c = new ClassNode();
        c.version = Opcodes.V17;
        c.name = "test/Attach";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "(Ljava/lang/Object;)Z", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new TypeInsnNode(Opcodes.CHECKCAST, ForgeApiRewrites1201.PROVIDER));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new TypeInsnNode(Opcodes.INSTANCEOF, ForgeApiRewrites1201.PROVIDER));
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        c.methods.add(m);

        assertEquals(2, ForgeApiRewrites1201.providerCasts(c));
        int asProvider = 0, isProvider = 0;
        for (AbstractInsnNode in : m.instructions) {
            assertFalse(in instanceof TypeInsnNode t && t.desc.equals(ForgeApiRewrites1201.PROVIDER), "type instruction left");
            if (in instanceof MethodInsnNode call && call.owner.equals(ForgeApiRewrites1201.CAPS)) {
                if (call.name.equals("asProvider")) asProvider++;
                if (call.name.equals("isProvider")) isProvider++;
            }
        }
        assertEquals(1, asProvider);
        assertEquals(1, isProvider);
    }

    @Test
    void otherCastsAreLeftAlone() {
        ClassNode c = new ClassNode();
        c.name = "test/Other";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "(Ljava/lang/Object;)V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new TypeInsnNode(Opcodes.CHECKCAST, "java/lang/String"));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        c.methods.add(m);
        assertEquals(0, ForgeApiRewrites1201.providerCasts(c));
    }
}
