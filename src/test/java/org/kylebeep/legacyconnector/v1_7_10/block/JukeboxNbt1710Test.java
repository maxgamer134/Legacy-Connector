package org.kylebeep.legacyconnector.v1_7_10.block;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_7_10.net.minecraft.block.BlockJukebox;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** TileEntityJukebox.writeToNBT and readFromNBT of the game's own jukebox: the disc as "RecordItem" and its number as "Record", as 1.7.10 wrote them. */
class JukeboxNbt1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** Counts the discs put in through the game's setter, which starts the song. */
    private static final class Box extends JukeboxBlockEntity {
        int put;

        Box() {
            super(BlockPos.ZERO, Blocks.JUKEBOX.defaultBlockState());
        }

        @Override
        public void setTheItem(net.minecraft.world.item.ItemStack stack) {
            item = stack;
            put++;
        }
    }

    @Test
    void theDiscIsSavedAndReadBack() {
        Box from = new Box(), to = new Box();
        from.item = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.MUSIC_DISC_CAT);
        var tag = new NBTTagCompound();
        new BlockJukebox.TileEntityJukebox(from).writeToNBT(tag);
        assertSame(Items.record_cat, ItemStack.loadItemStackFromNBT(tag.getCompoundTag("RecordItem")).getItem());
        assertEquals(Item.getIdFromItem(Items.record_cat), tag.getInteger("Record"));
        var view = new BlockJukebox.TileEntityJukebox(to);
        view.readFromNBT(tag);
        assertSame(net.minecraft.world.item.Items.MUSIC_DISC_CAT, to.getTheItem().getItem());
        view.readFromNBT(tag);
        assertEquals(0, to.put, "reading a tag starts no song: 1.7.10's game does that when the disc is put in");
        view.readFromNBT(new NBTTagCompound());
        assertFalse(to.getTheItem().isEmpty(), "a tag without a disc says nothing of it");
    }

    @Test
    void anEmptyOneSavesNone() {
        var tag = new NBTTagCompound();
        new BlockJukebox.TileEntityJukebox(new Box()).writeToNBT(tag);
        assertFalse(tag.hasKey("RecordItem"));
        assertFalse(tag.hasKey("Record"));
    }
}
