package legacyconnector.v1_20_1.net.minecraftforge.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Method;
import java.util.function.Predicate;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * Forge's private {@code NetworkRegistry.createInstance}, which a mod with its own copy of Forge's {@code SimpleChannel} class calls reflectively
 * (Pixelmon 9: its channel stayed null, so its packet registration threw and the rest of its setup, its config included, never ran).
 */
class NetworkInstance1201Test {
    private static NetworkInstance create(Identifier id) throws ReflectiveOperationException {
        Method m = NetworkRegistry.class.getDeclaredMethod("createInstance", Identifier.class, Supplier.class, Predicate.class, Predicate.class);
        m.setAccessible(true);
        Supplier<String> version = () -> "9";
        Predicate<String> any = v -> true;
        return (NetworkInstance) m.invoke(null, id, version, any, any);
    }

    @Test
    void aReflectiveCreateInstanceGivesAnInstanceWithARawChannel() throws ReflectiveOperationException {
        Identifier id = Identifier.fromNamespaceAndPath("lctest", "own_copy");
        NetworkInstance instance = create(id);
        assertEquals(id, instance.getChannelName());
        assertEquals("9", instance.networkProtocolVersion().get());
        assertNotNull(instance.raw(), "the instance carries its packets on a raw channel of the name");
        java.util.function.Consumer<NetworkEvent.ServerCustomPayloadEvent> listener = e -> {};
        instance.addListener(listener);
        instance.addGatherListener((java.util.function.Consumer<NetworkEvent.GatherLoginPayloadsEvent>) e -> {});
    }

    @Test
    void aNameASimpleChannelCarriesGetsNoSecondTransport() {
        Identifier id = Identifier.fromNamespaceAndPath("lctest", "taken");
        new SimpleChannel(id, () -> "1", v -> true, v -> true);
        NetworkInstance instance = new NetworkInstance(id, () -> "1", v -> true, v -> true);
        assertNull(instance.raw());
        instance.addListener((java.util.function.Consumer<NetworkEvent.ServerCustomPayloadEvent>) e -> {});
    }
}
