package legacyconnector.v1_12_2.net.minecraftforge.fml.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicReference;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side;
import org.junit.jupiter.api.Test;

/** A mod's own thread that the server thread started was in the server's thread group, so 1.12.2 called it the server. */
class SideOfStartedThreadsTest {
    @Test
    void aThreadOfTheServerThreadIsTheServer() throws InterruptedException {
        assertEquals(Side.SERVER, askedFromAThreadOfTheServer(() -> FMLCommonHandler.instance().getEffectiveSide()));
    }

    /** 1.8.9 to 1.10.2 told the side by the thread's name alone. */
    @Test
    void byNameItIsNot() throws InterruptedException {
        assertEquals(Side.CLIENT, askedFromAThreadOfTheServer(() -> FMLCommonHandler.instance().mcc$effectiveSideByName()));
    }

    private static Side askedFromAThreadOfTheServer(java.util.function.Supplier<Side> ask) throws InterruptedException {
        var side = new AtomicReference<Side>();
        Thread server = new Thread(() -> {
            FMLCommonHandler.instance().getEffectiveSide();
            Thread own = new Thread(() -> side.set(ask.get()), "Preparation Thread");
            own.start();
            try {
                own.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }, "Server thread");
        server.start();
        server.join();
        return side.get();
    }
}
