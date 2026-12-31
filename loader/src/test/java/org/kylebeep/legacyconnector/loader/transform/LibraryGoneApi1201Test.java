package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Members Moonlight 1.20.1 (and 1.19.2) had that its 1.21.1 build does not: a mod that used one got a soft-link stand-in, and the constructor of the
 * fuel item threw while the items registered. They reach the layer's copies through the library tables.
 */
class LibraryGoneApi1201Test implements Opcodes {
    private static final String API = "net/mehvahdjukaar/moonlight/api/";
    private static final String MIGRATE = "org/kylebeep/legacyconnector/v1_20_1/migrate/";
    private static final String TRACE_END = "Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/ClipContext$Block;Lnet/minecraft/world/level/ClipContext$Fluid;";

    private static MethodInsnNode migrated(String owner, String name, String desc) {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "use", "()V", null, null);
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, owner, name, desc, false));
        m.instructions.add(new InsnNode(RETURN));
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "test/User";
        c.superName = "java/lang/Object";
        c.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        Mc1201Migration.apply(c, h);
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode call) return call;
        throw new AssertionError("no call left");
    }

    @Test
    void theFuelItemIsTheLayersCopy() {
        assertEquals(MIGRATE + "MoonlightCompat$FuelItem", Mc1201Tables.classOf(API + "item/FuelItem"));
    }

    @Test
    void bothRayTracesGoToTheHelper() {
        for (String desc : new String[] {"(Lnet/minecraft/world/entity/LivingEntity;" + TRACE_END + ")Lnet/minecraft/world/phys/HitResult;",
                "(Lnet/minecraft/world/entity/Entity;" + TRACE_END + "D)Lnet/minecraft/world/phys/HitResult;"}) {
            MethodInsnNode call = migrated(API + "util/Utils", "rayTrace", desc);
            assertEquals(MIGRATE + "MoonlightCompat", call.owner);
            assertEquals(desc, call.desc);
        }
    }

    @Test
    void theModelByResourceLocationGoesToTheHelper() {
        MethodInsnNode call = migrated(API + "platform/ClientHelper", "getModel",
                "(Lnet/minecraft/client/resources/model/ModelManager;Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/resources/model/BakedModel;");
        assertEquals(MIGRATE + "ModelLocationCompat", call.owner);
        assertEquals("getModel", call.name);
    }
}
