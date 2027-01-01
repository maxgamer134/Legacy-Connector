package org.kylebeep.legacyconnector.core;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * Effects without an end. Minecraft has them since 1.19.4, as the time {@code -1}; before, a mod that meant "for ever" gave {@code Integer.MAX_VALUE} ticks.
 * Such an effect of an old mod is the game's own endless one here: shown, saved and sent as that. Every other time, 999999 ticks too, runs out and stays what it is.
 * <p>The old mod never reads the {@code -1} (it would renew the effect at every tick, or take it for over): it reads what its own game gave it, the largest number
 * less the ticks the effect has lived. Its potions are asked with the same number, as many act by it ("every 40th tick", "in the last tick").
 */
public final class EndlessEffects {
    /** What old mods give for "for ever". */
    public static final int OLD = Integer.MAX_VALUE;
    /** From here on the old games told the client no time but "max" ({@code S1DPacketEntityEffect}, {@code SPacketEntityEffect}). */
    public static final int OLD_LONGEST_SHOWN = 32767;

    private EndlessEffects() {}

    /** An effect of the game, which counts the ticks it lives without an end (a mixin). */
    public interface Lived {
        int legacyconnector$lived();
    }

    /** A potion of an old mod behind a class of the layer. */
    public interface OldPotion {}

    /** The game's time for an old mod's. A negative one was over at once in the old games. */
    public static int toModern(int old) {
        return old == OLD ? MobEffectInstance.INFINITE_DURATION : Math.max(old, 0);
    }

    /** As {@link #toModern(int)}, for a legacy effect that reads as {@code endlessAt} while it has no end (0: it has one). */
    public static int toModern(int old, int endlessAt) {
        return endlessAt != 0 && old == endlessAt ? MobEffectInstance.INFINITE_DURATION : toModern(old);
    }

    /** What an old mod reads as the time of an effect ({@code getDuration}). */
    public static int toOld(MobEffectInstance effect) {
        return effect.isInfiniteDuration() ? left(effect) : effect.getDuration();
    }

    /** {@code super.getDuration()} in an old mod's own class of effect. */
    public static int toOldSuper(MobEffectInstance effect) {
        return effect.isInfiniteDuration() ? left(effect) : effect.mapDuration(ticks -> ticks);
    }

    /** The number a legacy view of this effect has while it stays endless; 0 for an effect that ends. */
    public static int endlessAt(MobEffectInstance effect) {
        return effect.isInfiniteDuration() ? left(effect) : 0;
    }

    private static int left(MobEffectInstance effect) {
        return OLD - ((Object) effect instanceof Lived lived ? lived.legacyconnector$lived() : 0);
    }

    private static final ClassValue<Boolean> OLD_CLASS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return before1194(LegacyCallers.sourceVersion(type));
        }
    };

    /** Whether this potion was written for a game without endless effects, and expects a number that counts down. */
    public static boolean ofOldMod(MobEffect effect) {
        return effect instanceof OldPotion || OLD_CLASS.get(effect.getClass());
    }

    /** The versions whose mods run on the game's own classes: 1.13.2 to 1.19.3. */
    static boolean before1194(String version) {
        return version.matches("1\\.1[3-9](\\..*)?") && !version.equals("1.19.4");
    }
}
