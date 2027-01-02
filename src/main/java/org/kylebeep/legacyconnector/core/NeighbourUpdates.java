package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites;

/**
 * Neighbour updates of a legacy block write at the edge of the loaded area. The write tells the blocks around it, and telling one reads it: 1.7.10 and
 * 1.12.2 loaded (or generated) the chunk of that neighbour on the spot, which took one chunk's time. The modern game waits on the server thread until its
 * generation threads have finished that chunk, behind everything else they have to do: a structure's tile entity that grows a block two blocks from a
 * border stood the server still for more than a minute. The block itself is placed at once, where the mod wants it; a neighbour in a chunk that is not
 * loaded yet is told when it is ({@link DeferredGenWrites#updateWhenLoaded}, kept over a save), which nothing in a loaded chunk can tell from before.
 *
 * <p>Only while a legacy mod writes (or notifies) from the server thread: updates of the game and of modern mods are left as they are.
 */
public final class NeighbourUpdates {
    private NeighbourUpdates() {}

    /** Legacy writes with an unloaded chunk beside them that are running. Only the server thread changes it. */
    private static int atEdge;

    /** {@code level.setBlock}, with the updates of neighbours in chunks that are not loaded put off. */
    public static boolean setBlock(LevelAccessor level, BlockPos pos, BlockState state, int flags) {
        return setBlock(level, pos, state, flags, 4);
    }

    /** {@code lampOff}: the ticks after which a lit lamp written where there is no power goes out (up to 1.7.10 four, in 1.12.2 at once: 0). */
    public static boolean setBlock(LevelAccessor level, BlockPos pos, BlockState state, int flags, int lampOff) {
        if (!state.is(Blocks.REDSTONE_LAMP) || !(level instanceof ServerLevel server)) return write(level, pos, state, flags);
        BlockState before = level.getBlockState(pos);
        if (!write(level, pos, state, flags)) return false;
        if (before != state) lampAdded(server, pos, state, lampOff);
        return true;
    }

    /**
     * {@code BlockRedstoneLight.onBlockAdded}: a lamp looked at its power when it was written. Today's does so only when a player places it
     * ({@code getStateForPlacement}), so one that a mod set beside power stayed dark until something changed there. Beside a chunk that is not loaded
     * it stays as written: asking for the power would wait for that chunk.
     */
    private static void lampAdded(ServerLevel level, BlockPos pos, BlockState state, int lampOff) {
        if (level.captureBlockSnapshots || !level.getServer().isSameThread() || level.getBlockState(pos) != state || besideMissing(pos, (cx, cz) -> ReadyChunks.ready(level, cx, cz))) return;
        boolean lit = state.getValue(RedstoneLampBlock.LIT);
        if (level.hasNeighborSignal(pos) == lit) return;
        if (lit && lampOff > 0) level.scheduleTick(pos, state.getBlock(), lampOff);
        else level.setBlock(pos, state.cycle(RedstoneLampBlock.LIT), Block.UPDATE_CLIENTS);
    }

    private static boolean write(LevelAccessor level, BlockPos pos, BlockState state, int flags) {
        int how = level instanceof ServerLevel ? quiet(flags) : flags;
        if (UnloadingChunk.writing()) {
            if (UnloadingChunk.keeps(level, pos, state, flags)) return true;
            if (UnloadingChunk.leavingTile() && level instanceof ServerLevel server) {
                // the blocks around may stand in the chunk that goes: they hear of it when that is done
                boolean changed = level.setBlock(pos, state, how & ~Block.UPDATE_NEIGHBORS | Block.UPDATE_KNOWN_SHAPE);
                if (changed && (flags & Block.UPDATE_NEIGHBORS) != 0) UnloadingChunk.tellLater(server, pos, state);
                return changed;
            }
            UnloadingChunk.wrote(level, pos);
        }
        boolean quiet = (how & QUIET) != 0 && level instanceof ServerLevel server && server.getServer().isSameThread();
        if (quiet) quietWrites++;
        boolean edge = enter(level, pos);
        try {
            return level.setBlock(pos, state, how);
        } finally {
            if (edge) atEdge--;
            if (quiet) quietWrites--;
        }
    }

    /** Quiet writes of old mods that are running. Only the server thread changes it. */
    private static int quietWrites;

    /**
     * Whether a sand or gravel hears nothing of the change beside it: a write without flag 1 is running. Up to 1.12 such a write told no block, and sand
     * that hung in the air stayed until something else changed beside it; today the shape update alone starts its fall.
     */
    public static boolean heldUp(LevelAccessor level) {
        return quietWrites > 0 && level instanceof ServerLevel server && server.getServer().isSameThread();
    }

    /**
     * A flag of our own beside the game's. A write without flag 1 told no neighbour anything up to 1.12: a torch, a door's half or a flower stayed until
     * something else beside it changed. Today such a write still updates the shapes around it, and a block that has lost its support, or a door whose other
     * half is written next, goes at once. The game hands the flags on from update to update, so what follows from the write is known by it, whenever it runs.
     */
    static final int QUIET = 1 << 24;

    static int quiet(int flags) {
        return (flags & (Block.UPDATE_NEIGHBORS | Block.UPDATE_KNOWN_SHAPE)) == 0 ? flags | QUIET : flags;
    }

    /** Whether a shape update leaves the block, or the side a vine hangs on, that it would take away: an old mod's quiet write is the cause. Fences and panes still connect. */
    public static boolean stays(BlockState before, BlockState now, int flags) {
        return (flags & QUIET) != 0 && before != now && (now.isAir() || before.getBlock() instanceof net.minecraft.world.level.block.VineBlock);
    }

    /**
     * Up to 1.12 plants and cocoa looked at their support at every random tick, told or not ({@code BlockBush.updateTick}); today's do not. One that a quiet
     * write left without support gets one tick for it, at a time its position gives, on average as far away as the random one was. The lower half of a tall
     * plant also asked for its upper one there ({@code BlockDoublePlant.canBlockStay}); today's asks for its ground only.
     */
    public static void checkLater(LevelAccessor level, BlockPos pos) {
        if (level.isClientSide() || !level.hasChunksAt(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) return;
        BlockState state = level.getBlockState(pos);
        if (!checksItself(state)) return;
        // where the chunk beside it cannot be waited for the tick looks again
        if (LegacyChunkRead.asked(level, pos, () -> !lacksUpperHalf(state, level, pos) && state.canSurvive(level, pos), false)) return;
        int speed = level instanceof net.minecraft.world.level.ServerLevelAccessor in
                ? in.getLevel().getGameRules().getInt(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING) : 0;
        if (speed > 0) level.scheduleTick(pos, state.getBlock(), delay(pos, speed));
    }

    private static boolean lacksUpperHalf(BlockState state, LevelAccessor level, BlockPos pos) {
        var half = net.minecraft.world.level.block.DoublePlantBlock.HALF;
        var upper = net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER;
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.DoublePlantBlock) || state.getValue(half) == upper) return false;
        BlockState above = level.getBlockState(pos.above());
        return !above.is(state.getBlock()) || above.getValue(half) != upper;
    }

    static int delay(BlockPos pos, int speed) {
        return 1 + Math.floorMod(net.minecraft.util.Mth.getSeed(pos), 2 * Math.max(1, 4096 / speed));
    }

    /** The kinds that did; cane and cactus still do at a tick of theirs, and an old mod's own block has its own tick. */
    static boolean checksItself(BlockState state) {
        Block block = state.getBlock();
        return block instanceof net.minecraft.world.level.block.BushBlock || block instanceof net.minecraft.world.level.block.CocoaBlock
                || block instanceof net.minecraft.world.level.block.SugarCaneBlock || block instanceof net.minecraft.world.level.block.CactusBlock;
    }

    /** The tick of {@link #checkLater}, for the kinds that have none of their own. */
    public static void ticked(BlockState state, ServerLevel level, BlockPos pos) {
        if (checksItself(state)) dropIfUnsupported(level, pos);
    }

    /**
     * The other half of that rule: an old mod tells the blocks around {@code pos} itself, often after writing many quietly. Up to 1.12 that was when a block
     * without support dropped; today it looks at its support in shape updates alone.
     */
    public static void dropUnsupported(LevelAccessor access, BlockPos pos, Direction skip) {
        for (Direction side : SHAPE_ORDER) if (side != skip) dropIfUnsupported(access, pos.relative(side));
    }

    /** The same for one block that was told. */
    public static void dropIfUnsupported(LevelAccessor access, BlockPos pos) {
        if (!(access instanceof ServerLevel level) || !level.getServer().isSameThread() || level.isOutsideBuildHeight(pos)
                || !ReadyChunks.ready(level, pos.getX() >> 4, pos.getZ() >> 4)) return;
        BlockState state = level.getBlockState(pos);
        if (looksAround(state) && missingBeside(level, pos)) {
            DeferredGenWrites.updateWhenLoaded(level, pos, LOOK_LATER);
            return;
        }
        BlockState now = told(state, level, pos);
        if (now.isAir()) {
            if (!state.isAir()) Block.updateOrDestroy(state, now, level, pos, Block.UPDATE_ALL);
        } else if (now != state) {
            setBlock(level, pos, now, Block.UPDATE_CLIENTS);
        }
    }

    /** Written beside no block: what stands for the question of {@link #dropIfUnsupported} among the updates that wait. */
    private static final BlockState LOOK_LATER = net.minecraft.world.level.block.Blocks.STRUCTURE_VOID.defaultBlockState();

    /** Whether what waits is a block's look for its support, not an update of a block beside it. */
    public static boolean isLook(BlockState source) {
        return source == LOOK_LATER;
    }

    /** Whether an update that waited is a block's look for its support; it takes that look now. */
    public static boolean lookedNow(ServerLevel level, BlockPos pos, BlockState source) {
        if (!isLook(source)) return false;
        dropIfUnsupported(level, pos);
        return true;
    }

    /** Whether the chunk of a block right beside this one is not loaded. 1.7.10 and 1.12.2 loaded it to see the wall of a torch; here the torch waits for it. */
    private static boolean missingBeside(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            int cx = pos.getX() + side.getStepX() >> 4, cz = pos.getZ() + side.getStepZ() >> 4;
            if ((cx != pos.getX() >> 4 || cz != pos.getZ() >> 4) && !ReadyChunks.ready(level, cx, cz)) return true;
        }
        return false;
    }

    /** The kinds of the game that ask what is around them: all with a {@code canSurvive} of their own, vines and halves. */
    private static final ClassValue<Boolean> OWN_SUPPORT = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                for (Class<?> c = type; c != null && c != net.minecraft.world.level.block.state.BlockBehaviour.class; c = c.getSuperclass()) {
                    for (var m : c.getDeclaredMethods()) {
                        if (m.getName().equals("canSurvive") && m.getParameterCount() == 3) return true;
                    }
                }
                return false;
            } catch (LinkageError e) {
                return true;
            }
        }
    };

    private static boolean looksAround(BlockState state) {
        Block block = state.getBlock();
        return !(block instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockHostBase)
                && !(block instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockHostBase)
                && (isHalf(block) || block instanceof net.minecraft.world.level.block.VineBlock || OWN_SUPPORT.get(block.getClass()));
    }

    private static boolean isHalf(Block block) {
        return block instanceof net.minecraft.world.level.block.BedBlock || block instanceof net.minecraft.world.level.block.DoorBlock
                || block instanceof net.minecraft.world.level.block.DoublePlantBlock;
    }

    /** The same for a block of a building that is generated, which leaves nothing behind. */
    public static void toldInRegion(LevelAccessor level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos) || !level.hasChunksAt(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) return;
        BlockState state = level.getBlockState(pos), now = told(state, level, pos);
        if (now != state && standsAlone(level, pos)) level.setBlock(pos, now, Block.UPDATE_CLIENTS);
    }

    /** Whether all around it is there already: past the land being generated stands what was there before, and the building's own wall or other half waits. */
    private static boolean standsAlone(LevelAccessor level, BlockPos pos) {
        if (!(level instanceof net.minecraft.server.level.WorldGenRegion region)) return true;
        for (Direction side : SHAPE_ORDER) {
            BlockPos beside = pos.relative(side);
            if (!org.kylebeep.legacyconnector.core.worldgen.RegionChunks.writable(region, beside.getX() >> 4, beside.getZ() >> 4)
                    || org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.waitingInReach(region.getLevel(), beside) != null) return false;
        }
        return true;
    }

    /**
     * What a block of the game is after it was told: air without its support or, for half a bed, door or tall plant, the other half (its lower half stands on
     * the ground, and went all the same); a vine keeps the sides that still hang on something. Asks for the support first: an observer takes a shape update for a change it has seen. Old mods' own blocks hear the notification itself.
     */
    static BlockState told(BlockState state, LevelAccessor level, BlockPos pos) {
        Block block = state.getBlock();
        if (state.isAir() || block instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockHostBase
                || block instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockHostBase) return state;
        boolean vine = block instanceof net.minecraft.world.level.block.VineBlock;
        if (!vine && !isHalf(block) && state.canSurvive(level, pos)) return state;
        for (Direction side : SHAPE_ORDER) {
            BlockPos beside = pos.relative(side);
            if (!level.hasChunkAt(beside)) continue;
            BlockState now = state.updateShape(side, level.getBlockState(beside), level, pos, beside);
            if (now.isAir() || vine) state = now;
            if (state.isAir()) return state;
        }
        return state; // the game leaves it as well
    }

    /** Runs a legacy mod's own notification of the blocks around {@code pos} the same way. */
    public static void notifying(LevelAccessor level, BlockPos pos, Runnable notify) {
        if (!enter(level, pos)) {
            notify.run();
            return;
        }
        try {
            notify.run();
        } finally {
            atEdge--;
        }
    }

    /**
     * {@code markDirty} of an old tile entity, which tells the comparators beside it. A mod that does so while the chunk of the tile entity arrives (Forge's
     * ChunkEvent.Load) would wait for the chunk beside it, whose arrival waits for this one: the world never opened.
     */
    public static void changed(net.minecraft.world.level.block.entity.BlockEntity entity) {
        notifying(entity.getLevel(), entity.getBlockPos(), entity::setChanged);
    }

    /**
     * Hands a chunk that arrives to old mods (Forge's ChunkEvent.Load). Whatever they change there, through the game's own methods too (an item put into a
     * chest), tells no neighbour in a chunk that is not there yet: none of those can arrive before these handlers are done.
     */
    public static void arriving(LevelAccessor access, Runnable handlers) {
        if (!(access instanceof ServerLevel level) || !level.getServer().isSameThread()) {
            handlers.run();
            return;
        }
        atEdge++;
        try {
            ArrivingChunks.telling(level, handlers);
        } finally {
            atEdge--;
        }
    }

    /**
     * Tells one block of the game that something beside it changed, for a legacy mod that called the block's own hook ({@code onNeighborBlockChange},
     * {@code neighborChanged}) instead of the world's notification: redstone mods run through the blocks around a wire themselves. As there, the block
     * answers before the call returns.
     */
    public static void tell(ServerLevel level, BlockPos pos, BlockState state, Block neighbor, BlockPos from) {
        notifying(level, pos, () -> {
            state.handleNeighborChanged(level, pos, neighbor, from, false);
            dropIfUnsupported(level, pos);
        });
    }

    /**
     * The other thing a change of a block entity told the blocks around it ({@code onNeighborChange}, with the place of the block entity): right beside it all of
     * them, behind a solid block those that ask for it, as comparators do. For an update that waited, which knows the block that changed and not where it is.
     * It waited for the block right beside; where that one is solid, the one behind it is told as well.
     */
    public static void changedBeside(ServerLevel level, BlockPos pos, BlockState source) {
        if (!source.hasBlockEntity()) return;
        BlockState told = level.getBlockState(pos);
        for (Direction side : Direction.values()) {
            BlockPos from = pos.relative(side);
            if (!readable(level, from)) continue;
            BlockState beside = level.getBlockState(from);
            if (!beside.is(source.getBlock())) {
                if (!told.getWeakChanges(level, pos) || !beside.isRedstoneConductor(level, from) || !readable(level, from = from.relative(side))
                        || !level.getBlockState(from).is(source.getBlock())) continue;
            }
            told.onNeighborChange(level, pos, from);
            if (from.distManhattan(pos) != 1 || !told.isRedstoneConductor(level, pos)) continue;
            BlockPos behind = pos.relative(side.getOpposite());
            if (!readable(level, behind)) continue;
            BlockState there = level.getBlockState(behind);
            if (there.getWeakChanges(level, behind)) there.onNeighborChange(level, behind, from);
        }
    }

    private static boolean readable(ServerLevel level, BlockPos pos) {
        return !level.isOutsideBuildHeight(pos) && ReadyChunks.ready(level, pos.getX() >> 4, pos.getZ() >> 4);
    }

    private static boolean enter(LevelAccessor access, BlockPos pos) {
        if (!(access instanceof ServerLevel level) || !level.getServer().isSameThread() || !besideMissing(pos, (cx, cz) -> ReadyChunks.ready(level, cx, cz))) return false;
        atEdge++;
        return true;
    }

    interface Loaded {
        boolean chunk(int cx, int cz);
    }

    /** Whether a chunk within two blocks (an update passes through a neighbour, as redstone and comparators do) is not loaded. */
    static boolean besideMissing(BlockPos pos, Loaded loaded) {
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4, x = pos.getX() & 15, z = pos.getZ() & 15;
        if (x > 1 && x < 14 && z > 1 && z < 14) return false;
        int x0 = x <= 1 ? -1 : 0, x1 = x >= 14 ? 1 : 0, z0 = z <= 1 ? -1 : 0, z1 = z >= 14 ? 1 : 0;
        for (int dx = x0; dx <= x1; dx++) {
            for (int dz = z0; dz <= z1; dz++) if ((dx | dz) != 0 && !loaded.chunk(cx + dx, cz + dz)) return true;
        }
        return false;
    }

    /** Asked before the game updates the block at {@code pos}: true when its chunk is not loaded and a legacy write is the cause. It is updated on arrival. */
    public static boolean putOff(LevelAccessor access, BlockPos pos, BlockState source) {
        if (atEdge == 0 || !(access instanceof ServerLevel level) || !level.getServer().isSameThread() || level.isOutsideBuildHeight(pos)
                || ReadyChunks.ready(level, pos.getX() >> 4, pos.getZ() >> 4)) return false;
        DeferredGenWrites.updateWhenLoaded(level, pos, source);
        return true;
    }

    private static final Direction[] SHAPE_ORDER = {Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH, Direction.DOWN, Direction.UP};

    /**
     * {@code Block.updateFromNeighbourShapes} (its order), without the sides whose chunk is not loaded: the block connects to those when they arrive, as
     * the neighbour's update refreshes the shapes around it.
     */
    public static BlockState connected(BlockState state, LevelAccessor access, BlockPos pos) {
        if (!(access instanceof ServerLevel level) || !level.getServer().isSameThread()) return Block.updateFromNeighbourShapes(state, access, pos);
        for (Direction side : SHAPE_ORDER) {
            BlockPos at = pos.relative(side);
            if (ReadyChunks.ready(level, at.getX() >> 4, at.getZ() >> 4)) state = state.updateShape(side, level.getBlockState(at), level, pos, at);
        }
        return state;
    }

    /**
     * What the old games drew from the blocks beside it and today's keeps in the state (1.12.2 {@code getActualState}, 1.7.10 the renderer): the arms of
     * fences, panes and walls, the corners of stairs, the low gate, the lines of redstone and tripwire, the chorus plant, snow on grass. Old code writes
     * the plain block, so it is joined here as it stands. Only the state to write is worked out: nothing is written or told, and the flags of the write
     * stay the mod's. For a level that lives; a chunk being made is joined when it is finished.
     */
    public static BlockState drawn(BlockState written, LevelAccessor level, BlockPos pos) {
        if (!WrittenKinds.joins(written) || level instanceof net.minecraft.server.level.WorldGenRegion) return written;
        Block block = written.getBlock();
        boolean wire = block instanceof net.minecraft.world.level.block.RedStoneWireBlock, chorus = block instanceof net.minecraft.world.level.block.ChorusPlantBlock;
        if (wire) {
            BlockState stood = level.getBlockState(pos);
            var power = net.minecraft.world.level.block.RedStoneWireBlock.POWER;
            if (stood.is(block)) return stood.setValue(power, written.getValue(power)); // its lines are there, and a player may have made it a dot
            // joined to nothing it gave power to all sides, as today's cross does and its dot does not
            for (var side : net.minecraft.world.level.block.RedStoneWireBlock.PROPERTY_BY_DIRECTION.values())
                written = written.setValue(side, net.minecraft.world.level.block.state.properties.RedstoneSide.SIDE);
        }
        // these look at every side whichever one they are told of: beside a chunk that isn't loaded they are joined when it arrives, never waited for
        if ((wire || chorus || block instanceof net.minecraft.world.level.block.StairBlock || block instanceof net.minecraft.world.level.block.FenceGateBlock)
                && level instanceof ServerLevel server && besideMissing(pos, (cx, cz) -> ReadyChunks.ready(server, cx, cz))) return written;
        if (chorus) return net.minecraft.world.level.block.ChorusPlantBlock.getStateWithConnections(level, pos, written);
        BlockState joined = connected(written, level, pos);
        return joined.is(block) ? joined : written; // the old game wrote what nothing holds, too
    }

    /** Whether {@code from} is two blocks away in a straight line: a comparator update that went through a solid block (every other update comes from beside). */
    public static boolean throughABlock(net.minecraft.core.BlockPos pos, net.minecraft.core.BlockPos from) {
        int x = Math.abs(pos.getX() - from.getX()), y = Math.abs(pos.getY() - from.getY()), z = Math.abs(pos.getZ() - from.getZ());
        return x + y + z == 2 && (x == 2 || y == 2 || z == 2);
    }
}
