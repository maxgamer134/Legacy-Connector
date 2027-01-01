package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_13_2.migrate.WorldListener1132;

/** What a mod of 1.13.2 to 1.15.2 says about a block outside the world, here -64..320: its listeners hear it, the chunk is told nothing. */
class SendOutsideWorld1152Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    private static final int[] OUTSIDE = {-100, -65, 320, 1000}, INSIDE = {-64, 70, 319};

    @Test
    void aBlockOutsideTheWorldIsNotSent() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer();
        var heard = new ArrayList<Integer>();
        level.legacyconnector$listeners().add(new WorldListener1132() {
            @Override
            public void blockChanged(BlockGetter in, BlockPos pos, BlockState before, BlockState after, int flags) {
                heard.add(pos.getY());
            }
        });
        var stone = Blocks.STONE.defaultBlockState();
        for (int y : OUTSIDE) {
            Misc1152.sendBlockUpdated(level, new BlockPos(3, y, -5), stone, stone, 3);
            Misc1152.blockChanged(level.getChunkSource(), new BlockPos(3, y, -5));
        }
        assertEquals(List.of(), level.told);
        // the game's level tells its listeners itself, by a mixin a unit test does not apply
        assertEquals(List.of(-100, -65, 320, 1000), heard);
        var inside = new ArrayList<BlockPos>();
        for (int y : INSIDE) {
            var pos = new BlockPos(3, y, -5);
            Misc1152.sendBlockUpdated(level, pos, stone, stone, 3);
            Misc1152.blockChanged(level.getChunkSource(), pos);
            inside.add(pos);
            inside.add(pos);
        }
        assertEquals(inside, level.told);
    }
}
