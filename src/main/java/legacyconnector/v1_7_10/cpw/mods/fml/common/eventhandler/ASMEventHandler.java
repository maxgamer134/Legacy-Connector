package legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler;

import legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer;
import org.kylebeep.legacyconnector.core.event.ReflectiveEventBus;

/**
 * A {@code @SubscribeEvent} method as an entry of an event's listener list (Forge generated a class per handler). Mods read the fields by
 * reflection.
 */
public class ASMEventHandler implements IEventListener {
    private final IEventListener handler;
    private final SubscribeEvent subInfo;
    private ModContainer owner;
    private String readable;
    private final Object target;
    /** The bus's own handler behind this entry. */
    final java.util.function.Consumer<Object> mcc$handler;
    private final EventPriority priority;
    /** The entries' texts, made once per object and handler: the lists are read anew at each call. */
    private static final java.util.Map<Object, java.util.Map<Object, String>> TEXTS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    ASMEventHandler(ReflectiveEventBus.ListenerView view, EventPriority priority, ModContainer owner) {
        this.handler = event -> view.invoker().accept(event);
        this.mcc$handler = view.invoker();
        this.subInfo = view.method() == null ? null : view.method().getAnnotation(SubscribeEvent.class);
        this.owner = owner;
        this.readable = view.owner() == null ? readable(view)
                : TEXTS.computeIfAbsent(view.owner(), o -> new java.util.concurrent.ConcurrentHashMap<>())
                        .computeIfAbsent(view.method() == null ? view.name() : view.method(), k -> readable(view));
        this.target = view.owner();
        this.priority = priority;
    }

    private static String readable(ReflectiveEventBus.ListenerView view) {
        var method = view.method();
        String name = method == null ? view.name() : method.getName();
        try {
            if (method != null) name += org.objectweb.asm.Type.getMethodDescriptor(method);
            return "ASM: " + view.owner() + " " + name;
        } catch (RuntimeException | LinkageError e) {
            // an object whose toString fails still has its entry
            return "ASM: " + (view.owner() == null ? null : view.owner().getClass().getName()) + " " + name;
        }
    }

    @Override
    public void invoke(Event event) {
        if (event.isCancelable() && event.isCanceled() && (subInfo == null || !subInfo.receiveCanceled())) return;
        handler.invoke(event);
    }

    public EventPriority getPriority() {
        return priority;
    }

    /** The object whose method this is (a {@link Class} for static handlers). */
    public Object mcc$owner() {
        return target;
    }

    @Override
    public String toString() {
        return readable;
    }
}
