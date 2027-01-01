package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.achievement.StatsScreen;

/** {@code StatsScreen.getActiveList()} of up to 1.20.1: the list that is shown, which 1.21.1 only lets be set. */
public final class StatsScreens1201 {
    private StatsScreens1201() {}

    private static VarHandle active;

    public static ObjectSelectionList<?> activeList(StatsScreen screen) {
        try {
            if (active == null) active = MethodHandles.privateLookupIn(StatsScreen.class, MethodHandles.lookup()).findVarHandle(StatsScreen.class, "activeList", ObjectSelectionList.class);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("StatsScreen.activeList", e);
        }
        return (ObjectSelectionList<?>) active.get(screen);
    }
}
