package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;

/**
 * Block writes a 1.0 or 1.1 mod changes. Its copy of the game's {@code World} asked the mod in {@code setBlock} and {@code setBlockAndMetadata}: is this write yours, which
 * block instead, and told it afterwards (the {@code IBlockSet} of the ShockAhPI library: water put into a frame lights a portal). The layer drops the copy; the loader's
 * {@code EditedBlockWrites} makes a {@link Hook} of the three calls. Asked for the single player's own world on the server; the terrain a generator writes is not asked for.
 */
public final class BlockWriteHooks {
    private BlockWriteHooks() {}

    /** The calls of one edited {@code World}. */
    public interface Hook {
        /** What takes this write, or null. */
        Object find(World world, int x, int y, int z, int id);

        /** The number of the block to write. */
        int replace(Object found, World world, int x, int y, int z, int id);

        /** After the write. */
        void after(Object found, World world, int x, int y, int z, int id);
    }

    private static final List<Hook> HOOKS = new CopyOnWriteArrayList<>();
    private static final java.util.Set<String> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static final class Own {
        final Level level;
        final BlockPos pos;
        final BlockState state;
        boolean entered;

        Own(Level level, BlockPos pos, BlockState state) {
            this.level = level;
            this.pos = pos;
            this.state = state;
        }
    }

    /** The writes of an answer: each goes through once without being asked for again. */
    private static final ThreadLocal<ArrayDeque<Own>> OWN = ThreadLocal.withInitial(ArrayDeque::new);

    public static void register(Hook hook) {
        for (Hook h : HOOKS) if (h.getClass() == hook.getClass()) return; // every mod class of the jar enters it
        HOOKS.add(hook);
    }

    /** For tests. */
    static void clear() {
        HOOKS.clear();
    }

    public static boolean any() {
        return !HOOKS.isEmpty();
    }

    /** A write to a level: null when it goes on as it is, else its result. */
    public static Boolean write(Level level, BlockPos pos, BlockState state, int flags, int limit) {
        return level.isClientSide || level.isOutsideBuildHeight(pos) || !OneWorld125.known(level) ? null : asked(level, pos, state, flags, limit);
    }

    static Boolean asked(Level level, BlockPos pos, BlockState state, int flags, int limit) {
        var writes = OWN.get();
        Own own = writes.peek();
        if (own != null && !own.entered && own.level == level && own.state == state && own.pos.equals(pos)) {
            own.entered = true;
            return null;
        }
        Block block = BlockBridge.rawLegacyBlock(state);
        if (block.mcc$vanilla != null && block.mcc$vanilla.legacyId() < 0) return null; // a block no old game had a number for
        int id = Block.getIdFromBlock(block);
        if (id < 0) return null;
        World world = World.mcc$wrap(level);
        BlockPos at = pos.immutable();
        int x = at.getX(), y = at.getY(), z = at.getZ();
        for (Hook hook : HOOKS) {
            Object found;
            BlockState before = level.getBlockState(at), written = state;
            try {
                found = hook.find(world, x, y, z, id);
                if (found == null) continue;
                int made = hook.replace(found, world, x, y, z, id);
                Block other = made == id ? null : made == 0 ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.air : Ids.block(made);
                if (other != null) written = BlockBridge.toModern(other, BlockBridge.legacyMeta(state));
            } catch (RuntimeException | LinkageError e) {
                failed(hook, e);
                return null;
            }
            BlockState now = level.getBlockState(at);
            // a mod that built the whole portal itself has put this block there already: the old game left the same number as it was (and its direction)
            boolean changed = written != state && now != before && now.is(written.getBlock());
            if (!changed) {
                writes.push(new Own(level, at, written));
                try {
                    changed = level.setBlock(at, written, flags, limit);
                } finally {
                    writes.pop();
                }
            }
            try {
                hook.after(found, world, x, y, z, id);
            } catch (RuntimeException | LinkageError e) {
                failed(hook, e);
            }
            return changed;
        }
        return null;
    }

    private static void failed(Hook hook, Throwable e) {
        if (FAILED.add(hook.getClass().getName() + e.getClass())) {
            org.apache.logging.log4j.LogManager.getLogger("LegacyConnector").warn("The block hook of a 1.0 or 1.1 mod failed, the block is written as asked for", e);
        }
    }
}
