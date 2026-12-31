package legacyconnector.v1_12_2.net.minecraftforge.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraft.Util;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** FML 1.12.2 let a Windows window answer while a mod kept the game busy (FMLClientHandler.processWindowMessages); on other systems it did nothing. */
class WindowMessages1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void onlyAWindowsWindowIsAskedAndOnlyOnItsThread() throws Exception {
        Runnable before = FMLClientHandler.mcc$pump;
        int[] asked = {0};
        FMLClientHandler.mcc$pump = () -> asked[0]++;
        try (RunningGame game = new RunningGame()) {
            FMLClientHandler.mcc$pump(Util.OS.LINUX);
            FMLClientHandler.mcc$pump(Util.OS.OSX);
            assertEquals(0, asked[0]);
            FMLClientHandler.mcc$pump(Util.OS.WINDOWS);
            assertEquals(1, asked[0]);
            int here = Util.getPlatform() == Util.OS.WINDOWS ? 1 : 0;
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "gameThread", Thread.currentThread());
            FMLCommonHandler.instance().processWindowMessages();
            assertEquals(1 + here, asked[0]);
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "gameThread", new Thread("another"));
            FMLCommonHandler.instance().processWindowMessages();
            assertEquals(1 + here, asked[0], "GLFW allows it on the window's own thread only");
        } finally {
            FMLClientHandler.mcc$pump = before;
        }
    }
}
