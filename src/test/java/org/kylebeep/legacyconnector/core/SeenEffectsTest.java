package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A player who starts to see a mob is told its effects, as up to 1.19.4 ({@link SeenEffects}). */
class SeenEffectsTest {
    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    @Test
    void everyActiveEffectOfAMobIsSentWithItsStrengthAndTime() throws ReflectiveOperationException {
        var pig = new Pig(EntityType.PIG, BlocksLevel.of(Map.of()));
        assertEquals(List.of(), SeenEffects.packets(pig), "a mob without effects sends nothing");
        pig.getActiveEffectsMap().put(MobEffects.POISON, new MobEffectInstance(MobEffects.POISON, 200, 1, true, false));
        pig.getActiveEffectsMap().put(MobEffects.MOVEMENT_SPEED, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40));
        var sent = SeenEffects.packets(pig);
        assertEquals(2, sent.size());
        var poison = sent.stream().filter(p -> p.getEffect().equals(MobEffects.POISON)).findFirst().orElseThrow();
        assertEquals(pig.getId(), poison.getEntityId());
        assertEquals(200, poison.getEffectDurationTicks());
        assertEquals(1, poison.getEffectAmplifier());
        assertTrue(poison.isEffectAmbient());
        assertFalse(poison.isEffectVisible());
    }

    @Test
    void whatIsNotAliveHasNoEffects() throws ReflectiveOperationException {
        assertEquals(List.of(), SeenEffects.packets(Allocated.of(ItemEntity.class)));
    }

    @Test
    void onlyVersionsThatSentThemAskForThem() {
        for (String v : List.of("1.2.5", "1.4.7", "1.6.4", "1.7.10", "1.8.9", "1.12.2", "1.13.2", "1.16.5", "1.19.2", "1.19.4")) assertTrue(SeenEffects.sentBy(v), v);
        for (String v : new String[] {"1.20.1", "1.20", "b1.7.3", "", null}) assertFalse(SeenEffects.sentBy(v), String.valueOf(v));
    }
}
