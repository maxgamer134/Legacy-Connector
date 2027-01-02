package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * RelicEx overrides FabricItem.getAttributeModifiers(stack, slot) from a mixin of ArmorItem: the marker interface the layer asks the override through goes onto
 * the mixin class, and Mixin adds it to the game class with the method.
 */
class FabricMarkedMixin1201Test {
    @Test
    void aMixinThatAddsTheOverrideIsMarkedLikeAnItemClass() {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V17;
        n.access = Opcodes.ACC_ABSTRACT;
        n.name = "mod/ArmorItemMixin";
        n.superName = "net/minecraft/world/item/Item";
        AnnotationNode mixin = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        mixin.values = List.of("value", List.of(org.objectweb.asm.Type.getObjectType("net/minecraft/world/item/ArmorItem")));
        n.invisibleAnnotations = new java.util.ArrayList<>(List.of(mixin));
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "getAttributeModifiers",
                "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;)Lcom/google/common/collect/Multimap;", null, null);
        m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        n.methods.add(m);
        Mc1201Migration.apply(n, new Mc1201Hierarchy(), Mc1201Tables.forSource("fabric-1.19.2"));
        assertTrue(n.interfaces.stream().anyMatch(i -> i.endsWith("/LegacyFabricAttributeSource")), n.interfaces.toString());
    }
}
