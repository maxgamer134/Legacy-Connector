package legacyconnector.v1_12_2.net.minecraft.client.gui;

import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/**
 * The title screen. Displaying it shows the modern title screen; the title screen opening is announced to mods as this class in
 * {@code GuiOpenEvent} (main menu replacements check for it). Mods' subclasses are legacy screens of their own.
 */
public class GuiMainMenu extends GuiScreen {
    private static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger();
    public static final ResourceLocation[] TITLE_PANORAMA_PATHS = {
        new ResourceLocation("textures/gui/title/background/panorama_0.png"), new ResourceLocation("textures/gui/title/background/panorama_1.png"),
        new ResourceLocation("textures/gui/title/background/panorama_2.png"), new ResourceLocation("textures/gui/title/background/panorama_3.png"),
        new ResourceLocation("textures/gui/title/background/panorama_4.png"), new ResourceLocation("textures/gui/title/background/panorama_5.png")};

    public static final ResourceLocation MINECRAFT_TITLE_TEXTURES = new ResourceLocation("textures/gui/title/minecraft.png");
    /** The yellow splash line (one of the game's splashes). */
    protected String splashText = mcc$splash();
    /** How far the panorama has turned, in ticks. The title screen's own is the modern one's (see {@link #mcc$panoramaTicks}). */
    private float panoramaTimer;
    /** Forge's "Mods" button, and its update dot. On the stand-in of the modern title screen the button is the modern one's mirror. */
    private GuiButton modButton;
    private legacyconnector.v1_12_2.net.minecraftforge.client.gui.NotificationModUpdateScreen modUpdateNotification;

    public GuiMainMenu() {
    }

    private static String mcc$splash() {
        try {
            var splash = net.minecraft.client.Minecraft.getInstance().getSplashManager().getSplash();
            Object text = splash == null ? null
                    : org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.get(net.minecraft.client.gui.components.SplashRenderer.class, splash, "splash");
            return text instanceof String s ? s : "missingno";
        } catch (RuntimeException | LinkageError e) {
            return "missingno";
        }
    }

    /**
     * The 1.12 title screen's buttons, for the subclasses that draw their own title screen and call {@code super.initGui()} for the
     * buttons; the modern title screen has them itself. Some pick them by their place in {@code buttonList}, so all seven of Forge
     * 1.12.2 are there in its order: singleplayer, multiplayer, Realms, mods, options, quit, language.
     */
    @Override
    public void initGui() {
        int j = this.height / 4 + 48;
        this.buttonList.add(new GuiButton(1, this.width / 2 - 100, j, legacyconnector.v1_12_2.net.minecraft.client.resources.I18n.format("menu.singleplayer")));
        this.buttonList.add(new GuiButton(2, this.width / 2 - 100, j + 24, legacyconnector.v1_12_2.net.minecraft.client.resources.I18n.format("menu.multiplayer")));
        this.buttonList.add(new GuiButton(14, this.width / 2 + 2, j + 48, 98, 20, legacyconnector.v1_12_2.net.minecraft.client.resources.I18n.format("menu.online")));
        this.modButton = new GuiButton(6, this.width / 2 - 100, j + 48, 98, 20, legacyconnector.v1_12_2.net.minecraft.client.resources.I18n.format("fml.menu.mods"));
        this.buttonList.add(this.modButton);
        this.buttonList.add(new GuiButton(0, this.width / 2 - 100, j + 72 + 12, 98, 20, legacyconnector.v1_12_2.net.minecraft.client.resources.I18n.format("menu.options")));
        this.buttonList.add(new GuiButton(4, this.width / 2 + 2, j + 72 + 12, 98, 20, legacyconnector.v1_12_2.net.minecraft.client.resources.I18n.format("menu.quit")));
        this.buttonList.add(new GuiButtonLanguage(5, this.width / 2 - 124, j + 72 + 12));
        this.modUpdateNotification = legacyconnector.v1_12_2.net.minecraftforge.client.gui.NotificationModUpdateScreen.init(this, this.modButton);
    }

    @Override
    protected void actionPerformed(GuiButton button) throws java.io.IOException {
        switch (button.id) {
            case 0 -> this.mc.displayGuiScreen(new GuiOptions(this, legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$gameSettings(this.mc)));
            case 5 -> this.mc.displayGuiScreen(new GuiLanguage(this, legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$gameSettings(this.mc), this.mc.getLanguageManager()));
            case 1 -> this.mc.displayGuiScreen(new GuiWorldSelection(this));
            case 2 -> this.mc.displayGuiScreen(new GuiMultiplayer(this));
            case 4 -> this.mc.shutdown();
            case 6 -> this.mc.displayGuiScreen(new legacyconnector.v1_12_2.net.minecraftforge.fml.client.GuiModList(this));
            case 14 -> org.kylebeep.legacyconnector.core.RealmsMenu.open();
            default -> { }
        }
    }

    /** A mod's own title screen that calls super: the buttons, then the dot of a mod with an update. The logo and panorama are the mod's to draw. */
    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (modUpdateNotification != null && !mcc$isModern()) modUpdateNotification.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    /** 1.12 added the frame's part of a tick in drawScreen, older versions 1 here: the same speed, and subclasses may leave out either. */
    @Override
    public void updateScreen() {
        super.updateScreen();
        panoramaTimer += 1.0F;
    }

    /**
     * {@code panoramaTimer}, whole ticks up to 1.11.2: mods hand it to a screen of their own and back, so the panorama goes on turning where it
     * was. For the title screen itself it is the angle of the game's panorama, which turns 0.1 degrees per tick as it always did.
     */
    public static int mcc$panoramaTicks(GuiMainMenu menu) {
        return (int) (menu.mcc$isModern() ? org.kylebeep.legacyconnector.v1_12_2.client.TitlePanorama1122.ticks() : menu.panoramaTimer);
    }

    public static void mcc$setPanoramaTicks(GuiMainMenu menu, int ticks) {
        menu.panoramaTimer = ticks;
        if (menu.mcc$isModern()) org.kylebeep.legacyconnector.v1_12_2.client.TitlePanorama1122.setTicks(ticks);
    }

    /** The modern title screen's "Mods" button as handlers see it; the modern screen draws its update dot itself. */
    public void mcc$modButton(GuiButton button) {
        this.modButton = button;
    }

    /** The game's title screen stands for this one (a mod's subclass draws its own). */
    private boolean mcc$isModern() {
        return getClass() == GuiMainMenu.class || this instanceof org.kylebeep.legacyconnector.v1_12_2.client.ScreenEvents1122.Modern;
    }
}
