package legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;

/**
 * The listeners of one event class, per bus (Forge's buses are numbered, see {@link EventBus#mcc$busId}). The entries are
 * built from the bus's registrations: each priority followed by its handlers, highest first, as Forge listed them
 * (OpenBlocks dumps the death-drop handlers to find out who takes a player's items).
 */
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

    public IEventListener[] getListeners(int id) {
        EventBus bus = EventBus.mcc$byId(id);
        return bus == null ? new IEventListener[0] : mcc$listeners(bus, bus.mcc$listenersFor(eventType));
    }

    static IEventListener[] mcc$listeners(EventBus bus, List<org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.ListenerView> views) {
        List<IEventListener> out = new ArrayList<>();
        EventPriority current = null;
        for (var view : views) {
            EventPriority p = EventPriority.mcc$of(view.priority());
            if (p != current) {
                out.add(p);
                current = p;
            }
            out.add(view.owner() instanceof IEventListener direct ? direct : new ASMEventHandler(view, p, bus.mcc$owner(view.owner())));
        }
        return out.toArray(new IEventListener[0]);
    }

    /** Where the {@code index}th listener is among {@link #mcc$listeners}: the priorities up to it are entries too. */
    static int mcc$indexIn(List<org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.ListenerView> views, int index) {
        int markers = 0;
        for (int i = 0; i <= index && i < views.size(); i++) if (i == 0 || views.get(i).priority() != views.get(i - 1).priority()) markers++;
        return index + markers;
    }

    /** A listener added to this event on bus {@code id} directly, as Forge's own list took it; posted in its priority's place. */
    public void register(int id, EventPriority priority, IEventListener listener) {
        EventBus bus = EventBus.mcc$byId(id);
        if (bus != null) bus.mcc$registerDirect(listener, eventType, 4 - priority.ordinal(), INVOKE.bindTo(listener));
    }

    public void unregister(int id, IEventListener listener) {
        EventBus bus = EventBus.mcc$byId(id);
        if (bus == null) return;
        if (listener instanceof ASMEventHandler entry) bus.mcc$unregisterHandler(entry, eventType);
        bus.mcc$unregisterDirect(listener, eventType);
    }

    public static void unregisterAll(int id, IEventListener listener) {
        EventBus bus = EventBus.mcc$byId(id);
        if (bus == null) return;
        if (listener instanceof ASMEventHandler entry) bus.mcc$unregisterHandler(entry, null);
        bus.unregister(listener);
    }
}
