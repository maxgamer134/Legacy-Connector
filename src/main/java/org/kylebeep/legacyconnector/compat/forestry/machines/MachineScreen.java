package org.kylebeep.legacyconnector.compat.forestry.machines;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;

/** The windows of the three machines. The engine's and the generator's pictures are still in Forestry CE; the rain tank's is this mod's. */
final class MachineScreen extends GuiContainer {
    private static final int TANK_Y = 17, TANK_WIDTH = 16, TANK_HEIGHT = 58, SOCKET_X = 30, SOCKET_Y = 40;

    private final MachineTile machine;
    private final ResourceLocation picture;
    private final OwnerTab owner;

    MachineScreen(MachineContainer container) {
        super(container);
        machine = container.machine;
        picture = new ResourceLocation(machine instanceof RainTankTile ? "legacyconnector:textures/gui/forestry_raintank.png"
                : machine instanceof GeneratorTile ? "forestry:textures/gui/generator.png" : "forestry:textures/gui/electricalengine.png");
        owner = new OwnerTab(this, machine.access);
    }

    int sizeX() {
        return xSize;
    }

    void bind(ResourceLocation what) {
        mc.getTextureManager().bindTexture(what);
    }

    /** The bound picture as a whole. */
    void drawPicture(int x, int y, int size) {
        drawModalRectWithCustomSizedTexture(x, y, 0, 0, size, size, size, size);
    }

    private boolean isOwners() {
        return machine.access.isOwner(Minecraft.mcc$get$thePlayer(mc).getGameProfile());
    }

    /** Whether the owner's tab is under the place on the screen. */
    boolean overTab(int x, int y, int w, int h) {
        int left = x - guiLeft - xSize, top = y - guiTop;
        return owner.holds(left, top) || owner.holds(left + w, top) || owner.holds(left, top + h) || owner.holds(left + w, top + h);
    }

    private int tankX() {
        return machine instanceof RainTankTile ? 53 : 49;
    }

    private void picture() {
        GL11.glColor4f(1, 1, 1, 1);
        mc.getTextureManager().bindTexture(picture);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        window();
        owner.draw(fontRendererObj, guiLeft + xSize, guiTop, isOwners());
    }

    private void window() {
        picture();
        drawTexturedModalRect(guiLeft, guiTop, 0, 0, xSize, ySize);
        if (machine instanceof ElectricalEngineTile engine) {
            int percent = engine.charge(100), high = engine.charge(46);
            int step = percent < 5 ? 0 : percent < 30 ? 1 : percent < 60 ? 2 : percent < 90 ? 3 : 4;
            drawTexturedModalRect(guiLeft + 74, guiTop + 25 + 46 - high, 176 + step * 4, 46 - high, 4, high);
            if (engine.board() != null) itemRender.renderItemIntoGUI(fontRendererObj, mc.getTextureManager(), engine.board(), guiLeft + SOCKET_X, guiTop + SOCKET_Y);
            return;
        }
        if (machine instanceof GeneratorTile generator) {
            int wide = generator.charge(49);
            if (wide > 0) drawTexturedModalRect(guiLeft + 108, guiTop + 38, 176, 91, wide, 18);
        } else if (machine instanceof RainTankTile rain) {
            int left = rain.progress(24);
            if (left > 0) drawTexturedModalRect(guiLeft + 80, guiTop + 39, 176, 74, 24 - left, 16);
        }
        tank(((TankTile) machine).tank.getFluid(), ((TankTile) machine).tank.getCapacity());
    }

    private boolean overSocket(int mouseX, int mouseY) {
        int x = mouseX - guiLeft, y = mouseY - guiTop;
        return machine instanceof ElectricalEngineTile && x >= SOCKET_X && x < SOCKET_X + 16 && y >= SOCKET_Y && y < SOCKET_Y + 16;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        if (overSocket(mouseX, mouseY) && Minecraft.mcc$get$thePlayer(mc).inventory.getItemStack() != null) mc.playerController.sendEnchantPacket(inventorySlots.windowId, MachineContainer.SOCKET);
        if (button == 0 && overTab(mouseX, mouseY, 0, 0) && owner.click(mouseY - guiTop, isOwners())) mc.playerController.sendEnchantPacket(inventorySlots.windowId, MachineContainer.LOCK);
    }

    private void tank(FluidStack fluid, int capacity) {
        int x = guiLeft + tankX(), y = guiTop + TANK_Y;
        IIcon icon = fluid == null || fluid.amount <= 0 ? null : fluid.getFluid().getIcon(fluid);
        if (icon != null) {
            int high = Math.min(TANK_HEIGHT, (int) ((long) fluid.amount * TANK_HEIGHT / capacity));
            mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
            int color = fluid.getFluid().getColor(fluid);
            GL11.glColor4f((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, 1);
            for (int done = 0; done < high; done += 16) {
                int part = Math.min(16, high - done);
                drawTexturedModelRectFromIcon(x, y + TANK_HEIGHT - done - part, icon, TANK_WIDTH, part);
            }
        }
        picture();
        drawTexturedModalRect(x, y, 176, 0, TANK_WIDTH, 60);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        String title = StatCollector.translateToLocal(machine.title());
        fontRendererObj.drawString(title, (xSize - fontRendererObj.getStringWidth(title)) / 2, 6, 0x404040);
        List<String> lines = new ArrayList<>();
        int x = mouseX - guiLeft, y = mouseY - guiTop;
        if (machine instanceof TankTile tank && x >= tankX() && x < tankX() + TANK_WIDTH && y >= TANK_Y && y < TANK_Y + TANK_HEIGHT) {
            FluidStack fluid = tank.tank.getFluid();
            if (fluid != null) lines.add(fluid.getLocalizedName());
            lines.add((fluid == null ? 0 : fluid.amount) + " / " + tank.tank.getCapacity() + " mB");
        } else if (overSocket(mouseX, mouseY)) {
            ItemStack board = ((ElectricalEngineTile) machine).board();
            if (board == null) {
                lines.add(StatCollector.translateToLocal("for.gui.emptysocket"));
            } else {
                for (Object line : board.getTooltip(Minecraft.mcc$get$thePlayer(mc), false)) lines.add((String) line);
                lines.add(EnumChatFormatting.ITALIC + StatCollector.translateToLocal("for.gui.socket.remove"));
            }
        } else if (machine instanceof ElectricalEngineTile engine && x >= 68 && x < 106 && y >= 19 && y < 76 && !(x >= 84 && x < 100 && y >= 53 && y < 69)) {
            lines.add(StatCollector.translateToLocal("for.gui.energy"));
            lines.add(StatCollector.translateToLocal("for.gui.currentOutput") + ": " + engine.core.output + " RF/t");
            lines.add(StatCollector.translateToLocal("for.gui.stored") + ": " + engine.core.energy.getEnergyStored() + " RF");
            lines.add(StatCollector.translateToLocal("for.gui.heat") + ": " + (engine.core.heat / 10 + 20) + " °C");
        }
        if (overTab(mouseX, mouseY, 0, 0)) lines.add(owner.tooltip());
        if (!lines.isEmpty()) drawHoveringText(lines, x, y, fontRendererObj);
    }
}
