package legacyconnector.v1_7_10.net.minecraft.tileentity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10 writes "Primary", "Secondary" (potion ids: speed 1, regeneration 10) and "Levels"; a vanilla beacon's view does too. */
class BeaconViewNbt1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static BeaconBlockEntity modern() {
        return new BeaconBlockEntity(BlockPos.ZERO, Blocks.BEACON.defaultBlockState());
    }

    @Test
    void thePowersGoIntoTheTagAndBackOutOfIt() {
        NBTTagCompound in = new NBTTagCompound();
        in.setInteger("Primary", 1);
        in.setInteger("Secondary", 10);
        in.setInteger("Levels", 4);
        TileEntityBeacon view = new TileEntityBeacon(modern());
        view.readFromNBT(in);
        NBTTagCompound out = new NBTTagCompound();
        view.writeToNBT(out);
        assertEquals(1, out.getInteger("Primary"));
        assertEquals(10, out.getInteger("Secondary"));
        assertEquals(4, out.getInteger("Levels"));
        assertEquals(4, view.getLevels());
        NBTTagCompound modern = new NBTTagCompound(); // the shape the game itself writes
        modern.setInteger("Levels", 1);
        view.readFromNBT(modern);
        assertEquals(1, view.getPrimaryEffect());
        assertEquals(4, view.getLevels());
    }
}
