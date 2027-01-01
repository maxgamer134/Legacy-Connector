package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.Direction;

/**
 * Vines up a column to y=128: in each air block a vine attaches to the first wall the old block takes; at a solid block the column moves
 * a few blocks sideways (jungles and swamps).
 */
public class WorldGenVines extends WorldGenerator {
    /** The walls in the order the old block is asked about them, and the vine's metadata at each. */
    private static final int[] META = {1, 4, 8, 2};
    private static final Direction[] WALL = {Direction.SOUTH, Direction.NORTH, Direction.EAST, Direction.WEST};

    @Override
    public boolean generate(World world, Random random, int x, int y, int z) {
        int startX = x;
        int startZ = z;
        for (; y < 128; y++) {
            if (world.isAirBlock(x, y, z)) {
                for (int i = 0; i < 4; i++) {
                    // the side that is touched looks away from the wall
                    if (!Blocks.vine.canPlaceBlockOnSide(world, x, y, z, WALL[i].getOpposite().get3DDataValue())) continue;
                    world.setBlock(x, y, z, Blocks.vine, META[i], 2);
                    break;
                }
            } else {
                x = startX + random.nextInt(4) - random.nextInt(4);
                z = startZ + random.nextInt(4) - random.nextInt(4);
            }
        }
        return true;
    }
}
