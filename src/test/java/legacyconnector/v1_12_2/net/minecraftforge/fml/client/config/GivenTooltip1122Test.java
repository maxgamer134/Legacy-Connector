package legacyconnector.v1_12_2.net.minecraftforge.fml.client.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderTooltipEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** GuiUtils.drawHoveringText posts RenderTooltipEvent.Pre whoever calls it and whenever, with the very stack, lines and sizes it was given. */
class GivenTooltip1122Test {
    public static final class Hears {
        final List<RenderTooltipEvent.Pre> heard = new ArrayList<>();

        @SubscribeEvent
        public void tooltip(RenderTooltipEvent.Pre event) {
            heard.add(event);
            event.setCanceled(true);
        }
    }

    @Test
    void theEventHasWhatTheCallerGave() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        var mod = new Hears();
        MinecraftForge.EVENT_BUS.register(mod);
        try {
            var stack = new ItemStack(Items.APPLE);
            GuiUtils.drawHoveringText(stack, List.of("one", "two"), 10, 20, 300, 200, 90, null);
            GuiUtils.drawHoveringText(stack, List.of(), 10, 20, 300, 200, 90, null); // no lines, no box
            assertEquals(1, mod.heard.size());
            var event = mod.heard.get(0);
            assertSame(stack, event.getStack());
            assertEquals(List.of("one", "two"), event.getLines());
            assertEquals(List.of(10, 20, 300, 200, 90), List.of(event.getX(), event.getY(), event.getScreenWidth(), event.getScreenHeight(), event.getMaxWidth()));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
    }
}
