package org.kylebeep.legacyconnector.v1_12_2.block;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.block.BlockJukebox;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122;

/** The game's own jukebox is 1.12.2's TileEntityJukebox to a mod: getRecord and setRecord, and the disc in its tag. */
class JukeboxNbt1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** Counts the discs put in through the game's setter, which starts the song. */
    private static final class Box extends JukeboxBlockEntity {
        int put;
        /** Where it stands; null: in a chunk that is being made. */
        net.minecraft.world.level.Level on;

        Box() {
            super(BlockPos.ZERO, Blocks.JUKEBOX.defaultBlockState());
        }

        @Override
        public net.minecraft.world.level.Level getLevel() {
            return on;
        }

        @Override
        public void setTheItem(net.minecraft.world.item.ItemStack stack) {
            item = stack;
            put++;
        }
    }

    private static BlockJukebox.TileEntityJukebox view(Box box) {
        return assertInstanceOf(BlockJukebox.TileEntityJukebox.class, TileViews1122.view(null, box));
    }

    @Test
    void theDiscOfTheGamesJukebox() throws Exception {
        Box from = new Box(), to = new Box();
        assertTrue(view(from).getRecord().isEmpty());
        assertFalse(view(from).writeToNBT(new NBTTagCompound()).hasKey("RecordItem"));
        view(from).setRecord(new ItemStack(Items.RECORD_CAT));
        assertSame(net.minecraft.world.item.Items.MUSIC_DISC_CAT, from.getTheItem().getItem());
        assertSame(Items.RECORD_CAT, view(from).getRecord().getItem());
        var tag = view(from).writeToNBT(new NBTTagCompound());
        assertEquals("minecraft:jukebox", tag.getString("id"));
        assertTrue(tag.hasKey("RecordItem", 10));
        view(to).readFromNBT(tag);
        view(to).readFromNBT(tag);
        assertSame(net.minecraft.world.item.Items.MUSIC_DISC_CAT, to.getTheItem().getItem());
        assertEquals(0, to.put, "reading a tag starts no song: 1.12.2's game does that when the disc is put in");
        to.on = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of());
        view(to).setRecord(new ItemStack(Items.RECORD_CAT));
        assertEquals(0, to.put, "it has that disc already");
        view(to).setRecord(new ItemStack(Items.RECORD_13));
        assertEquals(1, to.put, "another one goes through the game's setter");
        assertSame(net.minecraft.world.item.Items.MUSIC_DISC_13, to.getTheItem().getItem());
        view(to).setRecord(ItemStack.EMPTY);
        assertTrue(to.getTheItem().isEmpty());
    }
}
