package org.kylebeep.legacyconnector.v1_20_1.compat.framework;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mrcrayfish.framework.api.FrameworkAPI;
import com.mrcrayfish.framework.api.network.FrameworkNetworkBuilder;
import com.mrcrayfish.framework.api.network.FrameworkResponse;
import com.mrcrayfish.framework.api.network.MessageContext;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.Test;

/** A Framework 0.8 message (Minecraft 1.20.1) registered, sent and handled through Framework 0.13's builder (#795). */
class FrameworkCompatTest {
    /** As a 1.20.1 add-on writes it. */
    static final class Hold extends PlayMessage<Hold> {
        static final List<Boolean> HANDLED = new ArrayList<>();
        private boolean held;

        Hold() {}

        Hold(boolean held) {
            this.held = held;
        }

        @Override
        public void encode(Hold message, FriendlyByteBuf buffer) {
            buffer.writeBoolean(message.held);
        }

        @Override
        public Hold decode(FriendlyByteBuf buffer) {
            return new Hold(buffer.readBoolean());
        }

        public void handle(Hold message, MessageContext context) {
            FrameworkCompat.execute(context, () -> HANDLED.add(message.held));
        }

        /** The bridge method javac writes in the mod's class (there the interface declares {@code handle}). */
        public void handle(Object message, MessageContext context) {
            handle((Hold) message, context);
        }
    }

    static final class NoEmptyConstructor extends PlayMessage<NoEmptyConstructor> {
        NoEmptyConstructor(int x) {}

        @Override
        public void encode(NoEmptyConstructor message, FriendlyByteBuf buffer) {}

        @Override
        public NoEmptyConstructor decode(FriendlyByteBuf buffer) {
            return this;
        }
    }

    private static final class Builder implements FrameworkNetworkBuilder {
        String name;
        Class<?> type;
        StreamCodec<RegistryFriendlyByteBuf, Object> play;
        BiConsumer<Object, MessageContext> handler;
        PacketFlow flow;
        StreamCodec<FriendlyByteBuf, Object> login;
        BiFunction<Object, Consumer<Runnable>, FrameworkResponse> loginHandler;
        Supplier<List<Object>> loginMessages;
        boolean built;

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public <T> FrameworkNetworkBuilder registerPlayMessage(String name, Class<T> type, StreamCodec<RegistryFriendlyByteBuf, T> codec,
                BiConsumer<T, MessageContext> handler, PacketFlow flow) {
            this.name = name;
            this.type = type;
            this.play = (StreamCodec) codec;
            this.handler = (BiConsumer) handler;
            this.flow = flow;
            return this;
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public <T> FrameworkNetworkBuilder registerConfigurationMessage(String name, Class<T> type, StreamCodec<FriendlyByteBuf, T> codec,
                BiFunction<T, Consumer<Runnable>, FrameworkResponse> handler, Supplier<List<T>> messages) {
            this.login = (StreamCodec) codec;
            this.loginHandler = (BiFunction) handler;
            this.loginMessages = (Supplier) messages;
            return this;
        }

        @Override
        public Object build() {
            built = true;
            return this;
        }
    }

    private static final class Context extends MessageContext {
        final List<Runnable> queued = new ArrayList<>();

        @Override
        public PacketFlow getFlow() {
            return PacketFlow.SERVERBOUND;
        }

        @Override
        public Optional<Player> getPlayer() {
            return Optional.empty();
        }

        @Override
        public void execute(Runnable task) {
            queued.add(task);
        }
    }

    @Test
    void aMessageRegisteredByItsClassTravelsAndIsHandled() {
        Builder builder = new Builder();
        assertSame(builder, FrameworkCompat.registerPlayMessage(builder, Hold.class, MessageDirection.PLAY_SERVER_BOUND), "the calls are chained");
        assertSame(Hold.class, builder.type);
        assertSame(PacketFlow.SERVERBOUND, builder.flow);
        assertEquals("a:play/" + builder.name, ResourceLocation.fromNamespaceAndPath("a", "play").withSuffix("/" + builder.name).toString(), "a valid id");

        RegistryFriendlyByteBuf wire = new RegistryFriendlyByteBuf(Unpooled.buffer(), null);
        builder.play.encode(wire, new Hold(true));
        Object received = builder.play.decode(wire);
        Context context = new Context();
        Hold.HANDLED.clear();
        builder.handler.accept(received, context);
        assertTrue(Hold.HANDLED.isEmpty(), "waits for the game thread");
        context.queued.forEach(Runnable::run);
        assertEquals(List.of(true), Hold.HANDLED);
    }

    @Test
    void aMessageWithoutDirectionGoesBothWays() {
        Builder builder = new Builder();
        FrameworkCompat.registerPlayMessage(builder, Hold.class);
        assertNull(builder.flow);
    }

    @Test
    void aMessageWithoutAnEmptyConstructorIsNamed() {
        String message = assertThrows(IllegalArgumentException.class, () -> FrameworkCompat.registerPlayMessage(new Builder(), NoEmptyConstructor.class)).getMessage();
        assertTrue(message.contains(NoEmptyConstructor.class.getName()), message);
    }

    @Test
    void theContextAnswersInTheOldShape() {
        Context context = new Context();
        CompletableFuture<Void> done = FrameworkCompat.execute(context, () -> {});
        assertFalse(done.isDone());
        context.queued.forEach(Runnable::run);
        assertTrue(done.isDone());
        assertNull(FrameworkCompat.getPlayer(context), "no sender: null, not an empty Optional");
        assertSame(MessageDirection.PLAY_SERVER_BOUND, FrameworkCompat.getDirection(context));
    }

    @Test
    void loginDataIsSentWhileThePlayerJoins() {
        org.kylebeep.legacyconnector.GameForTests.boot(); // the buffers carry the game's registries
        List<String> read = new ArrayList<>();
        class Data implements ILoginData {
            @Override
            public void writeData(FriendlyByteBuf buffer) {
                buffer.writeUtf("guns");
            }

            @Override
            public Optional<String> readData(FriendlyByteBuf buffer) {
                read.add(buffer.readUtf());
                return read.size() == 1 ? Optional.empty() : Optional.of("not the same guns");
            }
        }
        Builder builder = new Builder();
        List<ResourceLocation> ids = new ArrayList<>();
        FrameworkAPI.builders = (id, version) -> {
            ids.add(id);
            return builder;
        };
        FrameworkCompat.registerLoginData(ResourceLocation.fromNamespaceAndPath("a", "guns"), Data::new, FrameworkCompatTest.class.getClassLoader());
        assertEquals("a:login_data/guns", ids.get(0).toString());
        assertTrue(builder.built);

        FriendlyByteBuf wire = new FriendlyByteBuf(Unpooled.buffer());
        builder.login.encode(wire, builder.loginMessages.get().get(0));
        Object received = builder.login.decode(wire);
        assertTrue(builder.loginHandler.apply(received, Runnable::run).state());
        assertEquals(List.of("guns"), read);
        FrameworkResponse refused = builder.loginHandler.apply(received, Runnable::run);
        assertFalse(refused.state());
        assertEquals("not the same guns", refused.message());
    }
}
