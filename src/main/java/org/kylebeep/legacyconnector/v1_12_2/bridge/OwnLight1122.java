package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.function.ToIntFunction;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.NibbleArray;

/**
 * The light of a chunk in a world a mod made itself ({@link OwnWorlds1122}), kept and spread as 1.12.2 did: a section has light of its own from its first block
 * on, a block that opens a new top section or changes its column's height darkens what lies under it, and {@link #spread} carries light from place to place
 * where the chunks around are there. A world whose class answers {@code checkLightFor} itself spreads none, as in 1.12.2.
 */
public final class OwnLight1122 {
    private static final int SECTIONS = 16, QUEUE = 32768, INSIDE = 30000000;
    private static final EnumFacing[] AROUND = {EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.EAST};
    private static final EnumFacing[] BRIGHTER = {EnumFacing.EAST, EnumFacing.WEST, EnumFacing.SOUTH, EnumFacing.NORTH};
    /** In the order the light goes on in. */
    private static final EnumFacing[] ONWARD = {EnumFacing.WEST, EnumFacing.EAST, EnumFacing.DOWN, EnumFacing.UP, EnumFacing.NORTH, EnumFacing.SOUTH};
    /** The places {@link #spread} still has to look at; taken while in use, as a block's light may ask for light again. */
    private static final ThreadLocal<int[]> SPARE = new ThreadLocal<>();

    private final Chunk chunk;
    private final NibbleArray[] sky = new NibbleArray[SECTIONS], lamps = new NibbleArray[SECTIONS];
    private final boolean[] gaps = new boolean[256];
    private boolean waiting;

    public OwnLight1122(Chunk chunk) {
        this.chunk = chunk;
    }

    private static boolean noSky(World world) {
        var provider = World.mcc$get$provider(world);
        return provider != null && !provider.hasSkyLight();
    }

    private boolean noSky() {
        return noSky(chunk.getWorld());
    }

    /** Whether the section is there; one that holds blocks gets its light, dark at first. */
    private boolean has(int section) {
        if (section < 0 || section >= SECTIONS) return false;
        if (sky[section] != null) return true;
        if (!chunk.mcc$holdsBlocks(section)) return false;
        open(section);
        return true;
    }

    private void open(int section) {
        sky[section] = new NibbleArray();
        lamps[section] = new NibbleArray();
    }

    /** The section's light itself, not a copy. */
    public NibbleArray array(EnumSkyBlock type, int section) {
        if (!has(section)) open(section);
        return (type == EnumSkyBlock.SKY ? sky : lamps)[section];
    }

    public void array(EnumSkyBlock type, int section, NibbleArray own) {
        if (!has(section)) open(section);
        (type == EnumSkyBlock.SKY ? sky : lamps)[section] = own;
    }

    /** {@code getLightFor}. */
    public int saved(EnumSkyBlock type, BlockPos pos) {
        int section = pos.getY() >> 4;
        if (!has(section)) return chunk.canSeeSky(pos) ? type.defaultLightValue : 0;
        if (!type.mcc$stored()) return type.defaultLightValue;
        if (type == EnumSkyBlock.SKY && noSky()) return 0;
        return (type == EnumSkyBlock.SKY ? sky : lamps)[section].get(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
    }

    /** {@code setLightFor}. */
    public void set(EnumSkyBlock type, BlockPos pos, int value) {
        int section = pos.getY() >> 4;
        if (section < 0 || section >= SECTIONS) return;
        if (!has(section)) {
            open(section);
            chunk.generateSkylightMap();
        }
        if (type.mcc$stored() && (type != EnumSkyBlock.SKY || !noSky())) {
            (type == EnumSkyBlock.SKY ? sky : lamps)[section].set(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, value);
        }
    }

    /** {@code getLightSubtracted}. */
    public int brightest(BlockPos pos, int subtracted) {
        int section = pos.getY() >> 4, x = pos.getX() & 15, y = pos.getY() & 15, z = pos.getZ() & 15;
        boolean dark = noSky();
        if (!has(section)) return !dark && subtracted < EnumSkyBlock.SKY.defaultLightValue ? EnumSkyBlock.SKY.defaultLightValue - subtracted : 0;
        return Math.max(lamps[section].get(x, y, z), (dark ? 0 : sky[section].get(x, y, z)) - subtracted);
    }

    private BlockPos at(int x, int y, int z) {
        return new BlockPos((chunk.x << 4) + x, y, (chunk.z << 4) + z);
    }

    /** The light half of {@code generateSkylightMap}: every column anew, from the top down. */
    public void generate() {
        int top = 0;
        for (int section = 0; section < SECTIONS; section++) if (has(section)) top = section << 4;
        if (noSky()) return;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int light = 15, y = top + 15;
                do {
                    int dims = chunk.mcc$dims(x, y, z);
                    if (dims == 0 && light != 15) dims = 1;
                    light -= dims;
                    if (light > 0 && has(y >> 4)) {
                        sky[y >> 4].set(x, y & 15, z, light);
                        chunk.getWorld().notifyLightSet(at(x, y, z));
                    }
                } while (--y > 0 && light > 0);
            }
        }
    }

    /** The light half of {@code relightBlock}: the column's height went from one value to another. */
    public void column(int x, int z, int before, int now) {
        if (before == now) return;
        World world = chunk.getWorld();
        int gx = (chunk.x << 4) + x, gz = (chunk.z << 4) + z, low = Math.min(before, now), high = Math.max(before, now);
        world.markBlocksDirtyVertical(gx, gz, now, before);
        if (noSky()) return;
        for (int y = low; y < high; y++) {
            if (!has(y >> 4)) continue;
            sky[y >> 4].set(x, y & 15, z, now < before ? 15 : 0);
            world.notifyLightSet(at(x, y, z));
        }
        for (int y = now, light = 15; y > 0 && light > 0; ) {
            light = Math.max(0, light - Math.max(1, chunk.mcc$dims(x, --y, z)));
            if (has(y >> 4)) sky[y >> 4].set(x, y & 15, z, light);
        }
        for (EnumFacing side : AROUND) between(gx + side.getXOffset(), gz + side.getZOffset(), low, high);
        between(gx, gz, low, high);
    }

    /** {@code updateSkylightNeighborHeight}. */
    private void between(int x, int z, int from, int to) {
        if (to <= from || !chunk.getWorld().isAreaLoaded(new BlockPos(x, 0, z), 16)) return;
        for (int y = from; y < to; y++) chunk.getWorld().checkLightFor(EnumSkyBlock.SKY, new BlockPos(x, y, z));
    }

    /** {@code propagateSkylightOcclusion}: the column and those beside it are looked at when the chunk is next ticked. */
    public void gap(int x, int z) {
        gaps[x + z * 16] = true;
        waiting = true;
    }

    /** {@code recheckGaps}, from the chunk's tick. */
    public void gaps(boolean onlyOne) {
        World world = chunk.getWorld();
        if (!waiting || noSky() || !world.isAreaLoaded(at(8, 0, 8), 16)) return;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                if (!gaps[x + z * 16]) continue;
                gaps[x + z * 16] = false;
                int height = chunk.getHeightValue(x, z), gx = (chunk.x << 4) + x, gz = (chunk.z << 4) + z, lowest = Integer.MAX_VALUE;
                for (EnumFacing side : AROUND) lowest = Math.min(lowest, world.getChunksLowestHorizon(gx + side.getXOffset(), gz + side.getZOffset()));
                beside(gx, gz, lowest);
                for (EnumFacing side : AROUND) beside(gx + side.getXOffset(), gz + side.getZOffset(), height);
                if (onlyOne) return;
            }
        }
        waiting = false;
    }

    /** {@code checkSkylightNeighborHeight}. */
    private void beside(int x, int z, int height) {
        int there = chunk.getWorld().getHeight(new BlockPos(x, 0, z)).getY();
        if (there > height) between(x, z, height, there + 1);
        else if (there < height) between(x, z, there, height + 1);
    }

    // ------------------------------------------------------------------ the world's questions

    private static boolean wide(BlockPos pos) {
        return pos.getX() >= -INSIDE && pos.getZ() >= -INSIDE && pos.getX() < INSIDE && pos.getZ() < INSIDE;
    }

    /** {@code World.getLightFor}. */
    public static int light(World world, EnumSkyBlock type, BlockPos pos) {
        if (pos.getY() < 0) pos = new BlockPos(pos.getX(), 0, pos.getZ());
        return world.isValid(pos) && world.isBlockLoaded(pos) ? world.getChunk(pos).getLightFor(type, pos) : type.defaultLightValue;
    }

    /** {@code World.getLightFromNeighborsFor}. */
    public static int lightBeside(World world, EnumSkyBlock type, BlockPos pos) {
        if (type == EnumSkyBlock.SKY && noSky(world)) return 0;
        if (pos.getY() < 0) pos = new BlockPos(pos.getX(), 0, pos.getZ());
        if (!world.isValid(pos) || !world.isBlockLoaded(pos)) return type.defaultLightValue;
        if (!world.getBlockState(pos).useNeighborBrightness()) return world.getChunk(pos).getLightFor(type, pos);
        return brightestBeside(pos, at -> world.getLightFor(type, at));
    }

    private static int brightestBeside(BlockPos pos, ToIntFunction<BlockPos> light) {
        int best = light.applyAsInt(pos.up());
        for (EnumFacing side : BRIGHTER) best = Math.max(best, light.applyAsInt(pos.offset(side)));
        return best;
    }

    /** {@code World.getLight(pos)}: without the darkness of the night. */
    public static int plain(World world, BlockPos pos) {
        return pos.getY() < 0 ? 0 : world.getChunk(pos).getLightSubtracted(pos.getY() < 256 ? pos : new BlockPos(pos.getX(), 255, pos.getZ()), 0);
    }

    /** {@code World.getLight(pos, checkNeighbors)}. */
    public static int seen(World world, BlockPos pos, boolean checkNeighbors) {
        if (!wide(pos)) return 15;
        if (checkNeighbors && world.getBlockState(pos).useNeighborBrightness()) return brightestBeside(pos, at -> world.getLight(at, false));
        if (pos.getY() < 0) return 0;
        return world.getChunk(pos).getLightSubtracted(pos.getY() < 256 ? pos : new BlockPos(pos.getX(), 255, pos.getZ()), world.getSkylightSubtracted());
    }

    /** {@code World.setLightFor}. */
    public static void put(World world, EnumSkyBlock type, BlockPos pos, int value) {
        if (!world.isValid(pos) || !world.isBlockLoaded(pos)) return;
        world.getChunk(pos).setLightFor(type, pos, value);
        world.notifyLightSet(pos);
    }

    /** {@code World.checkLight}: both kinds. */
    public static boolean check(World world, BlockPos pos) {
        boolean sky = !noSky(world) && world.checkLightFor(EnumSkyBlock.SKY, pos);
        return world.checkLightFor(EnumSkyBlock.BLOCK, pos) | sky;
    }

    /** What the place's light should be: {@code World.getRawLight}. */
    private static int due(World world, EnumSkyBlock type, BlockPos pos) {
        boolean fromSky = type == EnumSkyBlock.SKY;
        if (fromSky && world.canSeeSky(pos)) return 15;
        IBlockState state = world.getBlockState(pos);
        int light = fromSky ? 0 : state.getLightValue(world, pos), dims = Math.max(1, state.getLightOpacity(world, pos));
        if (dims >= 15 || light >= 14) return light;
        for (EnumFacing side : EnumFacing.values()) {
            light = Math.max(light, world.getLightFor(type, pos.offset(side)) - dims);
            if (light >= 14) return light;
        }
        return light;
    }

    private static int packed(BlockPos from, BlockPos pos, int light) {
        return pos.getX() - from.getX() + 32 | pos.getY() - from.getY() + 32 << 6 | pos.getZ() - from.getZ() + 32 << 12 | light << 18;
    }

    private static BlockPos unpacked(BlockPos from, int at) {
        return new BlockPos((at & 63) - 32 + from.getX(), (at >> 6 & 63) - 32 + from.getY(), (at >> 12 & 63) - 32 + from.getZ());
    }

    private static int steps(BlockPos from, BlockPos pos) {
        return Math.abs(pos.getX() - from.getX()) + Math.abs(pos.getY() - from.getY()) + Math.abs(pos.getZ() - from.getZ());
    }

    /** {@code World.checkLightFor}. */
    public static boolean spread(World world, EnumSkyBlock type, BlockPos asked) {
        BlockPos from = asked.toImmutable();
        if (!world.isAreaLoaded(from, 16, false)) return false;
        int reach = world.isAreaLoaded(from, 18, false) ? 17 : 15, now = world.getLightFor(type, from), due = due(world, type, from);
        if (now == due) return true;
        int[] queue = SPARE.get();
        if (queue == null) queue = new int[QUEUE];
        else SPARE.remove();
        try {
            spread(world, type, from, reach, now, due, queue);
        } finally {
            SPARE.set(queue);
        }
        return true;
    }

    private static void spread(World world, EnumSkyBlock type, BlockPos from, int reach, int now, int due, int[] queue) {
        int next = 0, end = 0;
        queue[end++] = packed(from, from, due < now ? now : 0);
        if (due < now) { // first take away what came from here
            while (next < end) {
                int at = queue[next++], light = at >> 18 & 15;
                BlockPos pos = unpacked(from, at);
                if (world.getLightFor(type, pos) != light) continue;
                world.setLightFor(type, pos, 0);
                if (light <= 0 || steps(from, pos) >= reach) continue;
                for (EnumFacing side : EnumFacing.values()) {
                    BlockPos beside = pos.offset(side);
                    int dims = Math.max(1, world.getBlockState(beside).getLightOpacity(world, beside));
                    if (world.getLightFor(type, beside) == light - dims && end < queue.length) queue[end++] = packed(from, beside, light - dims);
                }
            }
            next = 0;
        }
        while (next < end) {
            BlockPos pos = unpacked(from, queue[next++]);
            int is = world.getLightFor(type, pos), light = due(world, type, pos);
            if (light == is) continue;
            world.setLightFor(type, pos, light);
            if (light <= is || steps(from, pos) >= reach || end >= queue.length - 6) continue;
            for (EnumFacing side : ONWARD) {
                BlockPos beside = pos.offset(side);
                if (world.getLightFor(type, beside) < light) queue[end++] = packed(from, beside, 0);
            }
        }
    }
}
