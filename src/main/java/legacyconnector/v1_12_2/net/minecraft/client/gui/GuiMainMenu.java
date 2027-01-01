package legacyconnector.v1_12_2.net.minecraft.client.gui;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.DynamicTexture;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;

/**
 * The title screen. Displaying it shows the modern title screen; the title screen opening is announced to mods as this class in
 * {@code GuiOpenEvent} (main menu replacements check for it). Mods' subclasses are legacy screens of their own: their {@code super.drawScreen()} draws
 * all of 1.12.2's title, the panorama with its blur, the logo, the splash, the version lines and the buttons.
 */
public class GuiMainMenu extends GuiScreen {
    private static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger();
    /** The panorama's six pictures. Mods put their own here, also for the game's title screen, which takes them from here (see TitlePictures). */
    public static ResourceLocation[] TITLE_PANORAMA_PATHS = {
        new ResourceLocation("textures/gui/title/background/panorama_0.png"), new ResourceLocation("textures/gui/title/background/panorama_1.png"),
        new ResourceLocation("textures/gui/title/background/panorama_2.png"), new ResourceLocation("textures/gui/title/background/panorama_3.png"),
        new ResourceLocation("textures/gui/title/background/panorama_4.png"), new ResourceLocation("textures/gui/title/background/panorama_5.png")};

    static {
        org.kylebeep.legacyconnector.client.TitlePictures.from(() -> org.kylebeep.legacyconnector.client.TitlePictures.named(TITLE_PANORAMA_PATHS,
                legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager::mcc$modern));
    }

    private static final ResourceLocation field_194400_H = new ResourceLocation("textures/gui/title/edition.png");
    /** Chooses the rare "Minceraft" logo. */
    private final float minceraftRoll = new java.util.Random().nextFloat();
    /** The panorama is copied into this one to be blurred. */
    private DynamicTexture viewportTexture;
    private ResourceLocation backgroundTexture;
    private int widthCopyright;
    private int widthCopyrightRest;
    /** A frame has turned the panorama since the last tick. */
    private boolean mcc$turned;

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
        if (!mcc$isModern()) {
            if (viewportTexture == null) mcc$viewport();
            this.widthCopyright = this.fontRenderer.getStringWidth("Copyright Mojang AB. Do not distribute!");
            this.widthCopyrightRest = this.width - this.widthCopyright - 2;
        }
        var today = java.util.Calendar.getInstance();
        int month = today.get(java.util.Calendar.MONTH) + 1, day = today.get(java.util.Calendar.DAY_OF_MONTH);
        if (month == 12 && day == 24) this.splashText = "Merry X-mas!";
        else if (month == 1 && day == 1) this.splashText = "Happy new year!";
        else if (month == 10 && day == 31) this.splashText = "OOoooOOOoooo! Spooky!";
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

    /** The six pictures around the eye, 120 degrees wide: 64 times a little beside each other, each fainter than the one before. */
    private void drawPanorama(int mouseX, int mouseY, float partialTicks) {
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        GlStateManager.matrixMode(5889);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        legacyconnector.v1_12_2.org.lwjgl.util.glu.Project.gluPerspective(120.0F, 1.0F, 0.05F, 10.0F);
        GlStateManager.matrixMode(5888);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
        GlStateManager.rotate(90.0F, 0.0F, 0.0F, 1.0F);
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.disableCull();
        GlStateManager.depthMask(false);
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        for (int pass = 0; pass < 64; pass++) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(((float) (pass % 8) / 8.0F - 0.5F) / 64.0F, ((float) (pass / 8) / 8.0F - 0.5F) / 64.0F, 0.0F);
            GlStateManager.rotate(MathHelper.sin(panoramaTimer / 400.0F) * 25.0F + 20.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.rotate(-panoramaTimer * 0.1F, 0.0F, 1.0F, 0.0F);
            for (int side = 0; side < 6; side++) {
                GlStateManager.pushMatrix();
                if (side == 1) GlStateManager.rotate(90.0F, 0.0F, 1.0F, 0.0F);
                if (side == 2) GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
                if (side == 3) GlStateManager.rotate(-90.0F, 0.0F, 1.0F, 0.0F);
                if (side == 4) GlStateManager.rotate(90.0F, 1.0F, 0.0F, 0.0F);
                if (side == 5) GlStateManager.rotate(-90.0F, 1.0F, 0.0F, 0.0F);
                this.mc.getTextureManager().bindTexture(TITLE_PANORAMA_PATHS[side]);
                buffer.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
                int alpha = 255 / (pass + 1);
                buffer.pos(-1.0D, -1.0D, 1.0D).tex(0.0D, 0.0D).color(255, 255, 255, alpha).endVertex();
                buffer.pos(1.0D, -1.0D, 1.0D).tex(1.0D, 0.0D).color(255, 255, 255, alpha).endVertex();
                buffer.pos(1.0D, 1.0D, 1.0D).tex(1.0D, 1.0D).color(255, 255, 255, alpha).endVertex();
                buffer.pos(-1.0D, 1.0D, 1.0D).tex(0.0D, 1.0D).color(255, 255, 255, alpha).endVertex();
                tessellator.draw();
                GlStateManager.popMatrix();
            }
            GlStateManager.popMatrix();
            GlStateManager.colorMask(true, true, true, false);
        }
        buffer.setTranslation(0.0D, 0.0D, 0.0D);
        GlStateManager.colorMask(true, true, true, true);
        GlStateManager.matrixMode(5889);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(5888);
        GlStateManager.popMatrix();
        GlStateManager.depthMask(true);
        GlStateManager.enableCull();
        GlStateManager.enableDepth();
    }

    /** What was drawn so far goes into the texture, and that three times over the picture, each a pixel further. */
    private void rotateAndBlurSkybox() {
        this.mc.getTextureManager().bindTexture(backgroundTexture);
        GlStateManager.glTexParameteri(3553, 10241, 9729);
        GlStateManager.glTexParameteri(3553, 10240, 9729);
        GlStateManager.glCopyTexSubImage2D(3553, 0, 0, 0, 0, 0, 256, 256);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.colorMask(true, true, true, false);
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
        GlStateManager.disableAlpha();
        for (int i = 0; i < 3; i++) {
            float alpha = 1.0F / (i + 1), off = (i - 1) / 256.0F;
            buffer.pos(this.width, this.height, this.zLevel).tex(off, 1.0D).color(1.0F, 1.0F, 1.0F, alpha).endVertex();
            buffer.pos(this.width, 0.0D, this.zLevel).tex(1.0F + off, 1.0D).color(1.0F, 1.0F, 1.0F, alpha).endVertex();
            buffer.pos(0.0D, 0.0D, this.zLevel).tex(1.0F + off, 0.0D).color(1.0F, 1.0F, 1.0F, alpha).endVertex();
            buffer.pos(0.0D, this.height, this.zLevel).tex(off, 0.0D).color(1.0F, 1.0F, 1.0F, alpha).endVertex();
        }
        tessellator.draw();
        GlStateManager.enableAlpha();
        GlStateManager.colorMask(true, true, true, true);
    }

    /** The panorama is drawn 256 pixels wide, blurred seven times there and stretched over the screen. */
    private void renderSkybox(int mouseX, int mouseY, float partialTicks) {
        if (viewportTexture == null) mcc$viewport(); // a menu that left out super.initGui()
        this.mc.getFramebuffer().unbindFramebuffer();
        GlStateManager.viewport(0, 0, 256, 256);
        drawPanorama(mouseX, mouseY, partialTicks);
        for (int i = 0; i < 7; i++) rotateAndBlurSkybox();
        this.mc.getFramebuffer().bindFramebuffer(true);
        GlStateManager.viewport(0, 0, Minecraft.mcc$get$displayWidth(this.mc), Minecraft.mcc$get$displayHeight(this.mc));
        float scale = 120.0F / Math.max(this.width, this.height);
        float u = this.height * scale / 256.0F, v = this.width * scale / 256.0F;
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
        buffer.pos(0.0D, this.height, this.zLevel).tex(0.5F - u, 0.5F + v).color(1.0F, 1.0F, 1.0F, 1.0F).endVertex();
        buffer.pos(this.width, this.height, this.zLevel).tex(0.5F - u, 0.5F - v).color(1.0F, 1.0F, 1.0F, 1.0F).endVertex();
        buffer.pos(this.width, 0.0D, this.zLevel).tex(0.5F + u, 0.5F - v).color(1.0F, 1.0F, 1.0F, 1.0F).endVertex();
        buffer.pos(0.0D, 0.0D, this.zLevel).tex(0.5F + u, 0.5F + v).color(1.0F, 1.0F, 1.0F, 1.0F).endVertex();
        tessellator.draw();
    }

    /** One texture for a menu, also when the window changes its size: 1.12.2 left the one before behind each time. */
    private void mcc$viewport() {
        viewportTexture = new DynamicTexture(256, 256);
        backgroundTexture = this.mc.getTextureManager().getDynamicTextureLocation("background", viewportTexture);
    }

    /** All of the title for a mod's own title screen that calls super. The game's title screen draws itself. */
    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (mcc$isModern()) {
            super.drawScreen(mouseX, mouseY, partialTicks);
            return;
        }
        this.panoramaTimer += partialTicks;
        this.mcc$turned = true;
        GlStateManager.disableAlpha();
        if (org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.gui() != null) renderSkybox(mouseX, mouseY, partialTicks);
        GlStateManager.enableAlpha();
        int left = this.width / 2 - 137;
        this.drawGradientRect(0, 0, this.width, this.height, -2130706433, 16777215);
        this.drawGradientRect(0, 0, this.width, this.height, 0, Integer.MIN_VALUE);
        this.mc.getTextureManager().bindTexture(MINECRAFT_TITLE_TEXTURES);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        if (this.minceraftRoll < 1.0E-4) {
            this.drawTexturedModalRect(left, 30, 0, 0, 99, 44);
            this.drawTexturedModalRect(left + 99, 30, 129, 0, 27, 44);
            this.drawTexturedModalRect(left + 99 + 26, 30, 126, 0, 3, 44);
            this.drawTexturedModalRect(left + 99 + 26 + 3, 30, 99, 0, 26, 44);
        } else {
            this.drawTexturedModalRect(left, 30, 0, 0, 155, 44);
        }
        this.drawTexturedModalRect(left + 155, 30, 0, 45, 155, 44);
        this.mc.getTextureManager().bindTexture(field_194400_H);
        drawModalRectWithCustomSizedTexture(left + 88, 67, 0.0F, 0.0F, 98, 14, 128.0F, 16.0F);
        this.splashText = legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient.renderMainMenu(this, this.fontRenderer, this.width, this.height, this.splashText);
        GlStateManager.pushMatrix();
        GlStateManager.translate(this.width / 2 + 90, 70.0F, 0.0F);
        GlStateManager.rotate(-20.0F, 0.0F, 0.0F, 1.0F);
        float size = 1.8F - MathHelper.abs(MathHelper.sin((float) (Minecraft.getSystemTime() % 1000L) / 1000.0F * ((float) Math.PI * 2.0F)) * 0.1F);
        size = size * 100.0F / (this.fontRenderer.getStringWidth(this.splashText) + 32);
        GlStateManager.scale(size, size, size);
        this.drawCenteredString(this.fontRenderer, this.splashText, 0, -8, -256);
        GlStateManager.popMatrix();
        var brandings = com.google.common.collect.Lists.reverse(legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLCommonHandler.instance().getBrandings(true));
        for (int i = 0; i < brandings.size(); i++) {
            String brand = brandings.get(i);
            if (brand != null && !brand.isEmpty()) this.drawString(this.fontRenderer, brand, 2, this.height - (10 + i * (this.fontRenderer.FONT_HEIGHT + 1)), 16777215);
        }
        this.drawString(this.fontRenderer, "Copyright Mojang AB. Do not distribute!", this.widthCopyrightRest, this.height - 10, -1);
        if (mouseX > this.widthCopyrightRest && mouseX < this.widthCopyrightRest + this.widthCopyright && mouseY > this.height - 10 && mouseY < this.height
                && legacyconnector.v1_12_2.org.lwjgl.input.Mouse.isInsideWindow())
            drawRect(this.widthCopyrightRest, this.height - 1, this.widthCopyrightRest + this.widthCopyright, this.height, -1);
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (modUpdateNotification != null) modUpdateNotification.drawScreen(mouseX, mouseY, partialTicks);
    }

    /** A click on the copyright line shows the credits. */
    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws java.io.IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (!mcc$isModern() && mouseX > this.widthCopyrightRest && mouseX < this.widthCopyrightRest + this.widthCopyright && mouseY > this.height - 10 && mouseY < this.height)
            this.mc.displayGuiScreen(new GuiWinGame(false, com.google.common.util.concurrent.Runnables.doNothing()));
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    /** 1.12 adds the frame's part of a tick in drawScreen, older versions 1 here: the same speed, and a subclass that draws its own title has this one. */
    @Override
    public void updateScreen() {
        super.updateScreen();
        if (!mcc$turned) panoramaTimer += 1.0F;
        mcc$turned = false;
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
