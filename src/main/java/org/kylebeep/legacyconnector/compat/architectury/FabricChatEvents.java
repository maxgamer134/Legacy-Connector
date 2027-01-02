package org.kylebeep.legacyconnector.compat.architectury;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ServerChatEvent;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The chat events of a Fabric Architectury of 1.16.5 or 1.18.2. Its own mixins fired them from packet handlers and a screen method 1.21.1 no longer has, so
 * they are fired from NeoForge's chat events instead, cancelling and changed text included. Only a jar that declares the event with its old listener shape
 * is served: the Architectury for 1.21.1 has other fields and listener types, and fires its events itself.
 */
public final class FabricChatEvents {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    private static final String OLD = "me.shedaniel.architectury.event.events.";   // 1.16.5
    private static final String NEW = "dev.architectury.event.events.";            // 1.18.2

    private FabricChatEvents() {}

    public static void register(boolean client) {
        NeoForge.EVENT_BUS.addListener(FabricChatEvents::onServerChat);
        if (client) Client.register();
    }

    /** What is said in place of {@code message}: the same text, another one, or null when a listener took the message back. */
    static String outgoing(ClassLoader loader, String eventClass, String field, String listener, String message) {
        Object result = fire(loader, eventClass, field, listener, new Class<?>[] {String.class}, message);
        if (result == null) return message;
        if (result instanceof InteractionResultHolder<?> holder) {
            if (holder.getResult() == InteractionResult.FAIL) return null;
            return holder.getObject() instanceof String s ? s : message;
        }
        if (is(result, "isFalse")) return null;
        return answered(result) instanceof String s ? s : message;
    }

    /** The same for a message as a component. */
    static Component shown(Object result, Component message) {
        if (result == null) return message;
        if (result instanceof InteractionResultHolder<?> holder) {
            if (holder.getResult() == InteractionResult.FAIL) return null;
            return holder.getObject() instanceof Component c ? c : message;
        }
        if (is(result, "isFalse")) return null;
        return answered(result) instanceof Component c ? c : message;
    }

    private static void onServerChat(ServerChatEvent event) {
        ClassLoader loader = FabricChatEvents.class.getClassLoader();
        Component message = event.getMessage();
        // 1.16.5: (player, the words, the line) answering an InteractionResultHolder
        Object result = fire(loader, OLD + "ChatEvent", "SERVER", "Server", null, event.getPlayer(), event.getRawText(), message);
        if (result != null) {
            Component now = shown(result, message);
            if (now == null) event.setCanceled(true);
            else if (now != message) event.setMessage(now);
        }
        // 1.18.2: (player, the words raw and filtered, a component the listener changes) answering an EventResult
        Method process = listener(loader, NEW + "ChatEvent", "SERVER", "Server");
        if (process == null) return;
        try {
            Class<?>[] types = process.getParameterTypes();
            if (types.length != 3) return;
            Object words = types[1].getMethod("passThrough", String.class).invoke(null, event.getRawText());
            Object chat = Class.forName("dev.architectury.impl.fabric.ChatComponentImpl", true, process.getDeclaringClass().getClassLoader())
                    .getConstructor(Component.class, Component.class).newInstance(message, message);
            Object answer = fire(loader, NEW + "ChatEvent", "SERVER", "Server", null, event.getPlayer(), words, chat);
            if (answer == null) return;
            if (is(answer, "isFalse")) {
                event.setCanceled(true);
                return;
            }
            Component raw = (Component) types[2].getMethod("getRaw").invoke(chat);
            if (raw != null && raw != message) event.setMessage(raw);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            warn(NEW + "ChatEvent", e);
        }
    }

    /** The listener method of {@code eventClass.field}, or null when no jar has that event in this shape. */
    private static Method listener(ClassLoader loader, String eventClass, String field, String listener) {
        try {
            Class<?> events = Class.forName(eventClass, false, loader);
            events.getField(field);
            for (Method m : Class.forName(eventClass + "$" + listener, false, events.getClassLoader()).getMethods()) {
                if (Modifier.isAbstract(m.getModifiers())) return m;
            }
        } catch (ClassNotFoundException | NoSuchFieldException absent) {
            // no such event here
        } catch (LinkageError e) {
            warn(eventClass, e);
        }
        return null;
    }

    /** What the listeners of the event answered; null when there is no such event or a listener failed. {@code shape}, when given, must be its parameters. */
    private static Object fire(ClassLoader loader, String eventClass, String field, String listener, Class<?>[] shape, Object... args) {
        Method process = listener(loader, eventClass, field, listener);
        if (process == null || process.getParameterCount() != args.length || shape != null && !java.util.Arrays.equals(shape, process.getParameterTypes())) {
            return null;
        }
        try {
            Object event = process.getDeclaringClass().getClassLoader().loadClass(eventClass).getField(field).get(null);
            Method invoker = Declared.publicMethod(event.getClass(), "invoker");
            invoker.setAccessible(true);
            process.setAccessible(true);
            return process.invoke(invoker.invoke(event), args);
        } catch (InvocationTargetException e) {
            warn(eventClass, e.getCause());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            warn(eventClass, e);
        }
        return null;
    }

    static boolean is(Object result, String question) {
        try {
            return Boolean.TRUE.equals(Declared.publicMethod(result.getClass(), question).invoke(result));
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /** {@code CompoundEventResult.object()}. */
    private static Object answered(Object result) {
        try {
            return Declared.publicMethod(result.getClass(), "object").invoke(result);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static final java.util.Set<String> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static void warn(String event, Throwable e) {
        if (WARNED.add(event)) LOG.warn("Legacy Connector: a listener of the Architectury event {} failed", event, e);
    }

    /** The client's two events, apart so that a server never loads their classes. */
    private static final class Client {
        static void register() {
            NeoForge.EVENT_BUS.addListener(Client::onSend);
            NeoForge.EVENT_BUS.addListener(Client::onReceived);
        }

        static void onSend(net.neoforged.neoforge.client.event.ClientChatEvent event) {
            ClassLoader loader = FabricChatEvents.class.getClassLoader();
            String message = event.getMessage();
            String now = outgoing(loader, OLD + "client.ClientChatEvent", "CLIENT", "Client", message);
            if (now != null) now = outgoing(loader, NEW + "client.ClientChatEvent", "PROCESS", "Process", now);
            if (now == null) event.setCanceled(true);
            else if (!now.equals(message)) event.setMessage(now);
        }

        static void onReceived(net.neoforged.neoforge.client.event.ClientChatReceivedEvent event) {
            Component message = event.getMessage();
            Component now = received(OLD + "client.ClientChatEvent", "CLIENT_RECEIVED", "ClientReceived", event, message);
            if (now != null) now = received(NEW + "client.ClientChatEvent", "RECEIVED", "Received", event, now);
            if (now == null) event.setCanceled(true);
            else if (now != message) event.setMessage(now);
        }

        /** (the old chat type enum, the line, who sent it). */
        private static Component received(String events, String field, String listener,
                net.neoforged.neoforge.client.event.ClientChatReceivedEvent event, Component message) {
            ClassLoader loader = FabricChatEvents.class.getClassLoader();
            Method process = FabricChatEvents.listener(loader, events, field, listener);
            if (process == null || process.getParameterCount() != 3 || !process.getParameterTypes()[0].isEnum()) return message;
            String kind = !(event instanceof net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System system) ? "CHAT"
                    : system.isOverlay() ? "GAME_INFO" : "SYSTEM";
            for (Object type : process.getParameterTypes()[0].getEnumConstants()) {
                if (!((Enum<?>) type).name().equals(kind)) continue;
                UUID sender = event.getSender() == null ? net.minecraft.Util.NIL_UUID : event.getSender();
                return shown(fire(loader, events, field, listener, null, type, message, sender), message);
            }
            return message;
        }
    }
}
