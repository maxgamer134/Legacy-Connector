package org.kylebeep.legacyconnector.v1_20_1.compat.framework;

import io.netty.buffer.Unpooled;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.util.OwnMethods;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round3Compat;

/**
 * The network API of MrCrayfish's Framework 0.7/0.8 (Minecraft 1.19.2, 1.20.1) on its native 1.21.1 build (0.13). The old API registers a message by its class alone:
 * the class encodes, decodes and handles itself. The new one takes a name, a stream codec and a handler, any object being a message. Every method here is
 * named by a row of {@code forward/1.20.1/lib-calls.tsv}. Framework is no compile dependency: its objects arrive as {@code Object} and its interfaces are
 * reached by reflection, so nothing here loads without it.
 */
public final class FrameworkCompat {
    private static final String NETWORK = "com.mrcrayfish.framework.api.network.";

    private FrameworkCompat() {}

    /** {@code FrameworkNetworkBuilder.registerPlayMessage(type)}: the message travels both ways. */
    public static Object registerPlayMessage(Object builder, Class<?> type) {
        return register(builder, type, null);
    }

    /** {@code FrameworkNetworkBuilder.registerPlayMessage(type, direction)}. */
    public static Object registerPlayMessage(Object builder, Class<?> type, MessageDirection direction) {
        return register(builder, type, direction == null ? null : direction.flow());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object register(Object builder, Class<?> type, PacketFlow flow) {
        PlayMessage prototype = prototype(type);
        StreamCodec<FriendlyByteBuf, Object> codec = StreamCodec.of((buffer, message) -> prototype.encode(message, buffer), prototype::decode);
        MethodHandle handle = handler(type);
        BiConsumer<Object, Object> handler = (message, context) -> handle(handle, prototype, message, context);
        Class<?> api = api(builder, "FrameworkNetworkBuilder");
        return invoke(method(api, "registerPlayMessage", String.class, Class.class, StreamCodec.class, BiConsumer.class, PacketFlow.class),
                builder, messageName(type), type, codec, handler, flow);
    }

    private static PlayMessage<?> prototype(Class<?> type) {
        try {
            Constructor<?> empty = type.getDeclaredConstructor();
            empty.setAccessible(true);
            return (PlayMessage<?>) empty.newInstance();
        } catch (InvocationTargetException e) {
            throw sneaky(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException("The message " + type.getName() + " is missing an empty parameter constructor", e);
        }
    }

    /**
     * The name the message has in its network: the same on both sides whatever else is registered. The whole class name, since a mod may have two
     * messages of one simple name.
     */
    static String messageName(Class<?> type) {
        return type.getName().toLowerCase(Locale.ROOT).replace('$', '.').replaceAll("[^a-z0-9._-]", "_");
    }

    /** The mod's {@code handle(T, MessageContext)}: the bridge method taking any object where the compiler wrote one. */
    static MethodHandle handler(Class<?> type) {
        MethodHandle found = null;
        // only the methods of that name are looked at: a server cannot load a client class another method of the message names
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (OwnMethods.Shape m : OwnMethods.named(c, "handle")) {
                MethodType shape = m.type();
                if (m.sig().isStatic() || shape.parameterCount() != 2 || !shape.parameterType(1).getName().equals(NETWORK + "MessageContext")) continue;
                if (shape.parameterType(0) == Object.class) return m.handle();
                if (found == null) found = m.handle();
            }
        }
        if (found == null) throw new IllegalArgumentException("The message " + type.getName() + " has no handle(message, MessageContext)");
        return found;
    }

    private static void handle(MethodHandle handle, Object prototype, Object message, Object context) {
        try {
            handle.invoke(prototype, message, context);
        } catch (Throwable e) {
            throw sneaky(e);
        }
    }

    /** {@code MessageContext.execute(task)}: answered a future of the task on the game thread, the new one answers nothing. */
    public static CompletableFuture<Void> execute(Object context, Runnable task) {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Runnable tracked = () -> {
            try {
                task.run();
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
                throw t;
            }
        };
        invoke(method(api(context, "MessageContext"), "execute", Runnable.class), context, tracked);
        return done;
    }

    /** {@code MessageContext.getPlayer()}: the sender on the server, null on a client (the new one answers the client's own player there). */
    public static ServerPlayer getPlayer(Object context) {
        Object player = invoke(method(api(context, "MessageContext"), "getPlayer"), context);
        return player instanceof Optional<?> o && o.orElse(null) instanceof ServerPlayer sender ? sender : null;
    }

    /** {@code MessageContext.getDirection()}. */
    public static MessageDirection getDirection(Object context) {
        return invoke(method(api(context, "MessageContext"), "getFlow"), context) == PacketFlow.CLIENTBOUND ? MessageDirection.PLAY_CLIENT_BOUND
                : MessageDirection.PLAY_SERVER_BOUND;
    }

    /** The level of {@code LevelLocation.create(level, ...)}: only a server's level can be sent around, the new method takes nothing else. */
    public static ServerLevel serverLevel(Level level) {
        return level instanceof ServerLevel server ? server : null;
    }

    /**
     * {@code FrameworkAPI.registerLoginData(id, data)}: the server sent the data while a player logged in. The new build has no such list; the data goes
     * through a network of its own whose one message is sent in the configuration phase, before the player enters the world.
     */
    public static void registerLoginData(ResourceLocation id, Supplier<?> data) {
        registerLoginData(id, data, data.getClass().getClassLoader());
    }

    static void registerLoginData(ResourceLocation id, Supplier<?> data, ClassLoader loader) {
        Class<?> framework = type("com.mrcrayfish.framework.api.FrameworkAPI", loader), api = type(NETWORK + "FrameworkNetworkBuilder", loader),
                response = type(NETWORK + "FrameworkResponse", loader);
        Object builder = invoke(method(framework, "createNetworkBuilder", ResourceLocation.class, int.class), null, id.withPrefix("login_data/"), 1);
        Method success = method(response, "success"), error = method(response, "error", String.class);
        BiFunction<LoginData, Consumer<Runnable>, Object> handler = (message, executor) -> {
            Optional<String> problem = read(data, message, executor);
            return problem.isPresent() ? invoke(error, null, problem.get()) : invoke(success, null);
        };
        Supplier<List<LoginData>> messages = () -> List.of(write(data));
        builder = invoke(method(api, "registerConfigurationMessage", String.class, Class.class, StreamCodec.class, BiFunction.class, Supplier.class),
                builder, "data", LoginData.class, LoginData.CODEC, handler, messages);
        invoke(method(api, "build"), builder);
    }

    /** What one piece of login data wrote. */
    record LoginData(byte[] bytes) {
        static final StreamCodec<FriendlyByteBuf, LoginData> CODEC =
                StreamCodec.of((buffer, message) -> buffer.writeByteArray(message.bytes()), buffer -> new LoginData(buffer.readByteArray()));
    }

    static LoginData write(Supplier<?> data) {
        FriendlyByteBuf buffer = Round3Compat.registryBuffer(new FriendlyByteBuf(Unpooled.buffer()));
        ((ILoginData) data.get()).writeData(buffer);
        byte[] bytes = new byte[buffer.readableBytes()];
        buffer.readBytes(bytes);
        return new LoginData(bytes);
    }

    /** Reads the data on the game thread and waits for it, as Framework 0.8 did; the error text the mod answers ends the connection. */
    static Optional<String> read(Supplier<?> data, LoginData message, Consumer<Runnable> executor) {
        CompletableFuture<Optional<String>> read = new CompletableFuture<>();
        executor.accept(() -> {
            try {
                read.complete(((ILoginData) data.get()).readData(Round3Compat.registryBuffer(new FriendlyByteBuf(Unpooled.wrappedBuffer(message.bytes())))));
            } catch (Throwable t) {
                read.completeExceptionally(t);
            }
        });
        try {
            return read.join();
        } catch (java.util.concurrent.CompletionException e) {
            throw sneaky(e.getCause());
        }
    }

    private static Class<?> api(Object of, String name) {
        return type(NETWORK + name, of.getClass().getClassLoader());
    }

    private static Class<?> type(String name, ClassLoader loader) {
        try {
            return Class.forName(name, true, loader);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("Framework is installed without " + name, e);
        }
    }

    private static Method method(Class<?> owner, String name, Class<?>... parameters) {
        try {
            return owner.getMethod(name, parameters);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("The installed Framework has no " + owner.getSimpleName() + "." + name, e);
        }
    }

    private static Object invoke(Method method, Object on, Object... arguments) {
        try {
            return method.invoke(on, arguments);
        } catch (InvocationTargetException e) {
            throw sneaky(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> RuntimeException sneaky(Throwable t) throws T {
        throw (T) t;
    }
}
