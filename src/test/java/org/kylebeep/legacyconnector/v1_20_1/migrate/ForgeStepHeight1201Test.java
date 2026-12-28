package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.monster.zombie.Zombie;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** What an entity climbs: its own step, Forge's addition (registered in the game only), a mod's own answer. */
class ForgeStepHeight1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    static class Climber extends Zombie implements ForgeStepHeight1201 {
        float own = -1;

        Climber() {
            super(null, null);
        }

        @Override public AttributeMap getAttributes() { return new AttributeMap(AttributeSupplier.builder().build()); }
        @Override public float maxUpStep() { return 0.6F; }
        @Override public float getStepHeight() { return own < 0 ? ForgeStepHeight1201.super.getStepHeight() : own; }
    }

    @Test
    void theAdditionStartsAtNothing() {
        assertEquals(0.0D, StepHeightAddition1201.create().getDefaultValue());
        assertTrue(StepHeightAddition1201.create().isClientSyncable());
        assertEquals(-512.0D, StepHeightAddition1201.create().sanitizeValue(-1000));
    }

    @Test
    void anEntityWithoutItKeepsItsStep() throws Exception {
        Climber zombie = Allocated.of(Climber.class);
        zombie.own = -1;
        assertEquals(0.6F, EntityCompat.stepHeight(zombie));
        assertEquals(0.6F, ForgeStepHeight1201.climbed(zombie, 0.6F));
    }

    @Test
    void aModsOwnAnswerIsWhatTheEntityClimbs() throws Exception {
        Climber zombie = Allocated.of(Climber.class);
        zombie.own = 1.5F;
        assertEquals(1.5F, ForgeStepHeight1201.climbed(zombie, 0.6F));
        assertEquals(1.9F, ForgeStepHeight1201.climbed(zombie, 1.0F), 1e-6F); // a modern mod's hook raised it by 0.4 there
    }
}
