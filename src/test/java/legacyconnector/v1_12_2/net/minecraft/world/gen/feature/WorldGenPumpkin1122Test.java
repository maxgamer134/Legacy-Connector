package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's pumpkins go through the world, which keeps the ones past the generation region, and each looks the way the original's did. */
class WorldGenPumpkin1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Plain extends World {
        final List<String> set = new ArrayList<>();

        Plain() {
            super((LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class}, (proxy, method, args) -> {
                if (method.getName().equals("setBlock")) throw new AssertionError("past the world, straight into the region");
                return method.getReturnType() == boolean.class ? (Object) false : method.getReturnType() == int.class ? (Object) 0 : null;
            }));
        }

        @Override
        public BlockState mcc$state(net.minecraft.core.BlockPos p) {
            return (p.getY() > 63 ? Blocks.AIR : Blocks.GRASS_BLOCK).defaultBlockState();
        }

        @Override
        public boolean mcc$setModernState(BlockPos pos, BlockState state, int flags) {
            assertTrue(state.is(Blocks.CARVED_PUMPKIN), state.toString());
            set.add(pos.getX() + " " + pos.getY() + " " + pos.getZ() + " " + state.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING));
            return true;
        }
    }

    @Test
    void everyPumpkinGoesThroughTheWorld() {
        var world = new Plain();
        Random random = new Random(11), original = new Random(11);
        new WorldGenPumpkin().generate(world, random, new BlockPos(100, 64, -40));
        var want = new ArrayList<String>();
        for (int i = 0; i < 64; i++) {
            int x = 100 + original.nextInt(8) - original.nextInt(8), y = 64 + original.nextInt(4) - original.nextInt(4), z = -40 + original.nextInt(8) - original.nextInt(8);
            if (y != 64) continue;
            want.add(x + " " + y + " " + z + " " + List.of("north", "east", "south", "west").get(original.nextInt(4)));
        }
        assertEquals(want, world.set);
        assertEquals(original.nextLong(), random.nextLong());
    }
}
