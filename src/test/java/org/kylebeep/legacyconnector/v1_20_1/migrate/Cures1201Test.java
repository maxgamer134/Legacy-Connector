package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.EffectCure;
import net.neoforged.neoforge.common.EffectCures;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge's curative items as NeoForge's cures. */
class Cures1201Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static Set<EffectCure> filled(Cures1201.Named effect) {
        Set<EffectCure> cures = new HashSet<>();
        Cures1201.fill(effect, cures, null);
        return cures;
    }

    @Test
    void anEffectWithoutCurativeItemsIsNotEndedByMilk() {
        // a totem ended every effect in 1.20.1, so that cure stays
        assertEquals(Set.of(EffectCures.PROTECTED_BY_TOTEM), filled(List::of));
    }

    @Test
    void milkIsTheMilkCureAndAnotherItemItsOwn() {
        Set<EffectCure> cures = filled(() -> List.of(new ItemStack(Items.MILK_BUCKET), new ItemStack(Items.GOLDEN_APPLE)));
        assertEquals(Set.of(EffectCures.PROTECTED_BY_TOTEM, EffectCures.MILK, Cures1201.cure(new ItemStack(Items.GOLDEN_APPLE))), cures);
        assertFalse(cures.contains(Cures1201.cure(new ItemStack(Items.APPLE))));
    }

    @Test
    void itemsAskedTooEarlyLeaveNeoForgesCures() {
        assertEquals(EffectCures.DEFAULT_CURES, filled(() -> {
            throw new NullPointerException("Registry Object not present");
        }));
    }

    @Test
    void anInstanceTakesOtherItems() {
        MobEffectInstance speed = new MobEffectInstance(MobEffects.SPEED, 20);
        ItemStack milk = new ItemStack(Items.MILK_BUCKET), honeycomb = new ItemStack(Items.HONEYCOMB);
        assertTrue(Cures1201.isCurative(speed, milk));
        assertFalse(Cures1201.isCurative(speed, honeycomb));
        Cures1201.set(speed, List.of(honeycomb));
        assertFalse(Cures1201.isCurative(speed, milk));
        assertTrue(Cures1201.isCurative(speed, honeycomb));
        assertTrue(speed.getCures().contains(EffectCures.PROTECTED_BY_TOTEM));
        Cures1201.add(speed, milk);
        assertEquals(Set.of(Items.MILK_BUCKET, Items.HONEYCOMB), new HashSet<>(Cures1201.items(speed).stream().map(ItemStack::getItem).toList()));
        Cures1201.set(speed, List.of());
        assertTrue(Cures1201.items(speed).isEmpty());
    }
}
