package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.LostDefaults1122;

/** The modern game's question of who is on a mob's side reaches a 1.12.2 mod's {@code isOnSameTeam}. */
class LostAllies1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    @Test
    void theModsAnswerCounts() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var mob = HostedMob1122.in(LostDefaults1122.Friend.class, level);
        var friend = HostedMob1122.in(LostDefaults1122.Silent.class, level);
        var stranger = HostedMob1122.in(LostDefaults1122.Silent.class, level);
        mob.friend = friend;
        assertTrue(HostedMob1122.host(mob).isAlliedTo(HostedMob1122.host(friend)));
        assertFalse(HostedMob1122.host(mob).isAlliedTo(HostedMob1122.host(stranger)));
    }

    /** Every host class of an entity asks, not only the mob's. */
    @Test
    void theOtherHostsAskToo() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var mob = HostedMob1122.in(LostDefaults1122.Friend.class, level);
        var friend = HostedMob1122.in(LostDefaults1122.Silent.class, level);
        mob.friend = friend;
        for (Class<? extends net.minecraft.world.entity.Entity> type : List.of(EntityHost1122.class, ItemHost1122.class, ProjectileHost1122.class)) {
            var host = Allocated.of(type);
            Allocated.set(host, type, "legacy", mob);
            assertTrue(host.isAlliedTo(HostedMob1122.host(friend)), type.getSimpleName());
        }
    }

    @Test
    void aCallOfSuperEndsAtTheModernAnswer() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var mob = HostedMob1122.in(LostDefaults1122.Deferring.class, level);
        var other = HostedMob1122.in(LostDefaults1122.Silent.class, level);
        assertFalse(HostedMob1122.host(mob).isAlliedTo(HostedMob1122.host(other)));
        assertEquals(1, mob.calls, "asked once, not round and round");
    }

    /** A mod's own code asks its mob: the override runs once, its super is the team's answer. */
    @Test
    void anOverrideAskedByOldCodeRunsOnce() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var mob = HostedMob1122.in(LostDefaults1122.Contrary.class, level);
        var other = HostedMob1122.in(LostDefaults1122.Silent.class, level);
        assertTrue(mob.isOnSameTeam(other), "no team, turned round once");
        assertEquals(1, mob.calls);
        assertTrue(HostedMob1122.host(mob).isAlliedTo(HostedMob1122.host(other)), "the same for the modern game");
        assertEquals(2, mob.calls);
        // and nothing stays behind: the next question asks the class again, from either side
        assertTrue(mob.isOnSameTeam(other));
        assertTrue(HostedMob1122.host(mob).isAlliedTo(HostedMob1122.host(other)));
        assertEquals(4, mob.calls);
    }

    /** A mob without an answer of its own, and one asked about a mob that has one. */
    @Test
    void theOldDefaultIsTheTeamsAnswer() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var silent = HostedMob1122.in(LostDefaults1122.Silent.class, level);
        var contrary = HostedMob1122.in(LostDefaults1122.Contrary.class, level);
        assertFalse(silent.isOnSameTeam(contrary));
        assertEquals(0, contrary.calls);
        assertTrue(HostedMob1122.host(contrary).isAlliedTo(HostedMob1122.host(silent)));
        assertEquals(1, contrary.calls);
    }

    @Test
    void aClassWithoutAnOverrideIsNotAsked() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var mob = HostedMob1122.in(LostDefaults1122.Silent.class, level);
        var other = HostedMob1122.in(LostDefaults1122.Silent.class, level);
        assertNull(HostForwards1122.allied(mob, HostedMob1122.host(other)));
    }
}
