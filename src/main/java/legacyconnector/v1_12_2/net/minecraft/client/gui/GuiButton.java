package legacyconnector.v1_12_2.net.minecraft.client.gui;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.client.gui.components.WidgetSprites;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** 1.12.2 button. The face is the modern button sprite, nine-sliced to any size; the label and hover colours are 1.12's. */
public class GuiButton extends Gui {
    protected static final ResourceLocation BUTTON_TEXTURES = new ResourceLocation("textures/gui/widgets.png");
    private static final WidgetSprites SPRITES = new WidgetSprites(net.minecraft.resources.ResourceLocation.withDefaultNamespace("widget/button"),
            net.minecraft.resources.ResourceLocation.withDefaultNamespace("widget/button_disabled"),
            net.minecraft.resources.ResourceLocation.withDefaultNamespace("widget/button_highlighted"));

    public int width;
    public int height;
    public int x;
    public int y;
    public String displayString;
    public int id;
    public boolean enabled = true;
    public boolean visible = true;
    protected boolean hovered;
    public int packedFGColour;

    public GuiButton(int buttonId, int x, int y, String buttonText) {
        this(buttonId, x, y, 200, 20, buttonText);
    }

    public GuiButton(int buttonId, int x, int y, int widthIn, int heightIn, String buttonText) {
        this.id = buttonId;
        this.x = x;
        this.y = y;
        this.width = widthIn;
        this.height = heightIn;
        this.displayString = buttonText;
    }

    /** The button face for a hover state (0 disabled, 1 normal, 2 highlighted). */
    public static void mcc$drawBackground(int hoverState, int x, int y, int width, int height) {
        var gui = RenderContext.gui();
        if (gui != null) gui.blitSprite(SPRITES.get(hoverState != 0, hoverState == 2), x, y, width, height);
    }

    private static final ClassValue<Boolean> OWN_RECT = legacyconnector.v1_7_10.net.minecraft.client.gui.Gui.mcc$overrides(Gui.class,
            "drawTexturedModalRect", int.class, int.class, int.class, int.class, int.class, int.class);

    /**
     * The button's face. 1.12.2 drew it from widgets.png and left that bound, white and blending: a slider draws its handle from it in
     * {@link #mouseDragged}. {@code halves}: the face was two rectangles of the sheet, drawn through the button's own method.
     */
    protected final void mcc$drawFace(Minecraft mc, int hoverState, boolean halves) {
        (mc == null ? Minecraft.getMinecraft() : mc).getTextureManager().bindTexture(BUTTON_TEXTURES);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        if (halves && (height == 20 && width <= 200 && width % 2 == 0 || OWN_RECT.get(getClass()))) {
            drawTexturedModalRect(x, y, 0, 46 + hoverState * 20, width / 2, height);
            drawTexturedModalRect(x + width / 2, y, 200 - width / 2, 46 + hoverState * 20, width / 2, height);
        } else {
            // the two halves of the sheet's 200x20 button do not make one of another size: today's does
            mcc$drawBackground(hoverState, x, y, width, height);
            (mc == null ? Minecraft.getMinecraft() : mc).getTextureManager().bindTexture(BUTTON_TEXTURES);
        }
    }

    protected int getHoverState(boolean mouseOver) {
        return !enabled ? 0 : mouseOver ? 2 : 1;
    }

    public void drawButton(Minecraft mc, int mouseX, int mouseY, float partialTicks) {
        if (!visible) return;
        hovered = mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height;
        mcc$drawFace(mc, getHoverState(hovered), true);
        mouseDragged(mc, mouseX, mouseY);
        int color = packedFGColour != 0 ? packedFGColour : !enabled ? 10526880 : hovered ? 16777120 : 14737632;
        drawCenteredString(mc == null || mc.fontRenderer == null ? FontRenderer.mcc$INSTANCE : mc.fontRenderer, displayString, x + width / 2, y + (height - 8) / 2, color);
    }

    protected void mouseDragged(Minecraft mc, int mouseX, int mouseY) {
    }

    public void mouseReleased(int mouseX, int mouseY) {
    }

    public boolean mousePressed(Minecraft mc, int mouseX, int mouseY) {
        return enabled && visible && mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height;
    }

    public boolean isMouseOver() {
        return hovered;
    }

    public void drawButtonForegroundLayer(int mouseX, int mouseY) {
    }

    public void playPressSound(legacyconnector.v1_12_2.net.minecraft.client.audio.SoundHandler soundHandler) {
        net.minecraft.client.Minecraft.getInstance().getSoundManager().play(
                net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    public int getButtonWidth() {
        return width;
    }

    public void setWidth(int width) {
        this.width = width;
    }
}
