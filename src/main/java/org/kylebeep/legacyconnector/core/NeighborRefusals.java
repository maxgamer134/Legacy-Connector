package org.kylebeep.legacyconnector.core;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * A {@code NeighborNotifyEvent} an old mod cancelled. Up to 1.18.2 {@code Level.updateNeighborsAt} told no neighbour then; from 1.19 on Forge and NeoForge
 * post the event there and go on whatever it says (checked in Forge's 1.12.2, 1.16.5, 1.18.2, 1.19.2 and 1.20.1 classes). The game's rule stays for
 * newer mods; a mod of those versions is obeyed ({@code ServerLevelNeighborRefusedLegacyMixin}).
 */
public final class NeighborRefusals {
    private static final Set<BlockEvent.NeighborNotifyEvent> REFUSED = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private NeighborRefusals() {}

    /** A translated mod set the event's cancel flag; the version it was written for decides whether that counts. */
    public static void canceledByMod(BlockEvent.NeighborNotifyEvent event) {
        if (obeyed(LegacyCallers.callerWrittenFor())) refuse(event);
    }

    /** A mod refused the event whose version is known to be obeyed. */
    public static void refuse(BlockEvent.NeighborNotifyEvent event) {
        REFUSED.add(event);
    }

    /** Whether the neighbours stay untold: refused by an old mod, and nobody took that back. */
    public static boolean refused(BlockEvent.NeighborNotifyEvent event) {
        return event != null && event.isCanceled() && REFUSED.remove(event);
    }

    static boolean obeyed(String version) {
        return version.matches("1\\.1[0-8](\\..*)?");
    }
}
