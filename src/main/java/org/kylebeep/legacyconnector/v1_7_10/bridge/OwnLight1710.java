package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.util.Facing;
import legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray;

/**
 * The light of a chunk in a world a mod made itself ({@link OwnWorlds1710}), kept and spread as 1.7.10 did: a section has light of its own from its first block
 * on, a block that opens a new top section or changes its column's height darkens what lies under it, and {@link #spread} carries light from place to place
 * where the chunks 17 blocks around are there. A world whose class answers {@code updateLightByType} itself spreads none, as in 1.7.10.
 */
public final class OwnLight1710 {
    private static final int SECTIONS = 16, QUEUE = 32768;
    /** The places {@link #spread} still has to look at; taken while in use, as a block's light may ask for light again. */
    private static final ThreadLocal<int[]> SPARE = new ThreadLocal<>();

    private final Chunk chunk;
    private final NibbleArray[] sky = new NibbleArray[SECTIONS], lamps = new NibbleArray[SECTIONS];
    private final boolean[] gaps = new boolean[256];

    public OwnLight1710(Chunk chunk) {
        this.chunk = chunk;
    }

    private boolean noSky() {
        var provider = World.mcc$get$provider(chunk.worldObj);
        return provider != null && provider.hasNoSky;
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
        sky[section] = new NibbleArray(4096, 4);
        lamps[section] = new NibbleArray(4096, 4);
    }

    private NibbleArray of(EnumSkyBlock type, int section) {
        return (type == EnumSkyBlock.Sky ? sky : lamps)[section];
    }

    /** The section's light itself, not a copy. */
    public NibbleArray array(EnumSkyBlock type, int section) {
        if (!has(section)) open(section);
        return of(type, section);
    }

    public void array(EnumSkyBlock type, int section, NibbleArray own) {
        if (!has(section)) open(section);
        (type == EnumSkyBlock.Sky ? sky : lamps)[section] = own;
    }

    /** {@code getSavedLightValue}. */
    public int saved(EnumSkyBlock type, int x, int y, int z) {
        if (!has(y >> 4)) return chunk.canBlockSeeTheSky(x, y, z) ? type.defaultLightValue : 0;
        if (type == EnumSkyBlock.Sky && noSky()) return 0;
        return of(type, y >> 4).get(x, y & 15, z);
    }

    /** {@code setLightValue}. */
    public void set(EnumSkyBlock type, int x, int y, int z, int value) {
        if (y < 0 || y >> 4 >= SECTIONS) return;
        if (!has(y >> 4)) {
            open(y >> 4);
            chunk.generateSkylightMap();
        }
        if (type != EnumSkyBlock.Sky || !noSky()) of(type, y >> 4).set(x, y & 15, z, value);
    }

    /** {@code getBlockLightValue}. */
    public int brightest(int x, int y, int z, int subtracted) {
        boolean dark = noSky();
        if (!has(y >> 4)) return !dark && subtracted < EnumSkyBlock.Sky.defaultLightValue ? EnumSkyBlock.Sky.defaultLightValue - subtracted : 0;
        int fromSky = dark ? 0 : sky[y >> 4].get(x, y & 15, z);
        return Math.max(lamps[y >> 4].get(x, y & 15, z), fromSky - subtracted);
    }

    private void setSky(int x, int y, int z, int value) {
        sky[y >> 4].set(x, y & 15, z, value);
    }

    private void redraw(int x, int y, int z) {
        int gx = chunk.xPosition * 16 + x, gz = chunk.zPosition * 16 + z;
        chunk.worldObj.mcc$tell(l -> l.markBlockForRenderUpdate(gx, y, gz));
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
                    int dims = chunk.getBlockLightOpacity(x, y, z);
                    if (dims == 0 && light != 15) dims = 1;
                    light -= dims;
                    if (light > 0 && has(y >> 4)) {
                        setSky(x, y, z, light);
                        redraw(x, y, z);
                    }
                } while (--y > 0 && light > 0);
            }
        }
    }

    /** The light half of {@code relightBlock}: the column's height went from one value to another. */
    public void column(int x, int z, int before, int now) {
        if (before == now) return;
        World world = chunk.worldObj;
        int gx = chunk.xPosition * 16 + x, gz = chunk.zPosition * 16 + z, low = Math.min(before, now), high = Math.max(before, now);
        world.markBlocksDirtyVertical(gx, gz, now, before);
        if (noSky()) return;
        for (int y = low; y < high; y++) {
            if (!has(y >> 4)) continue;
            setSky(x, y, z, now < before ? 15 : 0);
            redraw(x, y, z);
        }
        for (int y = now, light = 15; y > 0 && light > 0; ) {
            light = Math.max(0, light - Math.max(1, chunk.getBlockLightOpacity(x, --y, z)));
            if (has(y >> 4)) setSky(x, y, z, light);
        }
        between(gx - 1, gz, low, high);
        between(gx + 1, gz, low, high);
        between(gx, gz - 1, low, high);
        between(gx, gz + 1, low, high);
        between(gx, gz, low, high);
    }

    /** {@code updateSkylightNeighborHeight}. */
    private void between(int x, int z, int from, int to) {
        if (to <= from || !chunk.worldObj.doChunksNearChunkExist(x, 0, z, 16)) return;
        for (int y = from; y < to; y++) chunk.worldObj.updateLightByType(EnumSkyBlock.Sky, x, y, z);
    }

    /** {@code propagateSkylightOcclusion}: the column and those beside it are looked at when the chunk is next ticked. */
    public void gap(int x, int z) {
        gaps[x + z * 16] = true;
        chunk.isGapLightingUpdated = true;
    }

    /** {@code recheckGaps}. */
    public void gaps(boolean onlyOne) {
        World world = chunk.worldObj;
        if (!world.doChunksNearChunkExist(chunk.xPosition * 16 + 8, 0, chunk.zPosition * 16 + 8, 16)) return;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                if (!gaps[x + z * 16]) continue;
                gaps[x + z * 16] = false;
                int height = chunk.getHeightValue(x, z), gx = chunk.xPosition * 16 + x, gz = chunk.zPosition * 16 + z;
                int lowest = Math.min(Math.min(world.getChunkHeightMapMinimum(gx - 1, gz), world.getChunkHeightMapMinimum(gx + 1, gz)),
                        Math.min(world.getChunkHeightMapMinimum(gx, gz - 1), world.getChunkHeightMapMinimum(gx, gz + 1)));
                beside(gx, gz, lowest);
                beside(gx - 1, gz, height);
                beside(gx + 1, gz, height);
                beside(gx, gz - 1, height);
                beside(gx, gz + 1, height);
                if (onlyOne) return;
            }
        }
        chunk.isGapLightingUpdated = false;
    }

    /** {@code checkSkylightNeighborHeight}. */
    private void beside(int x, int z, int height) {
        int there = chunk.worldObj.getHeightValue(x, z);
        if (there > height) between(x, z, height, there + 1);
        else if (there < height) between(x, z, there, height + 1);
    }

    /** What the place's light should be: {@code World.computeLightValue}. */
    private static int due(World world, EnumSkyBlock type, int x, int y, int z) {
        boolean fromSky = type == EnumSkyBlock.Sky;
        if (fromSky && world.canBlockSeeTheSky(x, y, z)) return 15;
        Block block = world.getBlock(x, y, z);
        int shines = block.getLightValue(world, x, y, z), light = fromSky ? 0 : shines, dims = block.getLightOpacity(world, x, y, z);
        if (dims >= 15 && shines > 0) dims = 1;
        if (dims < 1) dims = 1;
        if (dims >= 15) return 0;
        if (light >= 14) return light;
        for (int side = 0; side < 6; side++) {
            light = Math.max(light, world.getSavedLightValue(type, x + Facing.offsetsXForSide[side], y + Facing.offsetsYForSide[side],
                    z + Facing.offsetsZForSide[side]) - dims);
            if (light >= 14) return light;
        }
        return light;
    }

    private static int packed(int dx, int dy, int dz, int light) {
        return dx + 32 | dy + 32 << 6 | dz + 32 << 12 | light << 18;
    }

    /** {@code updateLightByType}, once the chunks around are known to be there. */
    public static boolean spread(World world, EnumSkyBlock type, int x, int y, int z) {
        int now = world.getSavedLightValue(type, x, y, z), due = due(world, type, x, y, z);
        if (now == due) return true;
        int[] queue = SPARE.get();
        if (queue == null) queue = new int[QUEUE];
        else SPARE.remove();
        try {
            spread(world, type, x, y, z, now, due, queue);
        } finally {
            SPARE.set(queue);
        }
        return true;
    }

    private static void spread(World world, EnumSkyBlock type, int x, int y, int z, int now, int due, int[] queue) {
        int next = 0, end = 0;
        queue[end++] = packed(0, 0, 0, due < now ? now : 0);
        if (due < now) { // first take away what came from here
            while (next < end) {
                int at = queue[next++], px = (at & 63) - 32 + x, py = (at >> 6 & 63) - 32 + y, pz = (at >> 12 & 63) - 32 + z, light = at >> 18 & 15;
                if (world.getSavedLightValue(type, px, py, pz) != light) continue;
                world.setLightValue(type, px, py, pz, 0);
                if (light <= 0 || Math.abs(px - x) + Math.abs(py - y) + Math.abs(pz - z) >= 17) continue;
                for (int side = 0; side < 6; side++) {
                    int nx = px + Facing.offsetsXForSide[side], ny = py + Facing.offsetsYForSide[side], nz = pz + Facing.offsetsZForSide[side];
                    int dims = Math.max(1, world.getBlock(nx, ny, nz).getLightOpacity(world, nx, ny, nz));
                    if (world.getSavedLightValue(type, nx, ny, nz) == light - dims && end < queue.length) queue[end++] = packed(nx - x, ny - y, nz - z, light - dims);
                }
            }
            next = 0;
        }
        while (next < end) {
            int at = queue[next++], px = (at & 63) - 32 + x, py = (at >> 6 & 63) - 32 + y, pz = (at >> 12 & 63) - 32 + z;
            int is = world.getSavedLightValue(type, px, py, pz), light = due(world, type, px, py, pz);
            if (light == is) continue;
            world.setLightValue(type, px, py, pz, light);
            if (light <= is || Math.abs(px - x) + Math.abs(py - y) + Math.abs(pz - z) >= 17 || end >= queue.length - 6) continue;
            if (world.getSavedLightValue(type, px - 1, py, pz) < light) queue[end++] = packed(px - 1 - x, py - y, pz - z, 0);
            if (world.getSavedLightValue(type, px + 1, py, pz) < light) queue[end++] = packed(px + 1 - x, py - y, pz - z, 0);
            if (world.getSavedLightValue(type, px, py - 1, pz) < light) queue[end++] = packed(px - x, py - 1 - y, pz - z, 0);
            if (world.getSavedLightValue(type, px, py + 1, pz) < light) queue[end++] = packed(px - x, py + 1 - y, pz - z, 0);
            if (world.getSavedLightValue(type, px, py, pz - 1) < light) queue[end++] = packed(px - x, py - y, pz - 1 - z, 0);
            if (world.getSavedLightValue(type, px, py, pz + 1) < light) queue[end++] = packed(px - x, py - y, pz + 1 - z, 0);
        }
    }
}
