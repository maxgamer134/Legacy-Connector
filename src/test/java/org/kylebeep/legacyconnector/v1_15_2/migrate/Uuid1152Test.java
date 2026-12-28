package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** UUIDs in a compound as 1.15.2's {@code CompoundTag} kept them: two longs, {@code <key>Most} and {@code <key>Least}. */
class Uuid1152Test {
    private static final UUID ID = new UUID(0x0123456789abcdefL, 0xfedcba9876543210L);

    @Test
    void theKeyItselfStaysFree() {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "mod:locker");
        Misc1152.putUUID(tag, "id", ID);
        assertEquals("mod:locker", tag.getStringOr("id", ""), "a block entity's own id next to a mod's UUID named id");
        assertEquals(ID.getMostSignificantBits(), tag.getLongOr("idMost", 0L));
        assertEquals(ID.getLeastSignificantBits(), tag.getLongOr("idLeast", 0L));
        assertTrue(Misc1152.hasUUID(tag, "id"));
        assertEquals(ID, Misc1152.getUUID(tag, "id"));
        LevelMembers1152.removeUuid(tag, "id");
        assertFalse(Misc1152.hasUUID(tag, "id"));
        assertEquals("mod:locker", tag.getStringOr("id", ""));
    }

    @Test
    void aMissingIdReadsAsZeros() {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "mod:locker");
        assertEquals(new UUID(0L, 0L), Misc1152.getUUID(tag, "KnotUUID"));
        assertEquals(new UUID(0L, 0L), Misc1152.getUUID(tag, "id"), "another tag under the key is no id");
        assertFalse(Misc1152.hasUUID(tag, "id"));
        tag.putLong("halfMost", 5L);
        assertEquals(new UUID(5L, 0L), Misc1152.getUUID(tag, "half"));
        assertFalse(Misc1152.hasUUID(tag, "half"), "both longs are needed");
    }

    @Test
    void whatTheGameWroteIsReadAndWhatItReadsIsWritten() {
        CompoundTag game = new CompoundTag();
        org.kylebeep.legacyconnector.core.OldNbt.putUuid(game, "Owner", ID);
        assertTrue(Misc1152.hasUUID(game, "Owner"));
        assertEquals(ID, Misc1152.getUUID(game, "Owner"));
        CompoundTag entity = new CompoundTag();
        Misc1152.putUUID(entity, "UUID", ID);
        assertEquals(ID, org.kylebeep.legacyconnector.core.OldNbt.uuid(entity, "UUID"), "an entity made from a mod's tag keeps its id");
        Misc1152.putUUID(entity, "MyOwner", ID);
        assertFalse(entity.contains("MyOwner"));
    }
}
