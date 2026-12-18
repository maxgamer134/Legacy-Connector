package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

class ErasedRegistryEntry1182PassTest {
    @Test void erasedSuperclassSignatureBecomesPlainObject() {
        assertEquals("<M::La/I<TM;>;>Ljava/lang/Object;La/J;",
                ErasedRegistryEntry1182Pass.erasedSuperSignature("<M::La/I<TM;>;>Ljava/lang/Object<La/D<*>;>;La/J;"));
        assertEquals("Ljava/lang/Object;", ErasedRegistryEntry1182Pass.erasedSuperSignature("Ljava/lang/Object<La/D;>;"));
        assertNull(ErasedRegistryEntry1182Pass.erasedSuperSignature("Ljava/lang/Object;La/J<La/D;>;"));
        assertNull(ErasedRegistryEntry1182Pass.erasedSuperSignature(null));
    }

    @Test void formerRegistryEntryGetsItsOwnRegistryName() {
        ClassNode node = new ClassNode();
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "a/Data";
        node.superName = "java/lang/Object";
        node.signature = "Ljava/lang/Object<La/Data;>;La/Provider;";
        node.interfaces.add("a/Provider");
        assertTrue(ErasedRegistryEntry1182Pass.apply(node) > 0);
        assertEquals("Ljava/lang/Object;La/Provider;", node.signature);
        MethodNode get = node.methods.stream().filter(m -> m.name.equals("getRegistryName")).findFirst().orElseThrow();
        assertEquals("()Lnet/minecraft/resources/ResourceLocation;", get.desc);
        assertTrue(get.instructions.get(1) instanceof MethodInsnNode call && call.owner.equals(ErasedRegistryEntry1182Pass.NAMES));
    }

    @Test void instanceofObjectAsksTheRegistries() {
        ClassNode node = new ClassNode();
        node.name = "a/User";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "test", "(Ljava/lang/Object;)Z", null, null);
        InsnList in = m.instructions;
        in.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        in.add(new TypeInsnNode(Opcodes.INSTANCEOF, "java/lang/Object"));
        in.add(new InsnNode(Opcodes.IRETURN));
        node.methods.add(m);
        assertEquals(1, ErasedRegistryEntry1182Pass.apply(node));
        assertTrue(m.instructions.get(1) instanceof MethodInsnNode call && call.name.equals("isRegistryEntry"));
        assertTrue(node.methods.stream().noneMatch(x -> x.name.equals("getRegistryName")));
    }
}
