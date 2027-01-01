package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The stages of 1.20.2 to 1.20.6: stage D's tables, what a later release had changed left out, what NeoForge and 1.21 changed afterwards added. */
class Stage120xTest {
    private static String calls(ForwardStage stage) {
        return new String(stage.read("mc-calls.tsv"), StandardCharsets.UTF_8);
    }

    @Test
    void oneStageToTheHost() {
        assertEquals(List.of(ForwardStage.G_1206), ForwardStage.chainFrom("1.20.6"));
        assertEquals(List.of(ForwardStage.G_1202), ForwardStage.chainFrom("1.20.2"));
        assertEquals(List.of(ForwardStage.D_1201), ForwardStage.chainFrom("1.20.1"));
    }

    @Test
    void aReleaseReadsTheChangesMadeAfterIt() {
        String savedData = "net/minecraft/world/level/saveddata/SavedData$Factory\t<init>\t(Ljava/util/function/Supplier;Ljava/util/function/Function;)V";
        String ignite = "net/minecraft/world/entity/Entity\tigniteForSeconds\t";
        assertTrue(calls(ForwardStage.G_1204).contains(savedData));
        assertFalse(calls(ForwardStage.G_1206).contains(savedData));
        assertTrue(calls(ForwardStage.G_1204).contains(ignite));
        assertTrue(calls(ForwardStage.G_1206).contains(ignite));
        assertFalse(calls(ForwardStage.D_1201).contains(ignite));
    }

    @Test
    void theFourArgumentFinalizeSpawnIsAnOverrideFrom1205() {
        assertTrue(Mc1201Tables.load(ForwardStage.G_1204).bridges.stream().anyMatch(b -> b.oldName().equals("finalizeSpawn")));
        assertFalse(Mc1201Tables.load(ForwardStage.G_1205).bridges.stream().anyMatch(b -> b.oldName().equals("finalizeSpawn")));
        assertTrue(Mc1201Tables.load(ForwardStage.D_1201).bridges.stream().anyMatch(b -> b.oldName().equals("finalizeSpawn")));
    }

    @Test
    void the204NetworkingNamesReachTheLayersClasses() {
        var classes = Mc1201Tables.load(ForwardStage.G_1204).classes;
        assertEquals("legacyconnector/v1_20_4/net/neoforged/neoforge/network/PacketDistributor", classes.get("net/neoforged/neoforge/network/PacketDistributor"));
        assertTrue(classes.get("net/neoforged/neoforge/network/handling/PlayPayloadContext").startsWith("legacyconnector/v1_20_4/"));
        // 1.20.5 has 1.21's networking already
        assertFalse(Mc1201Tables.load(ForwardStage.G_1205).classes.containsKey("net/neoforged/neoforge/network/PacketDistributor"));
    }

    @Test
    void neoForgeNamesOfA120JarReachTheHostClasses() {
        var classes = Mc1201Tables.load(ForwardStage.G_1206).classes;
        assertEquals("net/neoforged/neoforge/common/ItemAbility", classes.get("net/neoforged/neoforge/common/ToolAction"));
        assertTrue(Mc1201Tables.load(ForwardStage.G_1204).classes.get("net/neoforged/neoforge/event/TickEvent$ServerTickEvent").endsWith("TickEvent$ServerTickEvent"));
    }
}
