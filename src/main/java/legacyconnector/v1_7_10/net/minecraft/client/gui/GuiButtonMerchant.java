package legacyconnector.v1_7_10.net.minecraft.client.gui;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * The arrow buttons of the trading screen that step through a trader's offers (mods with traders of their own put two of them on their screens): 12 x 19, without text.
 * 1.7.10 cut them from its trading sheet, which the modern game drew anew without them, so the arrows are the modern recipe book's page buttons (the same width, two
 * pixels less high); there is no picture of a disabled one, it is drawn darkened as the old sheet's was.
 * Public here, package-private in 1.7.10: a mod's class in the same package reaches it either way.
 */
public class GuiButtonMerchant extends GuiButton {
    /** True for the arrow to the right (the next offer). */
    private final boolean mirrored;

    public GuiButtonMerchant(int id, int x, int y, boolean mirrored) {
        super(id, x, y, 12, 19, "");
        this.mirrored = mirrored;
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY) {
        if (!visible) return;
        RenderContext.color(1.0F, 1.0F, 1.0F, 1.0F);
        boolean over = mouseX >= xPosition && mouseY >= yPosition && mouseX < xPosition + width && mouseY < yPosition + height;
        var gui = RenderContext.gui();
        if (gui == null) return;
        String arrow = "recipe_book/page_" + (mirrored ? "forward" : "backward") + (enabled && over ? "_highlighted" : "");
        if (!enabled) gui.setColor(0.35F, 0.35F, 0.35F, 1.0F);
        gui.blitSprite(Identifier.withDefaultNamespace(arrow), xPosition, yPosition + 1, 12, 17);
        if (!enabled) gui.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
