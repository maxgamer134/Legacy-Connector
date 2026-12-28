package testentries;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.network.chat.Component;

/** A mod's list (outside the layer's packages) whose override of the 1.21.1 rows method stands for the bridge of a 1.16 {@code renderList} override. */
public class OwnRowsList1165 extends ObjectSelectionList<OwnRowsList1165.Row> {
    public int ownRows;
    public int rowWidthAsked;

    public OwnRowsList1165() {
        super(null, 200, 100, 0, 20);
    }

    @Override
    protected void renderListItems(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        ownRows++;
    }

    @Override
    public int getRowWidth() {
        rowWidthAsked++;
        return 180;
    }

    public static final class Row extends ObjectSelectionList.Entry<Row> {
        @Override
        public Component getNarration() {
            return Component.empty();
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean hovered, float partialTick) {}
    }
}
