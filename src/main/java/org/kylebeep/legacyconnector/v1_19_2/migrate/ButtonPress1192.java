package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.lang.invoke.MethodHandle;
import java.util.Optional;
import net.minecraft.world.level.LevelReader;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201;

/**
 * {@code ButtonBlock.getPressDuration()} (1.16 to 1.19.2, private in the game and opened by mods' access transformers): how many ticks the button stays
 * pressed, asked at every press. Since 1.19.3 it is a number given to the constructor, so a button that answers by its state (an oxidizing copper button)
 * stayed pressed for the time of its constructor.
 */
public final class ButtonPress1192 {
    private ButtonPress1192() {}

    private static final ClassValue<Optional<MethodHandle>> OWN = new ClassValue<>() {
        @Override
        protected Optional<MethodHandle> computeValue(Class<?> type) {
            OwnMethods1201.Own own = OwnMethods1201.nearest(type, OwnMethods1201::belowTheGame, "getPressDuration", int.class);
            return own == null ? Optional.empty() : Optional.of(own.handle());
        }
    };

    /** The ticks a button stays pressed: its own {@code getPressDuration()} or, until 1.15.2, {@code getTickDelay(level)}, else {@code ticks}. */
    public static int ticks(Object button, LevelReader level, int ticks) {
        return ticks(button, level, ticks, LegacyCallers.sourceVersion(button.getClass()));
    }

    /** @param source the Minecraft version the button's mod was written for */
    static int ticks(Object button, LevelReader level, int ticks, String source) {
        MethodHandle own = OWN.get(button.getClass()).orElse(null);
        if (own == null) {
            // until 1.15.2 the button's tick delay was that time; 1.16 no longer asked it
            boolean asked = source.startsWith("1.13") || source.startsWith("1.14") || source.startsWith("1.15");
            return asked ? org.kylebeep.legacyconnector.v1_15_2.migrate.Misc1152.ownTickDelay(button, level, () -> ticks) : ticks;
        }
        try {
            return (int) own.invoke(button);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }
}
