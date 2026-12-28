package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Beta's height map ({@code World.getTopY}): above the topmost block that takes light, by the opacities of b1.7.3's own table. */
class WorldTopYB173Test {
    @BeforeAll
    static void boot() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        VanillaB173.init();
    }

    /** A column of blocks from the given y up. */
    private record Column(int bottom, int from, List<Block> blocks) implements BlockGetter {
        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            int i = pos.getY() - from;
            return (i < 0 || i >= blocks.size() ? Blocks.AIR : blocks.get(i)).defaultBlockState();
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return 384;
        }

        @Override
        public int getMinY() {
            return bottom;
        }
    }

    /** The answer for stone at 63 with {@code above} on it. */
    private static int top(Block... above) {
        List<Block> all = new java.util.ArrayList<>(List.of(Blocks.STONE));
        all.addAll(List.of(above));
        return World.mcc$lightTop(new Column(-64, 63, all), 5, -9, 64 + above.length);
    }

    @Test
    void whatPassesLightDoesNotCount() {
        for (Block b : new Block[] {Blocks.SHORT_GRASS, Blocks.DANDELION, Blocks.TORCH, Blocks.SNOW, Blocks.GLASS, Blocks.OAK_FENCE, Blocks.CACTUS, Blocks.RAIL, Blocks.SUGAR_CANE}) {
            assertEquals(64, top(b), b.toString());
        }
    }

    @Test
    void whatDimsLightDoes() {
        for (Block b : new Block[] {Blocks.WATER, Blocks.LAVA, Blocks.ICE, Blocks.OAK_LEAVES, Blocks.COBWEB, Blocks.OAK_STAIRS, Blocks.FARMLAND, Blocks.DIRT}) {
            assertEquals(65, top(b), b.toString());
        }
        assertEquals(68, top(Blocks.WATER, Blocks.WATER, Blocks.GLASS, Blocks.OAK_LEAVES));
        assertEquals(66, top(Blocks.WATER, Blocks.WATER, Blocks.GLASS));
        // blocks Beta never had, by their own opacity
        assertEquals(65, top(Blocks.DEEPSLATE));
        assertEquals(64, top(Blocks.LANTERN));
    }

    @Test
    void anEmptyColumnIsZero() {
        assertEquals(0, World.mcc$lightTop(new Column(-64, 0, List.of()), 0, 0, -64));
        assertEquals(0, World.mcc$lightTop(new Column(-64, 70, List.of(Blocks.GLASS)), 0, 0, 71));
        assertEquals(-59, World.mcc$lightTop(new Column(-64, -60, List.of(Blocks.GRASS_BLOCK)), 0, 0, -59));
    }

    /** Read from b1.7.3's Block.lightOpacity after its set-up. */
    @Test
    void theTableIsTheGamesOwn() {
        String then = "1:255 2:255 3:255 4:255 5:255 6:0 7:255 8:3 9:3 10:255 11:255 12:255 13:255 14:255 15:255 16:255 17:255 18:1 19:255 20:0 21:255 22:255 23:255 "
                + "24:255 25:255 26:0 27:0 28:0 29:0 30:1 31:0 32:0 33:0 34:0 35:255 36:0 37:0 38:0 39:0 40:0 41:255 42:255 43:255 44:255 45:255 46:255 47:255 48:255 "
                + "49:255 50:0 51:0 52:0 53:255 54:255 55:0 56:255 57:255 58:255 59:0 60:255 61:255 62:255 63:0 64:0 65:0 66:0 67:255 68:0 69:0 70:0 71:0 72:0 73:255 "
                + "74:255 75:0 76:0 77:0 78:0 79:3 80:255 81:0 82:255 83:0 84:255 85:0 86:255 87:255 88:255 89:255 90:0 91:255 92:0 93:0 94:0 95:255 96:0";
        for (String e : then.split(" ")) {
            String[] p = e.split(":");
            assertEquals(Integer.parseInt(p[1]), VanillaB173.opacity(Integer.parseInt(p[0])), "block " + p[0]);
        }
    }
}
