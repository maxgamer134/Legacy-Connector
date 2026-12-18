package org.kylepitcock.legacyconnector.core;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import net.minecraft.world.level.Level;

/**
 * Legacy {@code World.setSkylightSubtracted} / writes to {@code skylightSubtracted}: the level's sky darkening (0 by day, 11 at night). The
 * level works it out again every tick, as the legacy worlds did, so a write lasts until then; mods write it to darken the sky light for
 * their own light reads in the same tick.
 */
public final class SkyDarken {
    private static final VarHandle FIELD = find();

    private SkyDarken() {
    }

    private static VarHandle find() {
        try {
            return MethodHandles.privateLookupIn(Level.class, MethodHandles.lookup()).findVarHandle(Level.class, "skyDarken", int.class);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    public static void set(Level level, int value) {
        if (level != null && FIELD != null) FIELD.set(level, value);
    }

    /** Whether the field was found (a test checks it). */
    static boolean available() {
        return FIELD != null;
    }
}
