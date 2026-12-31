package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Answering1122;

/** What a 1.12.2 mod's mob answers about its speed, its experience and its drops is what the game uses. */
class AnsweringMobs1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** {@code EntityLivingBase.travel} walks at {@code getAIMoveSpeed()}. */
    @Test
    void itWalksAtItsOwnSpeed() throws ReflectiveOperationException {
        var mob = HostedMob1122.of(Answering1122.Own.class);
        var host = HostedMob1122.host(mob);
        host.setSpeed(0.25F);
        assertEquals(0.5F, mob.getAIMoveSpeed(), "once doubled, not again and again");
        assertEquals(0.5F, host.getSpeed());
    }

    /** {@code EntityLivingBase.onDeathUpdate} hands over {@code attackingPlayer}, also when another mob struck last. */
    @Test
    void itsExperienceKnowsTheKiller() throws ReflectiveOperationException {
        var mob = HostedMob1122.of(Answering1122.Own.class);
        var host = HostedMob1122.host(mob);
        assertEquals(0, mob.mcc$experience());
        assertNull(mob.killer);
        host.lastHurtByPlayer = AServerPlayer.of(BlocksLevel.of(Map.of()).withWorldData(), GameType.SURVIVAL);
        assertEquals(7, mob.mcc$experience());
        assertNotNull(mob.killer);
    }

    /** {@code EntityLiving.dropLoot} rolls the table and drops the equipment: a mod's own that does not call it drops only its own. */
    @Test
    void itsOwnDropsReplaceTheTable() throws ReflectiveOperationException {
        var mob = HostedMob1122.of(Answering1122.Own.class);
        var host = HostedMob1122.host(mob);
        assertDoesNotThrow(() -> host.dropFromLootTable(null, true), "the table waits for the mob's dropLoot"); // rolling needs a server, there is none here
        mob.mcc$dropLoot(true, 0, null);
        assertEquals(1, mob.dropped);
        assertEquals(0, mob.equipment);
    }

    @Test
    void withoutATableItDropsItsFewItems() throws ReflectiveOperationException {
        var mob = HostedMob1122.of(Answering1122.Few.class);
        mob.mcc$dropLoot(true, 0, null);
        assertEquals("few equipment ", mob.order);
    }
}
