package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's mob sees 16 blocks far unless it says otherwise, also before it is in a world (a hosted one has it from its type). */
class FollowRange1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static class Plain extends legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature {
        public Plain(legacyconnector.v1_12_2.net.minecraft.world.World world) {
            super(world);
        }
    }

    @Test
    void sixteenBeforeItIsInAWorld() {
        assertEquals(16.0, new Plain(null).getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).getBaseValue());
    }
}
