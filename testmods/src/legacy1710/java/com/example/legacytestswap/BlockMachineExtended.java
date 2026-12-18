package com.example.legacytestswap;

import com.example.legacytest.BlockMachine;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

/** The add-on's extension of the fixture mod's machine: its own tile entity and hardness. */
public class BlockMachineExtended extends BlockMachine {
    public BlockMachineExtended() {
        setHardness(7.0F);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileEntityCounterExtended();
    }
}
