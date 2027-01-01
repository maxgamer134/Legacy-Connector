package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.InvocationTargetException;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.IEventBusInvokeDispatcher;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.IEventExceptionHandler;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.IEventListener;
import net.neoforged.bus.BusBuilderImpl;
import net.neoforged.bus.EventBus;
import net.neoforged.bus.ListenerList;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventListener;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.IEventBus;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * What Forge's event bus and its builder answered and NeoForge's keep to themselves (rows of {@code forge-call-rewrites.tsv}): the builder's settings, a
 * bus that is shut down, and a post whose caller calls the listeners.
 */
public final class EventBuses1201 {
    private static final Logger LOGGER = LogManager.getLogger("EVENTBUS");
    /** {@code setTrackPhases} of each builder; NeoForge's bus has no such switch. */
    private static final Map<BusBuilder, Boolean> PHASES = Collections.synchronizedMap(new WeakHashMap<>());

    private EventBuses1201() {}

    /** NeoForge's fields and methods behind the calls, all private to its package. */
    private static final class Inside {
        static final MethodHandle HANDLER_SET;
        static final MethodHandle STARTS_SHUT_DOWN;
        static final MethodHandle HANDLER;
        static final MethodHandle IS_SHUT_DOWN;
        static final MethodHandle SHUT_DOWN;
        static final MethodHandle CHECK;
        static final MethodHandle LISTENERS;

        static {
            try {
                MethodHandles.Lookup all = ReflectiveAdapters1201.trustedLookup();
                HANDLER_SET = all.findGetter(BusBuilderImpl.class, "exceptionHandler", net.neoforged.bus.api.IEventExceptionHandler.class);
                STARTS_SHUT_DOWN = all.findGetter(BusBuilderImpl.class, "startShutdown", boolean.class);
                HANDLER = all.findGetter(EventBus.class, "exceptionHandler", net.neoforged.bus.api.IEventExceptionHandler.class);
                IS_SHUT_DOWN = all.findGetter(EventBus.class, "shutdown", boolean.class);
                SHUT_DOWN = all.findSetter(EventBus.class, "shutdown", boolean.class);
                CHECK = all.findVirtual(EventBus.class, "doPostChecks", MethodType.methodType(void.class, Event.class));
                LISTENERS = all.findVirtual(EventBus.class, "getListenerList", MethodType.methodType(ListenerList.class, Class.class));
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    private static Object ask(MethodHandle handle, Object... arguments) {
        try {
            return handle.invokeWithArguments(arguments);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /** A mod's handler as NeoForge's bus calls one. */
    private record Handler(IEventExceptionHandler mods) implements net.neoforged.bus.api.IEventExceptionHandler {
        @Override
        public void handleException(IEventBus bus, Event event, EventListener[] listeners, int index, Throwable throwable) {
            mods.handleException(bus, event, forge(listeners), index, throwable);
        }
    }

    /** A listener of NeoForge's bus as Forge's, under the name it has. */
    private record Listener(EventListener listener) implements IEventListener {
        @Override
        public void invoke(Event event) {
            listener.invoke(event);
        }

        @Override
        public String toString() {
            return listener.toString();
        }
    }

    private static IEventListener[] forge(EventListener[] listeners) {
        IEventListener[] out = new IEventListener[listeners.length];
        for (int i = 0; i < out.length; i++) out[i] = new Listener(listeners[i]);
        return out;
    }

    public static BusBuilder setExceptionHandler(BusBuilder builder, IEventExceptionHandler handler) {
        return builder.setExceptionHandler(handler == null ? null : new Handler(handler));
    }

    /** The handler set, null for none; one that is not a mod's is asked with its listeners unwrapped. */
    public static IEventExceptionHandler getExceptionHandler(BusBuilder builder) {
        var set = (net.neoforged.bus.api.IEventExceptionHandler) ask(Inside.HANDLER_SET, builder);
        if (set == null) return null;
        if (set instanceof Handler own) return own.mods;
        return (bus, event, listeners, index, throwable) -> {
            EventListener[] own = new EventListener[listeners.length];
            for (int i = 0; i < own.length; i++) own[i] = listeners[i] instanceof Listener l ? l.listener : null;
            set.handleException(bus, event, own, index, throwable);
        };
    }

    public static BusBuilder setTrackPhases(BusBuilder builder, boolean track) {
        PHASES.put(builder, track);
        return builder;
    }

    /** Forge's builder began with true. */
    public static boolean getTrackPhases(BusBuilder builder) {
        return PHASES.getOrDefault(builder, true);
    }

    public static boolean isStartingShutdown(BusBuilder builder) {
        return (boolean) ask(Inside.STARTS_SHUT_DOWN, builder);
    }

    /** {@code bus.shutdown()}: no event is posted from now on, until {@code start()}. A mod's own bus class does what its method says. */
    public static void shutdown(IEventBus bus) {
        if (!(bus instanceof EventBus)) {
            own(bus, "shutdown", new Class<?>[0]);
            return;
        }
        LOGGER.fatal("EventBus {} shutting down - future events will not be posted.", System.identityHashCode(bus), new Exception("stacktrace"));
        ask(Inside.SHUT_DOWN, bus, true);
    }

    /** {@code bus.post(event, dispatcher)}: the dispatcher is handed each listener in turn; answers whether the event was cancelled. */
    public static boolean post(IEventBus bus, Event event, IEventBusInvokeDispatcher dispatcher) {
        if (!(bus instanceof EventBus)) {
            return (boolean) own(bus, "post", new Class<?>[] {Event.class, IEventBusInvokeDispatcher.class}, event, dispatcher);
        }
        if ((boolean) ask(Inside.IS_SHUT_DOWN, bus)) return false;
        ask(Inside.CHECK, bus, event);
        EventListener[] listeners = ((ListenerList) ask(Inside.LISTENERS, bus, event.getClass())).getListeners();
        int index = 0;
        try {
            for (; index < listeners.length; index++) dispatcher.invoke(new Listener(listeners[index]), event);
        } catch (Throwable e) {
            ((net.neoforged.bus.api.IEventExceptionHandler) ask(Inside.HANDLER, bus)).handleException(bus, event, listeners, index, e);
            throw e;
        }
        return event instanceof ICancellableEvent cancellable && cancellable.isCanceled();
    }

    private static Object own(IEventBus bus, String name, Class<?>[] types, Object... arguments) {
        try {
            var method = Declared.publicMethod(bus.getClass(), name, types);
            method.trySetAccessible(); // the class need not be public
            return method.invoke(bus, arguments);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException x) throw x;
            if (e.getCause() instanceof Error x) throw x;
            throw new IllegalStateException(e.getCause());
        } catch (NoSuchMethodException e) {
            throw new AbstractMethodError(bus.getClass().getName() + "." + name);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
