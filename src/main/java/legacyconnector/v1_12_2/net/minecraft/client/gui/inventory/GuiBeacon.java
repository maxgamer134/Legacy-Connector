package legacyconnector.v1_12_2.net.minecraft.client.gui.inventory;

import io.netty.buffer.Unpooled;
import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiButton;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderHelper;
import legacyconnector.v1_12_2.net.minecraft.client.resources.I18n;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.init.MobEffects;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerBeacon;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketCloseWindow;
import legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketCustomPayload;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBeacon;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** 1.12.2's screen of a beacon (mods open it for a beacon of their own); the game's own is announced to mods as one of these, its buttons are the modern screen's. */
public class GuiBeacon extends GuiContainer {
    private static final ResourceLocation BEACON_GUI_TEXTURES = new ResourceLocation("textures/gui/container/beacon.png");
    private final IInventory tileBeacon;
    private ConfirmButton beaconConfirmButton;
    private boolean buttonsNotDrawn;

    public GuiBeacon(InventoryPlayer playerInventory, IInventory tileBeaconIn) {
        super(new ContainerBeacon(playerInventory, tileBeaconIn));
        this.tileBeacon = tileBeaconIn;
        this.xSize = 230;
        this.ySize = 219;
    }

    /** For a stand-in of the game's own window ({@code ModernScreens1122}). After the public one: a mixin that names only {@code <init>} means the first. */
    protected GuiBeacon(ContainerBeacon view) {
        super(view);
        this.tileBeacon = view.getTileEntity();
        this.xSize = 230;
        this.ySize = 219;
    }

    @Override
    public void initGui() {
        super.initGui();
        beaconConfirmButton = new ConfirmButton(-1, guiLeft + 164, guiTop + 107);
        buttonList.add(beaconConfirmButton);
        buttonList.add(new CancelButton(-2, guiLeft + 190, guiTop + 107));
        buttonsNotDrawn = true;
        beaconConfirmButton.enabled = false;
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        int levels = tileBeacon.getField(0);
        Potion primary = Potion.getPotionById(tileBeacon.getField(1));
        Potion secondary = Potion.getPotionById(tileBeacon.getField(2));
        if (buttonsNotDrawn && levels >= 0) {
            buttonsNotDrawn = false;
            int id = 100;
            for (int tier = 0; tier <= 2; ++tier) {
                int count = TileEntityBeacon.EFFECTS_LIST[tier].length;
                int wide = count * 22 + (count - 1) * 2;
                for (int i = 0; i < count; ++i) {
                    power(id++, guiLeft + 76 + i * 24 - wide / 2, guiTop + 22 + tier * 25, TileEntityBeacon.EFFECTS_LIST[tier][i], tier, levels, primary);
                }
            }
            int count = TileEntityBeacon.EFFECTS_LIST[3].length + 1;
            int wide = count * 22 + (count - 1) * 2;
            for (int i = 0; i < count - 1; ++i) {
                power(id++, guiLeft + 167 + i * 24 - wide / 2, guiTop + 47, TileEntityBeacon.EFFECTS_LIST[3][i], 3, levels, secondary);
            }
            if (primary != null) power(id++, guiLeft + 167 + (count - 1) * 24 - wide / 2, guiTop + 47, primary, 3, levels, secondary);
        }
        beaconConfirmButton.enabled = !tileBeacon.getStackInSlot(0).isEmpty() && primary != null;
    }

    private void power(int id, int x, int y, Potion effect, int tier, int levels, Potion chosen) {
        PowerButton button = new PowerButton(id, x, y, effect, tier);
        buttonList.add(button);
        if (tier >= levels) button.enabled = false;
        else if (effect == chosen) button.setSelected(true);
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (button.id == -2) {
            close();
        } else if (button.id == -1) {
            PacketBuffer data = new PacketBuffer(Unpooled.buffer());
            data.writeInt(tileBeacon.getField(1));
            data.writeInt(tileBeacon.getField(2));
            mc.getConnection().sendPacket(new CPacketCustomPayload("MC|Beacon", data));
            close();
        } else if (button instanceof PowerButton power) {
            if (power.isSelected()) return;
            tileBeacon.setField(power.tier < 3 ? 1 : 2, Potion.getIdFromPotion(power.effect));
            buttonList.clear();
            initGui();
            updateScreen();
        }
    }

    private void close() {
        mc.getConnection().sendPacket(new CPacketCloseWindow(EntityPlayer.mcc$get$openContainer(Minecraft.mcc$get$player(mc)).windowId));
        mc.displayGuiScreen(null);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTicks);
        renderHoveredToolTip(mouseX, mouseY);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        RenderHelper.disableStandardItemLighting();
        drawCenteredString(fontRenderer, I18n.format("tile.beacon.primary"), 62, 10, 14737632);
        drawCenteredString(fontRenderer, I18n.format("tile.beacon.secondary"), 169, 10, 14737632);
        for (Object o : buttonList) {
            GuiButton button = (GuiButton) o;
            if (button.isMouseOver()) {
                button.drawButtonForegroundLayer(mouseX - guiLeft, mouseY - guiTop);
                break;
            }
        }
        RenderHelper.enableGUIStandardItemLighting();
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        RenderContext.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(BEACON_GUI_TEXTURES);
        int left = (width - xSize) / 2;
        int top = (height - ySize) / 2;
        drawTexturedModalRect(left, top, 0, 0, xSize, ySize);
        itemRender.zLevel = 100.0F;
        Item[] payments = {Items.EMERALD, Items.DIAMOND, Items.GOLD_INGOT, Items.IRON_INGOT};
        for (int i = 0; i < 4; ++i) {
            itemRender.renderItemAndEffectIntoGUI(new ItemStack(payments[i]), left + 42 + i * 22, top + 109);
        }
        itemRender.zLevel = 0.0F;
    }

    abstract static class Button extends GuiButton {
        private final ResourceLocation iconTexture;
        private final int iconX;
        private final int iconY;
        private boolean selected;

        protected Button(int id, int x, int y, ResourceLocation iconTextureIn, int iconXIn, int iconYIn) {
            super(id, x, y, 22, 22, "");
            this.iconTexture = iconTextureIn;
            this.iconX = iconXIn;
            this.iconY = iconYIn;
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY, float partialTicks) {
            if (!visible) return;
            mc.getTextureManager().bindTexture(BEACON_GUI_TEXTURES);
            RenderContext.color(1.0F, 1.0F, 1.0F, 1.0F);
            hovered = mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height;
            int u = 0;
            if (!enabled) u = width * 2;
            else if (selected) u = width;
            else if (hovered) u = width * 3;
            drawTexturedModalRect(x, y, u, 219, width, height);
            if (!BEACON_GUI_TEXTURES.equals(iconTexture)) mc.getTextureManager().bindTexture(iconTexture);
            drawTexturedModalRect(x + 2, y + 2, iconX, iconY, 18, 18);
        }

        public boolean isSelected() {
            return selected;
        }

        public void setSelected(boolean selectedIn) {
            this.selected = selectedIn;
        }
    }

    class CancelButton extends Button {
        public CancelButton(int id, int x, int y) {
            super(id, x, y, BEACON_GUI_TEXTURES, 112, 220);
        }

        @Override
        public void drawButtonForegroundLayer(int mouseX, int mouseY) {
            drawHoveringText(I18n.format("gui.cancel"), mouseX, mouseY);
        }
    }

    class ConfirmButton extends Button {
        public ConfirmButton(int id, int x, int y) {
            super(id, x, y, BEACON_GUI_TEXTURES, 90, 220);
        }

        @Override
        public void drawButtonForegroundLayer(int mouseX, int mouseY) {
            drawHoveringText(I18n.format("gui.done"), mouseX, mouseY);
        }
    }

    class PowerButton extends Button {
        private final Potion effect;
        private final int tier;
        /** The screen, under the name the field had in 1.12.2 (coremods read it). */
        final GuiBeacon field_146150_o = GuiBeacon.this;

        public PowerButton(int id, int x, int y, Potion effectIn, int tierIn) {
            super(id, x, y, INVENTORY_BACKGROUND, effectIn.getStatusIconIndex() % 8 * 18, 198 + effectIn.getStatusIconIndex() / 8 * 18);
            this.effect = effectIn;
            this.tier = tierIn;
        }

        @Override
        public void drawButtonForegroundLayer(int mouseX, int mouseY) {
            String name = I18n.format(effect.getName());
            if (tier >= 3 && effect != MobEffects.REGENERATION) name += " II";
            drawHoveringText(name, mouseX, mouseY);
        }
    }
}
