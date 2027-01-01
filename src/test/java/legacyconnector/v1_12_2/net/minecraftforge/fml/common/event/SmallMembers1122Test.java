package legacyconnector.v1_12_2.net.minecraftforge.fml.common.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.InitNoiseGensEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLCommonHandler;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.InputEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Members of 1.12.2 and its Forge that mods call, read from the bytecode of MinecraftServer, InitNoiseGensEvent.Context, Event, IMCMessage and FMLCommonHandler. */
class SmallMembers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theServersThreadIsAskedByItsMethod() throws ReflectiveOperationException {
        var method = legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer.class.getMethod("getServerThread");
        assertSame(Thread.class, method.getReturnType());
    }

    @Test
    void theFirstNoiseHasASetterOfItsOwnName() {
        var context = new InitNoiseGensEvent.Context(null, null, null, null, null);
        var mine = new legacyconnector.v1_12_2.net.minecraft.world.gen.NoiseGeneratorOctaves(new java.util.Random(1), 2);
        context.setLPerlin1(mine);
        assertSame(mine, context.getLPerlin1());
    }

    @Test
    void anEventThatCannotBeCancelledSaysSo() {
        assertThrows(UnsupportedOperationException.class, () -> new Event().setCanceled(true));
    }

    public static final class Doubles implements Function<Integer, Integer> {
        @Override
        public Integer apply(Integer number) {
            return number * 2;
        }
    }

    @Test
    void onlyAFunctionMessageHasAFunction() {
        var sent = new FMLInterModComms.IMCMessage("double", Doubles.class.getName(), true);
        assertTrue(sent.isStringMessage());
        assertFalse(sent.isFunctionMessage());
        assertEquals(6, sent.getFunctionValue(Integer.class, Integer.class).orElseThrow().apply(3));
        // the same name sent as a text is a text
        assertTrue(new FMLInterModComms.IMCMessage("function", Doubles.class.getName()).getFunctionValue(Integer.class, Integer.class).isEmpty());
        assertTrue(new FMLInterModComms.IMCMessage("double", "no.such.Class", true).getFunctionValue(Integer.class, Integer.class).isEmpty());
        assertTrue(new FMLInterModComms.IMCMessage("double", String.class.getName(), true).getFunctionValue(Integer.class, Integer.class).isEmpty());
    }

    public static final class Hears {
        final List<String> heard = new ArrayList<>();

        @SubscribeEvent
        public void key(InputEvent.KeyInputEvent event) {
            heard.add("key");
        }

        @SubscribeEvent
        public void mouse(InputEvent.MouseInputEvent event) {
            heard.add("mouse");
        }
    }

    @Test
    void aModFiresTheInputEventsItself() {
        var mod = new Hears();
        MinecraftForge.EVENT_BUS.register(mod);
        try {
            FMLCommonHandler.instance().fireKeyInput();
            FMLCommonHandler.instance().fireMouseInput();
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
        assertEquals(List.of("key", "mouse"), mod.heard);
    }
}
