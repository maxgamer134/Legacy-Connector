package org.kylebeep.legacyconnector.core.client;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.core.FrameSteps;
import org.kylebeep.legacyconnector.core.LegacyConfig;

/** Tells {@link FrameSteps} of each frame, before a mod's own handlers of its start. */
public final class FrameStart {
    private FrameStart() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderFrameEvent.Pre e) -> FrameSteps.frame(System.nanoTime(), LegacyConfig.steadyFrameCounters()));
    }
}
