package org.kylebeep.legacyconnector;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;

/** The game's event bus running for one test: what the test listens to there is gone after it, and the bus is as it was. */
public final class GameEvents implements AutoCloseable {
    private final boolean wasShutDown;
    private net.minecraft.server.MinecraftServer before;
    private boolean running;
    private final List<Object> listeners = new ArrayList<>();

    public GameEvents() throws ReflectiveOperationException {
        wasShutDown = shutdown().getBoolean(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.start();
    }

    private static java.lang.reflect.Field shutdown() throws ReflectiveOperationException {
        var f = NeoForge.EVENT_BUS.getClass().getDeclaredField("shutdown");
        f.setAccessible(true);
        return f;
    }

    /** Also makes {@code server} the one that runs, which the game asks for its enchantments: it knows none. */
    public GameEvents running(net.minecraft.server.MinecraftServer server) throws ReflectiveOperationException {
        Allocated.set(server, net.minecraft.server.MinecraftServer.class, "registries",
                new net.minecraft.core.LayeredRegistryAccess<>(List.of(net.minecraft.server.RegistryLayer.values())));
        before = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        running = true;
        current().set(null, server);
        return this;
    }

    private static java.lang.reflect.Field current() throws ReflectiveOperationException {
        var f = net.neoforged.neoforge.server.ServerLifecycleHooks.class.getDeclaredField("currentServer");
        f.setAccessible(true);
        return f;
    }

    public <T extends Event> GameEvents on(Class<T> type, Consumer<T> listener) {
        NeoForge.EVENT_BUS.addListener(type, listener);
        listeners.add(listener);
        return this;
    }

    /** Passes these events on to what {@code bridge} registers, which stays off the game's bus. */
    @SafeVarargs
    public final GameEvents through(Consumer<IEventBus> bridge, Class<? extends Event>... types) {
        IEventBus own = BusBuilder.builder().build();
        bridge.accept(own);
        for (var type : types) pass(type, own);
        return this;
    }

    private <T extends Event> void pass(Class<T> type, IEventBus to) {
        Consumer<T> passing = to::post;
        on(type, passing);
    }

    @Override
    public void close() throws ReflectiveOperationException {
        listeners.forEach(NeoForge.EVENT_BUS::unregister);
        if (running) current().set(null, before);
        shutdown().setBoolean(NeoForge.EVENT_BUS, wasShutDown);
    }
}
