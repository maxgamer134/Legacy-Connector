package org.kylebeep.legacyconnector;

import java.util.function.Consumer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Player.BedSleepingProblem;
import net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent;
import org.kylebeep.legacyconnector.core.SleepAsk;

/** One tick of a sleeping player as the game runs it: {@code Player.tick} asks for the time, then {@code LivingEntity.tick} for the bed. */
public final class SleepTick {
    private SleepTick() {}

    /** "asleep", or the arguments of the {@code stopSleepInBed} that wakes the player. */
    public static String of(Player player, boolean day, boolean bed, Consumer<CanContinueSleepingEvent> listener) {
        if (!SleepAsk.time(player, () -> ask(player, day ? BedSleepingProblem.NOT_POSSIBLE_NOW : null, listener))) return "false true";
        if (!SleepAsk.bed(player, () -> ask(player, bed ? null : BedSleepingProblem.NOT_POSSIBLE_HERE, listener))) return "true true";
        return "asleep";
    }

    private static boolean ask(Player player, BedSleepingProblem problem, Consumer<CanContinueSleepingEvent> listener) {
        var event = new CanContinueSleepingEvent(player, problem);
        listener.accept(event);
        return event.mayContinueSleeping();
    }
}
