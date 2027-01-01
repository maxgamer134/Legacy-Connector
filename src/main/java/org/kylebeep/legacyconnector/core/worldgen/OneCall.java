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
 * when the call is over ({@link #settle}): only then it is known which blocks are a building's walls ({@link StructureWalls}).
 *
 * <p>Such a vein has to ask the stone only once as well. From its first ore on, what the mod asks about a place beside it is answered for the place where
 * that ore goes ({@link #read}), and an ore written there is kept until the end ({@link #takes}). That is over with the first other block the mod writes.
 * Only a tagged ore begins this: whether another block is an ore is not known while the mod writes. The first block was asked about at its old height: if
 * it finds no stone at the new one it is left out, or stays where it is when it is all there is of the vein.
 */
public final class OneCall {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldGen");
    private static final ThreadLocal<OneCall> RUN = new ThreadLocal<>();

    /** What a generator's veins did, for the log. */
    static final class Count {
        long calls, made, moved, stayed, noStone, walls;
        /** Places answered for the new height; of them: rock there and no ore written after it, so perhaps not the vein that asked; veins of one block left alone. */
        long answered, unused, alone;
        /** What stood at the new height instead of stone: when a block was moved, and when the mod asked. */
        final Map<String, Long> inTheWay = new java.util.TreeMap<>(), asked = new java.util.TreeMap<>();
    }

    private static final Map<String, Count> COUNTS = new ConcurrentHashMap<>();

    /**
     * A block a mod wrote into natural stone: what stood there, what it wrote last, the form that got there (null: it waits, see {@link #takes}), the pass its
     * vein belongs to and the vein's number.
     */
    private record Cell(BlockState before, BlockState asked, BlockState placed, int pass, int vein) {}

    /** How many calls run now: a world asks this at each read, so nothing is looked up while there is none. */
    private static final java.util.concurrent.atomic.AtomicInteger RUNNING = new java.util.concurrent.atomic.AtomicInteger();

    private final WorldGenRegion region;
    private final int min, passes;
    private final String owner;
    private final StructureWalls walls;
    private final Count count;
    private final BiFunction<BlockPos, BlockState, BlockState> fit;
    private final Long2ObjectLinkedOpenHashMap<Cell> cells = new Long2ObjectLinkedOpenHashMap<>();
    /** The mod's own vein: its number, its first block, its pass, and its ore while the mod writes it (null: over). */
    private int vein, firstX, firstY, firstZ, veinPass;
    /** How many veins have a number; and whether the game's generator makes one at its old height now: all it writes is that vein. */
    private int veins;
    private boolean standing;
    private Block veinOre;
    /** Places the mod asked about that were answered for the new height: whether there was stone. */
    private final it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap answers = new it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap();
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
        RUNNING.incrementAndGet();
        try {
            generate.run();
        } finally {
            call.placed = true; // also after a failure: what it wrote until then stands, as in the old game
            try {
                InPlaceStructureGuard.settling(call::settle);
            } finally {
                RUNNING.decrementAndGet();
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
            call.veinOre = null; // a vein of the mod's own is over
            if (pass == 0) return call.standing(make);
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

    /** Makes a vein of the game's generator where it is: its blocks are noted under a number of their own, whatever vein the mod wrote before. */
    private <T> T standing(Supplier<T> make) {
        int wasVein = vein, wasPass = veinPass;
        boolean was = standing;
        vein = ++veins;
        veinPass = 0;
        standing = true;
        try {
            return make.get();
        } finally {
            vein = wasVein;
            veinPass = wasPass;
            standing = was;
        }
    }

    private int pass(int x, int y, int z) {
        return OreSpread.veinPass(x, y, z, passes, (gx, gz) -> RegionChunks.ground(region, gx, gz));
    }

    /** The pass of an ore the mod writes by itself: that of the vein it is beside, else a new one's. */
    private int ownPass(BlockPos p) {
        if (!standing && !beside(p.getX(), p.getY(), p.getZ())) {
            OreSpread.reset();
            vein = ++veins;
            firstX = p.getX();
            firstY = p.getY();
            firstZ = p.getZ();
            veinPass = pass(firstX, firstY, firstZ);
            veinOre = null;
        }
        return veinPass;
    }

    private boolean beside(int x, int y, int z) {
        return vein != 0 && Math.abs(x - firstX) <= OreSpread.REACH && Math.abs(y - firstY) <= OreSpread.REACH && Math.abs(z - firstZ) <= OreSpread.REACH;
    }

    private static boolean tagged(BlockState state) {
        return state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES) && !state.hasBlockEntity();
    }

    /** Whether {@link #read} may have something to say. */
    public static boolean reads() {
        if (RUNNING.get() == 0) return false;
        OneCall call = RUN.get();
        return call != null && !call.placed && (call.veinOre != null || !call.answers.isEmpty());
    }

    /**
     * What a mod is told about a place beside the vein it writes: what is where that vein's ore goes ({@code there}, with the world view moved by
     * {@code shift}); an ore that waits for its place is seen where the mod wrote it ({@code own}). Null: the world has the answer.
     */
    public static <T> T read(int x, int y, int z, IntConsumer shift, Supplier<T> there, java.util.function.Function<BlockState, T> own) {
        OneCall call = RUN.get();
        long key = BlockPos.asLong(x, y, z);
        Cell cell = call.cells.get(key);
        if (cell != null) return cell.placed() == null ? own.apply(cell.asked()) : null;
        if (call.veinOre == null || call.veinPass == 0 || !call.beside(x, y, z) || !RegionChunks.writable(call.region, x >> 4, z >> 4)) return null;
        int up = OreSpread.bottomOfPass(call.min, call.passes - call.veinPass);
        BlockPos to = new BlockPos(x, y + up, z);
        if (call.region.isOutsideBuildHeight(to)) return null;
        if (!call.answers.containsKey(key)) {
            BlockState stands = call.region.getBlockState(to);
            boolean stone = stands.is(BlockTags.BASE_STONE_OVERWORLD);
            call.answers.put(key, stone);
            synchronized (call.count) {
                call.count.answered++;
                if (!stone) call.count.asked.merge(name(stands), 1L, Long::sum);
            }
        }
        call.placed = true;
        shift.accept(up);
        try {
            return there.get();
        } finally {
            shift.accept(0);
            call.placed = false;
        }
    }

    private static String name(BlockState state) {
        return String.valueOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    /** Whether an ore the mod writes at a place that was answered for the new height waits for the end of the call; the mod sees it where it wrote it. */
    public static boolean takes(BlockPos p, BlockState state) {
        if (RUNNING.get() == 0) return false;
        OneCall call = RUN.get();
        if (call == null || call.placed) return false;
        long key = p.asLong();
        Cell old = call.cells.get(key);
        boolean waits = old != null && old.placed() == null;
        if (!tagged(state) || !waits && (old != null || call.veinOre == null || !call.answers.containsKey(key) || !call.beside(p.getX(), p.getY(), p.getZ()))) return false;
        call.veinOre = state.getBlock();
        call.cells.put(key, waits ? new Cell(old.before(), state, null, old.pass(), old.vein())
                : new Cell(call.region.getBlockState(p), state, null, call.veinPass, call.vein));
        return true;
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
        Cell waiting = cells.get(key);
        if (waiting != null && waiting.placed() == null) cells.remove(key); // another block than an ore came into its place
        if (veinOre != null && asked.getBlock() != veinOre) veinOre = null;
        if (state.isAir()) {
            walls.air(p, before);
            cells.remove(key);
        } else if (state.hasBlockEntity()) {
            walls.opened(p);
            cells.remove(key);
        } else {
            if (!state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES)) walls.block(p);
            Cell cell = cells.get(key);
            if (cell != null) cells.put(key, new Cell(cell.before(), asked, state, cell.pass(), cell.vein()));
            else if (before.is(BlockTags.BASE_STONE_OVERWORLD) && ore(state) && cells.size() < StructureWalls.LIMIT) {
                int pass = ownPass(p);
                cells.put(key, new Cell(before, asked, state, pass, vein));
                if (pass != 0 && tagged(state)) veinOre = asked.getBlock();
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
        int pass = call.ownPass(p);
        return pass == 0 ? p : p.above(OreSpread.bottomOfPass(call.min, call.passes - pass));
    }

    private BlockPos moved(BlockPos p, Cell cell) {
        return p.above(OreSpread.bottomOfPass(min, passes - cell.pass()));
    }

    private boolean stone(BlockPos p) {
        return !region.isOutsideBuildHeight(p) && region.getBlockState(p).is(BlockTags.BASE_STONE_OVERWORLD);
    }

    private void settle() {
        record Move(BlockPos to, BlockState ore) {}
        List<Move> moves = new ArrayList<>();
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        long[] stayed = new long[3]; // at their height; walls; alone
        int[] sizes = new int[veins + 1];
        for (Cell cell : cells.values()) sizes[cell.vein()]++;
        for (var e : cells.long2ObjectEntrySet()) walls.ask(BlockPos.of(e.getLongKey()), e.getValue());
        walls.decide(k -> false, true, (p, what, wall) -> {
            Cell cell = (Cell) what;
            boolean waits = cell.placed() == null;
            if (wall || cell.pass() == 0) {
                stayed[wall ? 1 : 0]++;
                if (waits) region.setBlock(p, fit.apply(p, cell.asked()), flags);
                return;
            }
            if (waits) {
                moves.add(new Move(moved(p, cell), cell.asked()));
                return;
            }
            // all veins are taken out first: where one goes another may stand that goes as well
            BlockState now = region.getBlockState(p);
            if (!now.is(cell.placed().getBlock())) return;
            if (sizes[cell.vein()] == 1 && !stone(moved(p, cell))) {
                stayed[2]++;
                return;
            }
            region.setBlock(p, cell.before(), flags);
            moves.add(new Move(moved(p, cell), now == cell.placed() ? cell.asked() : now)); // its metadata may have been set since
        });
        int moved = 0;
        Map<String, Long> others = new java.util.HashMap<>();
        for (Move m : moves) {
            if (!stone(m.to())) others.merge(region.isOutsideBuildHeight(m.to()) ? "outside" : name(region.getBlockState(m.to())), 1L, Long::sum);
            else if (region.setBlock(m.to(), fit.apply(m.to(), m.ore()), flags)) moved++;
        }
        long unused = 0;
        for (var e : answers.long2BooleanEntrySet()) {
            if (e.getBooleanValue() && !cells.containsKey(e.getLongKey())) unused++;
        }
        synchronized (count) {
            count.calls++;
            count.moved += moved;
            count.noStone += moves.size() - moved;
            count.stayed += stayed[0];
            count.walls += stayed[1];
            count.alone += stayed[2];
            count.unused += unused;
            others.forEach((k, n) -> count.inTheWay.merge(k, n, Long::sum));
            if (Long.bitCount(count.calls) == 1) LOG.info("One call for each chunk: {}", line(owner, count));
        }
    }

    private static String line(String owner, Count c) {
        return owner + ": " + c.calls + " calls, " + c.made + " veins of the game's generator; of its own blocks in stone " + c.moved + " moved, " + c.stayed
                + " stay at their height, " + c.alone + " stay alone, " + c.noStone + " found no stone at the new one " + c.inTheWay + ", " + c.walls + " are walls; "
                + c.answered + " places answered for the new height, no stone at " + c.asked + ", stone and no ore after it at " + c.unused;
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
