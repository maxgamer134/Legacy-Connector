package legacyconnector.v1_12_2.net.minecraftforge.event;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.UseHoeEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** {@code ForgeEventFactory.onHoeUse}, which mods' own hoes call: it posts UseHoeEvent and answers -1 / 0 / 1 as Forge 1.12.2 did. */
class HoeUseEvent1122Test {
    public static final class Handler {
        final boolean cancel;
        final Event.Result result;
        int seen;

        Handler(boolean cancel, Event.Result result) {
            this.cancel = cancel;
            this.result = result;
        }

        @SubscribeEvent
        public void onHoe(UseHoeEvent event) {
            seen++;
            if (cancel) event.setCanceled(true);
            else event.setResult(result);
        }
    }

    @BeforeAll
    static void boot() {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static int use(Handler handler) {
        if (handler != null) MinecraftForge.EVENT_BUS.register(handler);
        try {
            return ForgeEventFactory.onHoeUse(null, null, null, new BlockPos(1, 64, 1));
        } finally {
            if (handler != null) MinecraftForge.EVENT_BUS.unregister(handler);
        }
    }

    @Test
    void noHandlerTillsAsUsual() {
        assertEquals(0, use(null));
    }

    @Test
    void cancelledIsMinusOne() {
        Handler h = new Handler(true, Event.Result.DEFAULT);
        assertEquals(-1, use(h));
        assertEquals(1, h.seen);
    }

    @Test
    void allowedIsOne() {
        Handler h = new Handler(false, Event.Result.ALLOW);
        assertEquals(1, use(h));
        assertEquals(1, h.seen);
    }

    @Test
    void defaultResultIsZero() {
        assertEquals(0, use(new Handler(false, Event.Result.DEFAULT)));
    }
}
