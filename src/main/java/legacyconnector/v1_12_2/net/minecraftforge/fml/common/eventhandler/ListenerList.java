package legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Per-event access to the same subscriptions and dispatch order used by EventBus.post: each priority followed by its listeners, as Forge listed them. */
public class ListenerList {
    private static final MethodHandle INVOKE;
    static {
        try {
            INVOKE = MethodHandles.lookup().findVirtual(IEventListener.class, "invoke", MethodType.methodType(void.class, Event.class));
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private final Class<? extends Event> eventType;

    public ListenerList() {
        this(Event.class);
    }

    public ListenerList(ListenerList parent) {
        this(parent == null ? Event.class : parent.eventType);
    }

    ListenerList(Class<? extends Event> eventType) {
        this.eventType = eventType;
    }

    public void register(int id, EventPriority priority, IEventListener listener) {
        var bus = EventBus.mcc$byId(id);
        if (bus != null) bus.delegate.registerDirect(listener, eventType, 4 - priority.ordinal(), INVOKE.bindTo(listener));
    }

    public IEventListener[] getListeners(int id) {
        var bus = EventBus.mcc$byId(id);
        if (bus == null) return new IEventListener[0];
        return mcc$listeners(mcc$entries(bus, bus.delegate.listenersFor(eventType)));
    }

    static IEventListener[] mcc$listeners(java.util.List<org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.ListenerView> views) {
        java.util.List<IEventListener> out = new java.util.ArrayList<>(views.size() + 5);
        EventPriority phase = null;
        for (var view : views) {
            EventPriority p = EventPriority.mcc$of(view.priority());
            if (p != phase) out.add(phase = p);
            out.add(view.owner() instanceof IEventListener listener ? listener : (IEventListener) view.invoker()::accept);
        }
        return out.toArray(IEventListener[]::new);
    }

    /** Where the {@code index}th listener is among {@link #mcc$listeners}: the priorities up to it are entries too. */
    static int mcc$indexIn(java.util.List<org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.ListenerView> views, int index) {
        int markers = 0;
        for (int i = 0; i <= index && i < views.size(); i++) if (i == 0 || views.get(i).priority() != views.get(i - 1).priority()) markers++;
        return index + markers;
    }

    public void unregister(int id, IEventListener listener) {
        var bus = EventBus.mcc$byId(id);
        if (bus == null) return;
        if (listener instanceof ASMEventHandler entry) bus.delegate.unregisterHandler(entry.mcc$handler, eventType);
        bus.delegate.unregisterDirect(listener, eventType);
    }

    public static void unregisterAll(int id, IEventListener listener) {
        var bus = EventBus.mcc$byId(id);
        if (bus == null) return;
        if (listener instanceof ASMEventHandler entry) bus.delegate.unregisterHandler(entry.mcc$handler, null);
        bus.unregister(listener);
    }

    public void unregisterAll(int id) {
        var bus = EventBus.mcc$byId(id);
        if (bus != null) bus.delegate.clear(eventType);
    }

    public static void clearBusID(int id) {
        EventBus bus = EventBus.mcc$byId(id);
        if (bus != null) bus.mcc$clear();
    }

    /** Annotated handlers as Forge's {@link ASMEventHandler} entries; a listener a mod put into the list itself stays itself. */
    private java.util.List<org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.ListenerView> mcc$entries(EventBus bus,
            java.util.List<org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.ListenerView> views) {
        return views.stream().map(view -> {
            if (view.owner() instanceof IEventListener && view.name().equals(view.owner().getClass().getName())) return view;
            EventPriority priority = EventPriority.values()[Math.max(0, Math.min(4, 4 - view.priority()))];
            ASMEventHandler handler = ASMEventHandler.mcc$of(view.owner(), view.name(), eventType, bus.mcc$owner(view.owner()),
                    view.invoker(), priority);
            return new org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.ListenerView(view.name(), view.priority(), handler, view.invoker());
        }).toList();
    }
}
