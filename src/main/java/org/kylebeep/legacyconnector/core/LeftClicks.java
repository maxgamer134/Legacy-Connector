package org.kylebeep.legacyconnector.core;

import com.google.common.collect.MapMaker;
import java.util.Map;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock.Action;

/**
 * Which of NeoForge's left-click posts the old Forge had. NeoForge posts LeftClickBlock when the click starts, when it is aborted, when
 * the block is done, and on the client once a tick while the button is held; 1.7.10 and 1.12.2 posted their event only for the start of a
 * click (1.7.10 on the server alone, 1.12.2 on both sides).
 */
public final class LeftClicks {
    private LeftClicks() {}

    public static boolean posted1710(Action action, boolean clientSide) {
        return action == Action.START && !clientSide;
    }

    public static boolean posted1122(Action action) {
        return action == Action.START;
    }

    /** The clicks (by identity) whose tool a handler of an old mod refused: the block hears of the click, but it is not dug. */
    private static final Map<Object, Boolean> TOOL_REFUSED = new MapMaker().weakKeys().makeMap();

    public static void refuseTool(Object click) {
        TOOL_REFUSED.put(click, Boolean.TRUE);
    }

    public static boolean toolRefused(Object click) {
        return TOOL_REFUSED.containsKey(click);
    }
}
