package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.criterion.ItemPredicate;
import net.minecraft.advancements.criterion.LocationPredicate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The 1.16-1.19.2 item-on-block condition constructor ({@link Round19Compat#newItemUsedOnBlockInstance}) and 1.20.1's sorted score list of an objective
 * ({@link MiddleCompat#sortedScores}, 1.16's {@code getSortedScores}).
 */
class TriggerAndScores1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void theOldItemOnBlockConstructorChecksLocationAndTool() {
        var location = LocationPredicate.Builder.location().build();
        var item = ItemPredicate.Builder.item().of(Items.BONE_MEAL).build();
        var both = Round19Compat.newItemUsedOnBlockInstance(null, location, item);
        assertTrue(both.player().isEmpty());
        assertTrue(both.location().isPresent());
        var checks = both.location().get().conditions;
        assertEquals(2, checks.size());
        assertTrue(checks.get(0) instanceof net.minecraft.world.level.storage.loot.predicates.LocationCheck l && l.predicate().get() == location);
        assertTrue(checks.get(1) instanceof net.minecraft.world.level.storage.loot.predicates.MatchTool t && t.predicate().get() == item);

        var any = Round19Compat.newItemUsedOnBlockInstance(null, null, null);
        assertTrue(any.location().isEmpty(), "no location and no item check nothing");
        // the advancement builders find the trigger that made it
        assertEquals(net.minecraft.advancements.CriteriaTriggers.ITEM_USED_ON_BLOCK, Round6Compat.newCriterion(any).trigger());
    }

    @Test
    void sortedScoresListAnObjectiveLowestFirst() {
        Scoreboard board = new Scoreboard();
        Objective kills = board.addObjective("kills", ObjectiveCriteria.DUMMY, Component.literal("Kills"), ObjectiveCriteria.RenderType.INTEGER, false, null);
        board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("alice"), kills).set(5);
        board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("bob"), kills).set(2);
        board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("carol"), kills).set(5);

        List<LegacyScore> scores = List.copyOf(MiddleCompat.sortedScores(board, kills));
        assertEquals(List.of("bob", "carol", "alice"), scores.stream().map(LegacyScore::getOwner).toList());
        assertEquals(List.of(2, 5, 5), scores.stream().map(LegacyScore::getScore).toList());
        scores.get(0).setScore(9);
        assertEquals(9, board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("bob"), kills).get(), "a live score");
    }

    /** The old Score.setScore wrote the scores the game keeps itself too, only add refused them. */
    @Test
    void aScoreTheGameKeepsCanBeSet() {
        Scoreboard board = new Scoreboard();
        Objective health = board.addObjective("hp", ObjectiveCriteria.HEALTH, Component.literal("HP"), ObjectiveCriteria.RenderType.HEARTS, false, null);
        LegacyScore score = MiddleCompat.playerScore(board, "alice", health);
        score.setScore(7);
        assertEquals(7, score.getScore());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, score::increment);
        assertEquals(health, score.getObjective());
        assertEquals(board, score.getScoreboard());
        score.reset();
        assertEquals(0, score.getScore());
    }
}
