package org.kylebeep.legacyconnector.v1_6_4.bridge;

import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.file.Path;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockPistonBase;
import legacyconnector.v1_7_10.net.minecraft.block.BlockPumpkin;
import legacyconnector.v1_7_10.net.minecraft.block.BlockRail;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** What 1.4.7's rails, pumpkins and pistons drew for the tile a mod gives their constructor (#766): the numbers are those of its texture methods. */
class OldTiles147Test {
    @BeforeAll
    static void boot(@TempDir Path dir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(dir);
        GameForTests.boot();
    }

    private static final class Rail extends BlockRail {
        Rail(boolean straight) {
            super(straight);
            blockIndexInTexture = 40;
        }

        @Override
        public String getTextureFile() {
            return "/testmod/tiles.png";
        }
    }

    private static final class Pumpkin extends BlockPumpkin {
        Pumpkin(boolean lit) {
            super(lit);
            blockIndexInTexture = 40;
        }

        @Override
        public String getTextureFile() {
            return "/testmod/tiles.png";
        }
    }

    private static final class Piston extends BlockPistonBase {
        Piston() {
            super(false);
            blockIndexInTexture = 40;
        }

        @Override
        public String getTextureFile() {
            return "/testmod/tiles.png";
        }
    }

    private static void tile(int expected, Block block, int side, int meta) {
        assertSame(SpriteSheets147.mcc$icon(block, expected), block.getIcon(side, meta), block.getClass().getSimpleName() + " side " + side + " meta " + meta);
    }

    @Test
    void aRailShowsItsTileAndTheOneAboveInACurve() {
        for (int meta = 0; meta < 10; meta++) tile(meta < 6 ? 40 : 24, new Rail(false), 1, meta);
        // one that cannot curve keeps its tile: the row above is the game's own powered rail without power only
        for (int meta = 0; meta < 16; meta++) tile(40, new Rail(true), 1, meta);
    }

    @Test
    void aPumpkinsFaceFollowsTheMetadata() {
        int[] front = {3, 4, 2, 5};
        for (int meta = 0; meta < 4; meta++) {
            for (int side = 0; side < 6; side++) {
                tile(side < 2 ? 40 : side == front[meta] ? 57 : 56, new Pumpkin(false), side, meta);
                tile(side < 2 ? 40 : side == front[meta] ? 58 : 56, new Pumpkin(true), side, meta);
            }
        }
    }

    @Test
    void aPistonsHeadBackAndSides() {
        Piston piston = new Piston();
        for (int facing = 0; facing < 6; facing++) {
            for (int side = 0; side < 6; side++) {
                tile(side == facing ? 40 : side == (facing ^ 1) ? 109 : 108, piston, side, facing);
                tile(side == facing ? 110 : side == (facing ^ 1) ? 109 : 108, piston, side, facing | 8);
            }
        }
    }
}
