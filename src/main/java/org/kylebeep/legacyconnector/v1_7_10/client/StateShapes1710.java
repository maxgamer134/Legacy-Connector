package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * What a mod's block of render type 0 looks like in each of its states where its class leaves that to the game's own class: 1.7.10 asked
 * {@code setBlockBoundsBasedOnState} and {@code getIcon(world, x, y, z, side)} for every block it drew (RenderBlocks.renderBlockByRenderType), also when
 * a mod's trapdoor, button or pressure plate only inherited them.
 *
 * <p>The game's class is asked over a view that holds nothing but the block and its metadata. One that looks no further has a box per metadata, and the
 * generated models show it; one that looks at a neighbour is drawn by place.
 */
public final class StateShapes1710 {
    private static final int Y = 64;

    /** Per block: its sixteen boxes, or {@link #NONE}, or {@link #BY_PLACE}. A block's class and fields are settled before its first model is made. */
    private static final java.util.Map<Block, double[][]> BOXES = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final double[][] NONE = {}, BY_PLACE = {};

    private StateShapes1710() {
    }

    /** The block's box in a state (min x, y, z, max x, y, z), or null where the metadata does not tell: its model then has the block's bounds. */
    public static double[] box(Block block, int meta) {
        double[][] boxes = boxes(block);
        return boxes == NONE || boxes == BY_PLACE ? null : boxes[meta & 15].clone();
    }

    /** Whether the inherited box depends on more than the metadata (a portal without an axis looks at the portal blocks beside it). */
    static boolean boxByPlace(Block block) {
        return boxes(block) == BY_PLACE;
    }

    private static double[][] boxes(Block block) {
        if (!inherits(block, "setBlockBoundsBasedOnState", IBlockAccess.class, int.class, int.class, int.class)) return NONE;
        double[][] known = BOXES.get(block);
        if (known == null) BOXES.put(block, known = ask(block));
        return known;
    }

    private static double[][] ask(Block block) {
        double[][] boxes = new double[16][];
        // the bounds are fields the collision code sets for each place under the same lock (LegacyBlockCore.updateBounds)
        synchronized (block) {
            double[] own = bounds(block);
            try {
                for (int meta = 0; meta < 16; meta++) {
                    set(block, own); // a button's class sets no box for a metadata without a wall
                    Alone alone = new Alone(block, meta);
                    block.setBlockBoundsBasedOnState(alone, 0, Y, 0);
                    if (alone.lookedAround) return BY_PLACE;
                    boxes[meta] = inOrder(bounds(block));
                }
            } catch (RuntimeException | LinkageError e) {
                return BY_PLACE; // it needs a real world
            } finally {
                set(block, own);
            }
        }
        return boxes;
    }

    /** Metadata that a block never has can give a box with its ends exchanged or far outside (the ninth bite of a cake); a model has to be able to hold it. */
    private static double[] inOrder(double[] b) {
        double[] box = new double[6];
        for (int axis = 0; axis < 3; axis++) {
            box[axis] = Math.clamp(Math.min(b[axis], b[axis + 3]), -1, 2);
            box[axis + 3] = Math.clamp(Math.max(b[axis], b[axis + 3]), -1, 2);
        }
        return box;
    }

    /** Whether the inherited icons depend on more than the metadata: the sides of grass and mycelium under snow. */
    static boolean iconsByPlace(Block block) {
        if (!inherits(block, "getIcon", IBlockAccess.class, int.class, int.class, int.class, int.class)) return false;
        for (int meta = 0; meta < 16; meta++) {
            Alone alone = new Alone(block, meta);
            for (int side = 0; side < 6; side++) {
                try {
                    block.getIcon(alone, 0, Y, 0, side);
                } catch (RuntimeException | LinkageError e) {
                    // metadata the mod's icons do not know: the model shows what it can
                }
            }
            if (alone.lookedAround) return true;
        }
        return false;
    }

    /** Whether the block shows another icon at this place than its generated model does. */
    static boolean otherIcons(Block block, IBlockAccess world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        for (int side = 0; side < 6; side++) {
            IIcon here = block.getIcon(world, x, y, z, side);
            if (here != null && !same(here, block.getIcon(side, meta))) return true;
        }
        return false;
    }

    /** The same picture; a block of the game (the dirt under grass) may hand out another object for it each time. */
    private static boolean same(IIcon a, IIcon b) {
        return a == b || b != null && a.getMinU() == b.getMinU() && a.getMinV() == b.getMinV() && java.util.Objects.equals(a.getIconName(), b.getIconName());
    }

    /** Whether a class of the game below {@link Block} answers the method for this block, with no class of a mod in front of it. */
    private static boolean inherits(Block block, String name, Class<?>... params) {
        for (Class<?> c = block.getClass(); c != null && c != Block.class; c = c.getSuperclass()) {
            try {
                Declared.method(c, name, params);
                return c.getName().startsWith("legacyconnector.");
            } catch (NoSuchMethodException ignored) {
                // the class above
            } catch (LinkageError e) {
                return false;
            }
        }
        return false;
    }

    private static double[] bounds(Block b) {
        return new double[] {b.getBlockBoundsMinX(), b.getBlockBoundsMinY(), b.getBlockBoundsMinZ(), b.getBlockBoundsMaxX(), b.getBlockBoundsMaxY(),
                b.getBlockBoundsMaxZ()};
    }

    private static void set(Block b, double[] box) {
        b.setBlockBounds((float) box[0], (float) box[1], (float) box[2], (float) box[3], (float) box[4], (float) box[5]);
    }

    /** The block with one metadata and nothing around it; notes when it is asked for anything else. */
    private static final class Alone implements IBlockAccess {
        private final Block block;
        private final int meta;
        boolean lookedAround;

        Alone(Block block, int meta) {
            this.block = block;
            this.meta = meta;
        }

        private boolean own(int x, int y, int z) {
            if (x == 0 && y == Y && z == 0) return true;
            lookedAround = true;
            return false;
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            return own(x, y, z) ? block : Blocks.air;
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            return own(x, y, z) ? meta : 0;
        }

        @Override
        public boolean isAirBlock(int x, int y, int z) {
            return !own(x, y, z);
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            lookedAround = true;
            return null;
        }

        @Override
        public int getLightBrightnessForSkyBlocks(int x, int y, int z, int min) {
            lookedAround = true;
            return 0;
        }

        @Override
        public int isBlockProvidingPowerTo(int x, int y, int z, int side) {
            lookedAround = true;
            return 0;
        }

        @Override
        public BiomeGenBase getBiomeGenForCoords(int x, int z) {
            lookedAround = true;
            return null;
        }

        @Override
        public int getHeight() {
            return 256;
        }

        @Override
        public boolean extendedLevelsInChunkCache() {
            return false;
        }

        @Override
        public net.minecraft.world.level.block.state.BlockState mcc$modernState(int x, int y, int z) {
            lookedAround = true;
            return null;
        }
    }
}
