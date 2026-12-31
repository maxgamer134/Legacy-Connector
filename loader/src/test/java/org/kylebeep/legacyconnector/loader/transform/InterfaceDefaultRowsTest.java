package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** {@code Interface.super.method(...)} in an override: the default's own answer, never the helper that asks the object (whose bridge asks the override). */
class InterfaceDefaultRowsTest {
    private static final String STACK = "Lnet/minecraft/world/item/ItemStack;";
    private static final String POS = "Lnet/minecraft/core/BlockPos;";
    private static final String SHEARS = "net/neoforged/neoforge/common/IShearable";
    private static final String ITEM = "net/neoforged/neoforge/client/extensions/common/IClientItemExtensions";
    private static final String DEFAULTS = "org/kylebeep/legacyconnector/v1_20_1/migrate/InterfaceDefaults";

    /** The static helpers the method calls after its class went from {@code version} to 1.21.1. */
    private static List<String> helpers(String version, String superName, String itf, String owner, String name, String desc) {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V1_8;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = "test/Own";
        n.superName = superName;
        n.interfaces = itf == null ? new ArrayList<>() : new ArrayList<>(List.of(itf));
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, name, desc, null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        int slot = 1;
        for (Type a : Type.getArgumentTypes(desc)) {
            m.instructions.add(new VarInsnNode(a.getOpcode(Opcodes.ILOAD), slot));
            slot += a.getSize();
        }
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, owner, name, desc, owner.equals(itf)));
        m.instructions.add(new InsnNode(Type.getReturnType(desc).getOpcode(Opcodes.IRETURN)));
        m.maxStack = m.maxLocals = slot;
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.forSource(version));
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c && c.getOpcode() == Opcodes.INVOKESTATIC) out.add(c.owner + "." + c.name);
        return out;
    }

    private static void answered(String version, String itf, String name, String desc, String helper) {
        assertEquals(List.of(helper), helpers(version, "java/lang/Object", itf, itf, name, desc), version + " " + name);
    }

    @Test
    void theOldDefaultAnswers() {
        String shear = "(" + STACK + "Lnet/minecraft/world/level/Level;" + POS + ")Z";
        String sheared = "(Lnet/minecraft/world/entity/player/Player;" + STACK + "Lnet/minecraft/world/level/Level;" + POS + "I)Ljava/util/List;";
        for (String version : List.of("1.16.5", "1.18.2", "1.19.2", "1.20.1")) {
            answered(version, SHEARS, "isShearable", shear, DEFAULTS + "1201.isShearable");
            answered(version, SHEARS, "onSheared", sheared, DEFAULTS + "1201.onSheared");
        }
        String reader = "(" + STACK + "Lnet/minecraft/world/level/LevelReader;" + POS + ")Z";
        for (String version : List.of("1.14.4", "1.15.2")) answered(version, SHEARS, "isShearable", reader, DEFAULTS + "1201.isShearableOld");
        for (String version : List.of("1.17.1", "1.18.2")) {
            answered(version, ITEM, "getFont", "(" + STACK + ")Lnet/minecraft/client/gui/Font;", DEFAULTS + "Client1201.font");
            String model = "Lnet/minecraft/client/model/HumanoidModel;";
            answered(version, ITEM, "getArmorModel", "(Lnet/minecraft/world/entity/LivingEntity;" + STACK + "Lnet/minecraft/world/entity/EquipmentSlot;" + model + ")" + model,
                    DEFAULTS + "Client1201.armorModel");
        }
        answered("1.20.1", "net/minecraft/world/level/block/entity/Hopper", "getSuckShape", "()Lnet/minecraft/world/phys/shapes/VoxelShape;", DEFAULTS + "1201.suckShape");
        answered("1.20.1", "net/minecraft/world/item/Equipable", "getEquipSound", "()Lnet/minecraft/sounds/SoundEvent;", DEFAULTS + "1201.equipSound");
    }

    /** A sheep's own onSheared drops the wool: a super call into a class still runs that class's method. */
    @Test
    void aSuperCallIntoAClassIsNoDefault() {
        String sheared = "(Lnet/minecraft/world/entity/player/Player;" + STACK + "Lnet/minecraft/world/level/Level;" + POS + "I)Ljava/util/List;";
        List<String> calls = helpers("1.20.1", "net/minecraft/world/entity/animal/Sheep", null, "net/minecraft/world/entity/animal/Sheep", "onSheared", sheared);
        assertNotEquals(List.of(), calls);
        assertTrue(calls.stream().noneMatch(c -> c.startsWith(DEFAULTS)), calls.toString());
    }
}
