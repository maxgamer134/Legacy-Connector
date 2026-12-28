package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class EntitySelfTestTest {
    @BeforeAll
    static void boot() throws Exception {
        BlockSelfTestTest.boot();
    }

    /** A damage source of the type that names no entity, as old mods' code gives it. */
    private static DamageSource bare(ResourceKey<DamageType> type) {
        return new DamageSource(Holder.Reference.createStandAlone(new HolderOwner<>() {}, type));
    }

    @Test
    void whatFallsOnAnEntityIsNotTheEntityItself() {
        assertTrue(EntitySelfTest.dealtByAnother(null, bare(DamageTypes.FALLING_BLOCK)));
        assertTrue(EntitySelfTest.dealtByAnother(null, bare(DamageTypes.FALLING_ANVIL)));
    }

    /** These come from the entity's own code or place: an entity that dies of them still counts as removed. */
    @Test
    void ownDamageStillCounts() {
        for (var type : java.util.List.of(DamageTypes.GENERIC, DamageTypes.FALL, DamageTypes.IN_WALL, DamageTypes.IN_FIRE, DamageTypes.FELL_OUT_OF_WORLD, DamageTypes.MAGIC)) {
            assertFalse(EntitySelfTest.dealtByAnother(null, bare(type)), type.toString());
        }
    }

    @Test
    void anEffectOfAnotherModCameFromAnotherSpawn() {
        var cow = Identifier.fromNamespaceAndPath("moda", "cow");
        assertTrue(EntitySelfTest.ofAnotherMod(cow, effect("modb", "infection")));
        assertFalse(EntitySelfTest.ofAnotherMod(cow, effect("moda", "rage")));
        assertFalse(EntitySelfTest.ofAnotherMod(cow, effect("minecraft", "poison")));
        assertFalse(EntitySelfTest.ofAnotherMod(cow, null));
    }

    private static ResourceKey<MobEffect> effect(String mod, String name) {
        return ResourceKey.create(Registries.MOB_EFFECT, Identifier.fromNamespaceAndPath(mod, name));
    }
}
