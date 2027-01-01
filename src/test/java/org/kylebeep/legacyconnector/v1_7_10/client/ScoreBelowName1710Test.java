package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.entity.EntityOtherPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer;
import legacyconnector.v1_7_10.net.minecraft.scoreboard.Scoreboard;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** RenderPlayer.renderOffsetLivingLabel of 1.7.10: the score shown below the name, 1.5 lower for a sleeper, and the name one line higher. */
class ScoreBelowName1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static class Somebody extends EntityOtherPlayerMP {
        Scoreboard board;
        boolean sleeps;

        public Somebody() {
            super(null, (String) null); // never called: made by Allocated
        }

        @Override
        public Scoreboard getWorldScoreboard() {
            return board;
        }

        @Override
        public String getCommandSenderName() {
            return "Steve";
        }

        @Override
        public boolean isPlayerSleeping() {
            return sleeps;
        }
    }

    public static class Labels extends RenderPlayer {
        List<String> drawn;
        FontRenderer font;

        @Override
        public FontRenderer getFontRendererFromRenderManager() {
            return font;
        }

        @Override
        public void renderLivingLabel(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, String text, double x, double y, double z, int distance) {
            drawn.add(text + " @" + Math.round(y * 100000.0D) / 100000.0D);
        }

        void name(Somebody player, double distance) {
            drawn.clear();
            renderOffsetLivingLabel(player, 0.0D, 1.0D, 0.0D, "Steve", 0.025F, distance);
        }
    }

    @Test
    void theScoreStandsBelowTheName() throws Exception {
        var modern = new net.minecraft.world.scores.Scoreboard();
        var objective = modern.addObjective("hp", ObjectiveCriteria.DUMMY, Component.literal("Health"), ObjectiveCriteria.RenderType.INTEGER, false, null);
        modern.setDisplayObjective(DisplaySlot.BELOW_NAME, objective);
        modern.getOrCreatePlayerScore(ScoreHolder.forNameOnly("Steve"), objective).set(7);
        var player = Allocated.of(Somebody.class);
        player.board = Scoreboard.mcc$wrap(modern);
        var renderer = Allocated.of(Labels.class);
        renderer.drawn = new ArrayList<>();
        renderer.font = Allocated.of(FontRenderer.class);
        Allocated.set(renderer.font, FontRenderer.class, "FONT_HEIGHT", 9);
        renderer.name(player, 99.0D);
        assertEquals("7 Health @1.0", renderer.drawn.get(0));
        assertEquals("Steve @1.25875", renderer.drawn.get(1));
        renderer.name(player, 100.0D);
        assertEquals(List.of("Steve @1.0"), renderer.drawn);
        player.sleeps = true;
        renderer.name(player, 99.0D);
        assertEquals("7 Health @-0.5", renderer.drawn.get(0));
    }
}
