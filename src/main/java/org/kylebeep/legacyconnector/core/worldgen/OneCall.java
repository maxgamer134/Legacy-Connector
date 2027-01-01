package org.kylebeep.legacyconnector.core.worldgen;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A trial ({@code deepLayer.oneCallMods}, off): a generator is called once for a chunk, as in the old game, and its ore veins move to the height
 * {@link OreSpread} gives them while they are written. In the shifted mode it is called once for each height instead, and a mod that notes what it has
 * built, or counts its calls, hears of each of them.
 *
 * <p>The game's own vein generator says where a vein starts before it looks at a block: the vein is made at its new height from the first look on
 * ({@link #vein}). What a mod writes block by block is written where the mod puts it, so all it reads meanwhile is right, and its veins move as a whole
 * when the call is over ({@link #settle}): only then it is known which blocks are a building's walls ({@link StructureWalls}). Such a vein was fitted to
 * the stone at its old height, so a block that finds none at the new one is left out, and counted.
 */
public final class OneCall {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldGen");
    private static final ThreadLocal<OneCall> RUN = new ThreadLocal<>();

    /** What a generator's veins did, for the log. */
    static final class Count {
        long calls, made, moved, stayed, noStone, walls;
    }

    private static final Map<String, Count> COUNTS = new ConcurrentHashMap<>();

    /** A block a mod wrote into natural stone: what stood there, what it wrote last, the form that got there, and the pass its vein belongs to. */
    private record Cell(BlockState before, BlockState asked, BlockState placed, int pass) {}

    private final WorldGenRegion region;
    private final int min, passes;
    private final String owner;
    private final StructureWalls walls;
    private final Count count;
    private final BiFunction<BlockPos, BlockState, BlockState> fit;
    private final Long2ObjectLinkedOpenHashMap<Cell> cells = new Long2ObjectLinkedOpenHashMap<>();
    /** Set while a vein is made at its new height, and while veins are moved: those writes are where they belong. */
    private boolean placed;

    private OneCall(WorldGenRegion region, String owner, BiFunction<BlockPos, BlockState, BlockState> fit) {
        this.region = region;
        this.min = region.getMinBuildHeight();
        this.passes = OreSpread.deepPasses(min);
        this.owner = owner;
        this.walls = new StructureWalls(owner);
        this.count = COUNTS.computeIfAbsent(owner, k -> new Count());
        this.fit = fit;
    }

    /**
     * Calls a generator. {@code fit}: the form of an ore at a place (the deepslate one in deepslate). In a level that is no generation region, and in a
     * dimension that begins at 0, the generator is just called.
     */
    public static void run(LevelAccessor level, String owner, BiFunction<BlockPos, BlockState, BlockState> fit, Runnable generate) {
        if (!(level instanceof WorldGenRegion region) || OreSpread.deepPasses(region.getMinBuildHeight()) <= 0) {
            generate.run();
            return;
        }
        OneCall outer = RUN.get(), call = new OneCall(region, owner, fit);
        OreSpread.reset();
        RUN.set(call);
        try {
            generate.run();
        } finally {
            call.placed = true; // also after a failure: what it wrote until then stands, as in the old game
            try {
                InPlaceStructureGuard.settling(call::settle);
            } finally {
                OreSpread.reset();
                if (outer == null) RUN.remove();
                else RUN.set(outer);
            }
        }
    }

    /**
     * Makes a vein of the game's generator at its height. {@code intoStone}: the vein puts something that is no natural stone into stone; any other is
     * made where it is. {@code shift} moves the world view of this thread (0: back).
     */
    public static <T> T vein(int x, int y, int z, BooleanSupplier intoStone, IntConsumer shift, Supplier<T> make) {
        OneCall call = RUN.get();
        if (call == null || call.placed) return OreSpread.vein(x, y, z, make);
        return OreSpread.vein(x, y, z, () -> {
            int pass = intoStone.getAsBoolean() ? call.pass(x, y, z) : 0;
            synchronized (call.count) {
                call.count.made++;
            }
            if (pass == 0) return make.get();
            call.placed = true;
            shift.accept(OreSpread.bottomOfPass(call.min, call.passes - pass));
            try {
                return make.get();
            } finally {
                shift.accept(0);
                call.placed = false;
            }
        });
    }

    private int pass(int x, int y, int z) {
        return OreSpread.veinPass(x, y, z, passes, (gx, gz) -> RegionChunks.ground(region, gx, gz));
    }

    /** Whether this thread makes a vein at its new height now. */
    public static boolean inVein() {
        OneCall call = RUN.get();
        return call != null && call.placed;
    }

    /** Whether a block written into natural stone counts as ore, as for the ore partition of the other modes. */
    public static boolean ore(BlockState state) {
        return state != null && !state.isAir() && !state.hasBlockEntity() && !state.is(BlockTags.BASE_STONE_OVERWORLD);
    }

    /** The generator wrote a block into the region, over {@code before}: {@code asked}, which got there as {@code state}. */
    public static void wrote(BlockPos p, BlockState before, BlockState asked, BlockState state) {
        OneCall call = RUN.get();
        if (call != null && !call.placed) call.note(p, before, asked, state);
    }

    private void note(BlockPos p, BlockState before, BlockState asked, BlockState state) {
        long key = p.asLong();
        if (state.isAir()) {
            walls.air(p, before);
            cells.remove(key);
        } else if (state.hasBlockEntity()) {
            walls.opened(p);
            cells.remove(key);
        } else {
            if (!state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES)) walls.block(p);
            Cell cell = cells.get(key);
            if (cell != null) cells.put(key, new Cell(cell.before(), asked, state, cell.pass()));
            else if (before.is(BlockTags.BASE_STONE_OVERWORLD) && ore(state) && cells.size() < StructureWalls.LIMIT) {
                cells.put(key, new Cell(before, asked, state, pass(p.getX(), p.getY(), p.getZ())));
            }
        }
    }

    /**
     * Where an ore goes that the generator writes past the region, into a chunk that gets it later. Only a tagged ore moves: whether another block is a wall
     * is known when the call is over, and it waits for its chunk by then.
     */
    public static BlockPos far(BlockPos p, BlockState state, BlockState predicted) {
        OneCall call = RUN.get();
        if (call == null || call.placed || predicted == null || !state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES) || state.hasBlockEntity()
                || !predicted.is(BlockTags.BASE_STONE_OVERWORLD)) return p;
        int pass = call.pass(p.getX(), p.getY(), p.getZ());
        return pass == 0 ? p : p.above(OreSpread.bottomOfPass(call.min, call.passes - pass));
    }

    private void settle() {
        record Move(BlockPos to, BlockState ore) {}
        List<Move> moves = new ArrayList<>();
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        long[] stayed = new long[2]; // at their height; walls
        for (var e : cells.long2ObjectEntrySet()) walls.ask(BlockPos.of(e.getLongKey()), e.getValue());
        walls.decide(k -> false, true, (p, what, wall) -> {
            Cell cell = (Cell) what;
            if (wall || cell.pass() == 0) {
                stayed[wall ? 1 : 0]++;
                return;
            }
            // all veins are taken out first: where one goes another may stand that goes as well
            BlockState now = region.getBlockState(p);
            if (!now.is(cell.placed().getBlock())) return;
            region.setBlock(p, cell.before(), flags);
            moves.add(new Move(p.above(OreSpread.bottomOfPass(min, passes - cell.pass())), now == cell.placed() ? cell.asked() : now)); // its metadata may have been set since
        });
        int moved = 0;
        for (Move m : moves) {
            if (region.isOutsideBuildHeight(m.to()) || !region.getBlockState(m.to()).is(BlockTags.BASE_STONE_OVERWORLD)) continue;
            if (region.setBlock(m.to(), fit.apply(m.to(), m.ore()), flags)) moved++;
        }
        synchronized (count) {
            count.calls++;
            count.moved += moved;
            count.noStone += moves.size() - moved;
            count.stayed += stayed[0];
            count.walls += stayed[1];
            if (Long.bitCount(count.calls) == 1) LOG.info("One call for each chunk: {}", line(owner, count));
        }
    }

    private static String line(String owner, Count c) {
        return owner + ": " + c.calls + " calls, " + c.made + " veins of the game's generator; of its own blocks in stone " + c.moved + " moved, " + c.stayed
                + " stay at their height, " + c.noStone + " found no stone at the new one, " + c.walls + " are walls";
    }

    /** What each generator has done so far. */
    public static List<String> report() {
        List<String> out = new ArrayList<>();
        COUNTS.forEach((owner, c) -> {
            synchronized (c) {
                out.add(line(owner, c));
            }
        });
        out.sort(null);
        return out;
    }
}
