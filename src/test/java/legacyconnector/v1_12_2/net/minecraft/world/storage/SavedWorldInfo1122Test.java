package legacyconnector.v1_12_2.net.minecraft.world.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;

/** A 1.12.2 world info read from a saved level.dat. */
class SavedWorldInfo1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static NBTTagCompound saved() {
        NBTTagCompound player = new NBTTagCompound();
        player.setInteger("Score", 7);
        NBTTagCompound rules = new NBTTagCompound();
        rules.setString("ownRule", "5");
        NBTTagCompound data = new NBTTagCompound();
        data.setString("LevelName", "Old");
        data.setLong("LastPlayed", 1234L);
        data.setLong("SizeOnDisk", 99L);
        data.setInteger("clearWeatherTime", 40);
        data.setBoolean("hardcore", true);
        data.setInteger("GameType", 1);
        data.setTag("Player", player);
        data.setTag("GameRules", rules);
        return data;
    }

    private static void holdsIt(WorldInfo info) {
        assertEquals(1234L, info.getLastTimePlayed());
        assertEquals(99L, info.getSizeOnDisk());
        assertEquals(7, info.getPlayerNBTTagCompound().getInteger("Score"));
        assertTrue(info.isHardcoreModeEnabled());
    }

    @Test
    void whatWasSavedIsRead() throws ReflectiveOperationException {
        WorldInfo info = new WorldInfo(saved());
        holdsIt(info);
        holdsIt(new WorldInfo(info));
        holdsIt(new DerivedWorldInfo(info));
        assertTrue(info.areCommandsAllowed(), "a creative world that says nothing about commands allows them");
        assertEquals(40, info.getCleanWeatherTime());
        assertEquals(5, info.getGameRulesInstance().getInt("ownRule"));
        var field = ReflectionCompat.getDeclaredField(WorldInfo.class, "lastTimePlayed");
        ReflectionCompat.setAccessible(field, true);
        assertEquals(1234L, ReflectionCompat.getLong(field, info));
    }

    @Test
    void aCopyAsATagKeepsThePlayerAndIsStampedNow() {
        long before = System.currentTimeMillis();
        NBTTagCompound tag = new WorldInfo(saved()).cloneNBTCompound(null);
        assertEquals(7, tag.getCompoundTag("Player").getInteger("Score"));
        assertNotEquals(1234L, tag.getLong("LastPlayed"));
        assertTrue(tag.getLong("LastPlayed") >= before);
    }

    @Test
    void anEmptyTagHasNoPlayerAndWasNeverPlayed() {
        WorldInfo info = new WorldInfo(new NBTTagCompound());
        assertNull(info.getPlayerNBTTagCompound());
        assertEquals(0L, info.getLastTimePlayed());
        assertFalse(info.areCommandsAllowed());
    }
}
