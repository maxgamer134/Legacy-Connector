package legacyconnector.v1_12_2.net.minecraft.tileentity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2 reads "Primary", "Secondary" (potion ids: speed 1, regeneration 10) and "Levels"; a view of the game's beacon does too. */
class BeaconViewNbt1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void thePowersGoIntoTheTagAndBackOutOfIt() {
        var in = new NBTTagCompound();
        in.setInteger("Primary", 1);
        in.setInteger("Secondary", 10);
        in.setInteger("Levels", 4);
        var beacon = new BeaconBlockEntity(BlockPos.ZERO, Blocks.BEACON.defaultBlockState());
        var view = new TileEntityBeacon(beacon);
        view.readFromNBT(in);
        // another view of the same beacon: the powers are the beacon's own
        var out = new TileEntityBeacon(beacon).writeToNBT(new NBTTagCompound());
        assertEquals(1, out.getInteger("Primary"));
        assertEquals(10, out.getInteger("Secondary"));
        assertEquals(4, out.getInteger("Levels"));
        var modern = new NBTTagCompound(); // the shape the game itself writes
        modern.setInteger("Levels", 1);
        view.readFromNBT(modern);
        assertEquals(1, view.getField(1));
        assertEquals(4, view.getField(0));
    }
}
