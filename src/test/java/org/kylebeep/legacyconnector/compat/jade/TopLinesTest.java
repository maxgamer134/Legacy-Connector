package org.kylebeep.legacyconnector.compat.jade;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.NumberFormat;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.compat.top.TopNode;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.JadeIds;

/** The Jade half of the The One Probe bridge as far as it does not draw. */
class TopLinesTest {
    @Test
    void barsSayWhatTopSaid() {
        assertEquals("P 1.5 kRF", TopElements1122.barText(bar(1500, NumberFormat.COMPACT, "P ", "RF")));
        assertEquals("30%", TopElements1122.barText(bar(30, NumberFormat.FULL, "", "%")));
        assertEquals("only", TopElements1122.barText(bar(30, NumberFormat.NONE, "", "only")));
    }

    private static TopNode.Progress bar(long current, NumberFormat format, String prefix, String suffix) {
        return new TopNode.Progress(current, 100_000, -1, -1, -1, 0, true, format.ordinal(), prefix, suffix, false, false, 100, 12);
    }

    @Test
    void jadesLinesForWhatIsOff() {
        assertEquals(Set.of(), LegacyJadeTop1122.linesOf(false, "", false));
        assertEquals(Set.of(JadeIds.CORE_OBJECT_NAME, JadeIds.CORE_MOD_NAME), LegacyJadeTop1122.linesOf(true, "", false));
        assertEquals(Set.of(JadeIds.UNIVERSAL_ENERGY_STORAGE, JadeIds.MC_HARVEST_TOOL), LegacyJadeTop1122.linesOf(false, "energy,harvest", false));
        assertEquals(Set.of(JadeIds.MC_REDSTONE), LegacyJadeTop1122.linesOf(false, "lever", true));
        assertEquals(Set.of(), LegacyJadeTop1122.linesOf(false, "lever", false));
    }

    /** Jade asks a provider registered for block entities only where there is one. */
    @Test
    void everyBlockIsAsked() {
        List<Class<?>> asked = new java.util.ArrayList<>();
        var registration = (IWailaCommonRegistration) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {IWailaCommonRegistration.class},
                (proxy, method, args) -> {
                    if (args != null && args.length == 2 && args[0] instanceof IServerDataProvider<?> && args[1] instanceof Class<?> c) asked.add(c);
                    return null;
                });
        LegacyJadeTop1122.registerCommon(registration);
        assertEquals(List.of(net.minecraft.world.level.block.Block.class, net.minecraft.world.entity.Entity.class), asked);
    }
}
