package org.kylebeep.legacyconnector.core;

import java.util.function.BooleanSupplier;
import java.util.function.Function;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent;

/**
 * Which of the two questions about a sleeper NeoForge's one event ({@code CanContinueSleepingEvent}) is asking: is it time to sleep ({@code Player.tick}; no
 * wakes with {@code stopSleepInBed(false, true)}), or is the bed still there ({@code LivingEntity.checkBedExists}; no wakes with
 * {@code stopSleepInBed(true, true)}). The older games had an event for each. Forge 1.14.4 to 1.20.1 asked them at these two places, in this order; 1.12.2 and
 * 1.7.10 asked for the bed first, and for the time only if the sleeper was still in it ({@link #inBed}).
 */
public final class SleepAsk {
    public enum Place { TIME, BED }

    private static final ThreadLocal<SleepAsk> NOW = ThreadLocal.withInitial(SleepAsk::new);

    private LivingEntity sleeper;
    private Place place;
    private Boolean settled;

    private SleepAsk() {}

    /** {@code Player.tick} asks whether it is time to sleep. */
    public static boolean time(LivingEntity sleeper, BooleanSupplier question) {
        SleepAsk now = NOW.get();
        now.sleeper = sleeper;
        now.settled = null;
        boolean stays = now.ask(Place.TIME, question);
        if (!stays) now.sleeper = null; // awake: nobody asks for the bed
        return stays;
    }

    /** {@code LivingEntity.checkBedExists} asks for the bed, in the same tick after the time. */
    public static boolean bed(LivingEntity sleeper, BooleanSupplier question) {
        SleepAsk now = NOW.get();
        if (now.sleeper != sleeper) now.settled = null;
        now.sleeper = sleeper;
        try {
            return now.ask(Place.BED, question);
        } finally {
            now.sleeper = null;
            now.settled = null;
        }
    }

    private boolean ask(Place where, BooleanSupplier question) {
        place = where;
        try {
            return question.getAsBoolean();
        } finally {
            place = null;
        }
    }

    /** The question being asked about this sleeper, or null when the event comes from somewhere else. */
    public static Place place(LivingEntity sleeper) {
        SleepAsk now = NOW.get();
        return now.sleeper == sleeper ? now.place : null;
    }

    /** At the bed's question: what the mods said about the bed in this tick, or null when none did. */
    public static Boolean settled() {
        return NOW.get().settled;
    }

    /**
     * At the question for the time, which comes first in the modern game: the older games' question for the bed. {@code question} gets whether the bed is there
     * and answers what a mod says, null for nothing. A sleeper out of bed stays asleep here; the bed's question, in the same tick, wakes it the way the older
     * games did, and the time is not asked. Returns whether the sleeper is in bed.
     */
    public static boolean inBed(CanContinueSleepingEvent event, LivingEntity sleeper, Function<Boolean, Boolean> question) {
        boolean there = sleeper.getSleepingPos().map(pos -> sleeper.level().getBlockState(pos).isBed(sleeper.level(), pos, sleeper)).orElse(false);
        Boolean said = question.apply(there);
        SleepAsk now = NOW.get();
        if (said != null) now.settled = now.settled == null ? said : Boolean.valueOf(now.settled && said);
        boolean stays = now.settled != null ? now.settled : there;
        if (!stays) event.setContinueSleeping(true);
        return stays;
    }
}
