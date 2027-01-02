package org.kylebeep.legacyconnector.core;

import net.minecraft.world.effect.MobEffectInstance;

/**
 * The duration of an effect that does not end, as an old mod reads it. Up to 1.19.3 every effect had a number of ticks, and a lasting one a large number;
 * since 1.19.4 it is -1. A mod that renews its effect when little is left ({@code getDuration() < 210}) or counts the ticks itself read -1 as almost over.
 */
public final class EndlessEffects {
    /** 1000000 seconds, the longest the old {@code /effect} command gave. */
    public static final int SHOWN = 20_000_000;

    private EndlessEffects() {}

    /** {@code effect.getDuration()} of a mod translated in place. */
    public static int duration(MobEffectInstance effect) {
        return shown(effect.getDuration());
    }

    /** The modern effect's duration as the old code reads it. */
    public static int shown(int duration) {
        return duration == -1 ? SHOWN : duration;
    }

    /** The duration to give the game for an old effect: one read from an endless effect, and marked as lasting, is endless again. */
    public static int given(int duration, boolean lasting) {
        return lasting && duration == SHOWN ? -1 : duration;
    }
}
