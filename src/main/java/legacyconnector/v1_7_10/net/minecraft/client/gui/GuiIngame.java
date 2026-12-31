package legacyconnector.v1_7_10.net.minecraft.client.gui;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.BossStatus;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.scoreboard.Score;
import legacyconnector.v1_7_10.net.minecraft.scoreboard.ScoreObjective;
import legacyconnector.v1_7_10.net.minecraft.scoreboard.ScorePlayerTeam;
import legacyconnector.v1_7_10.net.minecraft.scoreboard.Scoreboard;
import legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import org.kylebeep.legacyconnector.v1_12_2.client.Fields1122;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * The in-game HUD ({@code Minecraft.ingameGUI}); mods mostly reach the chat window through it. The HUD itself is the
 * modern one; mods that subclass this to draw their own overlays (Witchery) get the hotbar slot helper below.
 */
public class GuiIngame extends Gui {
    private final GuiNewChat persistantChatGUI = new GuiNewChat();
    protected final Minecraft mc;
    protected final java.util.Random rand = new java.util.Random();

    public GuiIngame() {
        this(Minecraft.getMinecraft());
    }

    public GuiIngame(Minecraft mc) {
        this.mc = mc;
    }

    private GuiStreamIndicator streamIndicator;

    private GuiStreamIndicator mcc$stream() {
        if (streamIndicator == null) streamIndicator = new GuiStreamIndicator(mc);
        return streamIndicator;
    }

    /** Draws the signs of a running broadcast (its viewers, paused, microphone) with their right edge 10 left of {@code width}. */
    public void renderStreamIndicator(float width, float height) {
        mcc$stream().render((int) (width - 10.0F), 10);
    }

    private static boolean mcc$drawingAll;

    /**
     * Draws the whole HUD where the caller draws: the game's own, with its layers (a mod's picture of the game's screen, a HUD subclass that calls its
     * parent). The overlay events of the frame are the game's own drawing's; a mod that calls this from one of them gets nothing drawn twice.
     */
    public void renderGameOverlay(float partialTicks, boolean hasScreen, int mouseX, int mouseY) {
        if (org.kylebeep.legacyconnector.v1_7_10.client.ReplacedHud1710.drawAll(this)) return;
        var modern = net.minecraft.client.Minecraft.getInstance();
        if (mcc$drawingAll || modern.level == null || modern.player == null || !modern.isSameThread()) return;
        var graphics = RenderContext.gui();
        boolean own = graphics == null;
        if (own) graphics = new net.minecraft.client.gui.GuiGraphics(modern, modern.renderBuffers().bufferSource());
        mcc$drawingAll = true;
        try {
            modern.gui.render(graphics, modern.getTimer());
            if (own) graphics.flush();
        } finally {
            mcc$drawingAll = false;
        }
    }

    /**
     * One tick of the HUD. Its counters (action bar, held item's name, age) are the modern HUD's own, which the game ticks once; here only the broadcast
     * sign pulses, or a mod ticking a HUD of its own would run the game's messages out twice as fast.
     */
    public void updateTick() {
        mcc$stream().func_152439_a();
    }

    public GuiNewChat getChatGUI() {
        return persistantChatGUI;
    }

    public int getUpdateCounter() {
        return net.minecraft.client.Minecraft.getInstance().gui.getGuiTicks();
    }

    public void setRecordPlayingMessage(String message) {
        setRecordPlaying(legacyconnector.v1_7_10.net.minecraft.client.resources.I18n.format("record.nowPlaying", message), true);
    }

    /** The action-bar message above the hotbar; {@code isPlaying} cycles its colours as a playing record did. */
    public void setRecordPlaying(String message, boolean isPlaying) {
        net.minecraft.client.Minecraft.getInstance().gui.setOverlayMessage(net.minecraft.network.chat.Component.literal(message), isPlaying);
    }

    /** Draws hotbar slot {@code slot}'s item at (x, y) with its count and damage bar, bobbing while it was just picked up. */
    protected void renderInventorySlot(int slot, int x, int y, float partialTicks) {
        var gui = RenderContext.gui();
        var player = org.kylebeep.legacyconnector.v1_7_10.client.ClientPlayers.local();
        if (gui == null || player == null) return;
        var stack = player.getInventory().getItem(slot);
        if (stack.isEmpty()) return;
        float pop = stack.getPopTime() - partialTicks;
        if (pop > 0.0F) {
            float s = 1.0F + pop / 5.0F;
            gui.pose().pushPose();
            gui.pose().translate(x + 8, y + 12, 0.0F);
            gui.pose().scale(1.0F / s, (s + 1.0F) / 2.0F, 1.0F);
            gui.pose().translate(-(x + 8), -(y + 12), 0.0F);
        }
        gui.renderItem(player, stack, x, y, slot);
        if (pop > 0.0F) gui.pose().popPose();
        gui.renderItemDecorations(net.minecraft.client.Minecraft.getInstance().font, stack, x, y);
    }

    // The parts of the old HUD that Forge's draws through, for a mod's HUD in its place.

    private static final ResourceLocation vignetteTexPath = new ResourceLocation("textures/misc/vignette.png");
    private static final ResourceLocation pumpkinBlurTexPath = new ResourceLocation("textures/misc/pumpkinblur.png");

    /** The eased darkness of the vignette this HUD draws itself ({@link #renderVignette}); null while the game's own HUD draws it. */
    private Float mcc$vignette;

    protected void renderScoreboard(ScoreObjective objective, int height, int width, FontRenderer font) {
        Scoreboard board = objective.getScoreboard();
        java.util.Collection<?> scores = board.getSortedScores(objective);
        if (scores.size() > 15) return;

        int widest = font.getStringWidth(objective.getDisplayName());
        for (Object o : scores) {
            Score score = (Score) o;
            ScorePlayerTeam team = board.getPlayersTeam(score.getPlayerName());
            String line = ScorePlayerTeam.formatPlayerName(team, score.getPlayerName()) + ": " + EnumChatFormatting.RED + score.getScorePoints();
            widest = Math.max(widest, font.getStringWidth(line));
        }

        int tall = scores.size() * font.FONT_HEIGHT;
        int bottom = height / 2 + tall / 3;
        int margin = 3;
        int x = width - widest - margin;
        int index = 0;

        for (Object o : scores) {
            Score score = (Score) o;
            ++index;
            ScorePlayerTeam team = board.getPlayersTeam(score.getPlayerName());
            String name = ScorePlayerTeam.formatPlayerName(team, score.getPlayerName());
            String points = EnumChatFormatting.RED + "" + score.getScorePoints();
            int y = bottom - index * font.FONT_HEIGHT;
            int right = width - margin + 2;
            drawRect(x - 2, y, right, y + font.FONT_HEIGHT, 1342177280);
            font.drawString(name, x, y, 553648127);
            font.drawString(points, right - font.getStringWidth(points), y, 553648127);

            if (index == scores.size()) {
                String title = objective.getDisplayName();
                drawRect(x - 2, y - font.FONT_HEIGHT - 1, right, y - 1, 1610612736);
                drawRect(x - 2, y - 1, right, y, 1342177280);
                font.drawString(title, x + widest / 2 - font.getStringWidth(title) / 2, y - font.FONT_HEIGHT, 553648127);
            }
        }
    }

    protected void renderBossHealth() {
        if (BossStatus.bossName == null || BossStatus.statusBarTime <= 0) return;
        --BossStatus.statusBarTime;
        FontRenderer font = mc.fontRenderer;
        ScaledResolution resolution = new ScaledResolution(mc, Minecraft.mcc$get$displayWidth(mc), Minecraft.mcc$get$displayHeight(mc));
        int width = resolution.getScaledWidth();
        int barWidth = 182;
        int x = width / 2 - barWidth / 2;
        int filled = (int) (BossStatus.healthScale * (float) (barWidth + 1));
        int y = 12;
        drawTexturedModalRect(x, y, 0, 74, barWidth, 5);
        drawTexturedModalRect(x, y, 0, 74, barWidth, 5);
        if (filled > 0) drawTexturedModalRect(x, y, 0, 79, filled, 5);
        String name = BossStatus.bossName;
        font.drawStringWithShadow(name, width / 2 - font.getStringWidth(name) / 2, y - 10, 16777215);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(icons);
    }

    protected void renderPumpkinBlur(int width, int height) {
        GL11.glDisable(2929);
        GL11.glDepthMask(false);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(3008);
        mc.getTextureManager().bindTexture(pumpkinBlurTexPath);
        mcc$fullScreen(width, height, 0.0D, 0.0D, 1.0D, 1.0D);
        GL11.glDepthMask(true);
        GL11.glEnable(2929);
        GL11.glEnable(3008);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    protected void renderVignette(float brightness, int width, int height) {
        brightness = 1.0F - brightness;
        if (brightness < 0.0F) brightness = 0.0F;
        if (brightness > 1.0F) brightness = 1.0F;

        float before = mcc$vignette == null ? 1.0F : mcc$vignette;
        float eased = (float) ((double) before + (double) (brightness - before) * 0.01D);
        mcc$vignette = eased;
        GL11.glDisable(2929);
        GL11.glDepthMask(false);
        OpenGlHelper.glBlendFunc(0, 769, 1, 0);
        GL11.glColor4f(eased, eased, eased, 1.0F);
        mc.getTextureManager().bindTexture(vignetteTexPath);
        mcc$fullScreen(width, height, 0.0D, 0.0D, 1.0D, 1.0D);
        GL11.glDepthMask(true);
        GL11.glEnable(2929);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
    }

    protected void func_130015_b(float strength, int width, int height) {
        if (strength < 1.0F) {
            strength *= strength;
            strength *= strength;
            strength = strength * 0.8F + 0.2F;
        }

        GL11.glDisable(3008);
        GL11.glDisable(2929);
        GL11.glDepthMask(false);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, strength);
        IIcon icon = Blocks.portal.getBlockTextureFromSide(1);
        mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
        mcc$fullScreen(width, height, icon.getMinU(), icon.getMinV(), icon.getMaxU(), icon.getMaxV());
        GL11.glDepthMask(true);
        GL11.glEnable(2929);
        GL11.glEnable(3008);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** The quad over the whole screen at depth -90 that all three drew, written out in each of them. */
    private static void mcc$fullScreen(int width, int height, double u0, double v0, double u1, double v1) {
        Tessellator t = Tessellator.mcc$get$instance();
        t.startDrawingQuads();
        t.addVertexWithUV(0.0D, height, -90.0D, u0, v1);
        t.addVertexWithUV(width, height, -90.0D, u1, v1);
        t.addVertexWithUV(width, 0.0D, -90.0D, u1, v0);
        t.addVertexWithUV(0.0D, 0.0D, -90.0D, u0, v0);
        t.draw();
    }

    // The rest of the old HUD's fields that mods read or write by reflection, on the modern HUD (phantoms). Without the first one a mod that
    // hides its held item's name failed in every frame.

    /** Phantom: ticks the held item's name stays shown above the hotbar. */
    @Deprecated
    protected int remainingHighlightTicks;
    /** Phantom: the stack whose name is shown. */
    @Deprecated
    protected ItemStack highlightingItemStack;
    /** Phantom: HUD ticks since the world was joined. */
    @Deprecated
    protected int updateCounter;
    /** Phantom: the action bar text. */
    @Deprecated
    protected String recordPlaying;
    /** Phantom: ticks the action bar text stays. */
    @Deprecated
    protected int recordPlayingUpFor;
    /** Phantom: whether that text cycles its colours. */
    @Deprecated
    protected boolean recordIsPlaying;

    /** Phantom: the vignette's eased brightness: what this HUD drew itself, else the modern HUD's. */
    @Deprecated
    public float prevVignetteBrightness;

    public static float mcc$get$prevVignetteBrightness(GuiIngame g) {
        if (g != null && g.mcc$vignette != null) return g.mcc$vignette;
        return net.minecraft.client.Minecraft.getInstance().gui.vignetteBrightness;
    }

    public static void mcc$set$prevVignetteBrightness(GuiIngame g, float value) {
        if (g != null) g.mcc$vignette = value;
        net.minecraft.client.Minecraft.getInstance().gui.vignetteBrightness = value;
    }

    private static Object hudField(String name) {
        return Fields1122.get(net.minecraft.client.gui.Gui.class, net.minecraft.client.Minecraft.getInstance().gui, name);
    }

    private static void hudField(String name, Object value) {
        Fields1122.set(net.minecraft.client.gui.Gui.class, net.minecraft.client.Minecraft.getInstance().gui, name, value);
    }

    public static int mcc$get$remainingHighlightTicks(GuiIngame g) {
        return hudField("toolHighlightTimer") instanceof Integer n ? n : 0;
    }

    public static void mcc$set$remainingHighlightTicks(GuiIngame g, int value) {
        hudField("toolHighlightTimer", value);
    }

    public static ItemStack mcc$get$highlightingItemStack(GuiIngame g) {
        return hudField("lastToolHighlight") instanceof net.minecraft.world.item.ItemStack s && !s.isEmpty() ? ItemStack.mcc$wrap(s) : null;
    }

    public static void mcc$set$highlightingItemStack(GuiIngame g, ItemStack stack) {
        hudField("lastToolHighlight", stack == null ? net.minecraft.world.item.ItemStack.EMPTY : ItemStack.mcc$toModern(stack));
    }

    public static int mcc$get$updateCounter(GuiIngame g) {
        return net.minecraft.client.Minecraft.getInstance().gui.getGuiTicks();
    }

    public static void mcc$set$updateCounter(GuiIngame g, int value) {
        hudField("tickCount", value);
    }

    public static String mcc$get$recordPlaying(GuiIngame g) {
        return hudField("overlayMessageString") instanceof net.minecraft.network.chat.Component c ? c.getString() : "";
    }

    public static void mcc$set$recordPlaying(GuiIngame g, String message) {
        hudField("overlayMessageString", message == null ? null : net.minecraft.network.chat.Component.literal(message));
    }

    public static int mcc$get$recordPlayingUpFor(GuiIngame g) {
        return hudField("overlayMessageTime") instanceof Integer n ? n : 0;
    }

    public static void mcc$set$recordPlayingUpFor(GuiIngame g, int value) {
        hudField("overlayMessageTime", value);
    }

    public static boolean mcc$get$recordIsPlaying(GuiIngame g) {
        return hudField("animateOverlayMessageColor") instanceof Boolean b && b;
    }

    public static void mcc$set$recordIsPlaying(GuiIngame g, boolean value) {
        hudField("animateOverlayMessageColor", value);
    }

    // Members125 batch 1

    /** 1.2.5 {@code GuiIngame.clearChat()}: removes every chat line. */
    public void mcc125$clearChat() {
        getChatGUI().clearChatMessages();
    }

    /** Phantom: the item renderer of the HUD ({@link #mcc$get$itemRenderer}); made when it is asked for, a dedicated server loads this class too. */
    @Deprecated
    protected static legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderItem itemRenderer;

    public static legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderItem mcc$get$itemRenderer() {
        return legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderItem.getInstance();
    }
}
