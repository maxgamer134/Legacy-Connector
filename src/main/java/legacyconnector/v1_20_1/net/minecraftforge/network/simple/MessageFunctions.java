package legacyconnector.v1_20_1.net.minecraftforge.network.simple;

import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkEvent;
import net.minecraft.network.FriendlyByteBuf;

/** NeoForge 20.2's functional interfaces of a {@code SimpleChannel} message, where Forge 1.20.1 took the JDK's. */
public final class MessageFunctions {
    private MessageFunctions() {}

    @FunctionalInterface
    public interface MessageEncoder<MSG> {
        void encode(MSG message, FriendlyByteBuf buffer);
    }

    @FunctionalInterface
    public interface MessageDecoder<MSG> {
        MSG decode(FriendlyByteBuf buffer);
    }

    @FunctionalInterface
    public interface MessageConsumer<MSG> {
        void handle(MSG message, NetworkEvent.Context context);

        default MessageConsumer<MSG> andThen(MessageConsumer<MSG> after) {
            return (message, context) -> {
                handle(message, context);
                after.handle(message, context);
            };
        }
    }
}
