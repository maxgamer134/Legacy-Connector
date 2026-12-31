package legacyconnector.v1_7_10.net.minecraft.client.gui;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderHelper;
import legacyconnector.v1_7_10.net.minecraft.client.resources.I18n;
import legacyconnector.v1_7_10.net.minecraft.entity.IMerchant;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerMerchant;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.network.play.client.C17PacketCustomPayload;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipe;
import legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.kylebeep.legacyconnector.v1_7_10.gui.ModernContainers1710;

/**
 * 1.7.10's trading screen: one trade at a time, an arrow button on each side. The game's own is announced to mods as one of these, with
 * {@link #getMerchant} its trader; a mod's subclass opened in its place trades through the menu the server opened.
 */
public class GuiMerchant extends GuiContainer {
    private static final ResourceLocation field_147038_v = new ResourceLocation("textures/gui/container/villager.png");
    private IMerchant field_147037_w;
    private MerchantButton field_147043_x;
    private MerchantButton field_147042_y;
    private int field_147041_z;
    private String field_147040_A;

    public GuiMerchant(InventoryPlayer inventory, IMerchant merchant, World world, String name) {
        super(mcc$container(inventory, merchant, world));
        this.field_147037_w = merchant;
        this.field_147040_A = name != null && name.length() >= 1 ? name : I18n.format("entity.Villager.name");
    }

    /** For a stand-in of the game's own window ({@code ModernViews1710}). After the public one: a mixin that names only {@code <init>} means the first. */
    protected GuiMerchant(ContainerMerchant view, String name) {
        super(view);
        this.field_147037_w = view.mcc$merchant();
        this.field_147040_A = name;
    }

    /** The open trading menu when the game's own is open, else a container of the merchant's. */
    private static Container mcc$container(InventoryPlayer inventory, IMerchant merchant, World world) {
        var game = net.minecraft.client.Minecraft.getInstance();
        if (game != null && game.player != null && game.player.containerMenu instanceof net.minecraft.world.inventory.MerchantMenu open) return ModernContainers1710.of(open);
        return new ContainerMerchant(inventory, merchant, world);
    }

    private MerchantRecipeList mcc$recipes() {
        return field_147037_w == null ? null : field_147037_w.getRecipes(Minecraft.mcc$get$thePlayer(mc));
    }

    /** The trade shown, or null. */
    private MerchantRecipe mcc$shown() {
        MerchantRecipeList list = mcc$recipes();
        return list == null || field_147041_z < 0 || field_147041_z >= list.size() ? null : (MerchantRecipe) list.get(field_147041_z);
    }

    @Override
    public void initGui() {
        super.initGui();
        int left = (width - xSize) / 2, top = (height - ySize) / 2;
        buttonList.add(field_147043_x = new MerchantButton(1, left + 120 + 27, top + 24 - 1, true));
        buttonList.add(field_147042_y = new MerchantButton(2, left + 36 - 19, top + 24 - 1, false));
        field_147043_x.enabled = false;
        field_147042_y.enabled = false;
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        fontRendererObj.drawString(field_147040_A, xSize / 2 - fontRendererObj.getStringWidth(field_147040_A) / 2, 6, 4210752);
        fontRendererObj.drawString(I18n.format("container.inventory"), 8, ySize - 96 + 2, 4210752);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        MerchantRecipeList list = mcc$recipes();
        if (list == null || field_147043_x == null) return;
        field_147043_x.enabled = field_147041_z < list.size() - 1;
        field_147042_y.enabled = field_147041_z > 0;
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button == null || button != field_147043_x && button != field_147042_y) return;
        field_147041_z += button == field_147043_x ? 1 : -1;
        if (inventorySlots instanceof ContainerMerchant own) own.setCurrentRecipeIndex(field_147041_z);
        var player = Minecraft.mcc$get$thePlayer(mc);
        if (player != null && player.sendQueue != null) {
            player.sendQueue.addToSendQueue(new C17PacketCustomPayload("MC|TrSel", java.nio.ByteBuffer.allocate(4).putInt(field_147041_z).array()));
        }
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        RenderContext.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(field_147038_v);
        drawTexturedModalRect((width - xSize) / 2, (height - ySize) / 2, 0, 0, xSize, ySize);
        MerchantRecipe recipe = mcc$shown();
        if (recipe != null && recipe.isRecipeDisabled()) {
            mc.getTextureManager().bindTexture(field_147038_v);
            drawTexturedModalRect(guiLeft + 83, guiTop + 21, 212, 0, 28, 21);
            drawTexturedModalRect(guiLeft + 83, guiTop + 51, 212, 0, 28, 21);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);
        MerchantRecipe recipe = mcc$shown();
        if (recipe == null) return;
        int left = (width - xSize) / 2, top = (height - ySize) / 2;
        ItemStack[] stacks = {recipe.getItemToBuy(), recipe.getSecondItemToBuy(), recipe.getItemToSell()};
        int[] at = {36, 62, 120};
        RenderHelper.enableGUIStandardItemLighting();
        itemRender.zLevel = 100.0F;
        for (int i = 0; i < 3; i++) {
            if (stacks[i] == null) continue;
            itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stacks[i], left + at[i], top + 24);
            itemRender.renderItemOverlayIntoGUI(fontRendererObj, mc.getTextureManager(), stacks[i], left + at[i], top + 24);
        }
        itemRender.zLevel = 0.0F;
        RenderContext.setLighting(false);
        for (int i = 0; i < 3; i++) {
            if (stacks[i] != null && isPointInRegion(at[i], 24, 16, 16, mouseX, mouseY)) {
                renderToolTip(stacks[i], mouseX, mouseY);
                break;
            }
        }
        RenderHelper.enableStandardItemLighting();
    }

    /** The trader. */
    public IMerchant getMerchant() {
        return field_147037_w;
    }

    /** An arrow button: a row of the sheet per direction, a column each for the plain, the pointed at and the used up one. */
    static class MerchantButton extends GuiButton {
        private final boolean field_146157_o;

        public MerchantButton(int id, int x, int y, boolean next) {
            super(id, x, y, 12, 19, "");
            this.field_146157_o = next;
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY) {
            if (!visible) return;
            mc.getTextureManager().bindTexture(field_147038_v);
            RenderContext.color(1.0F, 1.0F, 1.0F, 1.0F);
            boolean over = mouseX >= xPosition && mouseY >= yPosition && mouseX < xPosition + width && mouseY < yPosition + height;
            drawTexturedModalRect(xPosition, yPosition, 176 + (!enabled ? width * 2 : over ? width : 0), field_146157_o ? 0 : height, width, height);
        }
    }
}
