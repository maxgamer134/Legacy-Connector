package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import testmod1710.Landed1710;

/** The game's leaves beside a mod's block that keeps leaves alive though it is no log. */
class SustainedLeaves1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, -5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    @Test
    void aTrunkThatSaysYesCountsAsALog() throws Exception {
        var trunk = new Landed1710.Trunk();
        var modern = LegacyBlockAdapter.create(trunk).block();
        trunk.mcc$modern = modern;
        var state = modern.defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state));
        assertEquals(0, SustainedLeaves.distance(level, AT, state, 7));
        assertEquals(List.of("3,70,-5"), trunk.asked);
        trunk.keeps = false;
        assertEquals(7, SustainedLeaves.distance(level, AT, state, 7));
        assertEquals(0, SustainedLeaves.distance(level, AT, state, 0), "a log of the game's tag");
        assertEquals(2, trunk.asked.size(), "which is not asked");
        assertEquals(7, SustainedLeaves.distance(level, AT, Blocks.STONE.defaultBlockState(), 7));
    }

    /** What the mixin counts on. */
    @Test
    void theLeavesStillCountWhereItAnswers() throws Exception {
        String leaves = "net/minecraft/world/level/block/LeavesBlock";
        for (String method : List.of("updateDistance", "updateShape")) assertEquals(1, GameCalls.in(leaves, method, leaves, "getDistanceAt"), method);
        try (var in = SustainedLeaves1710Test.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            assertTrue(new String(in.readAllBytes(), StandardCharsets.UTF_8).contains("\"LeavesSustainedMixin\""));
        }
    }
}
