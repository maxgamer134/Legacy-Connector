package legacyconnector.v1_12_2.net.minecraftforge.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import legacyconnector.v1_12_2.net.minecraft.network.INetHandler;
import legacyconnector.v1_12_2.net.minecraft.network.login.INetHandlerLoginServer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayServer;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** The client side of FML: where the saves are and which thread works off a packet. */
class FMLClientHandlerAnswers1122Test {
    @TempDir
    static Path gameDir;

    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(gameDir);
    }

    @Test
    void theSavesAreInTheGameFolder() throws Exception {
        assertEquals(FMLPaths.GAMEDIR.get().resolve("saves").toFile(), Allocated.of(FMLClientHandler.class).getSavesDirectory());
    }

    private static INetHandler handler(Class<? extends INetHandler> kind) {
        return kind.cast(Proxy.newProxyInstance(kind.getClassLoader(), new Class<?>[] {kind}, (proxy, method, args) -> null));
    }

    /**
     * Every server side handler, the login one too, is worked off on the server's thread, a client side one on the client's. The game
     * here runs this thread as the client's and another as the running server's.
     */
    @Test
    void aLoginPacketOfAClientIsWorkedOffWhereItsPlayPacketsAre() throws Exception {
        var current = ServerLifecycleHooks.class.getDeclaredField("currentServer");
        current.setAccessible(true);
        Object before = current.get(null);
        var server = Allocated.of(net.minecraft.server.dedicated.DedicatedServer.class);
        Allocated.set(server, net.minecraft.server.MinecraftServer.class, "serverThread", new Thread(() -> { }));
        try (RunningGame game = new RunningGame()) {
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "gameThread", Thread.currentThread());
            current.set(null, server);
            var client = Allocated.of(FMLClientHandler.class);
            var play = client.getWorldThread(handler(INetHandlerPlayServer.class));
            var login = client.getWorldThread(handler(INetHandlerLoginServer.class));
            assertNotNull(play);
            assertSame(play, login);
            assertFalse(play.isCallingFromMinecraftThread(), "the server's thread, not this one");
            var own = client.getWorldThread(handler(INetHandlerPlayClient.class));
            assertNotSame(play, own);
            assertTrue(own.isCallingFromMinecraftThread(), "the client's thread");
        } finally {
            current.set(null, before);
        }
    }
}
