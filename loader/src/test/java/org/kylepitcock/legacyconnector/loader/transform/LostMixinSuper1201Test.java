package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/** A class mixin whose super class its 1.21.1 target no longer has (Forge's ingredient subclasses are NeoForge records) is dropped, not refused by Mixin. */
class LostMixinSuper1201Test {
    private static ClassNode mixin(String superName) {
        ClassNode node = new ClassNode();
        node.name = "mod/core/mixin/forge/DifferenceIngredientMixin";
        node.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT;
        node.superName = superName;
        return node;
    }

    @Test
    void aRecordTargetLostTheIngredientParent() {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        String target = "net/neoforged/neoforge/common/crafting/DifferenceIngredient";
        assertEquals(target, Mixin1201.lostSuperClass(mixin("legacyconnector/v1_20_1/net/minecraftforge/common/crafting/AbstractIngredient"), List.of(target), h));
        assertEquals("net/minecraft/world/item/crafting/Ingredient",
                Mixin1201.lostSuperClass(mixin("legacyconnector/v1_20_1/net/minecraftforge/common/crafting/AbstractIngredient"), List.of("net/minecraft/world/item/crafting/Ingredient"), h),
                "Forge's trivial ingredient types point at Ingredient itself, which never extended them");
    }

    @Test
    void aParentStillOnTheChainOrAnUnknownChainKeepsTheMixin() {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        assertNull(Mixin1201.lostSuperClass(mixin("net/minecraft/world/entity/LivingEntity"), List.of("net/minecraft/world/entity/player/Player"), h));
        assertNull(Mixin1201.lostSuperClass(mixin("java/lang/Object"), List.of("net/minecraft/world/item/crafting/Ingredient"), h));
        assertNull(Mixin1201.lostSuperClass(mixin("net/minecraft/world/entity/LivingEntity"), List.of("mod/SomeModClass"), h), "a mod target proves nothing");
    }
}
