package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.entity.animal.sniffer.Sniffer;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.zombie.Zombie;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.entity.MobHost1122;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyMobHost;

/** Which state numbers go to the entity although the game has a use of its own for them. */
class EntityStatesTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void whatOnlyOneMobOfTheGameUses() throws ReflectiveOperationException {
        for (Class<? extends net.minecraft.world.entity.Entity> mod : java.util.List.of(LegacyMobHost.class, MobHost1122.class, Zombie.class)) {
            assertTrue(EntityStates.itsOwn(Allocated.of(mod), (byte) 21), mod.getName());
            assertTrue(EntityStates.itsOwn(Allocated.of(mod), (byte) 63), mod.getName());
            assertFalse(EntityStates.itsOwn(Allocated.of(mod), (byte) 3), "every entity hears it anyway");
        }
        assertFalse(EntityStates.itsOwn(Allocated.of(Guardian.class), (byte) 21));
        assertFalse(EntityStates.itsOwn(Allocated.of(ElderGuardian.class), (byte) 21));
        assertFalse(EntityStates.itsOwn(Allocated.of(Sniffer.class), (byte) 63));
    }

    @Test
    void theTotemCameWith111() throws ReflectiveOperationException {
        assertTrue(EntityStates.itsOwn(Allocated.of(LegacyMobHost.class), (byte) 35));
        assertFalse(EntityStates.itsOwn(Allocated.of(MobHost1122.class), (byte) 35));
        assertFalse(EntityStates.itsOwn(Allocated.of(Zombie.class), (byte) 35));
        for (String old : new String[] {"1.8.9", "1.9.4", "1.10.2"}) assertTrue(EntityStates.beforeTotems(old), old);
        for (String since : new String[] {"1.11.2", "1.12.2", ""}) assertFalse(EntityStates.beforeTotems(since), since);
    }
}
