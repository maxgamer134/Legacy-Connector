package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testarch.impl.NetworkAggregator;
import testarch.networking.NetworkManager;
import testarch.networking.NetworkManager.Side;
import testarch.networking.simple.MessageDecoder;
import testarch.networking.simple.MessageType;
import testarch.networking.simple.SimpleNetworkManager;

/** Messages of Architectury 9's SimpleNetworkManager on Architectury 13, of which {@code testarch} has the registrations. */
class ArchitecturyMessages1201Test {
    private static final MessageDecoder<Object> DECODER = buffer -> buffer;
    private static final ResourceLocation SYNC = ResourceLocation.fromNamespaceAndPath("testmod", "sync");

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void start() {
        NetworkAggregator.clear();
    }

    private static MessageType register(boolean toClient, boolean client, List<?> transformers) throws ReflectiveOperationException {
        Class<?> helper = null;
        try {
            helper = Class.forName("org.kylebeep.legacyconnector.v1_20_1.migrate.ArchitecturyMessageCompat");
        } catch (ClassNotFoundException e) {
            // said below
        }
        assertNotNull(helper, "messages are registered as Architectury does, which leaves a server without the type");
        var register = helper.getDeclaredMethod("register", Object.class, String.class, Object.class, List.class, boolean.class, boolean.class);
        register.setAccessible(true);
        try {
            return (MessageType) register.invoke(null, new SimpleNetworkManager("testmod"), "sync", DECODER, transformers, toClient, client);
        } catch (InvocationTargetException e) {
            throw new AssertionError(e.getCause());
        }
    }

    @Test
    void aDedicatedServerKnowsWhatItSends() throws ReflectiveOperationException {
        var splitter = List.of(new Object());
        var type = register(true, false, splitter);
        assertEquals(SYNC, type.id);
        assertSame(Side.S2C, type.side);
        assertEquals(SYNC, NetworkManager.wire(Side.S2C, SYNC));
        assertSame(splitter, NetworkAggregator.TRANSFORMERS.get(SYNC));
        assertTrue(NetworkAggregator.S2C_RECEIVER.isEmpty(), "nothing is received there");
    }

    @Test
    void aClientReceives() throws ReflectiveOperationException {
        register(true, true, List.of());
        assertNotNull(NetworkAggregator.S2C_RECEIVER.get(SYNC));
    }

    @Test
    void oneNameBothWays() throws ReflectiveOperationException {
        for (boolean toClientFirst : new boolean[] {true, false}) {
            ResourceLocation[][] wires = new ResourceLocation[2][];
            for (boolean client : new boolean[] {true, false}) {
                NetworkAggregator.clear();
                assertEquals(SYNC, register(toClientFirst, client, List.of()).id);
                assertEquals(SYNC, register(!toClientFirst, client, List.of()).id, "the mod sees its own id");
                var down = NetworkManager.wire(Side.S2C, SYNC);
                var up = NetworkManager.wire(Side.C2S, SYNC);
                assertNotEquals(down, up);
                assertNotNull(NetworkAggregator.C2S_RECEIVER.get(up));
                assertEquals(client, NetworkAggregator.S2C_RECEIVER.containsKey(down));
                wires[client ? 0 : 1] = new ResourceLocation[] {down, up};
            }
            assertEquals(Arrays.asList(wires[0]), Arrays.asList(wires[1]), "client and server agree");
        }
    }

    /** {@code RegistrarManager.getId(object, key)}: enchantments are in no registry of the game any more. */
    @Test
    void theIdOfAnEnchantment() throws ReflectiveOperationException {
        var asked = Arrays.stream(ArchitecturyRegistryCompat.class.getMethods()).filter(m -> m.getName().equals("getId")).findFirst();
        assertTrue(asked.isPresent(), "Architectury is asked, which finds no such registry");
        var looting = ResourceLocation.withDefaultNamespace("looting");
        assertEquals(looting, asked.get().invoke(null, LegacyEnchantment.ofId(looting), Registries.ENCHANTMENT));
        assertEquals(ResourceLocation.withDefaultNamespace("stick"), asked.get().invoke(null, net.minecraft.world.item.Items.STICK, Registries.ITEM));
        assertNull(asked.get().invoke(null, "x", ResourceKey.createRegistryKey(ResourceLocation.withDefaultNamespace("no_such_registry"))));
        assertNull(asked.get().invoke(null, "x", null));
    }
}
