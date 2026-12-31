package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFlowerPot;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;

/** A generator keeps the tile entity of a note block or a flower pot it placed, and a later tick works on it: the chunk's generation step is over then and refuses every read. */
class KeptNoteTile1710Test {
    private static final BlockPos AT = new BlockPos(8, 64, 8);

    @BeforeAll
    static void boot() {
        GameForTests.entities();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static BlockState noteBlock(int note) {
        return Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.NOTE, note);
    }

    @Test
    void itWorksOnTheWorldOnceItsChunkIsDone() throws Exception {
        var region = GenRegionForTests.readable();
        region.blocks = new HashMap<>(Map.of(AT, noteBlock(5)));
        var tile = (TileEntityNote) World.mcc$wrap(region).getTileEntity(8, 64, 8);
        assertEquals(5, TileEntityNote.mcc$get$note(tile));
        TileEntityNote.mcc$set$note(tile, (byte) 12);
        assertEquals(noteBlock(12), region.getBlockState(AT));

        var level = BlocksLevel.of(Map.of(AT, noteBlock(3))).writable().withWorldData().withServer();
        region.over(level);
        assertEquals(3, TileEntityNote.mcc$get$note(tile));
        TileEntityNote.mcc$set$note(tile, (byte) 7);
        assertEquals(noteBlock(7), level.getBlockState(AT));
        assertEquals(noteBlock(12), region.blocks.get(AT), "nothing goes to the chunk's old step");
    }

    @Test
    void aPotToo() throws Exception {
        var region = GenRegionForTests.readable();
        region.blocks = new HashMap<>(Map.of(AT, Blocks.FLOWER_POT.defaultBlockState()));
        var tile = (TileEntityFlowerPot) World.mcc$wrap(region).getTileEntity(8, 64, 8);
        var level = BlocksLevel.of(Map.of(AT, Blocks.FLOWER_POT.defaultBlockState())).writable().withWorldData().withServer();
        List<BlockPos> told = new ArrayList<>();
        Allocated.set(level, Level.class, "neighborUpdater", new net.minecraft.world.level.redstone.InstantNeighborUpdater(level) {
            @Override
            public void neighborChanged(BlockPos pos, net.minecraft.world.level.block.Block block, BlockPos from) {
                told.add(pos.immutable());
            }
        });
        region.over(level);
        tile.func_145964_a(Item.getItemFromBlock(legacyconnector.v1_7_10.net.minecraft.init.Blocks.cactus), 0);
        assertEquals(Blocks.POTTED_CACTUS.defaultBlockState(), level.getBlockState(AT));
        assertEquals(Blocks.FLOWER_POT.defaultBlockState(), region.blocks.get(AT));
        assertEquals(List.of(), told, "the original set two fields and told no neighbour");
    }
}
