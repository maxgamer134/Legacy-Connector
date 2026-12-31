package legacyconnector.v1_7_10.codechicken.nei;

import java.util.HashMap;
import legacyconnector.v1_7_10.codechicken.nei.api.LayoutStyle;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.compat.nei.NeiBridge;

/**
 * NEI's layout of the overlay on the GUI. The recipe viewer lays out its own; what is here are the controls mods talk to: the item panel and the
 * search field stand for the viewer's.
 */
public class LayoutManager {
    private static final LayoutManager INSTANCE = new LayoutManager();
    private static Widget inputFocused;

    public static ItemPanel itemPanel = new ItemPanel();
    public static BookmarkPanel bookmarkPanel = new BookmarkPanel();
    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            var panel = itemPanel;
            if (panel != null) panel.draggedStack = null;
            if (bookmarkPanel != null) bookmarkPanel.draggedStack = null;
        });
    }
    /** NEI 1.0.5 declares it as {@link TextField}, later builds as the class it is. */
    public static SearchField searchField = new SearchField("search");
    public static ItemQuantityField quantity = new ItemQuantityField("quantity");
    public static HashMap<Integer, LayoutStyle> layoutStyles = new HashMap<>();

    static {
        layoutStyles.put(0, new ViewerStyle());
        quantity.setText(Integer.toString(NEIClientConfig.getItemQuantity()));
    }

    /** The style there always is (NEI's own drew its buttons and panels): the recipe viewer has laid out and drawn everything already. */
    private static final class ViewerStyle extends LayoutStyle {
        @Override
        public void init() {
        }

        @Override
        public void reset() {
        }

        @Override
        public void layout(GuiContainer gui, VisiblityData visiblity) {
        }

        @Override
        public String getName() {
            return "minecraft";
        }

        @Override
        public void drawButton(Button button, int mousex, int mousey) {
        }

        @Override
        public void drawSubsetTag(String text, int x, int y, int w, int h, int state, boolean mouseover) {
        }
    }

    public static LayoutManager instance() {
        return INSTANCE;
    }

    /** The item of the viewer's list at the position. */
    public ItemStack getStackUnderMouse(GuiContainer gui, int mousex, int mousey) {
        if (NEIClientConfig.isHidden() || !NEIClientConfig.isEnabled() || itemPanel == null) return null;
        var slot = itemPanel.getSlotMouseOver(mousex, mousey);
        return slot == null ? null : slot.item;
    }

    public static boolean isHidden() {
        return NEIClientConfig.isHidden();
    }

    /** The style of that id, the first one when there is none. */
    public static LayoutStyle getLayoutStyle(int id) {
        LayoutStyle style = layoutStyles.get(id);
        return style == null ? layoutStyles.get(0) : style;
    }

    public static LayoutStyle getLayoutStyle() {
        return getLayoutStyle(NEIClientConfig.getLayoutStyle());
    }

    /** An icon of a texture, or a part of NEI's own icon sheet. */
    public static void drawIcon(int x, int y, Image image) {
        var icon = image instanceof legacyconnector.v1_7_10.codechicken.nei.drawable.DrawableResource resource ? resource : null;
        if (icon == null) legacyconnector.v1_7_10.codechicken.lib.gui.GuiDraw.changeTexture("nei:textures/nei_sprites.png");
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(1, 1, 1, 1);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(3042);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glBlendFunc(770, 771);
        if (icon == null) legacyconnector.v1_7_10.codechicken.lib.gui.GuiDraw.drawTexturedModalRect(x, y, image.x, image.y, image.width, image.height);
        else icon.draw(x, y);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(3042);
    }

    /** The control that has the keyboard: one a mod focused, or the search field while the player types in the recipe viewer's. */
    public static Widget getInputFocused() {
        if (inputFocused != null) return inputFocused;
        var viewer = NeiBridge.viewer;
        return viewer != null && viewer.searchFocused() ? searchField : null;
    }

    /** The recipe viewer's own field keeps the keyboard when it has it: the viewers give no way to take it. */
    public static void setInputFocused(Widget widget) {
        if (inputFocused != null) inputFocused.loseFocus();
        inputFocused = widget;
        if (widget != null) widget.gainFocus();
    }
}
