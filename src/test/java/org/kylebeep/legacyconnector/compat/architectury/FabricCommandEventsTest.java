package org.kylebeep.legacyconnector.compat.architectury;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import net.minecraft.world.InteractionResult;
import net.neoforged.neoforge.event.CommandEvent;
import org.junit.jupiter.api.Test;

/** A stand-in for the event class: a static registration whose invoker runs the listener. */
class FabricCommandEventsTest {
    public static final class Performed {
        public static final Registered EVENT = new Registered();
        private final ParseResults<Object> results;

        public Performed(ParseResults<Object> results, Throwable failure) {
            this.results = results;
        }

        public ParseResults<Object> getResults() {
            return results;
        }

        public Throwable getThrowable() {
            return null;
        }
    }

    public static final class Registered {
        InteractionResult answer = InteractionResult.PASS;
        int asked;

        public Actor invoker() {
            return new Actor(this);
        }
    }

    public static final class Actor {
        private final Registered of;

        Actor(Registered of) {
            this.of = of;
        }

        public Object act(Object event) {
            of.asked++;
            return of.answer;
        }
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aListenerHearsTheCommandAndMayTakeItBack() {
        CommandDispatcher dispatcher = new CommandDispatcher();
        CommandEvent event = new CommandEvent(dispatcher.parse("say hi", null));
        ClassLoader loader = FabricCommandEventsTest.class.getClassLoader();
        FabricCommandEvents.perform(loader, Performed.class.getName(), event);
        assertEquals(1, Performed.EVENT.asked);
        assertFalse(event.isCanceled());
        Performed.EVENT.answer = InteractionResult.FAIL;
        FabricCommandEvents.perform(loader, Performed.class.getName(), event);
        assertTrue(event.isCanceled());
    }
}
