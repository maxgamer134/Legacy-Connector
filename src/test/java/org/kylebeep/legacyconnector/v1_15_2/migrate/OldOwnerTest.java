package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class OldOwnerTest {
    @Test
    void theOwnerStandsBesideTheGamesKeyAndAModsOwnStays() {
        UUID owner = UUID.randomUUID();
        var tag = new CompoundTag();
        tag.putUUID("Owner", owner);
        EntityMembers1152.oldOwner(tag, owner);
        assertEquals(owner.toString(), tag.getString("OwnerUUID"));
        assertEquals(owner, tag.getUUID("Owner"));

        var own = new CompoundTag();
        own.putString("OwnerUUID", "the mod's");
        EntityMembers1152.oldOwner(own, owner);
        assertEquals("the mod's", own.getString("OwnerUUID"));

        var wild = new CompoundTag();
        EntityMembers1152.oldOwner(wild, null);
        assertFalse(wild.contains("OwnerUUID"));
    }
}
