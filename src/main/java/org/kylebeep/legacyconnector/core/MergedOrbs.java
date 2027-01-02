package org.kylebeep.legacyconnector.core;

import java.lang.reflect.Field;
import net.minecraft.world.entity.ExperienceOrb;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/**
 * The worth of an experience orb as an old mod reads and writes it. Up to 1.16.5 an orb was worth its value. Since 1.17 one orb can stand for {@code count}
 * merged orbs of that value, so a mod that read the value and removed the orb (a magnet, a collector) got one orb's worth of all of them. On the server the
 * merged orbs become one orb of their sum when a mod's code asks, which is the total the players would have collected.
 */
public final class MergedOrbs {
    private static final Field VALUE = find("value");
    private static final Field COUNT = find("count");

    private MergedOrbs() {}

    /** What one orb of the whole sum is worth, or {@code value} when there is nothing to add up or the sum does not fit the saved number (a short). */
    public static int whole(int value, int count) {
        long sum = (long) value * count;
        return value > 0 && count > 1 && sum <= Short.MAX_VALUE ? (int) sum : value;
    }

    public static int value(ExperienceOrb orb) {
        int value = orb.getValue();
        if (VALUE == null || COUNT == null || orb.level().isClientSide()) return value;
        try {
            int sum = whole(value, COUNT.getInt(orb));
            if (sum != value) {
                VALUE.setInt(orb, sum);
                COUNT.setInt(orb, 1);
            }
            return sum;
        } catch (IllegalAccessException e) {
            return value;
        }
    }

    /** A mod writes the orb's worth: the whole orb's, so no merged ones stand behind it. */
    public static void setValue(ExperienceOrb orb, int value) {
        try {
            if (VALUE != null) VALUE.setInt(orb, value);
            if (COUNT != null && !orb.level().isClientSide()) COUNT.setInt(orb, 1);
        } catch (IllegalAccessException e) {
            // keeps the modern value
        }
    }

    private static Field find(String name) {
        try {
            return ObfuscationReflectionHelper.findField(ExperienceOrb.class, name);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
