package legacyconnector.v1_12_2.net.minecraft.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.command.ICommandManager;
import legacyconnector.v1_12_2.net.minecraft.command.ICommandSender;
import legacyconnector.v1_12_2.net.minecraft.server.management.PlayerList;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** What a server answers a mod that asks how a typed line goes on. */
class TabCompletions1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Players extends PlayerList {
        private Players() {
            super(null);
        }

        @Override
        public String[] getOnlinePlayerNames() {
            return new String[] {"Steve", "Alex", "Stan"};
        }
    }

    private static MinecraftServer server() throws ReflectiveOperationException {
        var manager = (ICommandManager) java.lang.reflect.Proxy.newProxyInstance(TabCompletions1122Test.class.getClassLoader(), new Class<?>[] {ICommandManager.class},
                (proxy, method, args) -> {
                    assertEquals("getTabCompletions", method.getName());
                    return args[1].equals("gi") ? List.of("give") : args[1].equals("give St") ? List.of("Steve") : List.of();
                });
        var server = Allocated.of(MinecraftServer.class);
        Allocated.set(server, MinecraftServer.class, "commandManager", manager);
        Allocated.set(server, MinecraftServer.class, "playerList", Allocated.of(Players.class));
        return server;
    }

    @Test
    void namesOfCommandsKeepTheSlash() throws Exception {
        var server = server();
        ICommandSender nobody = null;
        assertEquals(List.of("/give"), server.getTabCompletions(nobody, "/gi", BlockPos.ORIGIN, false));
        assertEquals(List.of("Steve"), server.getTabCompletions(nobody, "/give St", BlockPos.ORIGIN, false));
        assertEquals(List.of("give"), server.getTabCompletions(nobody, "gi", BlockPos.ORIGIN, true));
        assertEquals(List.of("give"), server.getTabCompletions(nobody, "/gi", BlockPos.ORIGIN, true));
        assertEquals(List.of(), server.getTabCompletions(nobody, "/xyz", BlockPos.ORIGIN, false));
    }

    @Test
    void anyOtherLineGetsThePlayers() throws Exception {
        assertEquals(List.of("Steve", "Stan"), server().getTabCompletions(null, "hello st", null, false));
        assertEquals(List.of("Steve", "Alex", "Stan"), server().getTabCompletions(null, "hello ", null, false));
    }
}
