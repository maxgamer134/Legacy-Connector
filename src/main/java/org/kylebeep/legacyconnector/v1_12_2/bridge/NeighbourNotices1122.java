package org.kylebeep.legacyconnector.v1_12_2.bridge;

import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent;

/**
 * What 1.12.2's {@code World.notifyNeighborsOfStateChange} told {@code NeighborNotifyEvent} and heard from it. Its third argument (whether observers are
 * told too) is the event's {@code getForceRedstoneUpdate}, and a cancelled event told nobody anything. The modern game posts its event without the first
 * and pays no heed to the second ({@link org.kylebeep.legacyconnector.core.NeighborRefusals} makes it).
 */
public final class NeighbourNotices1122 {
    /** A mod's own call, for as long as it runs. */
    public static final class Call implements AutoCloseable {
        private final BlockPos pos;
        private final boolean observers;
        private final Call outer = RUNNING.get();
        private boolean posted, refused;

        private Call(BlockPos pos, boolean observers) {
            this.pos = pos;
            this.observers = observers;
            RUNNING.set(this);
        }

        /** Whether a mod cancelled the event of this call. */
        public boolean refused() {
            return refused;
        }

        @Override
        public void close() {
            if (outer == null) RUNNING.remove();
            else RUNNING.set(outer);
        }
    }

    private static final ThreadLocal<Call> RUNNING = new ThreadLocal<>();

    /** Whether {@link WorldEvents1122} listens, so a game without 1.12.2 mods looks at one field per changed block. */
    private static volatile boolean listening;

    private NeighbourNotices1122() {}

    static void listening() {
        listening = true;
    }

    /** {@code tell}: what the game does for a block that was set with its neighbours to be told. 1.12.2's World.markAndNotifyBlock asked for the observers too. */
    public static void changed(BlockPos pos, Runnable tell) {
        if (!listening || !EventBridge1122.wants(legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.NeighborNotifyEvent.class)) {
            tell.run();
            return;
        }
        try (var call = calling(pos, true)) {
            tell.run();
        }
    }

    public static Call calling(BlockPos pos, boolean observers) {
        return new Call(pos, observers);
    }

    /** The call this event belongs to: the first at its place. What a neighbour tells on is told by the game. */
    private static Call of(NeighborNotifyEvent event) {
        Call call = RUNNING.get();
        return call != null && call.pos.equals(event.getPos()) ? call : null;
    }

    static boolean observers(NeighborNotifyEvent event) {
        Call call = of(event);
        return event.getForceRedstoneUpdate() || call != null && !call.posted && call.observers;
    }

    /** A 1.12.2 mod has heard the event. */
    static void heard(NeighborNotifyEvent event, boolean cancelled) {
        Call call = of(event);
        if (call != null && !call.posted) {
            call.posted = true;
            call.refused = cancelled;
        }
    }
}
