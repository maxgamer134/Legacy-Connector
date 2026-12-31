package legacyconnector.v1_12_2.mcp.mobius.waila.api.event;

import java.util.List;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaCommonAccessor;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;

/** Waila's event after the providers have added their lines and before the box is made of them: a listener may take lines out of the list and add some. */
public class WailaTooltipEvent extends Event {
    private final List<String> currentTip;
    private final IWailaCommonAccessor accessor;

    public WailaTooltipEvent(List<String> currentTip, IWailaCommonAccessor accessor) {
        this.currentTip = currentTip;
        this.accessor = accessor;
    }

    public List<String> getCurrentTip() {
        return currentTip;
    }

    public IWailaCommonAccessor getAccessor() {
        return accessor;
    }
}
