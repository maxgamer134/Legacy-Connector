package legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler;

import java.lang.annotation.Annotation;
import org.kylebeep.legacyconnector.core.event.ReflectiveEventBus;

public class EventBus implements IEventExceptionHandler {
    private static final ReflectiveEventBus.Adapter ADAPTER = new ReflectiveEventBus.Adapter() {
        @Override
        public Class<? extends Annotation> subscribeAnnotation() {
            return SubscribeEvent.class;
        }

        @Override
        public Class<?> eventBaseClass() {
            return Event.class;
        }

        @Override
        public int priority(Annotation subscribe) {
            return 4 - ((SubscribeEvent) subscribe).priority().ordinal();
        }

        @Override
        public boolean receiveCanceled(Annotation subscribe) {
            return ((SubscribeEvent) subscribe).receiveCanceled();
        }

        @Override
        public boolean isCanceled(Object event) {
            return ((Event) event).isCanceled();
        }

        @Override
        public void phase(Object event, int priority) {
            ((Event) event).setPhase(EventPriority.mcc$of(priority));
        }

        @Override
        public Object currentOwnerToken() {
            return org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active();
        }
    };

    /** Buses by id, as Forge numbered them for listener lists: FML's bus 0, Forge's main, terrain and ore buses 1 to 3. */
    private static final java.util.Map<Integer, EventBus> BY_ID = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.atomic.AtomicInteger NEXT_ID = new java.util.concurrent.atomic.AtomicInteger(4);

    private final ReflectiveEventBus delegate;
    private final int busID;
    private IEventExceptionHandler exceptionHandler;
    /** Forge's map of the registered objects' mods, by the object (weak on both sides, as there); mods that add listeners themselves enter theirs. */
    private final java.util.Map<Object, legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer> listenerOwners =
            new com.google.common.collect.MapMaker().weakKeys().weakValues().makeMap();

    public EventBus() {
        this("legacy-1.7.10");
    }

    public EventBus(String name) {
        delegate = new ReflectiveEventBus(name, ADAPTER);
        exceptionHandler = this;
        delegate.onFailure(this::mcc$failed);
        busID = switch (name) {
            case "1.7.10-fml" -> 0;
            case "1.7.10-forge" -> 1;
            case "1.7.10-terrain" -> 2;
            case "1.7.10-oregen" -> 3;
            default -> NEXT_ID.getAndIncrement();
        };
        mcc$registered = new org.kylebeep.legacyconnector.core.event.ForgeListenersMap<>(delegate, this::mcc$entry);
        BY_ID.put(busID, this);
    }

    /** A bus whose listeners' failures go to {@code handler}, then to the poster. */
    public EventBus(IEventExceptionHandler handler) {
        this();
        com.google.common.base.Preconditions.checkArgument(handler != null, "EventBus exception handler can not be null");
        exceptionHandler = handler;
    }

    /**
     * A listener failed. A mod's own handler is told, and the failure thrown on, as in Forge. Forge did that on every bus, which ended the game;
     * on a bus without a handler of its own the layer writes the failure to the log and goes on with the next listener (one old mod must not
     * take the game down).
     */
    private void mcc$failed(Object event, java.util.List<ReflectiveEventBus.ListenerView> reached, int index, Throwable failure) {
        IEventExceptionHandler handler = exceptionHandler;
        if (handler == this && !mcc$handlesFailures()) return;
        handler.handleException(this, (Event) event, ListenerList.mcc$listeners(this, reached), ListenerList.mcc$indexIn(reached, index), failure);
        com.google.common.base.Throwables.throwIfUnchecked(failure);
        throw new RuntimeException(failure);
    }

    /** Whether this is a mod's subclass with a {@link #handleException} of its own. */
    private boolean mcc$handlesFailures() {
        if (getClass() == EventBus.class) return false;
        try {
            return org.kylebeep.legacyconnector.util.Declared.publicOwner(getClass(), "handleException", EventBus.class, Event.class, IEventListener[].class,
                    int.class, Throwable.class) != EventBus.class;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /**
     * Phantom: Forge's private {@code listeners} (registered object -> its handlers). Mods read it by reflection to find another mod's
     * handler object and unregister it (HBM drops Railcraft's TrailTicker so); see {@link #mcc$get$listeners}.
     */
    @Deprecated
    private java.util.concurrent.ConcurrentHashMap<Object, java.util.ArrayList<IEventListener>> listeners;
    private final org.kylebeep.legacyconnector.core.event.ForgeListenersMap<IEventListener> mcc$registered;

    public static java.util.concurrent.ConcurrentHashMap<Object, java.util.ArrayList<IEventListener>> mcc$get$listeners(EventBus bus) {
        return bus.mcc$registered;
    }

    /** A handler's entry in {@link #mcc$get$listeners}. */
    private IEventListener mcc$entry(ReflectiveEventBus.Handled handled) {
        var view = handled.view();
        return new ASMEventHandler(view, EventPriority.values()[Math.max(0, Math.min(4, 4 - view.priority()))], mcc$owner(view.owner()));
    }

    /** The mod a registered object's handlers belong to; null only outside the game. */
    legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer mcc$owner(Object target) {
        var owner = listenerOwners.get(target);
        return owner != null ? owner : mcc$minecraft();
    }

    private static legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer mcc$minecraft() {
        // the loader's class needs the game folder
        return net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null ? null
                : legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance().getMinecraftModContainer();
    }

    public void register(Object target) {
        // as in Forge: the mod whose code registers, "minecraft" without one; an object with handlers keeps its first
        if (!delegate.isRegistered(target)) {
            legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer owner = org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active();
            if (owner == null) owner = mcc$minecraft();
            if (owner != null) listenerOwners.put(target, owner);
        }
        delegate.register(target);
    }

    public void unregister(Object target) {
        if (mcc$registered.isTakenOut(target)) return;
        var direct = mcc$registered.take(target);
        if (direct != null) direct.forEach(delegate::unregister);
        delegate.unregister(target);
    }

    /** @return true if the event was canceled */
    public boolean post(Event event) {
        if (event instanceof org.kylebeep.legacyconnector.v1_7_10.bridge.CrossEvent1710 carried) return carried.postHome(); // another version's event: its listeners are on its own bus
        org.kylebeep.legacyconnector.core.degraded.Gaps.postedObject(event);
        return delegate.post(event);
    }

    /** Forge's own handler: writes the failure and the listeners to the log. */
    @Override
    public void handleException(EventBus bus, Event event, IEventListener[] listeners, int index, Throwable throwable) {
        var log = org.slf4j.LoggerFactory.getLogger("LegacyConnector/EventBus");
        log.error("Exception caught during firing event {}:", event, throwable);
        log.error("Index: {} Listeners:", index);
        for (int i = 0; i < listeners.length; i++) log.error("{}: {}", i, listeners[i]);
    }

    /** Bridge helper: a server or world tick; a handler whose mod is generating a chunk at the moment runs a little later. */
    public void mcc$postTick(Event event) {
        delegate.postTick(event);
    }

    /** Bridge helper: runs the action once a listener of the event type exists. */
    public void mcc$whenListened(Class<? extends Event> type, Runnable action) {
        delegate.whenListened(type, action);
    }

    /** Bridge helper: avoids building legacy event objects nobody listens to. */
    public boolean mcc$hasListeners(Class<? extends Event> type) {
        return delegate.hasListeners(type);
    }

    public int mcc$busId() {
        return busID;
    }

    static EventBus mcc$byId(int id) {
        return BY_ID.get(id);
    }

    java.util.List<ReflectiveEventBus.ListenerView> mcc$listenersFor(Class<?> eventType) {
        return delegate.listenersFor(eventType);
    }

    /** A listener added through an event's {@link ListenerList}, dispatched with the bus's own handlers. */
    void mcc$registerDirect(Object owner, Class<?> eventType, int priority, java.lang.invoke.MethodHandle callback) {
        delegate.registerDirect(owner, eventType, priority, callback);
    }

    void mcc$unregisterDirect(Object owner, Class<?> eventType) {
        delegate.unregisterDirect(owner, eventType);
    }

    /** Takes off the one handler {@code entry} stands for, from the list of {@code eventType} or, for null, from all. */
    void mcc$unregisterHandler(ASMEventHandler entry, Class<?> eventType) {
        delegate.unregisterHandler(entry.mcc$handler, eventType);
    }
}
