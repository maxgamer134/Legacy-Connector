package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.EnumSet;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.modprobes.ModProbes;
import org.kylebeep.legacyconnector.testsupport.ModJars;
import org.kylebeep.legacyconnector.testsupport.SmallLevel;

/** Whose cancelled neighbour event keeps {@code updateNeighborsAt} from telling anybody: a mod's of up to 1.18.2. */
class NeighborRefusalsTest {
    @TempDir(cleanup = CleanupMode.NEVER) // the jar stays open
    Path dir;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static NeighborNotifyEvent event() {
        return new NeighborNotifyEvent(SmallLevel.make(), BlockPos.ZERO, Blocks.STONE.defaultBlockState(), EnumSet.allOf(Direction.class), false);
    }

    @ParameterizedTest
    @CsvSource({"1.16.5,true", "1.18.2,true", "1.19.2,false", "1.20.1,false"})
    @SuppressWarnings("unchecked")
    void theVersionOfTheModThatCancelsDecides(String version, boolean obeyed) throws Exception {
        var event = event();
        var mod = (Consumer<NeighborNotifyEvent>) ModJars.hostedAs(dir, version).get(ModProbes.Quiet.class, Consumer.class).getConstructor().newInstance();
        mod.accept(event);
        assertTrue(event.isCanceled());
        assertEquals(obeyed, NeighborRefusals.refused(event));
        assertFalse(NeighborRefusals.refused(event), "asked once");
    }

    @Test
    void aModernModsAnswerIsTheGamesBusiness() {
        var event = event();
        event.setCanceled(true);
        assertFalse(NeighborRefusals.refused(event));
        assertFalse(NeighborRefusals.refused(null));
    }

    @Test
    void aRefusalTakenBackIsNone() {
        var event = event();
        event.setCanceled(true);
        NeighborRefusals.refuse(event);
        event.setCanceled(false);
        assertFalse(NeighborRefusals.refused(event));
    }

    @Test
    void everyVersionFrom112To118() {
        for (String v : new String[] {"1.12.2", "1.13.2", "1.14.4", "1.16.5", "1.17.1", "1.18.2"}) assertTrue(NeighborRefusals.obeyed(v), v);
        for (String v : new String[] {"", "1.7.10", "1.19", "1.19.2", "1.20.1", "1.21.1"}) assertFalse(NeighborRefusals.obeyed(v), v);
    }
}
