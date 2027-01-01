package org.kylebeep.legacyconnector;

import java.util.function.Consumer;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.NeoForge;

/** A modern mod's handler of the name over an entity, on the game's bus while this is open; the bus posts nothing in a unit test before it is started. */
public final class NameHandler implements AutoCloseable {
    private final Consumer<RenderNameTagEvent> handler;
    private final boolean wasShutDown;
    public int heard;

    public NameHandler(Consumer<RenderNameTagEvent> mods) throws ReflectiveOperationException {
        wasShutDown = shutdown().getBoolean(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.start();
        handler = e -> {
            heard++;
            mods.accept(e);
        };
        NeoForge.EVENT_BUS.addListener(RenderNameTagEvent.class, handler);
    }

    private static java.lang.reflect.Field shutdown() throws ReflectiveOperationException {
        var field = NeoForge.EVENT_BUS.getClass().getDeclaredField("shutdown");
        field.setAccessible(true);
        return field;
    }

    @Override
    public void close() throws ReflectiveOperationException {
        NeoForge.EVENT_BUS.unregister(handler);
        if (wasShutDown) shutdown().setBoolean(NeoForge.EVENT_BUS, true);
    }
}
