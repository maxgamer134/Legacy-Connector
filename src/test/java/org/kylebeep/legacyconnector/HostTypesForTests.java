package org.kylebeep.legacyconnector;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts;

/**
 * For every test class or method that registers entities of a mod or the shared host types ({@code @ExtendWith}): the shared types of 1.7.10 and 1.12.2 are
 * there, and are taken away afterwards. Left behind, they give every old entity that a later class makes a host in the level, which ticks it with the game's
 * own code. The classes of a run share a JVM in an order that changes. {@code HostTypesForTestsTest} asks for it.
 */
public final class HostTypesForTests implements BeforeAllCallback, BeforeEachCallback, AfterEachCallback, AfterAllCallback {
    /** Registered once in a JVM: the registry keeps them. */
    private static final Map<String, Map<Object, Object>> MADE = new HashMap<>();

    @Override
    public void beforeAll(ExtensionContext context) throws Exception {
        there();
    }

    @Override
    public void beforeEach(ExtensionContext context) throws Exception {
        there();
    }

    @Override
    public void afterEach(ExtensionContext context) throws Exception {
        gone();
    }

    @Override
    public void afterAll(ExtensionContext context) throws Exception {
        gone();
    }

    @SuppressWarnings("unchecked")
    static void there() throws ReflectiveOperationException {
        GameForTests.boot();
        if (MADE.isEmpty()) {
            var types = (MappedRegistry<EntityType<?>>) (MappedRegistry<?>) BuiltInRegistries.ENTITY_TYPE;
            var pending = types.unregisteredIntrusiveHolders;
            types.unfreeze();
            LegacyHosts.registerFallbacks();
            Hosts1122.registerFallbacks();
            types.unregisteredIntrusiveHolders = pending;
            types.unfreeze();
            for (var e : types().entrySet()) MADE.put(e.getKey(), Map.copyOf(e.getValue()));
        }
        for (var e : types().entrySet()) e.getValue().putAll(MADE.get(e.getKey()));
    }

    static void gone() throws ReflectiveOperationException {
        for (var types : types().values()) types.clear();
    }

    /** The shared types of both versions, and the one of the dragon that 1.7.10's game has itself. */
    static Map<String, Map<Object, Object>> types() throws ReflectiveOperationException {
        return Map.of("1.7.10", types(LegacyHosts.class, "FALLBACK"), "1.7.10 dragon", types(LegacyHosts.class, "GAMES_OWN"), "1.12.2", types(Hosts1122.class, "FALLBACK"));
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> types(Class<?> hosts, String name) throws ReflectiveOperationException {
        var field = hosts.getDeclaredField(name);
        field.setAccessible(true);
        return (Map<Object, Object>) field.get(null);
    }
}
