package org.kylebeep.legacyconnector.compat.architectury;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import org.junit.jupiter.api.Test;

/** A stand-in for an event of the old shape: a static field whose invoker runs the listeners. */
class FabricChatEventsTest {
    public static final class Events {
        public static final Invoker CLIENT = new Invoker(message -> message.equals("drop") ? new InteractionResultHolder<>(InteractionResult.FAIL, message)
                : new InteractionResultHolder<>(InteractionResult.PASS, message.replace("a", "o")));

        public interface Client {
            InteractionResultHolder<String> process(String message);
        }
    }

    public static final class Invoker {
        private final Events.Client listeners;

        Invoker(Events.Client listeners) {
            this.listeners = listeners;
        }

        public Events.Client invoker() {
            return listeners;
        }
    }

    private static String say(String field, String message) {
        return FabricChatEvents.outgoing(FabricChatEventsTest.class.getClassLoader(), Events.class.getName(), field, "Client", message);
    }

    @Test
    void aListenerChangesOrTakesBackWhatIsSaid() {
        assertEquals("hot", say("CLIENT", "hat"));
        assertNull(say("CLIENT", "drop"));
        assertEquals("hat", say("MISSING", "hat"), "without such an event the text stands");
    }
}
