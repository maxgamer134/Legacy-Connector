package legacyconnector.v1_12_2.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.kylebeep.legacyconnector.core.network.ReceiverOrderTest;
import org.junit.jupiter.api.Test;

/** 1.12's {@code addScheduledTask} from the game thread runs at once, so a message handler's task is done before the next packet. */
class ScheduledTaskOrder1122Test {
    @Test
    void fromTheGameThreadTheTaskRunsAtOnce() {
        List<String> order = new ArrayList<>();
        ReceiverOrderTest.Loop loop = new ReceiverOrderTest.Loop();
        IThreadListener listener = IThreadListener.mcc$of(loop);
        loop.schedule(() -> {
            listener.addScheduledTask(() -> {
                order.add("task");
                listener.addScheduledTask(() -> order.add("queued by the task"));
            });
            order.add("rest of the handler");
        });
        loop.schedule(() -> order.add("next packet"));
        loop.runQueued();
        assertEquals(List.of("task", "queued by the task", "rest of the handler", "next packet"), order);
    }
}
