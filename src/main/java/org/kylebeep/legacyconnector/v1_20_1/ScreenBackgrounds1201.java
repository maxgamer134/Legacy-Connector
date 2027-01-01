package org.kylebeep.legacyconnector.v1_20_1;

import java.util.function.Consumer;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import org.kylebeep.legacyconnector.v1_20_1.client.ScreenCloses1201;

/**
 * Adds the listeners of 1.13.2 to 1.20.1 mods to a bus. A listener of Forge's background event ({@code GuiScreenEvent.BackgroundDrawnEvent},
 * {@code ScreenEvent.BackgroundRendered}) also hears about the screens NeoForge posts none for ({@code ContainerBackgrounds}), with the same priority and
 * an event of the class it knows. Nothing here loads a client class unless such a listener comes.
 */
public final class ScreenBackgrounds1201 {
    private static final String OPENING = "net.neoforged.neoforge.client.event.ScreenEvent$Opening";
    private static final String EARNED = "net.neoforged.neoforge.event.entity.player.AdvancementEvent$AdvancementEarnEvent";
    private static final String EVENT = "net.neoforged.neoforge.client.event.ScreenEvent$BackgroundRendered";

    private ScreenBackgrounds1201() {}

    /** {@code bus.addListener(...)}, and the background listener where the type asks for it; a listener of the HUD's events only runs while the HUD is shown. {@code owner}: what the mod would unregister. */
    public static void addListener(IEventBus bus, EventPriority priority, boolean receiveCanceled, Class<? extends Event> type, Consumer<?> listener, Object owner) {
        EventCensus1201.subscribed(bus, type, owner);
        add(bus, priority, receiveCanceled, type, listener, bus, owner);
    }

    /** The same, without the census, from outside the package. */
    public static void addUncounted(IEventBus bus, EventPriority priority, boolean receiveCanceled, Class<? extends Event> type, Consumer<?> listener, IEventBus named,
            Object target) {
        add(bus, priority, receiveCanceled, type, listener, named, target);
    }

    /** The same, without the census, for {@code target} as the mod gave it to {@code named} (the bus it would unregister it from). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void add(IEventBus bus, EventPriority priority, boolean receiveCanceled, Class<? extends Event> type, Consumer<?> listener, IEventBus named, Object target) {
        if (org.kylebeep.legacyconnector.core.client.HudShown.isHudEvent(type)) {
            org.kylebeep.legacyconnector.core.client.HudParts.register(bus);
            Consumer<?> shown = org.kylebeep.legacyconnector.core.client.HudShown.listener(listener);
            bus.addListener(priority, receiveCanceled, (Class) type, (Consumer) shown);
            Subscriptions1201.added(named, target, bus, shown);
            return;
        }
        if (ModBusOrder1201.add(bus, priority, receiveCanceled, type, listener)) return;
        bus.addListener(priority, receiveCanceled, (Class) type, (Consumer) listener);
        Subscriptions1201.added(named, target, bus, listener);
        also(priority, type, listener, named, target);
        Object owner = target == null ? listener : target;
        if (earns(type)) org.kylebeep.legacyconnector.core.EarnedUnseen.add(priority, (Consumer) listener, owner);
        if (closes(type, owner instanceof Class<?> c ? c : owner.getClass())) ScreenCloses1201.add(priority, receiveCanceled, (Consumer) listener, owner);
    }

    /** An old mod's listener of the screen opening event, which was told of closing screens too. */
    private static boolean closes(Class<?> type, Class<?> mod) {
        var dist = net.neoforged.fml.loading.FMLEnvironment.dist;
        return type.getName().equals(OPENING) && (dist == null || dist.isClient())
                && ScreenCloses1201.told(org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(mod));
    }

    /** A listener of earned advancements: Forge told it of those without a display too. */
    private static boolean earns(Class<?> type) {
        return type.getName().equals(EARNED);
    }

    /** {@code target} was unregistered ({@link Subscriptions1201#detach}): it hears of closing screens and unseen advancements no longer. */
    static void closesNoMore(Object target) {
        org.kylebeep.legacyconnector.core.EarnedUnseen.remove(target);
        var dist = net.neoforged.fml.loading.FMLEnvironment.dist;
        if (dist != null && dist.isClient()) ScreenCloses1201.remove(target);
    }

    /** For {@code target} given to the bus {@code named}, whose handler sits on another one (a mod bus event's handler of a game bus object). */
    public static void addListener(IEventBus bus, EventPriority priority, boolean receiveCanceled, Class<? extends Event> type, Consumer<?> listener, IEventBus named, Object target) {
        EventCensus1201.subscribed(bus, type, target);
        add(bus, priority, receiveCanceled, type, listener, named, target);
    }

    /** After {@code bus.register(target)}, which reads the handlers itself. */
    public static void registered(IEventBus bus, Object target) {
        boolean isClass = target instanceof Class<?>;
        for (var m : (isClass ? (Class<?>) target : target.getClass()).getMethods()) {
            var sub = m.getAnnotation(SubscribeEvent.class);
            if (sub == null || m.getParameterCount() != 1 || java.lang.reflect.Modifier.isStatic(m.getModifiers()) != isClass) continue;
            if (Event.class.isAssignableFrom(m.getParameterTypes()[0])) EventCensus1201.subscribed(bus, m.getParameterTypes()[0].asSubclass(Event.class), target);
            boolean closes = closes(m.getParameterTypes()[0], isClass ? (Class<?>) target : target.getClass());
            boolean earns = earns(m.getParameterTypes()[0]);
            if (!closes && !earns && !m.getParameterTypes()[0].getName().equals(EVENT)) continue;
            m.setAccessible(true);
            Object on = isClass ? null : target;
            if (closes) ScreenCloses1201.add(sub.priority(), sub.receiveCanceled(), event -> call(m, on, event), target);
            else if (earns) org.kylebeep.legacyconnector.core.EarnedUnseen.add(sub.priority(), event -> call(m, on, event), target);
            else also(sub.priority(), m.getParameterTypes()[0], event -> call(m, on, event), bus, target);
        }
    }

    private static void call(java.lang.reflect.Method m, Object on, Object event) {
        try {
            m.invoke(on, event);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw e.getCause() instanceof RuntimeException r ? r : new RuntimeException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void also(EventPriority priority, Class<?> type, Consumer<?> listener, IEventBus named, Object target) {
        if (!type.getName().equals(EVENT)) return;
        var dist = net.neoforged.fml.loading.FMLEnvironment.dist;
        if (dist != null && !dist.isClient()) return;
        Subscriptions1201.added(named, target, net.neoforged.neoforge.common.NeoForge.EVENT_BUS, Client.listen(priority, listener));
    }

    /** Client classes, loaded on the first background listener only. */
    private static final class Client {
        @SuppressWarnings({"unchecked", "removal"})
        static Object listen(EventPriority priority, Consumer<?> listener) {
            Consumer<org.kylebeep.legacyconnector.core.client.ContainerBackgrounds.Drawn> drawn = e -> {
                org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.pose(e.getGuiGraphics()); // what a handler of 1.15.2 and older draws with
                ((Consumer<Event>) listener).accept(new net.neoforged.neoforge.client.event.ScreenEvent.BackgroundRendered(e.getScreen(), e.getGuiGraphics()));
            };
            org.kylebeep.legacyconnector.core.client.ContainerBackgrounds.listen(priority, drawn);
            return drawn;
        }
    }
}
