package legacyconnector.v1_7_10.net.minecraft.client.gui;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.resources.I18n;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;

/**
 * 1.7.10 title screen. The real title screen is the modern one, and mods that replace it (Custom Main Menu) see this in the
 * GuiOpenEvent and swap it for a screen of their own. Mods whose menu EXTENDS it (The Betweenlands' {@code GuiBLMainMenu}) call
 * {@code super.initGui()} / {@code super.drawScreen()} and expect vanilla's buttons, so it has them, each opening the shim screen
 * that shows the modern one (see ClientGui). Some pick them by their place in {@code buttonList} (Lockdown), so all seven of Forge
 * 1.7.10 are there in its order: singleplayer, multiplayer, Realms, mods, options, quit, language. Such a menu's {@code super.drawScreen()} draws all of
 * 1.7.10's title: the panorama (without the blur), the logo, the splash, the version lines and the buttons.
 */
public class GuiMainMenu extends GuiScreen {
    private static final java.util.Random rand = new java.util.Random();
    /** Chooses the rare "Minceraft" logo. */
    private float updateCounter = rand.nextFloat();
    /** The yellow line beside the logo: one of the game's. */
    private String splashText = mcc$splash();
    /** Ticks the panorama has turned. */
    private int panoramaTimer;

    private static String mcc$splash() {
        try {
            var splash = net.minecraft.client.Minecraft.getInstance().getSplashManager().getSplash();
            var text = org.kylebeep.legacyconnector.util.Declared.openField(net.minecraft.client.gui.components.SplashRenderer.class, "splash");
            return splash != null && text != null && text.get(splash) instanceof String s ? s : "missingno";
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return "missingno"; // 1.7.10's own word for a list that could not be read
        }
    }

    @Override
    public void updateScreen() {
        panoramaTimer++;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    protected void keyTyped(char c, int keyCode) {
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (this instanceof org.kylebeep.legacyconnector.v1_7_10.client.ModernViews1710.View) {
            super.drawScreen(mouseX, mouseY, partialTicks); // the game's title screen draws itself
            return;
        }
        var gui = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.gui();
        if (gui != null) org.kylebeep.legacyconnector.v1_7_10.client.TitlePanorama1710.draw(gui, panoramaTimer + partialTicks);
        drawGradientRect(0, 0, width, height, -2130706433, 16777215);
        drawGradientRect(0, 0, width, height, 0, Integer.MIN_VALUE);
        int left = width / 2 - 137;
        mc.getTextureManager().bindTexture(minecraftTitleTextures);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (updateCounter < 1.0E-4) {
            drawTexturedModalRect(left, 30, 0, 0, 99, 44);
            drawTexturedModalRect(left + 99, 30, 129, 0, 27, 44);
            drawTexturedModalRect(left + 99 + 26, 30, 126, 0, 3, 44);
            drawTexturedModalRect(left + 99 + 26 + 3, 30, 99, 0, 26, 44);
        } else {
            drawTexturedModalRect(left, 30, 0, 0, 155, 44);
        }
        drawTexturedModalRect(left + 155, 30, 0, 45, 155, 44);
        GL11.glPushMatrix();
        GL11.glTranslatef(width / 2 + 90, 70.0F, 0.0F);
        GL11.glRotatef(-20.0F, 0.0F, 0.0F, 1.0F);
        float size = 1.8F - Math.abs((float) Math.sin((float) (Minecraft.getSystemTime() % 1000L) / 1000.0F * (float) Math.PI * 2.0F) * 0.1F);
        size = size * 100.0F / (fontRendererObj.getStringWidth(splashText) + 32);
        GL11.glScalef(size, size, size);
        drawCenteredString(fontRendererObj, splashText, 0, -8, -256);
        GL11.glPopMatrix();
        legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.renderMainMenu(this, fontRendererObj, width, height); // with the version lines
        String copyright = "Copyright Mojang AB. Do not distribute!";
        drawString(fontRendererObj, copyright, width - fontRendererObj.getStringWidth(copyright) - 2, height - 10, -1);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public void initGui() {
        var today = java.util.Calendar.getInstance();
        int month = today.get(java.util.Calendar.MONTH) + 1, day = today.get(java.util.Calendar.DAY_OF_MONTH);
        if (month == 11 && day == 9) splashText = "Happy birthday, ez!";
        else if (month == 6 && day == 1) splashText = "Happy birthday, Notch!";
        else if (month == 12 && day == 24) splashText = "Merry X-mas!";
        else if (month == 1 && day == 1) splashText = "Happy new year!";
        else if (month == 10 && day == 31) splashText = "OOoooOOOoooo! Spooky!";
        int y = this.height / 4 + 48;
        this.buttonList.add(new GuiButton(1, this.width / 2 - 100, y, I18n.format("menu.singleplayer")));
        this.buttonList.add(new GuiButton(2, this.width / 2 - 100, y + 24, I18n.format("menu.multiplayer")));
        this.buttonList.add(new GuiButton(14, this.width / 2 - 100, y + 48, 98, 20, I18n.format("menu.online")));
        this.buttonList.add(new GuiButton(6, this.width / 2 + 2, y + 48, 98, 20, "Mods"));
        this.buttonList.add(new GuiButton(0, this.width / 2 - 100, y + 72 + 12, 98, 20, I18n.format("menu.options")));
        this.buttonList.add(new GuiButton(4, this.width / 2 + 2, y + 72 + 12, 98, 20, I18n.format("menu.quit")));
        this.buttonList.add(new GuiButtonLanguage(5, this.width / 2 - 124, y + 72 + 12));
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        Minecraft mc = this.mc != null ? this.mc : Minecraft.getMinecraft();
        switch (button.id) {
            case 0 -> mc.displayGuiScreen(new GuiOptions(this, Minecraft.mcc$get$gameSettings(mc)));
            case 1 -> mc.displayGuiScreen(new GuiSelectWorld(this));
            case 2 -> mc.displayGuiScreen(new GuiMultiplayer(this));
            case 4 -> mc.shutdown();
            case 6 -> mc.displayGuiScreen(new legacyconnector.v1_7_10.cpw.mods.fml.client.GuiModList(this));
            case 14 -> org.kylebeep.legacyconnector.core.RealmsMenu.open();
            case 5 -> mc.displayGuiScreen(new GuiLanguage(this, Minecraft.mcc$get$gameSettings(mc), mc.getLanguageManager()));
            default -> { }
        }
    }

    private static final org.apache.logging.log4j.Logger logger = org.apache.logging.log4j.LogManager.getLogger();
    private static final legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation minecraftTitleTextures = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("textures/gui/title/minecraft.png");
}
