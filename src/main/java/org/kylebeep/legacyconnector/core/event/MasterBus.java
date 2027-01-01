package org.kylebeep.legacyconnector.core.event;

import com.google.common.eventbus.EventBus;
import com.google.common.eventbus.Subscribe;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * FML's own lifecycle bus ({@code LoadController.masterChannel}). FML's load controller was the first listener there, for the base event, and handed
 * each event on to the mods. Guava calls the listeners of an event's own class and nearer supertypes first and those of one class in the order they
 * registered, so a listener for a certain event heard it before the mods and one for {@code FMLEvent} or {@code Object} after the last of them. The
 * platform hands the events to the mods here, so the latter wait on a bus of their own.
 *
 * <p>An object with listeners of both kinds hears all of them before the mods.
 */
public final class MasterBus extends EventBus {
    private final EventBus afterMods = new EventBus();
    private final Set<Object> late = Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));
    private final Class<?> baseEvent;

    public MasterBus(Class<?> baseEvent) {
        this.baseEvent = baseEvent;
    }

    /** What hears the event before the mods. */
    public void beforeMods(Object event) {
        super.post(event);
    }

    /** What hears the event after the last mod. */
    public void afterMods(Object event) {
        afterMods.post(event);
    }

    /** An event a mod posts itself: everyone. */
    @Override
    public void post(Object event) {
        beforeMods(event);
        // Guava's note about an event nobody took comes through here too and is for this bus alone
        if (!(event instanceof com.google.common.eventbus.DeadEvent)) afterMods(event);
    }

    @Override
    public void register(Object listener) {
        if (takesOnlyBaseEvents(listener.getClass())) {
            afterMods.register(listener);
            late.add(listener);
        } else {
            super.register(listener);
        }
    }

    @Override
    public void unregister(Object listener) {
        if (late.remove(listener)) afterMods.unregister(listener);
        else super.unregister(listener);
    }

    private boolean takesOnlyBaseEvents(Class<?> type) {
        boolean any = false;
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Method m : Declared.methods(c)) {
                if (m.isSynthetic() || m.getParameterCount() != 1 || !m.isAnnotationPresent(Subscribe.class)) continue;
                if (!m.getParameterTypes()[0].isAssignableFrom(baseEvent)) return false;
                any = true;
            }
        }
        return any;
    }
}
