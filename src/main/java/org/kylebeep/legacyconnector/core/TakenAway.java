package org.kylebeep.legacyconnector.core;

import java.lang.ref.WeakReference;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Blocks of today that were taken away in this tick and that old code knew only as the old block they read as (a pumpkin without a face, an ore in deepslate). Old mods
 * read a block, take it away and ask what it drops then; the state they hold no longer says which one it was.
 */
public final class TakenAway {
    private TakenAway() {}

    private static final int MOST = 1024;
    private static final ThreadLocal<TakenAway.Tick> NOW = new ThreadLocal<>();

    private record Tick(WeakReference<LevelAccessor> level, long time, Map<BlockPos, BlockState> blocks) {
        boolean of(LevelAccessor other) {
            return level.get() == other && time == TakenAway.time(other);
        }
    }

    private static long time(LevelAccessor level) {
        var data = level.getLevelData(); // a mod's own stand-in level may have none
        return data == null ? 0 : data.getGameTime();
    }

    /** Before a chunk of a server puts {@code then} where {@code stood} is, whoever asked for it: a player's break is followed by the mod's question too. */
    public static void before(LevelAccessor level, BlockPos pos, BlockState stood, BlockState then) {
        if (!WrittenKinds.standsIn(stood) || stood.is(then.getBlock()) || !(level instanceof ServerLevel)) return;
        Tick tick = NOW.get();
        if (tick == null || !tick.of(level)) NOW.set(tick = new Tick(new WeakReference<>(level), time(level), new LinkedHashMap<>()));
        if (tick.blocks.size() >= MOST) tick.blocks.remove(tick.blocks.keySet().iterator().next());
        tick.blocks.put(pos.immutable(), stood);
    }

    /** What was taken away from there in this tick, if old code read it as another block, or null. */
    public static BlockState at(LevelAccessor level, BlockPos pos) {
        Tick tick = NOW.get();
        return tick == null || level == null || !tick.of(level) ? null : tick.blocks.get(pos);
    }
}
