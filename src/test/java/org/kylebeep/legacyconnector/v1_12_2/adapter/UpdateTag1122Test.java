package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** TileEntity.getUpdateTag of 1.12.2 calls writeInternal, never the tile entity's own writeToNBT: what a client is not told, it does not know. */
class UpdateTag1122Test {
    static class Counter extends TileEntity {
        int count = 200;

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setInteger("count", count);
            return tag;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void onlyThePlaceAndWhatOthersAttached() {
        var tile = new Counter();
        tile.setPos(new BlockPos(4, 70, 6));
        tile.getTileData().setString("theirs", "yes");
        var tag = tile.getUpdateTag();
        assertFalse(tag.hasKey("count"));
        assertEquals(4, tag.getInteger("x"));
        assertEquals("yes", tag.getCompoundTag("ForgeData").getString("theirs"));
        assertEquals(200, tile.writeToNBT(new NBTTagCompound()).getInteger("count"));
    }
}
