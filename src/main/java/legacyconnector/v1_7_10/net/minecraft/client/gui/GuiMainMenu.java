package legacyconnector.v1_7_10.net.minecraft.client.gui;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.DynamicTexture;
import legacyconnector.v1_7_10.net.minecraft.client.resources.I18n;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;

/**
 * 1.7.10 title screen. The real title screen is the modern one, and mods that replace it (Custom Main Menu) see this in the
 * GuiOpenEvent and swap it for a screen of their own. Mods whose menu EXTENDS it (The Betweenlands' {@code GuiBLMainMenu}) call
 * {@code super.initGui()} / {@code super.drawScreen()} and expect vanilla's buttons, so it has them, each opening the shim screen
 * that shows the modern one (see ClientGui). Some pick them by their place in {@code buttonList} (Lockdown), so all seven of Forge
 * 1.7.10 are there in its order: singleplayer, multiplayer, Realms, mods, options, quit, language. Such a menu's {@code super.drawScreen()} draws all of
 * 1.7.10's title: the panorama with its blur, the logo, the splash, the version lines and the buttons.
 */
public class GuiMainMenu extends GuiScreen {
    private static final java.util.Random rand = new java.util.Random();
    /** Chooses the rare "Minceraft" logo. */
    private float updateCounter = rand.nextFloat();
    /** The yellow line beside the logo: one of the game's. */
    private String splashText = mcc$splash();
    /** Ticks the panorama has turned. */
    private int panoramaTimer;
    /** The panorama is copied into this one to be blurred. */
    private DynamicTexture viewportTexture;
    private ResourceLocation field_110351_G;
    /** The panorama's six pictures. Mods put their own here, also for the game's title screen, which takes them from here (see TitlePictures). */
    private static ResourceLocation[] titlePanoramaPaths = {
        new ResourceLocation("textures/gui/title/background/panorama_0.png"), new ResourceLocation("textures/gui/title/background/panorama_1.png"),
        new ResourceLocation("textures/gui/title/background/panorama_2.png"), new ResourceLocation("textures/gui/title/background/panorama_3.png"),
        new ResourceLocation("textures/gui/title/background/panorama_4.png"), new ResourceLocation("textures/gui/title/background/panorama_5.png")};

    static {
        org.kylebeep.legacyconnector.client.TitlePictures.from(() -> org.kylebeep.legacyconnector.client.TitlePictures.named(titlePanoramaPaths,
                org.kylebeep.legacyconnector.v1_7_10.client.TextureLocations::modern));
    }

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
        GL11.glDisable(3008);
        if (org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.gui() != null) renderSkybox(mouseX, mouseY, partialTicks);
        GL11.glEnable(3008);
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
        java.util.List<String> brandings = new java.util.ArrayList<>(legacyconnector.v1_7_10.cpw.mods.fml.common.FMLCommonHandler.instance().getBrandings(true));
        java.util.Collections.reverse(brandings);
        for (int i = 0; i < brandings.size(); i++) {
            String brand = brandings.get(i);
            if (brand != null && !brand.isEmpty()) drawString(fontRendererObj, brand, 2, height - (10 + i * (fontRendererObj.FONT_HEIGHT + 1)), 16777215);
        }
        legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.renderMainMenu(this, fontRendererObj, width, height);
        String copyright = "Copyright Mojang AB. Do not distribute!";
        drawString(fontRendererObj, copyright, width - fontRendererObj.getStringWidth(copyright) - 2, height - 10, -1);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    /** The six pictures around the eye, 120 degrees wide: 64 times a little beside each other, each fainter than the one before. */
    private void drawPanorama(int mouseX, int mouseY, float partialTicks) {
        Tessellator tessellator = Tessellator.mcc$get$instance();
        GL11.glMatrixMode(5889);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        legacyconnector.v1_7_10.org.lwjgl.util.glu.Project.gluPerspective(120.0F, 1.0F, 0.05F, 10.0F);
        GL11.glMatrixMode(5888);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glRotatef(180.0F, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(90.0F, 0.0F, 0.0F, 1.0F);
        GL11.glEnable(3042);
        GL11.glDisable(3008);
        GL11.glDisable(2884);
        GL11.glDepthMask(false);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        for (int pass = 0; pass < 64; pass++) {
            GL11.glPushMatrix();
            GL11.glTranslatef(((float) (pass % 8) / 8.0F - 0.5F) / 64.0F, ((float) (pass / 8) / 8.0F - 0.5F) / 64.0F, 0.0F);
            GL11.glRotatef(MathHelper.sin((panoramaTimer + partialTicks) / 400.0F) * 25.0F + 20.0F, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(-(panoramaTimer + partialTicks) * 0.1F, 0.0F, 1.0F, 0.0F);
            for (int side = 0; side < 6; side++) {
                GL11.glPushMatrix();
                if (side == 1) GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
                if (side == 2) GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
                if (side == 3) GL11.glRotatef(-90.0F, 0.0F, 1.0F, 0.0F);
                if (side == 4) GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
                if (side == 5) GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
                mc.getTextureManager().bindTexture(titlePanoramaPaths[side]);
                tessellator.startDrawingQuads();
                tessellator.setColorRGBA_I(16777215, 255 / (pass + 1));
                tessellator.addVertexWithUV(-1.0D, -1.0D, 1.0D, 0.0D, 0.0D);
                tessellator.addVertexWithUV(1.0D, -1.0D, 1.0D, 1.0D, 0.0D);
                tessellator.addVertexWithUV(1.0D, 1.0D, 1.0D, 1.0D, 1.0D);
                tessellator.addVertexWithUV(-1.0D, 1.0D, 1.0D, 0.0D, 1.0D);
                tessellator.draw();
                GL11.glPopMatrix();
            }
            GL11.glPopMatrix();
            GL11.glColorMask(true, true, true, false);
        }
        tessellator.setTranslation(0.0D, 0.0D, 0.0D);
        GL11.glColorMask(true, true, true, true);
        GL11.glMatrixMode(5889);
        GL11.glPopMatrix();
        GL11.glMatrixMode(5888);
        GL11.glPopMatrix();
        GL11.glDepthMask(true);
        GL11.glEnable(2884);
        GL11.glEnable(2929);
    }

    /** What was drawn so far goes into the texture, and that three times over the picture, each a pixel further. */
    private void rotateAndBlurSkybox(float partialTicks) {
        mc.getTextureManager().bindTexture(field_110351_G);
        GL11.glTexParameteri(3553, 10241, 9729);
        GL11.glTexParameteri(3553, 10240, 9729);
        GL11.glCopyTexSubImage2D(3553, 0, 0, 0, 0, 0, 256, 256);
        GL11.glEnable(3042);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        GL11.glColorMask(true, true, true, false);
        Tessellator tessellator = Tessellator.mcc$get$instance();
        tessellator.startDrawingQuads();
        GL11.glDisable(3008);
        for (int i = 0; i < 3; i++) {
            tessellator.setColorRGBA_F(1.0F, 1.0F, 1.0F, 1.0F / (i + 1));
            float off = (i - 1) / 256.0F;
            tessellator.addVertexWithUV(width, height, zLevel, off, 1.0D);
            tessellator.addVertexWithUV(width, 0.0D, zLevel, 1.0F + off, 1.0D);
            tessellator.addVertexWithUV(0.0D, 0.0D, zLevel, 1.0F + off, 0.0D);
            tessellator.addVertexWithUV(0.0D, height, zLevel, off, 0.0D);
        }
        tessellator.draw();
        GL11.glEnable(3008);
        GL11.glColorMask(true, true, true, true);
    }

    /** The panorama is drawn 256 pixels wide, blurred seven times there and stretched over the screen. */
    private void renderSkybox(int mouseX, int mouseY, float partialTicks) {
        if (viewportTexture == null) mcc$viewport(); // a menu that left out super.initGui()
        mc.getFramebuffer().unbindFramebuffer();
        GL11.glViewport(0, 0, 256, 256);
        drawPanorama(mouseX, mouseY, partialTicks);
        for (int i = 0; i < 7; i++) rotateAndBlurSkybox(partialTicks);
        mc.getFramebuffer().bindFramebuffer(true);
        GL11.glViewport(0, 0, Minecraft.mcc$get$displayWidth(mc), Minecraft.mcc$get$displayHeight(mc));
        Tessellator tessellator = Tessellator.mcc$get$instance();
        tessellator.startDrawingQuads();
        float scale = width > height ? 120.0F / width : 120.0F / height;
        float u = height * scale / 256.0F, v = width * scale / 256.0F;
        tessellator.setColorRGBA_F(1.0F, 1.0F, 1.0F, 1.0F);
        tessellator.addVertexWithUV(0.0D, height, zLevel, 0.5F - u, 0.5F + v);
        tessellator.addVertexWithUV(width, height, zLevel, 0.5F - u, 0.5F - v);
        tessellator.addVertexWithUV(width, 0.0D, zLevel, 0.5F + u, 0.5F - v);
        tessellator.addVertexWithUV(0.0D, 0.0D, zLevel, 0.5F + u, 0.5F + v);
        tessellator.draw();
    }

    /** One texture for a menu, also when the window changes its size: 1.7.10 left the one before behind each time. */
    private void mcc$viewport() {
        viewportTexture = new DynamicTexture(256, 256);
        field_110351_G = mc.getTextureManager().getDynamicTextureLocation("background", viewportTexture);
    }

    @Override
    public void initGui() {
        if (viewportTexture == null && !(this instanceof org.kylebeep.legacyconnector.v1_7_10.client.ModernViews1710.View)) mcc$viewport();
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
    private static final ResourceLocation minecraftTitleTextures = new ResourceLocation("textures/gui/title/minecraft.png");
}
