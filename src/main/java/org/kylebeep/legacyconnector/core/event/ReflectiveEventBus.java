package org.kylebeep.legacyconnector.core.event;

import org.kylebeep.legacyconnector.core.flags.Flags;
import java.lang.annotation.Annotation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Version-neutral implementation of the legacy Forge event bus semantics: annotation-driven subscription,
 * dispatch to listeners of the event class and all its superclasses, priority ordering and cancellation.
 * Each shim's {@code EventBus} class is a thin facade over one of these.
 */
public final class ReflectiveEventBus {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/EventBus");
    private static final java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger> FAILURES =
            new java.util.concurrent.ConcurrentHashMap<>();
    /** Live buses so a failed legacy mod can lose its listeners immediately across every shim bus. */
    private static final Set<ReflectiveEventBus> BUSES = Collections.newSetFromMap(new WeakHashMap<>());
    /** (handler, event class) pairs already reported as cancelling: which mod hides something is the first thing to know. */
    private static final java.util.Set<String> CANCELLERS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Event classes posted at least once on any legacy bus (the diagnostics ledger lists subscribed events that never were). */
    private static final java.util.Set<Class<?>> POSTED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final java.util.Set<String> NEVER_POSTED_KEYS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static {
        org.kylebeep.legacyconnector.core.degraded.Degraded.addFlushHook(ReflectiveEventBus::listNeverPosted);
    }

    /** Handlers whose event class (or a subclass) was never posted this session, per owning mod (ledger {@code census}). */
    private static void listNeverPosted() {
        java.util.Map<String, Long> counts = new java.util.HashMap<>();
        java.util.List<ReflectiveEventBus> buses;
        synchronized (BUSES) {
            buses = new java.util.ArrayList<>(BUSES);
        }
        java.util.List<Class<?>> posted = new java.util.ArrayList<>(POSTED);
        java.util.Map<Class<?>, Boolean> postedMemo = new java.util.HashMap<>();
        for (ReflectiveEventBus bus : buses) {
            List<Listener> all;
            synchronized (bus) {
                all = new java.util.ArrayList<>();
                for (List<Listener> l : bus.byOwner.values()) all.addAll(l);
            }
            for (Listener l : all) {
                boolean was = postedMemo.computeIfAbsent(l.eventType, t -> {
                    for (Class<?> c : posted) if (t.isAssignableFrom(c)) return true;
                    return false;
                });
                if (was) continue;
                String owner = org.kylebeep.legacyconnector.core.degraded.DegradedOwners.ofInstance(l.owner instanceof Class<?> c ? c : l.owner);
                counts.merge(owner + "\u0000" + bus.name + " " + l.eventType.getName(), 1L, Long::sum);
            }
        }
        java.util.Set<String> now = new java.util.HashSet<>();
        for (var e : counts.entrySet()) {
            String k = e.getKey();
            int z = k.indexOf('\u0000');
            now.add(k);
            org.kylebeep.legacyconnector.core.degraded.Degraded.set(org.kylebeep.legacyconnector.core.degraded.Degraded.Category.EVENT_NEVER_POSTED,
                    k.substring(0, z), k.substring(z + 1), e.getValue(), () -> "subscribed (handlers listed as the count) and not posted during this session: what triggers it may not have happened while the game ran (a respawn, a dimension change, bone meal), or the layer has no source for it");
        }
        for (String old : NEVER_POSTED_KEYS) {
            if (!now.contains(old)) {
                int z = old.indexOf('\u0000');
                org.kylebeep.legacyconnector.core.degraded.Degraded.set(org.kylebeep.legacyconnector.core.degraded.Degraded.Category.EVENT_NEVER_POSTED,
                        old.substring(0, z), old.substring(z + 1), 0, () -> "");
            }
        }
        NEVER_POSTED_KEYS.clear();
        NEVER_POSTED_KEYS.addAll(now);
    }

    /** Version-specific knowledge: which annotation marks handlers and how events report cancellation. */
    public interface Adapter {
        Class<? extends Annotation> subscribeAnnotation();

        Class<?> eventBaseClass();

        /** Higher runs first. */
        int priority(Annotation subscribe);

        boolean receiveCanceled(Annotation subscribe);

        boolean isCanceled(Object event);

        /** The listeners of this priority are next (Forge's lists had a marker before each priority's listeners, which set the event's phase). */
        default void phase(Object event, int priority) {
        }

        /** The legacy mod active now, which registers a listener, or null. */
        default Object currentOwnerToken() {
            return null;
        }

        /** The mod a listener registered with no mod active belongs to (during play: from another listener, a tick), by its class; or null. */
        default Object ownerOf(Class<?> listener) {
            return null;
        }

        /** Before a listener of a mod runs; returns what {@link #exit} restores. */
        default Object enter(Object ownerToken) {
            return null;
        }

        /** The same with the event class the listener takes and the event. */
        default Object enter(Object ownerToken, Class<?> eventType, Object event) {
            return enter(ownerToken);
        }

        default void exit(Object previous) {
        }
    }

    /**
     * Client hook around the handlers of HUD events (legacy overlays drawn from RenderGameOverlayEvent and RenderTickEvent): it measures where
     * each handler draws and moves it out of the way of the others (client HudLayout). Null on a server.
     */
    public interface HudHook {
        boolean covers(Class<?> eventClass);

        /** Before one handler runs for a covered event; returns what {@link #exit} needs, or null when it has nothing to undo. */
        Object enter(Object event, String handler, Object ownerToken);

        void exit(Object token);
    }

    public static volatile HudHook hudHook;

    /** What a listener that throws while it draws left changed is put back; null on a server. */
    public interface DrawGuard {
        /** How drawing stands before a listener runs, or null when nothing is being drawn. */
        Object before();

        /** The listener threw. */
        void failed(Object before);
    }

    public static volatile DrawGuard drawGuard;

    /** A registered handler: its name as {@link HudHook#enter} gets it, the event class it takes, and its mod (or null). */
    public record Handler(String name, Class<?> eventType, Object ownerToken) {}

    /** The handlers registered now, on every legacy bus, whose event class passes {@code filter}: known before any such event is posted. */
    public static List<Handler> handlers(java.util.function.Predicate<Class<?>> filter) {
        List<ReflectiveEventBus> buses;
        synchronized (BUSES) {
            buses = List.copyOf(BUSES);
        }
        List<Handler> out = new ArrayList<>();
        for (ReflectiveEventBus bus : buses) {
            for (Listener l : bus.listeners) if (filter.test(l.eventType)) out.add(new Handler(l.name, l.eventType, l.ownerToken));
        }
        return out;
    }

    private static final class Listener {
        final Object owner;
        final Class<?> eventType;
        final int priority;
        final boolean receiveCanceled;
        final MethodHandle handle;
        final String name;
        final Class<?> generic;
        final Object ownerToken;
        /** What the log's repair calls this handler, made once: it is handed over after every call. */
        final String ranBefore;
        /** Last event class already checked against {@link #CANCELLERS}, avoiding per-cancel String + map work on hot events. */
        volatile Class<?> lastReportedCancelClass;
        /** The annotated method {@link #register} found; null for a listener a mod put into an event's list itself. */
        Method method;

        Listener(Object owner, Class<?> eventType, int priority, boolean receiveCanceled, MethodHandle handle, String name, Class<?> generic, Object ownerToken) {
            this.owner = owner;
            this.eventType = eventType;
            this.priority = priority;
            this.receiveCanceled = receiveCanceled;
            this.handle = handle;
            this.name = name;
            this.generic = generic;
            this.ownerToken = ownerToken;
            this.ranBefore = "legacy event handler " + name;
        }
    }

    /** The type argument of a handler's event parameter ({@code Register<Item>} gives Item), or null for raw and wildcard parameters. */
    private static Class<?> genericOf(Method m) {
        try {
            if (m.getGenericParameterTypes()[0] instanceof java.lang.reflect.ParameterizedType p && p.getActualTypeArguments().length == 1) {
                java.lang.reflect.Type t = p.getActualTypeArguments()[0];
                if (t instanceof Class<?> c) return c;
                if (t instanceof java.lang.reflect.ParameterizedType pt && pt.getRawType() instanceof Class<?> c) return c;
            }
        } catch (TypeNotPresentException e) {
            // the type argument's class is absent (Register<PlanterRecipe> of an optional mod that is not installed): no registry of that
            // type exists, so the handler matches no generic event (it ran on every Register event and threw NoClassDefFoundError)
            return AbsentType.class;
        } catch (RuntimeException | LinkageError e) {
            // a synthesized event class has no type parameters, so its generic signature does not parse
        }
        return null;
    }

    /**
     * Whether a handler of {@code Event<type>} gets this event. A 1.7.10 mod that brought Forge 1.8's generic events along (an event interface with
     * {@code Type getGenericType()}) patched the same filter into FML's handler class; its events say their type themselves.
     */
    private static boolean ofType(Object event, Class<?> type) {
        if (event instanceof GenericEventType g) return g.mcc$genericType() == type;
        java.util.Optional<Method> own = OWN_TYPE.get(event.getClass());
        if (own.isEmpty()) return true;
        try {
            return own.get().invoke(event) == type;
        } catch (ReflectiveOperationException e) {
            return true;
        }
    }

    private static final ClassValue<java.util.Optional<Method>> OWN_TYPE = new ClassValue<>() {
        @Override
        protected java.util.Optional<Method> computeValue(Class<?> event) {
            for (Class<?> c = event; c != null; c = c.getSuperclass()) for (Class<?> i : c.getInterfaces()) {
                try {
                    Method m = i.getMethod("getGenericType");
                    if (m.getReturnType() == java.lang.reflect.Type.class && m.trySetAccessible()) return java.util.Optional.of(m);
                } catch (NoSuchMethodException | LinkageError e) {
                    // not this one
                }
            }
            return java.util.Optional.empty();
        }
    };

    /** Generic filter of a handler whose type argument's class is missing: equal to no event's generic type. */
    private static final class AbsentType {
        private AbsentType() {}
    }

    private final String name;
    private final Adapter adapter;
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final java.util.Set<Method> staticHandlers = new java.util.HashSet<>();
    private final Map<Object, List<Listener>> byOwner = new IdentityHashMap<>();
    /** Grows with every registration and removal. */
    private volatile long changes;
    private final Map<Class<?>, List<Listener>> dispatchCache = new ConcurrentHashMap<>();
    /** Event classes that have at least one listener (including via superclass); lets bridges skip work. */
    private final Map<Class<?>, Boolean> interest = new ConcurrentHashMap<>();

    public ReflectiveEventBus(String name, Adapter adapter) {
        this.name = name;
        this.adapter = adapter;
        synchronized (BUSES) {
            BUSES.add(this);
        }
    }

    /** Removes all handlers attributed to {@code ownerToken} from every legacy bus. */
    public static void unregisterOwnerToken(Object ownerToken) {
        if (ownerToken == null) return;
        List<ReflectiveEventBus> buses;
        synchronized (BUSES) {
            buses = List.copyOf(BUSES);
        }
        for (ReflectiveEventBus bus : buses) bus.unregisterOwnerTokenLocal(ownerToken);
    }

    private synchronized void unregisterOwnerTokenLocal(Object ownerToken) {
        boolean changed = false;
        for (Listener listener : List.copyOf(listeners)) {
            if (listener.ownerToken != ownerToken) continue;
            listeners.remove(listener);
            List<Listener> own = byOwner.get(listener.owner);
            if (own != null) {
                own.remove(listener);
                if (own.isEmpty()) byOwner.remove(listener.owner);
            }
            changed = true;
        }
        if (changed) {
            changes++;
            dispatchCache.clear();
            interest.clear();
        }
    }

    /**
     * Registers instance handlers of {@code target}, or static handlers if {@code target} is a {@link Class}
     * (the 1.12 {@code @EventBusSubscriber} style).
     */
    /**
     * A handler marked {@code @SideOnly(CLIENT)}, on a dedicated server: FML removed it there, so it never subscribed. The loader keeps such a
     * method when its signature names no client class, but its body may call client members that were stripped (Thaumcraft's
     * {@code registerItemsClient} asks each item for its client-only mesh).
     */
    private static final boolean DEDICATED_SERVER = dedicatedServer();

    private static boolean dedicatedServer() {
        try {
            var dist = net.neoforged.fml.loading.FMLEnvironment.dist;
            return dist != null && dist.isDedicatedServer();
        } catch (RuntimeException | LinkageError e) {
            return false; // outside the game (unit tests)
        }
    }

    private static boolean clientOnlyOnServer(Method m) {
        if (!DEDICATED_SERVER) return false;
        for (Annotation a : m.getAnnotations()) {
            if (!a.annotationType().getSimpleName().equals("SideOnly")) continue;
            try {
                Object side = a.annotationType().getMethod("value").invoke(a);
                if (side instanceof Enum<?> e && e.name().equals("CLIENT")) return true;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // not FML's annotation: keep the handler
            }
        }
        return false;
    }

    /** Whether the object has handlers on this bus. */
    public synchronized boolean isRegistered(Object target) {
        List<Listener> own = byOwner.get(target);
        return own != null && !own.isEmpty();
    }

    public synchronized void register(Object target) {
        if (byOwner.containsKey(target)) return;
        boolean statics = target instanceof Class<?>;
        Class<?> type = statics ? (Class<?>) target : target.getClass();
        Object ownerToken = ownerTokenFor(type);
        List<Listener> added = new ArrayList<>();
        // superclasses are walked for static subscribers too (Forge registered inherited public handlers); a handler two subscriber classes
        // share (Techguns' ClientProxy extends its CommonProxy, both @EventBusSubscriber) is kept to one run by staticHandlers below
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Method m : Declared.methods(c)) {
                Annotation sub = m.getAnnotation(adapter.subscribeAnnotation());
                if (sub == null) continue;
                if (SkippedHandlers.skip(c.getName(), m.getName())) continue;
                if (clientOnlyOnServer(m)) continue;
                if (Modifier.isStatic(m.getModifiers()) != statics) continue;
                if (m.getParameterCount() != 1 || !adapter.eventBaseClass().isAssignableFrom(m.getParameterTypes()[0])) {
                    LOG.warn("[{}] Ignoring @SubscribeEvent method {} with invalid signature", name, m);
                    continue;
                }
                // an overriding method and the one it overrides, both annotated, are one handler, as in Forge: calling either runs the override
                // (Integrated Dynamics' facade item ran its ModelBakeEvent handler twice and made its model fall back to itself)
                if (!statics && !Modifier.isPrivate(m.getModifiers())
                        && added.stream().anyMatch(l -> l.name.endsWith("." + m.getName()) && l.eventType == m.getParameterTypes()[0])) continue;
                // a static handler inherited by a second subscriber class runs once (Techguns: ServerProxy extends CommonProxy, both
                // @EventBusSubscriber; its registerSounds nulls its list after the first run and threw on the second)
                if (statics && !staticHandlers.add(m)) continue;
                try {
                    m.setAccessible(true);
                    MethodHandle h = MethodHandles.lookup().unreflect(m);
                    if (!statics) h = h.bindTo(target);
                    Listener listener = new Listener(target, m.getParameterTypes()[0], adapter.priority(sub), adapter.receiveCanceled(sub), h,
                            m.getDeclaringClass().getName() + "." + m.getName(), genericOf(m), ownerToken);
                    listener.method = m;
                    added.add(listener);
                } catch (IllegalAccessException | RuntimeException e) {
                    LOG.error("[{}] Could not access event handler {}", name, m, e);
                }
            }
        }
        listeners.addAll(added);
        byOwner.put(target, added);
        changes++;
        dispatchCache.clear();
        interest.clear();
        IconPass pass = IconPass.ACTIVE.get();
        if (pass != null && !pass.closed && !statics && !added.isEmpty() && added.stream().allMatch(l -> IconPass.atlasEvent(l.eventType))) pass.owners.add(new Object[] {this, target});
        runDeferred(added);
    }

    /**
     * Listeners that belong to one atlas. Mods create objects in their icon registration that subscribe to texture stitch events for the
     * icons they just made (connected-texture submaps register themselves in their constructor). 1.7.10 ran icon registration once per
     * resource reload; the layer also runs it into detached maps (subtype discovery) and stitches more than once while it builds the pack.
     * Every such pass left its objects subscribed, and each stitch event then ran every earlier pass's handlers too (tens of thousands:
     * minutes on the loading screen). Instance subscribers registered during an icon pass whose handlers all take texture stitch events
     * are recorded; when an atlas pass ends, the recorded subscribers of earlier passes whose class subscribed again in that pass are
     * stale copies and are unsubscribed, and a detached pass unsubscribes at once what it subscribed of a class an earlier pass
     * already subscribed. An object subscribed once (a guarded singleton) is never dropped.
     */
    public static final class IconPass implements AutoCloseable {
        private static final ThreadLocal<IconPass> ACTIVE = new ThreadLocal<>();
        /** Subscribers of earlier passes not yet replaced: {bus, owner}. */
        private static final List<Object[]> EARLIER = new ArrayList<>();
        private final List<Object[]> owners = new ArrayList<>();
        private final IconPass outer;
        private final boolean atlas;

        private IconPass(IconPass outer, boolean atlas) {
            this.outer = outer;
            this.atlas = atlas;
        }

        static boolean atlasEvent(Class<?> eventType) {
            for (Class<?> c = eventType; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Class<?> n = c; n != null; n = n.getEnclosingClass()) if (n.getSimpleName().equals("TextureStitchEvent")) return true;
            }
            return false;
        }

        /** A pass into maps that are thrown away afterwards (subtype discovery). */
        public static IconPass detached() {
            return begin(false);
        }

        /** A pass that builds the atlas: it replaces the subscribers earlier passes left. */
        public static IconPass atlas() {
            return begin(true);
        }

        private static IconPass begin(boolean atlas) {
            IconPass pass = new IconPass(ACTIVE.get(), atlas);
            ACTIVE.set(pass);
            return pass;
        }

        private boolean closed;

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            ACTIVE.set(outer);
            if (outer != null) {
                outer.owners.addAll(owners);
                return;
            }
            List<Object[]> stale = new ArrayList<>();
            synchronized (EARLIER) {
                if (atlas) {
                    java.util.Set<Class<?>> again = new java.util.HashSet<>();
                    for (Object[] entry : owners) again.add(entry[1].getClass());
                    EARLIER.removeIf(entry -> {
                        if (!again.contains(entry[1].getClass())) return false;
                        stale.add(entry);
                        return true;
                    });
                    EARLIER.addAll(owners);
                } else {
                    // a detached pass after the atlas was built (subtype discovery of a late item): its subscribers of a class that earlier
                    // passes subscribed are copies for maps nobody stitches
                    java.util.Set<Class<?>> known = new java.util.HashSet<>();
                    for (Object[] entry : EARLIER) known.add(entry[1].getClass());
                    for (Object[] entry : owners) (known.contains(entry[1].getClass()) ? stale : EARLIER).add(entry);
                }
            }
            Map<ReflectiveEventBus, List<Object>> byBus = new IdentityHashMap<>();
            for (Object[] entry : stale) byBus.computeIfAbsent((ReflectiveEventBus) entry[0], k -> new ArrayList<>()).add(entry[1]);
            byBus.forEach(ReflectiveEventBus::unregisterAll);
            if (!stale.isEmpty() && atlas) LOG.info("Icon registration: {} stitch handler(s) of earlier icon passes replaced by this atlas's own", stale.size());
            else if (!stale.isEmpty()) LOG.debug("Icon registration: {} stitch handler(s) of a detached pass dropped", stale.size());
        }
    }

    private Object ownerTokenFor(Class<?> listener) {
        Object active = adapter.currentOwnerToken();
        return active != null ? active : adapter.ownerOf(listener);
    }

    /** Registers a callback supplied through Forge's per-event listener lists. */
    public synchronized void registerDirect(Object owner, Class<?> eventType, int priority, MethodHandle callback) {
        Listener listener = new Listener(owner, eventType, priority, true, callback, owner.getClass().getName(), null, ownerTokenFor(owner.getClass()));
        listeners.add(listener);
        byOwner.computeIfAbsent(owner, key -> new ArrayList<>()).add(listener);
        changes++;
        dispatchCache.clear();
        interest.clear();
        runDeferred(List.of(listener));
    }

    public synchronized void unregisterDirect(Object owner, Class<?> eventType) {
        List<Listener> own = byOwner.get(owner);
        if (own == null) return;
        own.removeIf(listener -> {
            if (listener.eventType != eventType) return false;
            listeners.remove(listener);
            return true;
        });
        if (own.isEmpty()) byOwner.remove(owner);
        changes++;
        dispatchCache.clear();
        interest.clear();
    }

    public synchronized void clear(Class<?> eventType) {
        for (var listener : List.copyOf(listeners)) {
            if (eventType == null || listener.eventType == eventType) unregisterDirect(listener.owner, listener.eventType);
        }
        if (eventType == null) staticHandlers.clear();
    }

    private record Deferred(Class<?> eventType, Runnable action) {}

    private final List<Deferred> deferred = new ArrayList<>();

    /**
     * Runs {@code action} once, as soon as a listener that receives {@code eventType} is registered (now if one already is). Bridges use it
     * to hook a modern event only when a legacy mod listens, so the modern event has no listener (and e.g. C2ME keeps its optimizations) otherwise.
     */
    public synchronized void whenListened(Class<?> eventType, Runnable action) {
        if (hasListeners(eventType)) action.run();
        else deferred.add(new Deferred(eventType, action));
    }

    /** Only the listeners just added can end a wait: each action was put off because no listener took its event, and every addition asks here. */
    private void runDeferred(List<Listener> added) {
        if (deferred.isEmpty() || added.isEmpty()) return;
        for (var it = deferred.iterator(); it.hasNext();) {
            Deferred d = it.next();
            if (anyTakes(added, d.eventType)) {
                it.remove();
                d.action.run();
            }
        }
    }

    private static final int DISABLE_AFTER = 1000;
    /** Failures in a row per handler (reset by a success); only handlers that ever failed are in here. */
    private static final java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger> STREAKS =
            new java.util.concurrent.ConcurrentHashMap<>();

    private synchronized void disable(Listener l, Throwable t, int failures) {
        if (!listeners.remove(l)) return;
        List<Listener> own = byOwner.get(l.owner);
        if (own != null) own.remove(l);
        changes++;
        dispatchCache.clear();
        interest.clear();
        LOG.error("[{}] Legacy event handler {} is disabled after {} failure(s) (last: {})", name, l.name, failures, t.toString());
    }

    public synchronized void unregister(Object target) {
        List<Listener> removed = byOwner.remove(target);
        if (removed != null) {
            listeners.removeAll(removed);
            changes++;
            dispatchCache.clear();
            interest.clear();
        }
    }

    /** {@link #unregister} for many objects in one pass over the listeners (an atlas's connected textures are thousands of subscribers). */
    private synchronized void unregisterAll(List<Object> targets) {
        Set<Listener> gone = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Object target : targets) {
            List<Listener> own = byOwner.remove(target);
            if (own != null) gone.addAll(own);
        }
        if (!gone.isEmpty()) listeners.removeIf(gone::contains);
        changes++;
        dispatchCache.clear();
        interest.clear();
    }

    /** {@code -Dlegacyconnector.traceHandlers=<part of a handler's name>}: log (the first 60) runs of matching legacy event handlers. */
    private static final String TRACE_HANDLERS = Flags.TRACE_HANDLERS.get();
    private static int traceCount;

    private static final ThreadLocal<Boolean> MOD_LOCKED = new ThreadLocal<>();

    /**
     * Runs {@code posts} so that every handler it reaches runs under its mod's lock ({@link org.kylebeep.legacyconnector.core.LegacyModLocks}),
     * the lock that mod's world generators hold too. 1.7.10 and 1.12.2 posted chunk load/populate events and ran world generators on the one
     * server thread, so mods keep plain (unsynchronised) sets and fields shared between them; here generation runs on workers.
     */
    public static void withModLocks(boolean clientSide, Runnable posts) {
        // the old client had a thread of its own and never waited for the server's: held up behind a mod's world generator the picture stood still
        // for up to five seconds (#151)
        if (clientSide) posts.run();
        else withModLocks(posts);
    }

    /** {@link #withModLocks(boolean, Runnable)} on the server's side. */
    public static void withModLocks(Runnable posts) {
        Boolean previous = MOD_LOCKED.get();
        MOD_LOCKED.set(Boolean.TRUE);
        try {
            posts.run();
        } finally {
            if (previous == null) MOD_LOCKED.remove(); else MOD_LOCKED.set(previous);
        }
    }

    /** Posts a server or world tick event: each handler runs in its mod's turn ({@link org.kylebeep.legacyconnector.core.LegacyTickTurns}). */
    public void postTick(Object event) {
        post(event, true);
    }

    /** Forgets put-off tick handlers: the server they belong to is stopping. */
    public static void dropWaitingTicks() {
        org.kylebeep.legacyconnector.core.LegacyTickTurns.drop();
    }

    /** Told of a listener's failure before the bus logs it; what it throws goes to the poster, and the event ends there. */
    public interface FailureHandler {
        void failed(Object event, List<ListenerView> listeners, int index, Throwable failure);
    }

    private volatile FailureHandler failureHandler;

    /** For a shim whose event bus lets mods handle failures; without one (or when it returns) a failure is logged and the next listener runs. */
    public void onFailure(FailureHandler handler) {
        failureHandler = handler;
    }

    /** @return true if the event was canceled */
    public boolean post(Object event) {
        return post(event, false);
    }

    private boolean post(Object event, boolean tick) {
        Class<?> eventClass = event.getClass();
        if (!POSTED.contains(eventClass)) POSTED.add(eventClass);
        List<Listener> targets = targets(eventClass);
        if (org.kylebeep.legacyconnector.core.degraded.Gaps.watching()) offer(eventClass, targets);
        HudHook hud = hudHook;
        boolean hudEvent = hud != null && hud.covers(eventClass);
        SomeListeners some = event instanceof SomeListeners s ? s : null;
        // indexed: posted for every entity every tick and for HUD elements every frame (no iterator, no lambda per post)
        for (int i = 0, count = targets.size(); i < count; i++) {
            Listener l = targets.get(i);
            int index = i;
            if (i == 0 || targets.get(i - 1).priority != l.priority) adapter.phase(event, l.priority);
            boolean canceledBefore = adapter.isCanceled(event);
            if (!l.receiveCanceled && canceledBefore) continue;
            if (l.generic != null && !ofType(event, l.generic)) continue;
            if (some != null && l.owner != null && !some.mcc$reaches(ownerClass(l))) continue;
            org.kylebeep.legacyconnector.core.LegacyModLocks.Turn modLock = null;
            if (tick && l.owner != null) {
                org.kylebeep.legacyconnector.core.LegacyTickTurns.run(ownerClass(l), () -> dispatch(l, targets, index, event, eventClass, null, canceledBefore));
                continue;
            }
            if (MOD_LOCKED.get() != null && l.owner != null) {
                modLock = org.kylebeep.legacyconnector.core.LegacyModLocks.forHandler(org.kylebeep.legacyconnector.core.LegacyModLocks.of(ownerClass(l)));
            }
            try {
                dispatch(l, targets, index, event, eventClass, hudEvent ? hud : null, canceledBefore);
            } finally {
                if (modLock != null) modLock.unlock();
            }
        }
        return adapter.isCanceled(event);
    }

    /** The listener lists already told to the gameplay gaps, by event class: a registration makes a new list. */
    private final Map<Class<?>, List<Listener>> offered = new ConcurrentHashMap<>();

    private void offer(Class<?> eventClass, List<Listener> targets) {
        if (offered.get(eventClass) == targets) return;
        offered.put(eventClass, targets);
        for (Listener l : targets) {
            Method m = l.method;
            // a generic handler takes only events of its type: standing in the list does not say that one came
            if (m == null || l.generic != null) continue;
            org.kylebeep.legacyconnector.core.degraded.Gaps.offered(m.getDeclaringClass().getName().replace('.', '/') + "#" + m.getName()
                    + java.lang.invoke.MethodType.methodType(m.getReturnType(), m.getParameterTypes()).toMethodDescriptorString());
        }
    }

    private static Class<?> ownerClass(Listener l) {
        return l.owner instanceof Class<?> c ? c : l.owner.getClass();
    }

    /** Whose data a listener reads from and writes into a chunk; one of the layer's own listeners stands for several mods. */
    private static String saverName(Listener l) {
        return l.owner == null || DeadClass.layer(ownerClass(l).getName()) ? "a mod of an older version" : org.kylebeep.legacyconnector.core.degraded.DegradedOwners.of(ownerClass(l));
    }

    /** Runs one listener, the {@code index}th of the event's {@code targets}; {@code hud} is the hook for an event of the screen, else null. */
    private void dispatch(Listener l, List<Listener> targets, int index, Object event, Class<?> eventClass, HudHook hud, boolean canceledBefore) {
        Object previousOwner = l.ownerToken == null ? null : adapter.enter(l.ownerToken, l.eventType, event);
        Object hudToken = null, drawing = null;
        DrawGuard guard = drawGuard;
        try {
            if (hud != null) hudToken = hud.enter(event, l.name, l.ownerToken);
            if (TRACE_HANDLERS != null && l.name.contains(TRACE_HANDLERS) && traceCount++ < 60) {
                LOG.info("[{}] Legacy handler {} runs for {}", name, l.name, eventClass.getName());
            }
            if (event instanceof org.kylebeep.legacyconnector.core.ChunkReadGuard.Writes) org.kylebeep.legacyconnector.core.ChunkReadGuard.turn(saverName(l));
            if (event instanceof org.kylebeep.legacyconnector.core.ChunkReadGuard.Reads) org.kylebeep.legacyconnector.core.ChunkReadGuard.asks();
            if (guard != null) drawing = guard.before();
            l.handle.invoke(event);
            if (!STREAKS.isEmpty()) {
                var streak = STREAKS.get(l.name);
                if (streak != null) streak.set(0);
            }
            if (!canceledBefore && adapter.isCanceled(event) && l.lastReportedCancelClass != eventClass) {
                l.lastReportedCancelClass = eventClass;
                if (CANCELLERS.add(l.name + " " + eventClass.getName())) {
                    LOG.info("[{}] Legacy handler {} cancels {} (reported once)", name, l.name, eventClass.getName());
                }
            }
        } catch (org.kylebeep.legacyconnector.core.worldgen.StoppedRun stop) {
            throw stop; // a generator posted the event and its run ends here: no failure of the handler's
        } catch (Throwable t) {
            org.kylebeep.legacyconnector.core.SafeLog.repairAfter(l.ranBefore);
            if (drawing != null) guard.failed(drawing);
            org.kylebeep.legacyconnector.core.LegacyLifecycle.handlerFailed(l.ownerToken);
            FailureHandler own = failureHandler;
            if (own != null) own.failed(event, targets.stream().map(ReflectiveEventBus::view).toList(), index, t);
            // A handler that fails every tick would flood the log (and the disk) in seconds: say so a few times.
            org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("legacy event handler " + l.name + " for " + eventClass.getSimpleName(), l.owner, t);
            // never taken off the list: its mod would go on saving, and write an empty start over the data of every chunk after that
            if (event instanceof org.kylebeep.legacyconnector.core.ChunkReadGuard.Reads && org.kylebeep.legacyconnector.core.ChunkReadGuard.failed(saverName(l), l.owner != null && !DeadClass.layer(ownerClass(l).getName()), t)) return;
            String dead = DeadClass.of(t);
            // a listener of the layer may serve several mods (world extensions, ModLoaderMP): it goes by the rule for repeated failures below
            if (dead != null && !(l.owner != null && DeadClass.layer(ownerClass(l).getName()))) {
                String mod = l.owner == null ? org.kylebeep.legacyconnector.core.degraded.Degraded.OTHER : org.kylebeep.legacyconnector.core.degraded.DegradedOwners.of(ownerClass(l)), reason = DeadClass.reason(t);
                org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.RUNTIME_ERROR, mod,
                        eventClass.getSimpleName() + " handler removed", "class " + dead + " cannot be initialized: " + reason);
                LOG.error("[{}] Legacy event handler {} of {} is not called any more: its class {} cannot be initialized (first cause: {})", name, l.name, mod, dead,
                        reason, t);
                disable(l, t, 1);
                return;
            }
            int n = FAILURES.computeIfAbsent(l.name, k -> new java.util.concurrent.atomic.AtomicInteger()).incrementAndGet();
            if (n <= 3) {
                LOG.error("[{}] Exception in legacy event handler {} for {}", name, l.name, eventClass.getName(), t);
            } else if (n == 4 || n % 5000 == 0) {
                LOG.error("[{}] Legacy event handler {} keeps failing ({} times so far, last: {}); further failures are not logged", name,
                        l.name, n, t.toString());
            }
            // A handler that can never work is dropped instead of paying for an exception on every tick or frame (ChromatiCraft's
            // handlers, registered before the mod failed for want of DragonAPI, failed ~1,000 times a second): 1,000 failures in a
            // row without one success is not a passing glitch. (One branch failing on a missing class resets with every success.)
            int streak = STREAKS.computeIfAbsent(l.name, k -> new java.util.concurrent.atomic.AtomicInteger()).incrementAndGet();
            if (streak >= DISABLE_AFTER) disable(l, t, n);
            // Mixin reports an attempt to load an unapplied accessor interface as an Error,
            // not a LinkageError. It is still a broken legacy handler, not a fatal JVM error.
            // While the mods load, the event is the same for all of them: an assertion of one mod would keep it from the mods after it.
            if (t instanceof Error err && !(t instanceof LinkageError)
                    && !(org.kylebeep.legacyconnector.core.LegacyLifecycle.isLoading() && (!(t instanceof VirtualMachineError) || t instanceof StackOverflowError))
                    && !(t instanceof org.spongepowered.asm.mixin.transformer.throwables.IllegalClassLoadError)) throw err;
        } finally {
            org.kylebeep.legacyconnector.core.SafeLog.repairAfter(l.ranBefore);
            try {
                if (hudToken != null) hud.exit(hudToken);
            } finally {
                if (l.ownerToken != null) adapter.exit(previousOwner);
            }
        }
    }

    /** One listener as legacy code sees it (Forge's listener lists): its handler's name, priority and an invoker. */
    public record ListenerView(String name, int priority, Object owner, java.util.function.Consumer<Object> invoker, Method method) {
        public ListenerView(String name, int priority, Object owner, java.util.function.Consumer<Object> invoker) {
            this(name, priority, owner, invoker, null);
        }
    }

    /** An annotated handler of a registered object and the event class it takes. */
    public record Handled(ListenerView view, Class<?> eventType) {}

    private static ListenerView view(Listener l) {
        return new ListenerView(l.name, l.priority, l.owner, new Invoker(l), l.method);
    }

    /** Runs one listener, and names it: the entries legacy code gets are made anew at each reading and lead back to the listener by this. */
    private record Invoker(Listener listener) implements java.util.function.Consumer<Object> {
        @Override
        public void accept(Object event) {
            try {
                listener.handle.invoke(event);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable t) {
                throw new RuntimeException(t);
            }
        }
    }

    /**
     * Takes one handler off, as Forge's listener lists did with an entry of theirs: the object's other handlers go on hearing, and the object stays
     * registered.
     *
     * @param invoker the {@link ListenerView#invoker} of the entry
     * @param eventType the event whose list it is taken from; null for every list
     */
    public synchronized void unregisterHandler(java.util.function.Consumer<Object> invoker, Class<?> eventType) {
        if (!(invoker instanceof Invoker(Listener listener)) || eventType != null && listener.eventType != eventType || !listeners.remove(listener)) return;
        List<Listener> own = byOwner.get(listener.owner);
        if (own != null) own.remove(listener);
        changes++;
        dispatchCache.clear();
        interest.clear();
    }

    /** The listeners an event of {@code eventType} reaches, in dispatch order. */
    public List<ListenerView> listenersFor(Class<?> eventType) {
        List<ListenerView> out = new ArrayList<>();
        for (Listener l : dispatchCache.computeIfAbsent(eventType, this::collect)) out.add(view(l));
        return out;
    }

    public long changes() {
        return changes;
    }

    /**
     * The objects registered with annotated handlers (a {@link Class} for static ones), also those whose handlers were all taken off one by one, each
     * with a mark that is another one after the object has been unregistered and registered again.
     */
    public synchronized Map<Object, Object> registrations() {
        Map<Object, Object> out = new IdentityHashMap<>();
        byOwner.forEach((owner, own) -> {
            if (own.isEmpty()) out.put(owner, own);
            for (Listener l : own) {
                if (l.method == null) continue;
                out.put(owner, own);
                break;
            }
        });
        return out;
    }

    /** The annotated handlers of a registered object, in registration order. */
    public synchronized List<Handled> annotatedHandlers(Object owner) {
        List<Handled> out = new ArrayList<>();
        for (Listener l : byOwner.getOrDefault(owner, List.of())) {
            if (l.method != null) out.add(new Handled(view(l), l.eventType));
        }
        return out;
    }

    public boolean hasListeners(Class<?> eventType) {
        Boolean known = interest.get(eventType);
        if (known != null) return known;
        return interest.computeIfAbsent(eventType, t -> anyTakes(listeners, t));
    }

    private static boolean anyTakes(List<Listener> listeners, Class<?> eventType) {
        for (Listener l : listeners) if (l.eventType.isAssignableFrom(eventType)) return true;
        return false;
    }

    /** The listeners of an event class in dispatch order: a plain read once cached (computeIfAbsent with this::collect allocates). */
    private List<Listener> targets(Class<?> eventType) {
        List<Listener> known = dispatchCache.get(eventType);
        if (known != null) return known;
        return dispatchCache.computeIfAbsent(eventType, this::collect);
    }

    private static int depth(Class<?> eventType) {
        int depth = 0;
        for (Class<?> c = eventType.getSuperclass(); c != null; c = c.getSuperclass()) depth++;
        return depth;
    }

    private List<Listener> collect(Class<?> eventType) {
        List<Listener> out = new ArrayList<>();
        for (Listener l : listeners) {
            if (l.eventType.isAssignableFrom(eventType)) out.add(l);
        }
        // Forge's ListenerList (1.4.7 to 1.12.2): in one priority the listeners of the event's own class, then those of its parent, each in order of registration
        out.sort(Comparator.comparingInt((Listener l) -> -l.priority).thenComparingInt(l -> -depth(l.eventType)));
        return out;
    }

    @Override
    public String toString() {
        return "LegacyEventBus[" + name + ", " + listeners.size() + " listeners]";
    }
}
