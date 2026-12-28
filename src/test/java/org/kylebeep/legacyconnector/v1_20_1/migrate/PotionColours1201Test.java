package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** 1.20.1's {@code PotionUtils.getColor} bodies (read from its bytecode): the constants, the weights and the returns mods hook by number. */
class PotionColours1201Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void theColoursAreTheOldOnes() {
        assertEquals(3694022, LegacyPotionUtils.getColor(List.<MobEffectInstance>of()));
        assertEquals(MobEffects.INSTANT_HEALTH.value().getColor(), LegacyPotionUtils.getColor(List.of(new MobEffectInstance(MobEffects.INSTANT_HEALTH, 1, 3))));
        assertEquals(0, LegacyPotionUtils.getColor(List.of(new MobEffectInstance(MobEffects.INSTANT_HEALTH, 1, 0, false, false))), "only effects nobody sees");
        assertEquals(16253176, LegacyPotionUtils.getColor(new ItemStack(Items.POTION)), "no potion");
        assertEquals(3694022, LegacyPotionUtils.getColor(PotionContents.createItemStack(Items.POTION, Potions.WATER)));
    }

    /** A mod changes the first return of the effects' colour: only no effects at all may come to it. */
    @Test
    void theFirstReturnIsTheOneWithoutEffectsAndAStackAsksTheEffects() throws java.io.IOException {
        ClassNode n = new ClassNode();
        try (var in = LegacyPotionUtils.class.getResourceAsStream("LegacyPotionUtils.class")) {
            new ClassReader(in).accept(n, 0);
        }
        MethodNode effects = method(n, "(Ljava/util/Collection;)I"), stack = method(n, "(Lnet/minecraft/world/item/ItemStack;)I");
        int empty = -1, first = -1, i = 0;
        for (AbstractInsnNode x : effects.instructions) {
            if (empty < 0 && x instanceof MethodInsnNode m && m.name.equals("isEmpty")) empty = i;
            if (first < 0 && x.getOpcode() == Opcodes.IRETURN) first = i;
            if (x instanceof MethodInsnNode m && m.name.equals("iterator")) assertEquals(true, first > empty && empty >= 0);
            i++;
        }
        boolean asks = false;
        for (AbstractInsnNode x : stack.instructions) asks |= x instanceof MethodInsnNode m && m.name.equals("getColor") && m.desc.equals(effects.desc);
        assertEquals(true, asks);
    }

    private static MethodNode method(ClassNode n, String desc) {
        return n.methods.stream().filter(m -> m.name.equals("getColor") && m.desc.equals(desc)).findFirst().orElseThrow();
    }
}
