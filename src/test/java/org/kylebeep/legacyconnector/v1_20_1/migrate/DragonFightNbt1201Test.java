package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.dimension.end.EnderDragonFight;
import org.junit.jupiter.api.Test;

/** The dragon fight in its saved form up to 1.19.4, and the keys a mod adds to it on the way through level.dat. */
class DragonFightNbt1201Test {
    private static EnderDragonFight.Data fight() {
        return new EnderDragonFight.Data(false, true, true, false, Optional.of(new UUID(1, 2)), Optional.of(new BlockPos(3, 64, -5)), Optional.of(List.of(4, 0, 9)));
    }

    @Test
    void theOldTagRoundTrips() {
        CompoundTag tag = DragonFightNbt1201.toTag(fight());
        assertEquals(-5, tag.getCompoundOrEmpty("ExitPortalLocation").getIntOr("Z", 0));
        assertEquals(fight(), DragonFightNbt1201.toData(tag));
    }

    @Test
    void aWorldWithoutAFightHasAnEmptyTag() {
        assertTrue(DragonFightNbt1201.toTag(EnderDragonFight.Data.DEFAULT).isEmpty());
        assertTrue(DragonFightNbt1201.toData(new CompoundTag()).dragonKilled());
    }

    @Test
    void whatASaveHookAddsIsReadBackByTheConstructorHook() {
        EnderDragonFight.Data data = fight();
        CompoundTag returned = (CompoundTag) DragonFightNbt1201.savedTag(data);
        returned.putInt("TimesKilled", 3);
        DragonFightNbt1201.savedData(returned, data);
        // level.dat: the game's own form with the mod's key beside it
        CompoundTag saved = (CompoundTag) EnderDragonFight.Data.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        DragonFightNbt1201.writeAdded(data, saved);
        assertEquals(3, saved.getIntOr("TimesKilled", 0));
        EnderDragonFight.Data read = EnderDragonFight.Data.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
        assertEquals(data, read);
        assertFalse(DragonFightNbt1201.toTag(read).contains("TimesKilled"), "equal records do not share the keys");
        DragonFightNbt1201.keepAdded(read, saved);
        assertEquals(3, DragonFightNbt1201.toTag(read).getIntOr("TimesKilled", 0));
    }

    @Test
    void aReplacedReturnValueBecomesTheRecord() {
        EnderDragonFight.Data data = fight();
        CompoundTag other = DragonFightNbt1201.toTag(data);
        other.putBoolean("DragonKilled", false);
        assertFalse(((EnderDragonFight.Data) DragonFightNbt1201.savedData(other, data)).dragonKilled());
    }

    @Test
    void theDefaultRecordKeepsNoKeys() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("TimesKilled", 1);
        DragonFightNbt1201.keepAdded(EnderDragonFight.Data.DEFAULT, tag);
        assertTrue(DragonFightNbt1201.toTag(EnderDragonFight.Data.DEFAULT).isEmpty());
    }
}
