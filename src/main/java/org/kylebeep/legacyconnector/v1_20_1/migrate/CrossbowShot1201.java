package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * Whether an arrow was shot from a crossbow, for the "killed by crossbow" criterion. 1.14 to 1.20.1 kept a flag on the arrow, which {@code CrossbowItem} set
 * for every crossbow and a mod could set itself; 1.21.1 asks whether the weapon was the game's own crossbow. The flag lives in the arrow's synced flags as it
 * did ({@code ShotFromCrossbowLegacy1201Mixin}); an arrow nobody told anything is 1.21.1's.
 */
public final class CrossbowShot1201 {
    private CrossbowShot1201() {}

    /** The old flag's bit in the arrow's flags (1.21.1 uses 1 and 2). */
    public static final int SHOT = 4;
    /** Marks an arrow that was told, also when it was told "no". */
    public static final int TOLD = 8;

    public interface Arrow {
        void lc$setShotFromCrossbow(boolean shot);
    }

    /** {@code AbstractArrow.shotFromCrossbow()}: what the arrow was told, else 1.21.1's answer. */
    public static boolean answer(int flags, boolean modern) {
        return (flags & TOLD) == 0 ? modern : (flags & SHOT) != 0;
    }

    /** {@code AbstractArrow.setShotFromCrossbow(flag)}. */
    public static void set(AbstractArrow arrow, boolean shot) {
        ((Arrow) arrow).lc$setShotFromCrossbow(shot);
    }

    /** An arrow of a crossbow: 1.20.1's {@code CrossbowItem.getArrow} told it for every item of that class, so a translated mod's crossbow counts. */
    public static void shotFrom(Object crossbow, AbstractArrow arrow) {
        if (LegacyCallers.fromTranslatedJar(crossbow.getClass())) set(arrow, true);
    }
}
