package legacyconnector.v1_12_2.net.minecraft.client.gui;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;

/** The player list shown while the list key is held, as a view over the modern tab list: shown state, header and footer. */
public class GuiPlayerTabOverlay extends Gui {
    public static final GuiPlayerTabOverlay mcc$INSTANCE = new GuiPlayerTabOverlay(null, null);
    /** The order of the list: spectators last, then by the team's name ("" without one), then by the player's name. */
    public static com.google.common.collect.Ordering<legacyconnector.v1_12_2.net.minecraft.client.network.NetworkPlayerInfo> ENTRY_ORDERING =
            com.google.common.collect.Ordering.from(GuiPlayerTabOverlay::mcc$compare);
    /** Phantom: the client ({@link #mcc$get$mc}). */
    @Deprecated
    public Minecraft mc;

    public static Minecraft mcc$get$mc(GuiPlayerTabOverlay overlay) {
        return Minecraft.getMinecraft();
    }

    private static int mcc$compare(legacyconnector.v1_12_2.net.minecraft.client.network.NetworkPlayerInfo a,
            legacyconnector.v1_12_2.net.minecraft.client.network.NetworkPlayerInfo b) {
        var teamA = a.getPlayerTeam();
        var teamB = b.getPlayerTeam();
        var spectator = legacyconnector.v1_12_2.net.minecraft.world.GameType.SPECTATOR;
        return com.google.common.collect.ComparisonChain.start()
                .compareTrueFirst(a.getGameType() != spectator, b.getGameType() != spectator)
                .compare(teamA != null ? teamA.getName() : "", teamB != null ? teamB.getName() : "")
                .compare(a.getGameProfile().getName(), b.getGameProfile().getName())
                .result();
    }

    public GuiPlayerTabOverlay(Minecraft mcIn, GuiIngame guiIngameIn) {
    }

    private static net.minecraft.client.gui.components.PlayerTabOverlay tab() {
        return net.minecraft.client.Minecraft.getInstance().gui.getTabList();
    }

    /** Called with whether the list key is held: the list fades in or out as the modern one does. */
    public void updatePlayerList(boolean willBeVisible) {
        tab().setVisible(willBeVisible);
    }

    public void setFooter(ITextComponent footerIn) {
        tab().setFooter(footerIn == null ? null : footerIn.mcc$modern());
    }

    public void setHeader(ITextComponent headerIn) {
        tab().setHeader(headerIn == null ? null : headerIn.mcc$modern());
    }

    public void resetFooterHeader() {
        tab().reset();
    }

    /** Draws the list (for a screen width) with the objective's scores, through the screen's or HUD's GuiGraphics. */
    public void renderPlayerlist(int width, legacyconnector.v1_12_2.net.minecraft.scoreboard.Scoreboard scoreboardIn,
            legacyconnector.v1_12_2.net.minecraft.scoreboard.ScoreObjective scoreObjectiveIn) {
        var gui = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.gui();
        if (gui == null) return;
        var modernBoard = scoreboardIn != null ? scoreboardIn.mcc$modern() : null;
        if (modernBoard == null) {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level == null) return;
            modernBoard = level.getScoreboard();
        }
        try {
            tab().extractRenderState(gui, width, modernBoard, scoreObjectiveIn == null ? null : scoreObjectiveIn.mcc$modern());
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing the player list", e);
        }
    }

    private static org.kylebeep.legacyconnector.mixin.PlayerTabOverlayAccessor access() {
        return (org.kylebeep.legacyconnector.mixin.PlayerTabOverlayAccessor) tab();
    }

    /** Phantom: the header the server sent ({@link #mcc$get$header}). */
    @Deprecated
    public ITextComponent header;

    /** Phantom: the footer the server sent ({@link #mcc$get$footer}). */
    @Deprecated
    public ITextComponent footer;

    public static ITextComponent mcc$get$header(GuiPlayerTabOverlay overlay) {
        var c = access().legacyconnector$header();
        return c == null ? null : org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.legacy(c);
    }

    public static void mcc$set$header(GuiPlayerTabOverlay overlay, ITextComponent value) {
        overlay.setHeader(value);
    }

    public static ITextComponent mcc$get$footer(GuiPlayerTabOverlay overlay) {
        var c = access().legacyconnector$footer();
        return c == null ? null : org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.legacy(c);
    }

    public static void mcc$set$footer(GuiPlayerTabOverlay overlay, ITextComponent value) {
        overlay.setFooter(value);
    }

    /** The name shown for a player: the display name the server set, else the name with the team's prefix and suffix (1.12.2's rule). */
    public String getPlayerName(legacyconnector.v1_12_2.net.minecraft.client.network.NetworkPlayerInfo info) {
        ITextComponent display = info.getDisplayName();
        if (display != null) return display.getFormattedText();
        return legacyconnector.v1_12_2.net.minecraft.scoreboard.ScorePlayerTeam.formatPlayerName(info.getPlayerTeam(), info.getGameProfile().getName());
    }

    /** The ping bars of a player at the right end of a row {@code width} wide (the modern tab list's own icons and thresholds). */
    public void drawPing(int width, int x, int y, legacyconnector.v1_12_2.net.minecraft.client.network.NetworkPlayerInfo info) {
        var gui = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.gui();
        if (gui == null || info == null) return;
        try {
            access().legacyconnector$renderPingIcon(gui, width, x, y, info.mcc$modern());
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing a player list ping", e);
        }
    }

    /**
     * A player's score in the list's objective, between {@code minX} and {@code maxX} on row {@code y}: hearts for a hearts objective (the
     * modern list's hearts, which blink on change as 1.12.2's did), else the number in yellow at the right end.
     */
    public void drawScoreboardValues(legacyconnector.v1_12_2.net.minecraft.scoreboard.ScoreObjective objective, int y, String name, int minX, int maxX,
            legacyconnector.v1_12_2.net.minecraft.client.network.NetworkPlayerInfo info) {
        var gui = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.gui();
        if (gui == null || objective == null) return;
        var modern = objective.mcc$modern();
        var score = modern.getScoreboard().getPlayerScoreInfo(net.minecraft.world.scores.ScoreHolder.forNameOnly(name), modern);
        int points = score == null ? 0 : score.value();
        try {
            if (modern.getRenderType() == net.minecraft.world.scores.criteria.ObjectiveCriteria.RenderType.HEARTS) {
                if (info != null) access().legacyconnector$renderHearts(y, minX, maxX, info.getGameProfile().getId(), gui, points);
            } else {
                ScoreText.draw(gui, points, y, maxX);
            }
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing a player list score", e);
        }
    }

    /** The number of a score, in its own class: the font is client-only, and the outer class must verify on a server. */
    private static final class ScoreText {
        static void draw(net.minecraft.client.gui.GuiGraphicsExtractor gui, int points, int y, int maxX) {
            var font = net.minecraft.client.Minecraft.getInstance().font;
            String text = net.minecraft.ChatFormatting.YELLOW + Integer.toString(points);
            gui.drawString(font, text, maxX - font.width(text), y, 0xFFFFFF);
        }
    }
}
