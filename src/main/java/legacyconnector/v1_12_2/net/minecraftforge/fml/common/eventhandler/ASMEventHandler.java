package legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer;
import org.kylebeep.legacyconnector.core.event.GenericEventType;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * A {@code @SubscribeEvent} method as an entry of an event's listener list (Forge generated a class per handler). Mods read the fields by
 * reflection.
 */
public class ASMEventHandler implements IEventListener {
    private final IEventListener handler;
    private final SubscribeEvent subInfo;
    private ModContainer owner;
    private String readable;
    private java.lang.reflect.Type filter;
    private final EventPriority priority;
    /** The bus's own handler behind this entry; null for one a mod made. */
    final java.util.function.Consumer<Object> mcc$handler;

    /** What the method itself says, read once per object and handler. */
    private record Info(SubscribeEvent subInfo, String readable, java.lang.reflect.Type filter) {}

    private static final Map<Object, Map<String, Info>> INFOS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    public ASMEventHandler(Object target, Method method, ModContainer owner) throws Exception {
        this(target, method, owner, false);
    }

    public ASMEventHandler(Object target, Method method, ModContainer owner, boolean isGeneric) throws Exception {
        method.setAccessible(true);
        MethodHandle call = MethodHandles.lookup().unreflect(method);
        if (!Modifier.isStatic(method.getModifiers())) call = call.bindTo(target);
        MethodHandle bound = call.asType(MethodType.methodType(void.class, Event.class));
        this.handler = event -> {
            try {
                bound.invokeExact(event);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable t) {
                throw new RuntimeException(t);
            }
        };
        this.subInfo = method.getAnnotation(SubscribeEvent.class);
        this.owner = owner;
        this.readable = "ASM: " + target + " " + method.getName() + org.objectweb.asm.Type.getMethodDescriptor(method);
        this.filter = isGeneric ? filterOf(method) : null;
        this.priority = subInfo == null ? EventPriority.NORMAL : subInfo.priority();
        this.mcc$handler = null;
    }

    private ASMEventHandler(java.util.function.Consumer<Object> handler, Info info, ModContainer owner, EventPriority priority) {
        this.handler = handler::accept;
        this.mcc$handler = handler;
        this.subInfo = info.subInfo();
        this.filter = info.filter();
        this.owner = owner;
        this.readable = info.readable();
        this.priority = priority;
    }

    /**
     * The entry for a handler the bus holds.
     *
     * @param name the declaring class and the method, joined by a dot
     * @param eventType the event whose list is read
     */
    static ASMEventHandler mcc$of(Object target, String name, Class<?> eventType, ModContainer owner, java.util.function.Consumer<Object> call,
            EventPriority priority) {
        Info info = INFOS.computeIfAbsent(target, t -> new ConcurrentHashMap<>())
                .computeIfAbsent(name + " " + eventType.getName(), k -> read(target, name, eventType));
        return new ASMEventHandler(call, info, owner, priority);
    }

    private static Info read(Object target, String name, Class<?> eventType) {
        int dot = name.lastIndexOf('.');
        Method found = null;
        String readable = "ASM: " + target + " " + name.substring(dot + 1);
        try {
            for (Class<?> c = target instanceof Class<?> type ? type : target.getClass(); c != null; c = c.getSuperclass()) {
                if (dot < 0 || !c.getName().equals(name.substring(0, dot))) continue;
                for (Method m : Declared.methods(c)) {
                    if (!m.getName().equals(name.substring(dot + 1)) || m.getParameterCount() != 1 || !m.isAnnotationPresent(SubscribeEvent.class)) continue;
                    Class<?> takes = m.getParameterTypes()[0];
                    if (takes.isAssignableFrom(eventType) && (found == null || found.getParameterTypes()[0].isAssignableFrom(takes))) found = m;
                }
            }
            if (found != null) {
                return new Info(found.getAnnotation(SubscribeEvent.class), readable + org.objectweb.asm.Type.getMethodDescriptor(found), filterOf(found));
            }
        } catch (RuntimeException | LinkageError e) {
            // a method naming an absent class: the entry says what the bus knows
        }
        return new Info(null, readable, null);
    }

    /** The type argument of the event parameter, which Forge's handler of a generic event compares. */
    private static java.lang.reflect.Type filterOf(Method method) {
        try {
            if (method.getGenericParameterTypes()[0] instanceof ParameterizedType p) return p.getActualTypeArguments()[0];
        } catch (TypeNotPresentException e) {
            return void.class; // no event is of an absent type
        } catch (RuntimeException | LinkageError e) {
            // a synthesized event class has no type parameters
        }
        return null;
    }

    @Override
    public void invoke(Event event) {
        if (event.isCancelable() && event.isCanceled() && (subInfo == null || !subInfo.receiveCanceled())) return;
        Class<?> wanted = filter instanceof Class<?> c ? c
                : filter instanceof ParameterizedType p && p.getRawType() instanceof Class<?> raw ? raw : null;
        if (wanted == null || !(event instanceof GenericEventType generic) || generic.mcc$genericType() == wanted) handler.invoke(event);
    }

    public EventPriority getPriority() {
        return priority;
    }

    @Override
    public String toString() {
        return readable;
    }
}
