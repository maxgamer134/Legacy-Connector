package legacyconnector.v1_12_2.net.minecraft.client.gui;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;

/** The in-game HUD ({@code Minecraft.ingameGUI}) as a view over the modern one: chat, action bar and titles. */
public class GuiIngame extends Gui {
    public static final GuiIngame mcc$INSTANCE = new legacyconnector.v1_12_2.net.minecraftforge.client.GuiIngameForge(null);

    public GuiIngame(Minecraft mcIn) {
        this.overlayDebug = new GuiOverlayDebug(mcIn);
        this.overlayBoss = GuiBossOverlay.mcc$INSTANCE;
        this.overlaySubtitle = new GuiSubtitleOverlay(mcIn);
        this.persistantChatGUI = GuiNewChat.mcc$INSTANCE;
    }

    /** The parts of the HUD that are classes of their own; a mod's HUD draws them itself, or puts its own in their place. */
    protected final GuiOverlayDebug overlayDebug;
    protected final GuiBossOverlay overlayBoss;
    protected final GuiSubtitleOverlay overlaySubtitle;

    // ------------------------------------------------------------------ drawing (a mod's HUD in ingameGUI is asked by the game, see Hud1122)

    /**
     * Draws the whole HUD: the game's own, with its layers. A mod's HUD that calls this from its {@code renderGameOverlay} gets it at that point.
     * The elements below are not asked one by one from here: the modern HUD draws its layers itself.
     */
    public void renderGameOverlay(float partialTicks) {
        org.kylebeep.legacyconnector.v1_12_2.client.Hud1122.drawAll();
    }

    private static net.minecraft.client.DeltaTracker timer() {
        return net.minecraft.client.Minecraft.getInstance().getTimer();
    }

    private static void draw(String element, Object... args) {
        org.kylebeep.legacyconnector.v1_12_2.client.Hud1122.draw(element, args);
    }

    private static void drawKeepingBlend(String element, Object... args) {
        org.kylebeep.legacyconnector.v1_12_2.client.Hud1122.drawKeepingBlend(element, args);
    }

    /** The crosshair with the attack indicator below it. */
    protected void renderAttackIndicator(float partialTicks, ScaledResolution resolution) {
        drawKeepingBlend("renderCrosshair", timer());
    }

    protected void renderPotionEffects(ScaledResolution resolution) {
        draw("renderEffects", timer());
    }

    protected void renderHotbar(ScaledResolution resolution, float partialTicks) {
        draw("renderItemHotbar", timer());
    }

    /** The charge of a ridden horse's jump; {@code x} is the bar's left edge. */
    public void renderHorseJumpBar(ScaledResolution resolution, int x) {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        var ridden = player == null ? null : player.jumpableVehicle();
        if (ridden != null) {
            drawKeepingBlend("renderJumpMeter", ridden, x);
            return;
        }
        // 1.12.2 asked for no mount: a mod that draws the bar itself gets it empty, or filled by the jump power the player has
        var self = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$player(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft());
        if (self == null) return;
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getTextureManager().bindTexture(ICONS);
        int filled = (int) (self.getHorseJumpPower() * 183.0F), y = resolution.getScaledHeight() - 32 + 3;
        drawTexturedModalRect(x, y, 0, 84, 182, 5);
        if (filled > 0) drawTexturedModalRect(x, y, 0, 89, filled, 5);
    }

    /** The experience bar and the level above it. */
    public void renderExpBar(ScaledResolution resolution, int x) {
        drawKeepingBlend("renderExperienceBar", x);
        var self = net.minecraft.client.Minecraft.getInstance().player;
        if (self == null || self.experienceLevel <= 0) return;
        // the modern HUD asks for the game mode and the mount here; 1.12.2 left that to the caller
        String level = "" + self.experienceLevel;
        FontRenderer font = getFontRenderer();
        int left = (resolution.getScaledWidth() - font.getStringWidth(level)) / 2, top = resolution.getScaledHeight() - 31 - 4;
        font.drawString(level, left + 1, top, 0);
        font.drawString(level, left - 1, top, 0);
        font.drawString(level, left, top + 1, 0);
        font.drawString(level, left, top - 1, 0);
        font.drawString(level, left, top, 8453920);
    }

    /** The name of the item just selected, above the hotbar. */
    public void renderSelectedItem(ScaledResolution resolution) {
        draw("renderSelectedItemName", 0);
    }

    /** The time left of the demo; whether this is one the caller asks. */
    public void renderDemo(ScaledResolution resolution) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return;
        long time = level.getGameTime();
        String text = time >= 120500L ? legacyconnector.v1_12_2.net.minecraft.client.resources.I18n.format("demo.demoExpired")
                : legacyconnector.v1_12_2.net.minecraft.client.resources.I18n.format("demo.remainingTime",
                        legacyconnector.v1_12_2.net.minecraft.util.StringUtils.ticksToElapsedTime((int) (120500L - time)));
        FontRenderer font = getFontRenderer();
        font.drawStringWithShadow(text, resolution.getScaledWidth() - font.getStringWidth(text) - 10, 5.0F, 16777215);
    }

    protected void renderScoreboard(legacyconnector.v1_12_2.net.minecraft.scoreboard.ScoreObjective objective, ScaledResolution resolution) {
        if (objective != null) draw("displayScoreboardSidebar", objective.mcc$modern());
    }

    /** Hearts, armour, food and air. */
    protected void renderPlayerStats(ScaledResolution resolution) {
        org.kylebeep.legacyconnector.v1_12_2.client.Hud1122.drawFromTheBottom("renderPlayerHealth");
    }

    /** The hearts of the living thing being ridden. */
    protected void renderMountHealth(ScaledResolution resolution) {
        org.kylebeep.legacyconnector.v1_12_2.client.Hud1122.drawFromTheBottom("renderVehicleHealth");
    }

    private static final net.minecraft.resources.ResourceLocation PUMPKIN_BLUR = net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/misc/pumpkinblur.png");

    protected void renderPumpkinOverlay(ScaledResolution resolution) {
        drawKeepingBlend("renderTextureOverlay", PUMPKIN_BLUR, 1.0F);
    }

    /** The dark edge of the view, red near the world border. The modern game eases its brightness itself, so {@code lightLevel} is not used. */
    protected void renderVignette(float lightLevel, ScaledResolution resolution) {
        drawKeepingBlend("renderVignette", net.minecraft.client.Minecraft.getInstance().getCameraEntity());
    }

    /** The purple veil of a nether portal, {@code timeInPortal} from 0 to 1. */
    protected void renderPortal(float timeInPortal, ScaledResolution resolution) {
        drawKeepingBlend("renderPortalOverlay", timeInPortal);
    }

    /** 1.12's chat listeners by kind: the game's own are the modern HUD, so the lists hold what mods add to them (BnBGaming Lib's chat copy, #393). */
    public final java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.text.ChatType,
            java.util.List<legacyconnector.v1_12_2.net.minecraft.client.gui.chat.IChatListener>> chatListeners = mcc$listeners();

    private static java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.text.ChatType,
            java.util.List<legacyconnector.v1_12_2.net.minecraft.client.gui.chat.IChatListener>> mcc$listeners() {
        java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.text.ChatType,
                java.util.List<legacyconnector.v1_12_2.net.minecraft.client.gui.chat.IChatListener>> map = new java.util.HashMap<>();
        for (var type : legacyconnector.v1_12_2.net.minecraft.util.text.ChatType.values()) map.put(type, new java.util.ArrayList<>());
        return map;
    }

    // ------------------------------------------------------------------ 1.12 fields over the modern HUD (phantoms)

    /** Phantom: the client. */
    @Deprecated
    protected Minecraft mc;
    protected final java.util.Random rand = new java.util.Random();
    /** Phantom: HUD ticks since the world was joined. */
    @Deprecated
    protected int updateCounter;
    /** Phantom: the action bar text. */
    @Deprecated
    protected String overlayMessage;
    @Deprecated
    protected int overlayMessageTime;
    @Deprecated
    protected boolean animateOverlayMessageColor;
    /** Phantom: ticks the held item's name stays shown. */
    @Deprecated
    protected int remainingHighlightTicks;
    @Deprecated
    protected int playerHealth;
    @Deprecated
    protected int lastPlayerHealth;
    @Deprecated
    protected long lastSystemTime;
    @Deprecated
    protected long healthUpdateCounter;
    /** Phantom: the tab list. */
    @Deprecated
    protected GuiPlayerTabOverlay overlayPlayerList;

    private static Class<?> hudClass() {
        return net.minecraft.client.gui.Gui.class;
    }

    private static int intField(String name) {
        return org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getInt(hudClass(), hud(), name);
    }

    private static void setField(String name, Object value) {
        org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(hudClass(), hud(), name, value);
    }

    public static Minecraft mcc$get$mc(GuiIngame g) {
        return Minecraft.getMinecraft();
    }

    private legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderItem mcc$itemRenderer;

    /** Phantom: the HUD's item renderer; the client's when asked (1.12 made its HUD after the mods' init), unless one was put here. */
    @Deprecated
    protected legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderItem itemRenderer;

    public static legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderItem mcc$get$itemRenderer(GuiIngame g) {
        return g.mcc$itemRenderer != null ? g.mcc$itemRenderer : Minecraft.getMinecraft().getRenderItem();
    }

    public static void mcc$set$itemRenderer(GuiIngame g, legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderItem value) {
        g.mcc$itemRenderer = value;
    }

    /** Phantom: the stack whose name the HUD shows above the hotbar after a slot change. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.item.ItemStack highlightingItemStack;

    public static legacyconnector.v1_12_2.net.minecraft.item.ItemStack mcc$get$highlightingItemStack(GuiIngame g) {
        Object stack = org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.get(hudClass(), hud(), "lastToolHighlight");
        return stack instanceof net.minecraft.world.item.ItemStack s ? org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(s)
                : legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
    }

    public static void mcc$set$highlightingItemStack(GuiIngame g, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        setField("lastToolHighlight", stack == null ? net.minecraft.world.item.ItemStack.EMPTY : org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack));
    }

    public static int mcc$get$updateCounter(GuiIngame g) {
        return hud().getGuiTicks();
    }

    public static String mcc$get$overlayMessage(GuiIngame g) {
        Object c = org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.get(hudClass(), hud(), "overlayMessageString");
        return c instanceof net.minecraft.network.chat.Component comp ? comp.getString() : "";
    }

    public static void mcc$set$overlayMessage(GuiIngame g, String message) {
        setField("overlayMessageString", message == null ? null : net.minecraft.network.chat.Component.literal(message));
    }

    public static int mcc$get$overlayMessageTime(GuiIngame g) {
        return intField("overlayMessageTime");
    }

    public static void mcc$set$overlayMessageTime(GuiIngame g, int value) {
        setField("overlayMessageTime", value);
    }

    public static boolean mcc$get$animateOverlayMessageColor(GuiIngame g) {
        return org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getBoolean(hudClass(), hud(), "animateOverlayMessageColor");
    }

    public static void mcc$set$animateOverlayMessageColor(GuiIngame g, boolean value) {
        setField("animateOverlayMessageColor", value);
    }

    public static int mcc$get$remainingHighlightTicks(GuiIngame g) {
        return intField("toolHighlightTimer");
    }

    public static void mcc$set$remainingHighlightTicks(GuiIngame g, int value) {
        setField("toolHighlightTimer", value);
    }

    public static int mcc$get$playerHealth(GuiIngame g) {
        return intField("lastHealth");
    }

    public static void mcc$set$playerHealth(GuiIngame g, int value) {
        setField("lastHealth", value);
    }

    public static int mcc$get$lastPlayerHealth(GuiIngame g) {
        return intField("displayHealth");
    }

    public static void mcc$set$lastPlayerHealth(GuiIngame g, int value) {
        setField("displayHealth", value);
    }

    public static long mcc$get$lastSystemTime(GuiIngame g) {
        return org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getLong(hudClass(), hud(), "lastHealthTime");
    }

    public static void mcc$set$lastSystemTime(GuiIngame g, long value) {
        setField("lastHealthTime", value);
    }

    /** 1.12 counted the heart blink in ticks of the HUD; the modern HUD keeps the tick the blinking ends. */
    public static long mcc$get$healthUpdateCounter(GuiIngame g) {
        return org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getLong(hudClass(), hud(), "healthBlinkTime");
    }

    public static void mcc$set$healthUpdateCounter(GuiIngame g, long value) {
        setField("healthBlinkTime", value);
    }

    /** Phantom: the ticks the title is still shown. */
    @Deprecated
    protected int titlesTimer;

    public static int mcc$get$titlesTimer(GuiIngame g) {
        return intField("titleTime");
    }

    public static void mcc$set$titlesTimer(GuiIngame g, int value) {
        setField("titleTime", value);
    }

    /** Phantom: the ticks a title takes to appear. */
    @Deprecated
    protected int titleFadeIn;

    public static int mcc$get$titleFadeIn(GuiIngame g) {
        return intField("titleFadeInTime");
    }

    public static void mcc$set$titleFadeIn(GuiIngame g, int value) {
        setField("titleFadeInTime", value);
    }

    /** Phantom: the ticks a title stays. */
    @Deprecated
    protected int titleDisplayTime;

    public static int mcc$get$titleDisplayTime(GuiIngame g) {
        return intField("titleStayTime");
    }

    public static void mcc$set$titleDisplayTime(GuiIngame g, int value) {
        setField("titleStayTime", value);
    }

    /** Phantom: the ticks a title takes to go. */
    @Deprecated
    protected int titleFadeOut;

    public static int mcc$get$titleFadeOut(GuiIngame g) {
        return intField("titleFadeOutTime");
    }

    public static void mcc$set$titleFadeOut(GuiIngame g, int value) {
        setField("titleFadeOutTime", value);
    }

    /** Phantom: the title, empty while there is none. */
    @Deprecated
    protected String displayedTitle;

    public static String mcc$get$displayedTitle(GuiIngame g) {
        return mcc$titles[0].read("title");
    }

    public static void mcc$set$displayedTitle(GuiIngame g, String value) {
        setField("title", mcc$titles[0].write(value));
    }

    /** Phantom: the line below the title. */
    @Deprecated
    protected String displayedSubTitle;

    public static String mcc$get$displayedSubTitle(GuiIngame g) {
        return mcc$titles[1].read("subtitle");
    }

    public static void mcc$set$displayedSubTitle(GuiIngame g, String value) {
        setField("subtitle", mcc$titles[1].write(value));
    }

    /** A title line a mod wrote reads back as the string it wrote; one the server sent as its formatted text. */
    private static final class TitleLine {
        private String written = "";
        private net.minecraft.network.chat.Component shown;

        net.minecraft.network.chat.Component write(String value) {
            written = value;
            return shown = value == null || value.isEmpty() ? null : net.minecraft.network.chat.Component.literal(value);
        }

        String read(String field) {
            Object now = org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.get(hudClass(), hud(), field);
            return now != null && now == shown ? written : mcc$text(field);
        }
    }

    private static final TitleLine[] mcc$titles = {new TitleLine(), new TitleLine()};

    private static String mcc$text(String field) {
        Object text = org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.get(hudClass(), hud(), field);
        return text instanceof net.minecraft.network.chat.Component component ? org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.legacy(component).getFormattedText() : "";
    }

    /**
     * 1.8: whether the crosshair is shown: not under the debug screen, and to a spectator only where there is something to choose. A HUD of a
     * mod's that answers no hides the game's.
     */
    protected boolean showCrosshair() {
        return mcc$crosshairShown();
    }

    /** Whether the mod's HUD hides a crosshair the game shows. */
    public final boolean mcc$hidesCrosshair() {
        return mcc$crosshairShown() && !showCrosshair();
    }

    private static boolean mcc$crosshairShown() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gameMode == null) return true;
        if (mc.getDebugOverlay().showDebugScreen() && !mc.player.isReducedDebugInfo() && !mc.options.reducedDebugInfo().get()) return false;
        if (mc.gameMode.getPlayerMode() != net.minecraft.world.level.GameType.SPECTATOR) return true;
        if (mc.crosshairPickEntity != null) return true;
        return mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                && mc.level.getBlockEntity(hit.getBlockPos()) instanceof net.minecraft.world.Container;
    }

    public static GuiPlayerTabOverlay mcc$get$overlayPlayerList(GuiIngame g) {
        return GuiPlayerTabOverlay.mcc$INSTANCE;
    }

    public GuiPlayerTabOverlay getTabList() {
        return GuiPlayerTabOverlay.mcc$INSTANCE;
    }

    /** An incoming message the game shows itself: only the listeners mods added still have to hear of it. */
    public void mcc$heard(legacyconnector.v1_12_2.net.minecraft.util.text.ChatType kind, legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent message) {
        mcc$hearing = true;
        try {
            for (var listener : new java.util.ArrayList<>(chatListeners.get(kind))) listener.say(kind, message);
        } finally {
            mcc$hearing = false;
        }
    }

    /** While mods' listeners hear a message the game shows itself: the game's own listeners, also as a mod's super class, show it no second time. */
    public static boolean mcc$hearing;

    public boolean mcc$hasListeners() {
        for (var list : chatListeners.values()) if (!list.isEmpty()) return true;
        return false;
    }

    /** A chat message of the given kind: game info goes to the action bar, the rest to the chat. */
    public void addChatMessage(legacyconnector.v1_12_2.net.minecraft.util.text.ChatType chatTypeIn, legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent message) {
        if (message == null || hud() == null) return; // a mod chatting during init (before the HUD exists)
        var kind = chatTypeIn == null ? legacyconnector.v1_12_2.net.minecraft.util.text.ChatType.CHAT : chatTypeIn;
        boolean shown = false;
        for (var listener : new java.util.ArrayList<>(chatListeners.get(kind))) {
            listener.say(kind, message);
            // a mod's HUD that listed the game's own listener, as 1.12's constructor did: the message is shown by it
            shown |= listener instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.chat.NormalChatListener
                    || listener instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.chat.OverlayChatListener;
        }
        if (shown) return;
        if (chatTypeIn == legacyconnector.v1_12_2.net.minecraft.util.text.ChatType.GAME_INFO) hud().setOverlayMessage(message.mcc$modern(), false);
        else hud().getChat().addMessage(message.mcc$modern());
    }

    private static net.minecraft.client.gui.Gui hud() {
        return net.minecraft.client.Minecraft.getInstance().gui;
    }

    /** The chat (1.12's field name, misspelled as there). Mods put one of their own here, which the game then uses (see Chat1122). */
    protected GuiNewChat persistantChatGUI;

    public GuiNewChat getChatGUI() {
        return persistantChatGUI;
    }

    public int getUpdateCounter() {
        return hud().getGuiTicks();
    }

    public FontRenderer getFontRenderer() {
        return FontRenderer.mcc$INSTANCE;
    }

    /** The action bar text ({@code animateColor}: the jukebox's rainbow). */
    public void setOverlayMessage(String message, boolean animateColor) {
        hud().setOverlayMessage(net.minecraft.network.chat.Component.literal(message), animateColor);
    }

    public void setOverlayMessage(legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent component, boolean animateColor) {
        if (component != null) hud().setOverlayMessage(component.mcc$modern(), animateColor);
    }

    public void setRecordPlayingMessage(String recordName) {
        hud().setNowPlaying(net.minecraft.network.chat.Component.literal(recordName));
    }

    public void displayTitle(String title, String subTitle, int timeFadeIn, int displayTime, int timeFadeOut) {
        var h = hud();
        if (title == null && subTitle == null && timeFadeIn < 0 && displayTime < 0 && timeFadeOut < 0) {
            h.clear();
            return;
        }
        // one thing a call, as in 1.12.2: the title, else the subtitle, else the times
        if (title != null) h.setTitle(title.isEmpty() ? net.minecraft.network.chat.Component.empty() : mcc$titles[0].write(title));
        else if (subTitle != null) h.setSubtitle(subTitle.isEmpty() ? net.minecraft.network.chat.Component.empty() : mcc$titles[1].write(subTitle));
        else h.setTimes(timeFadeIn, displayTime, timeFadeOut);
    }

    /** The boss bars (area R2b). */
    public GuiBossOverlay getBossOverlay() {
        return overlayBoss;
    }

    // ------------------------------------------------------------------ vignette and spectator hotbar (runtime list, client)

    /** Phantom: the vignette's eased brightness (the modern HUD's). */
    @Deprecated
    public float prevVignetteBrightness;

    public static float mcc$get$prevVignetteBrightness(GuiIngame g) {
        return hud().vignetteBrightness;
    }

    public static void mcc$set$prevVignetteBrightness(GuiIngame g, float value) {
        hud().vignetteBrightness = value;
    }

    private GuiSpectator mcc$spectatorGui;

    /** Phantom: the spectator hotbar (a view of the modern HUD's). */
    @Deprecated
    protected GuiSpectator spectatorGui;

    public static GuiSpectator mcc$get$spectatorGui(GuiIngame g) {
        return g.getSpectatorGui();
    }

    public static void mcc$set$spectatorGui(GuiIngame g, GuiSpectator value) {
        g.mcc$spectatorGui = value;
    }

    public GuiSpectator getSpectatorGui() {
        if (mcc$spectatorGui == null) mcc$spectatorGui = new GuiSpectator(Minecraft.getMinecraft());
        return mcc$spectatorGui;
    }
}
