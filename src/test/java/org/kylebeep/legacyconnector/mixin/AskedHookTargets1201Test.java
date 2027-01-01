package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** The places where the game is made to ask a mod's own method again: each is there, as often as the mixin expects. */
class AskedHookTargets1201Test {
    /** How many methods {@code type} has with that name and descriptor, or calls of {@code wanted} (owner.name) in the methods named so. */
    private static int count(String type, String method, String desc, String wanted) throws IOException {
        ClassNode node = new ClassNode();
        try (var in = AskedHookTargets1201Test.class.getClassLoader().getResourceAsStream(type + ".class")) {
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG);
        }
        int found = 0;
        for (var m : node.methods) {
            if (!m.name.equals(method) || desc != null && !m.desc.equals(desc)) continue;
            if (wanted == null) found++;
            else for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode c && (c.owner + "." + c.name).equals(wanted)) found++;
        }
        return found;
    }

    private static final String STACK = "Lnet/minecraft/world/item/ItemStack;", LIVING = "Lnet/minecraft/world/entity/LivingEntity;";

    @Test
    void anArmourPiecesMaterialIsAskedInTheseThreePlaces() throws IOException {
        String item = "net/minecraft/world/item/ArmorItem", material = item + ".getMaterial";
        assertEquals(1, count(item, "getEquipSound", "()Lnet/minecraft/core/Holder;", material));
        assertEquals(2, count("net/minecraft/client/renderer/entity/layers/HumanoidArmorLayer", "renderArmorPiece",
                "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;" + LIVING
                        + "Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V", material));
        assertEquals(1, count("net/neoforged/neoforge/common/extensions/IItemExtension", "makesPiglinsNeutral", "(" + STACK + LIVING + ")Z", material));
    }

    @Test
    void theInventoryTicksItsStacksInOnePlace() throws IOException {
        assertEquals(1, count("net/minecraft/world/entity/player/Inventory", "tick", "()V", "net/minecraft/world/item/ItemStack.inventoryTick"));
    }

    @Test
    void theBowTheThrownItemAndTheNameAreWhereTheyWere() throws IOException {
        assertEquals(1, count("net/minecraft/world/item/BowItem", "releaseUsing", "(" + STACK + "Lnet/minecraft/world/level/Level;" + LIVING + "I)V", null));
        assertEquals(1, count("net/minecraft/world/entity/projectile/ThrowableItemProjectile", "setItem", "(" + STACK + ")V", null));
        assertEquals(1, count("net/minecraft/world/level/storage/loot/functions/CopyNameFunction", "run", null, "net/minecraft/world/Nameable.getCustomName"));
    }
}
