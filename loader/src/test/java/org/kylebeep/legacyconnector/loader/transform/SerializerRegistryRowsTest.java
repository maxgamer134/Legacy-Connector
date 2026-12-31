package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Forge's registry of data serializers is a field of the registry's own type up to 1.18.1 and a supplier from 1.18.2 on: a mod of either kind reads its form. */
class SerializerRegistryRowsTest implements Opcodes {
    private static final String REGISTRIES = "legacyconnector/v1_20_1/net/minecraftforge/registries/ForgeRegistries";
    private static final String REGISTRY = "Llegacyconnector/v1_20_1/net/minecraftforge/registries/IForgeRegistry;";
    private static final String SUPPLIER = "Ljava/util/function/Supplier;";

    private static AbstractInsnNode read(String source, String desc) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "mod/Serializers";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "read", "()Ljava/lang/Object;", null, null);
        m.visitFieldInsn(GETSTATIC, REGISTRIES, "ENTITY_DATA_SERIALIZERS", desc);
        m.visitInsn(ARETURN);
        m.maxStack = 1;
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.loadChain(ForwardStage.chainFrom(source)));
        return m.instructions.getFirst();
    }

    @Test
    void theRegistryItselfUpTo1181() {
        for (String source : new String[] {"1.16.5", "1.18.1"}) {
            MethodInsnNode call = assertInstanceOf(MethodInsnNode.class, read(source, REGISTRY), source);
            assertEquals("org/kylebeep/legacyconnector/v1_19_2/migrate/DataSerializers1192", call.owner);
            assertEquals("registry", call.name);
        }
    }

    @Test
    void aSupplierFrom1182On() {
        for (String source : new String[] {"1.18.2", "1.19.2"}) {
            FieldInsnNode field = assertInstanceOf(FieldInsnNode.class, read(source, SUPPLIER), source);
            assertEquals(SUPPLIER, field.desc);
        }
    }
}
