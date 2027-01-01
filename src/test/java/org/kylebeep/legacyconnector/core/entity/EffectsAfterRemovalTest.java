package org.kylebeep.legacyconnector.core.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

class EffectsAfterRemovalTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    private static final class Counting extends MobEffect {
        int told;

        Counting() {
            super(MobEffectCategory.NEUTRAL, 0);
        }

        @Override
        public void onMobRemoved(LivingEntity mob, int amplifier, Entity.RemovalReason reason) {
            told++;
        }
    }

    /** setDead and then isDead = true, or removeEntity after setDead: old mods do both. */
    @Test
    void anEffectIsToldOnceThatItsMobIsGone() throws Exception {
        var zombie = new Zombie(EntityType.ZOMBIE, BlocksLevel.of(Map.of()).withWorldData().withServer());
        var effect = new Counting();
        var held = new MobEffectInstance(Holder.direct(effect), 400, 2);
        zombie.getActiveEffectsMap().put(held.getEffect(), held);
        EffectsAfterRemoval.discard(zombie);
        assertTrue(zombie.isRemoved());
        assertEquals(1, effect.told);
        EffectsAfterRemoval.discard(zombie);
        assertEquals(1, effect.told);
        assertSame(held, zombie.getActiveEffectsMap().get(held.getEffect()), "and the mob keeps it");
    }
}
