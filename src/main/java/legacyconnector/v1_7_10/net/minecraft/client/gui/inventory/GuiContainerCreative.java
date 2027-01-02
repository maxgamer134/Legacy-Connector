package legacyconnector.v1_7_10.net.minecraft.client.gui.inventory;

/**
 * 1.7.10's creative inventory. The modern game shows its own creative screen; this class carries the 1.7.10 members mods use
 * or find by reflection (Fisk's Heroes switches tabs and reads the scroll position).
 */
public class GuiContainerCreative extends legacyconnector.v1_7_10.net.minecraft.client.renderer.InventoryEffectRenderer {
    private static int selectedTabIndex = legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabBlock.getTabIndex();
    private float currentScroll;

    public GuiContainerCreative(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        super(player == null ? null : legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.mcc$get$inventoryContainer(player));
    }

    /** 1.7.10's name for the class of {@code inventorySlots} and of the open container while the creative inventory shows (it is nested here). */
    public static class ContainerCreative extends legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.ContainerCreative {
        public ContainerCreative(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
            super(player);
        }

        protected ContainerCreative() {
        }
    }

    public int func_147056_g() {
        return selectedTabIndex;
    }

    /** The game's own screen shows this tab. */
    public static void mcc$shown(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs tab) {
        selectedTabIndex = tab.getTabIndex();
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
    }

    private void setCurrentCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs tab) {
        if (tab == null) return;
        selectedTabIndex = tab.getTabIndex();
        mcc$select(tab);
    }

    /** The game's own screen behind this view shows the tab, listed again. */
    protected void mcc$select(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs tab) {
    }

    /** The scroll position of the game's own screen, for mods that read the private field. */
    protected final void mcc$setScroll(float scroll) {
        currentScroll = scroll;
    }
}
