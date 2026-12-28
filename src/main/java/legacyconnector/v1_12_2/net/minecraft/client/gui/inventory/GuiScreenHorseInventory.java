package legacyconnector.v1_12_2.net.minecraft.client.gui.inventory;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.AbstractChestHorse;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.AbstractHorse;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityLlama;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerHorseInventory;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.kylebeep.legacyconnector.v1_12_2.gui.ModernContainer1122;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * 1.12.2's horse screen: saddle, armour or carpet, the bags of a chested one, and the horse itself. While the server has the game's horse menu open
 * its slots are that menu's (mods replace the game's screen with a subclass of this one); else they are 1.12.2's own container over the inventories
 * given. The game's own horse screen is announced to mods as one of these.
 */
public class GuiScreenHorseInventory extends GuiContainer {
    private static final ResourceLocation HORSE_GUI_TEXTURES = new ResourceLocation("textures/gui/container/horse.png");
    private final IInventory playerInventory;
    private final IInventory horseInventory;
    private final AbstractHorse horseEntity;
    private float mousePosx;
    private float mousePosY;

    public GuiScreenHorseInventory(IInventory playerInv, IInventory horseInv, AbstractHorse horse) {
        super(mcc$container(playerInv, horseInv, horse));
        this.playerInventory = playerInv;
        this.horseInventory = horseInv;
        this.horseEntity = horse;
        this.allowUserInput = false;
    }

    private static Container mcc$container(IInventory playerInv, IInventory horseInv, AbstractHorse horse) {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player != null && player.containerMenu instanceof net.minecraft.world.inventory.HorseInventoryMenu open) return ModernContainer1122.of(open);
        return new ContainerHorseInventory(playerInv, horseInv, horse, Minecraft.mcc$get$player(Minecraft.getMinecraft()));
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        fontRenderer.drawString(horseInventory.getDisplayName().getUnformattedText(), 8, 6, 0x404040);
        fontRenderer.drawString(playerInventory.getDisplayName().getUnformattedText(), 8, ySize - 94, 0x404040);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(HORSE_GUI_TEXTURES);
        int x = (width - xSize) / 2;
        int y = (height - ySize) / 2;
        drawTexturedModalRect(x, y, 0, 0, xSize, ySize);
        // the slots' frames were on the sheet below the window; they are sprites of their own now
        GuiGraphicsExtractor gui = RenderContext.gui();
        if (gui != null) {
            if (horseEntity instanceof AbstractChestHorse chested && chested.hasChest())
                gui.blitSprite(sprite("chest_slots"), 90, 54, 0, 0, x + 79, y + 17, chested.getInventoryColumns() * 18, 54);
            if (horseEntity.canBeSaddled()) gui.blitSprite(sprite("saddle_slot"), x + 7, y + 17, 18, 18);
            if (horseEntity.wearsArmor()) gui.blitSprite(sprite(horseEntity instanceof EntityLlama ? "llama_armor_slot" : "armor_slot"), x + 7, y + 35, 18, 18);
        }
        GuiInventory.drawEntityOnScreen(x + 51, y + 60, 17, x + 51 - mousePosx, y + 25 - mousePosY, horseEntity);
    }

    private static net.minecraft.resources.Identifier sprite(String name) {
        return net.minecraft.resources.Identifier.withDefaultNamespace("container/horse/" + name);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        mousePosx = mouseX;
        mousePosY = mouseY;
        super.drawScreen(mouseX, mouseY, partialTicks);
        renderHoveredToolTip(mouseX, mouseY);
    }
}
