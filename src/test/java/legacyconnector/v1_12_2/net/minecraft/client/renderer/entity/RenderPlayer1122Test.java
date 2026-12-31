package legacyconnector.v1_12_2.net.minecraft.client.renderer.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.entity.EntityOtherPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_12_2.net.minecraft.scoreboard.Scoreboard;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** What RenderPlayer of 1.12.2 does that needs no drawing: the glide's yaw, the line below the name, the layer list. */
class RenderPlayer1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** RenderPlayer.applyRotations: signum(mx*lz - mz*lx) * acos of the flat angle, in degrees (pi as 3.1415927F). */
    @Test
    void glideYaw() {
        assertEquals(90.0F, RenderPlayer.mcc$elytraYaw(1, 0, 0, 1), 1.0E-4F);
        assertEquals(-90.0F, RenderPlayer.mcc$elytraYaw(0, 1, 1, 0), 1.0E-4F);
        assertEquals(45.0F, RenderPlayer.mcc$elytraYaw(1, 1, 0, 1), 1.0E-4F);
        assertEquals(0.0F, RenderPlayer.mcc$elytraYaw(0, 0, 0, 1)); // not moving
        assertEquals(0.0F, RenderPlayer.mcc$elytraYaw(1, 0, 0, 0)); // looking straight up or down
        assertEquals(0.0F, RenderPlayer.mcc$elytraYaw(0.3, 0.7, 0.3, 0.7), 1.0E-4F); // straight ahead
    }

    /** RenderPlayer's constructor in 1.12.2 adds these eight, in this order: mods reach them by index. */
    @Test
    void layersInTheOriginalOrder() throws Exception {
        var renderer = new RenderPlayer(null, false);
        var field = RenderLivingBase.class.getDeclaredField("layerRenderers");
        field.setAccessible(true);
        List<String> names = new ArrayList<>();
        for (Object layer : (List<?>) field.get(renderer)) names.add(layer.getClass().getSimpleName());
        assertEquals(List.of("LayerBipedArmor", "LayerHeldItem", "LayerArrow", "LayerDeadmau5Head", "LayerCape", "LayerCustomHead", "LayerElytra",
                "LayerEntityOnShoulder"), names);
    }

    static class Player extends EntityOtherPlayerMP {
        Scoreboard board;

        Player() {
            super((net.minecraft.world.entity.player.Player) null); // never called: made by Allocated
        }

        @Override
        public Scoreboard getWorldScoreboard() {
            return board;
        }

        @Override
        public String getName() {
            return "Steve";
        }
    }

    static class Labels extends RenderPlayer {
        List<String> drawn;
        FontRenderer font;

        Labels() {
            super(null);
        }

        @Override
        public FontRenderer getFontRendererFromRenderManager() {
            return font;
        }

        @Override
        public void renderLivingLabel(AbstractClientPlayer entity, String text, double x, double y, double z, int maxDistance) {
            drawn.add(text + " @" + Math.round(y * 100000.0D) / 100000.0D);
        }
    }

    /** RenderPlayer.renderEntityName: within 10 blocks the below-name score at y, then the name FONT_HEIGHT (9) * 1.15 * 0.025 higher. */
    @Test
    void scoreBelowTheName() throws Exception {
        var modern = new net.minecraft.world.scores.Scoreboard();
        var objective = modern.addObjective("hp", ObjectiveCriteria.DUMMY, Component.literal("Health"), ObjectiveCriteria.RenderType.INTEGER, false, null);
        modern.setDisplayObjective(DisplaySlot.BELOW_NAME, objective);
        modern.getOrCreatePlayerScore(ScoreHolder.forNameOnly("Steve"), objective).set(7);

        var player = Allocated.of(Player.class);
        player.board = Scoreboard.mcc$of(modern);
        var renderer = Allocated.of(Labels.class);
        renderer.drawn = new ArrayList<>();
        renderer.font = Allocated.of(FontRenderer.class);
        Allocated.set(renderer.font, FontRenderer.class, "FONT_HEIGHT", 9);

        renderer.renderEntityName(player, 0.0, 1.0, 0.0, "Steve", 99.0);
        assertEquals(List.of("7 Health @1.0", "Steve @1.25875"), renderer.drawn);
        renderer.drawn.clear();
        renderer.renderEntityName(player, 0.0, 1.0, 0.0, "Steve", 100.0);
        assertEquals(List.of("Steve @1.0"), renderer.drawn);
    }
}
