package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

/**
 * The experience a legacy handler of Forge's {@code BlockEvent.BreakEvent} set ({@code setExpToDrop}). The game's break event has none any more: a
 * block's experience is part of its drops, which the game makes within the same break. With a tool that does not harvest the block it makes none, yet
 * Forge gave the experience whenever the block went ({@code tryHarvestBlock}); then it is given when the break is over.
 */
public final class BreakExperience {
    private static final class Set {
        final Level level;
        final BlockPos pos;
        final long time;
        final int exp;
        boolean given;

        Set(Level level, BlockPos pos, int exp) {
            this.level = level;
            this.pos = pos.immutable();
            this.time = level.getGameTime();
            this.exp = exp;
        }
    }

    private static final WorldLocal<Set> SET = new WorldLocal<>();
    private static final ThreadLocal<Boolean> NONE = ThreadLocal.withInitial(() -> false);

    private BreakExperience() {}

    /** The experience the block would drop for this player: nothing when the player cannot harvest it (silk touch already answers 0). */
    public static int of(net.minecraft.world.entity.player.Player player, Level level, BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (player == null || !net.neoforged.neoforge.event.EventHooks.doPlayerHarvestCheck(player, state, level, pos)) return 0;
        return state.getExpDrop(level, pos, level.getBlockEntity(pos), player, player.getMainHandItem());
    }

    private static boolean listening;

    /** As {@link #set}, for the versions whose mods get the game's own event: no bridge of theirs listens to the drops. */
    public static void changed(Level level, BlockPos pos, int exp, net.minecraft.world.entity.player.Player player) {
        listen();
        set(level, pos, exp, player);
    }

    private static synchronized void listen() {
        if (listening) return;
        listening = true;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(BlockDropsEvent.class, BreakExperience::onDrops);
    }

    /** A handler set the experience of the block {@code player} is about to break; the last one set for the break counts. */
    public static void set(Level level, BlockPos pos, int exp, net.minecraft.world.entity.player.Player player) {
        Set s = new Set(level, pos, exp);
        Set before = SET.get();
        if (before != null && before.level == level && before.pos.equals(s.pos) && before.time == s.time) before.given = true;
        SET.set(s);
        if (exp <= 0 || player == null || player.isCreative() || !(level instanceof net.minecraft.server.level.ServerLevel world)) return;
        var state = level.getBlockState(s.pos);
        world.getServer().schedule(new net.minecraft.server.TickTask(world.getServer().getTickCount(), () -> afterwards(s, world, state)));
    }

    /** The break is over: the block went (it was not kept by another handler or the held item) and dropped nothing. */
    private static void afterwards(Set s, net.minecraft.server.level.ServerLevel world, net.minecraft.world.level.block.state.BlockState state) {
        if (SET.get() == s) SET.remove();
        if (s.given || world.getBlockState(s.pos) == state) return;
        s.given = true;
        state.getBlock().popExperience(world, s.pos, s.exp);
    }

    /** Legacy code harvests a block of the game: that gave its drops alone, the experience is the caller's to drop (it has it from the break event). */
    public static void without(Runnable harvest) {
        boolean before = NONE.get();
        NONE.set(true);
        try {
            harvest.run();
        } finally {
            NONE.set(before);
        }
    }

    /** The legacy {@code World.destroyBlock}: every block, a mod's or the game's, drops its items alone; a caller pays the experience the break event answered. */
    public static boolean destroyWithout(net.minecraft.world.level.LevelAccessor level, BlockPos pos, boolean drop) {
        if (!drop) return level.destroyBlock(pos, false);
        boolean[] gone = {false};
        without(() -> gone[0] = level.destroyBlock(pos, true));
        return gone[0];
    }

    /** The experience set for the block that drops now, or null; it is given once. */
    public static Integer take(Level level, BlockPos pos) {
        Set s = SET.get();
        if (s == null || s.level != level || !s.pos.equals(pos)) return null;
        SET.remove();
        s.given = true;
        return s.time == level.getGameTime() ? s.exp : null;
    }

    public static void onDrops(BlockDropsEvent e) {
        if (NONE.get()) {
            e.setDroppedExperience(0);
            return;
        }
        Integer exp = take(e.getLevel(), e.getPos());
        if (exp != null) e.setDroppedExperience(Math.max(0, exp));
    }
}
