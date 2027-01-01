package org.kylebeep.legacyconnector.compat.jade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.event.WailaTooltipEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.jade.WailaParts.Given;
import org.kylebeep.legacyconnector.compat.jade.WailaParts.Part;

/** A listener of Waila's tooltip event sees every provider's line in one list, and what it leaves is shown. */
public class WailaTooltipEvent1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static class Hider {
        final List<String> seen = new ArrayList<>();

        @SubscribeEvent
        public void tip(WailaTooltipEvent event) {
            seen.addAll(event.getCurrentTip());
            event.getCurrentTip().removeIf(line -> line.startsWith("Tier"));
            event.getCurrentTip().add("Unknown");
        }
    }

    private static final Map<Part, Given> GIVEN = Map.of(Part.HEAD, Given.NOTHING, Part.BODY, new Given(List.of("Tier 2", "Fuel: 3"), List.of()), Part.TAIL, Given.NOTHING);

    private static Map<Part, Given> shown() {
        return LegacyJade1122.afterEvent(null, GIVEN::get, part -> part == Part.HEAD ? List.of("Furnace") : part == Part.TAIL ? List.of("Mod") : List.of());
    }

    @Test
    void whatTheListenerLeavesIsShownInItsPart() {
        var hider = new Hider();
        MinecraftForge.EVENT_BUS.register(hider);
        try {
            var shown = shown();
            assertSame(Given.NOTHING, shown.get(Part.HEAD), "Jade's name stays as it is");
            assertEquals(List.of("Fuel: 3"), shown.get(Part.BODY).lines());
            assertEquals(new Given(List.of("Mod", "Unknown"), List.of("Mod")), shown.get(Part.TAIL));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(hider);
        }
        assertEquals(List.of("Furnace", "Tier 2", "Fuel: 3", "Mod"), hider.seen);
    }

    public static class Emptier {
        @SubscribeEvent
        public void tip(WailaTooltipEvent event) {
            event.getCurrentTip().clear();
        }
    }

    @Test
    void anEmptiedListTakesJadesTwoLinesToo() {
        var emptier = new Emptier();
        MinecraftForge.EVENT_BUS.register(emptier);
        try {
            var shown = shown();
            for (Part part : List.of(Part.HEAD, Part.TAIL)) {
                Given gave = shown.get(part);
                assertTrue(WailaLines.plan(gave.lines(), gave.own()).gone(), part.name());
            }
            assertEquals(List.of(), shown.get(Part.BODY).lines());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(emptier);
        }
    }

    @Test
    void anUntouchedListChangesNothing() {
        assertEquals(GIVEN, shown());
    }
}
