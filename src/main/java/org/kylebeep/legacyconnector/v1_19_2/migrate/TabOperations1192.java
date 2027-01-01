package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.item.CreativeModeTab;

/** The {@code Operation} an old mod's wrapper of a call with a creative tab gets: the tabs it passes on become 1.21.1's, one the game answers the old one. */
public final class TabOperations1192 {
    private TabOperations1192() {}

    public static Operation<Object> layer(Operation<Object> game) {
        return args -> {
            Object[] passed = args.clone();
            for (int i = 0; i < passed.length; i++) if (passed[i] instanceof LegacyCreativeModeTab1192 tab) passed[i] = Tabs1192.modernOf(tab);
            Object result = game.call(passed);
            return result instanceof CreativeModeTab tab ? Tabs1192.legacyOf(tab) : result;
        };
    }
}
