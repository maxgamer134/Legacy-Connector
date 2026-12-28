package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

/** Legacy achievements are statistics: earned ones survive the player's death (1.7.10 to 1.12.2 kept them in the stats file). */
class AchievementRecordTest {
    /** What the game keeps of a player's persistent data when the player respawns (ServerPlayer.restoreFrom copies this sub-tag). */
    private static CompoundTag respawn(CompoundTag before) {
        CompoundTag after = new CompoundTag();
        if (before.contains(Achievements1710.PERSISTED_TAG)) {
            after.put(Achievements1710.PERSISTED_TAG, before.getCompoundOrEmpty(Achievements1710.PERSISTED_TAG).copy());
        }
        return after;
    }

    @Test
    void anEarnedAchievementSurvivesDeathAndRespawn() {
        CompoundTag data = new CompoundTag();
        Achievements1710.record(data, "achievement.mod.first");
        CompoundTag afterDeath = respawn(data);
        assertTrue(Achievements1710.recorded(afterDeath, "achievement.mod.first"));
        assertFalse(Achievements1710.recorded(afterDeath, "achievement.mod.other"));
    }

    @Test
    void aRecordFromBeforeTheFixMovesUnderThePersistedTagAndSurvivesDeath() {
        CompoundTag data = new CompoundTag();
        ListTag old = new ListTag();
        old.add(StringTag.valueOf("achievement.mod.old"));
        data.put(Achievements1710.RECORD_TAG, old);
        Achievements1710.record(data, "achievement.mod.new");
        assertFalse(data.contains(Achievements1710.RECORD_TAG), "the top-level key is moved, not kept");
        CompoundTag afterDeath = respawn(data);
        assertTrue(Achievements1710.recorded(afterDeath, "achievement.mod.old"));
        assertTrue(Achievements1710.recorded(afterDeath, "achievement.mod.new"));
    }

    @Test
    void recordingTwiceKeepsOneEntry() {
        CompoundTag data = new CompoundTag();
        Achievements1710.record(data, "achievement.mod.first");
        Achievements1710.record(data, "achievement.mod.first");
        assertEquals(1, Achievements1710.records(data).size());
    }
}
