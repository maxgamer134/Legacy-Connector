package legacyconnector.v1_7_10.cpw.mods.fml.client;

import java.util.ArrayList;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Loader;
import legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer;
import legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;

/** The list on the left of FML's mod list; mods' own mod lists move it and change its {@code mods} by reflection. */
public class GuiSlotModList extends GuiScrollingList {
    private GuiModList parent;
    private ArrayList<ModContainer> mods;

    public GuiSlotModList(GuiModList parent, ArrayList<ModContainer> mods, int listWidth) {
        super(parent.getMinecraftInstance(), listWidth, parent.height, 32, parent.height - 88 + 4, 10, 35);
        this.parent = parent;
        this.mods = mods;
    }

    @Override
    protected int getSize() {
        return mods.size();
    }

    @Override
    protected void elementClicked(int index, boolean doubleClick) {
        parent.selectModIndex(index);
    }

    @Override
    protected boolean isSelected(int index) {
        return parent.modIndexSelected(index);
    }

    @Override
    protected void drawBackground() {
        parent.drawDefaultBackground();
    }

    @Override
    protected int getContentHeight() {
        return getSize() * 35 + 1;
    }

    @Override
    protected void drawSlot(int index, int right, int top, int height, Tessellator tessellator) {
        ModContainer mod = mods.get(index);
        FontRenderer font = parent.getFontRenderer();
        boolean disabled = Loader.instance().getModState(mod) == LoaderState.ModState.DISABLED;
        font.drawString(font.trimStringToWidth(mod.getName(), listWidth - 10), left + 3, top + 2, disabled ? 0xFF2222 : 0xFFFFFF);
        font.drawString(font.trimStringToWidth(mod.getDisplayVersion(), listWidth - 10), left + 3, top + 12, disabled ? 0xFF2222 : 0xCCCCCC);
        var metadata = mod.getMetadata();
        String third = disabled ? "DISABLED" : metadata == null ? "Metadata not found" : metadata.getChildModCountString();
        font.drawString(font.trimStringToWidth(third, listWidth - 10), left + 3, top + 22, disabled ? 0xFF2222 : 0xCCCCCC);
    }
}
