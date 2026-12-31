package legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.DummyModContainer;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.LoadController;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModMetadata;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Forge's record of the mod each registered object belongs to, and the listener-list entries that carry it. */
class HandlerOwners1122Test {
    @Cancelable
    public static class Poked extends Event {}

    public static final class Receiver {
        final List<Event> got = new ArrayList<>();

        @SubscribeEvent public void poke(Poked event) {
            got.add(event);
        }
    }

    @BeforeAll
    static void paths(@TempDir java.nio.file.Path gameDir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(gameDir);
    }

    private static Object read(Object of, Class<?> owner, String name) throws Exception {
        var f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }

    @Test
    void aRegisteredObjectAndItsHandlerCarryTheModThatRegisteredIt() throws Exception {
        ModMetadata metadata = new ModMetadata();
        metadata.modId = "registrant";
        ModContainer mod = new DummyModContainer(metadata);
        EventBus bus = new EventBus();
        Receiver receiver = new Receiver();
        ModContainer before = LoadController.mcc$active();
        try {
            LoadController.mcc$setActive(mod);
            bus.register(receiver);
            LoadController.mcc$setActive(null);
            bus.register(receiver);
        } finally {
            LoadController.mcc$setActive(before);
        }
        assertSame(mod, ((Map<?, ?>) read(bus, EventBus.class, "listenerOwners")).get(receiver));

        int id = (int) read(bus, EventBus.class, "busID");
        IEventListener[] listeners = new Poked().getListenerList().getListeners(id);
        ASMEventHandler handler = assertInstanceOf(ASMEventHandler.class,
                Arrays.stream(listeners).filter(l -> l instanceof ASMEventHandler).findFirst().orElse(null));
        assertSame(mod, read(handler, ASMEventHandler.class, "owner"));
        assertInstanceOf(IEventListener.class, read(handler, ASMEventHandler.class, "handler"));
        assertEquals("ASM: " + receiver + " poke(L" + Poked.class.getName().replace('.', '/') + ";)V",
                read(handler, ASMEventHandler.class, "readable"));

        Poked poked = new Poked();
        handler.invoke(poked);
        poked.setCanceled(true);
        handler.invoke(poked);
        assertEquals(List.of(poked), receiver.got, "once: a cancelled event is not passed on");
    }
}
