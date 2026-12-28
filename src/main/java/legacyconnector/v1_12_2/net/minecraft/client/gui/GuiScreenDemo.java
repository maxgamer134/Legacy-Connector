package legacyconnector.v1_12_2.net.minecraft.client.gui;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.resources.I18n;
import legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings;
import legacyconnector.v1_12_2.net.minecraft.client.settings.KeyBinding;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/** What the demo version tells a new player: the keys, how long the demo lasts, and where to buy the game. */
public class GuiScreenDemo extends GuiScreen {
    private static final ResourceLocation DEMO_BACKGROUND_LOCATION = new ResourceLocation("textures/gui/demo_background.png");
    private static final int WIDTH = 248, HEIGHT = 166;
    private static final int DARK = 0x1F1F1F, GREY = 0x4F4F4F;

    @Override
    public void initGui() {
        buttonList.clear();
        int y = height / 2 + 46;
        buttonList.add(new GuiButton(1, width / 2 - 116, y, 114, 20, I18n.format("demo.help.buy")));
        buttonList.add(new GuiButton(2, width / 2 + 2, y, 114, 20, I18n.format("demo.help.later")));
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 1) {
            button.enabled = false;
            net.minecraft.util.Util.getPlatform().openUri("http://www.minecraft.net/store?source=demo");
        } else if (button.id == 2) {
            mc.displayGuiScreen(null);
            mc.setIngameFocus();
        }
    }

    @Override
    public void drawDefaultBackground() {
        super.drawDefaultBackground();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(DEMO_BACKGROUND_LOCATION);
        drawTexturedModalRect((width - WIDTH) / 2, (height - HEIGHT) / 2, 0, 0, WIDTH, HEIGHT);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int x = (width - WIDTH) / 2 + 10;
        int y = (height - HEIGHT) / 2 + 8;
        GameSettings settings = Minecraft.mcc$get$gameSettings(mc);
        fontRenderer.drawString(I18n.format("demo.help.title"), x, y, DARK);
        fontRenderer.drawString(I18n.format("demo.help.movementShort", key(settings.keyBindForward), key(settings.keyBindLeft), key(settings.keyBindBack),
                key(settings.keyBindRight)), x, y + 12, GREY);
        fontRenderer.drawString(I18n.format("demo.help.movementMouse"), x, y + 24, GREY);
        fontRenderer.drawString(I18n.format("demo.help.jump", key(settings.keyBindJump)), x, y + 36, GREY);
        fontRenderer.drawString(I18n.format("demo.help.inventory", key(settings.keyBindInventory)), x, y + 48, GREY);
        fontRenderer.drawSplitString(I18n.format("demo.help.fullWrapped"), x, y + 80, 218, DARK);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private static String key(KeyBinding binding) {
        return GameSettings.getKeyDisplayString(binding.getKeyCode());
    }
}
