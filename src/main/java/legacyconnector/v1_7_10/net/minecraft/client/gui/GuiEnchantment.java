package legacyconnector.v1_7_10.net.minecraft.client.gui;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.client.resources.I18n;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerEnchantment;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.EnchantmentNameParts;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.object.book.BookModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * 1.7.10's enchanting table screen over a {@link ContainerEnchantment} (mods extend it: Enchanting Plus' vanilla table with a tab button). One item slot
 * and three offers with their level cost, drawn with the modern screen's sprites and book.
 */
public class GuiEnchantment extends GuiContainer {
    private static final Identifier BACKGROUND = Identifier.withDefaultNamespace("textures/gui/container/enchanting_table.png");
    private static final Identifier BOOK = Identifier.withDefaultNamespace("textures/entity/enchanting_table_book.png");
    private static final Identifier SLOT = Identifier.withDefaultNamespace("container/enchanting_table/enchantment_slot");
    private static final Identifier SLOT_HOVERED = Identifier.withDefaultNamespace("container/enchanting_table/enchantment_slot_highlighted");
    private static final Identifier SLOT_DISABLED = Identifier.withDefaultNamespace("container/enchanting_table/enchantment_slot_disabled");
    private static final Identifier GALACTIC = Identifier.withDefaultNamespace("alt");
    private final java.util.Random random = new java.util.Random();
    private final ContainerEnchantment container;
    private final String title;
    private BookModel book;
    private float flip, oldFlip, flipTarget, flipSpeed, open, oldOpen;
    private ItemStack lastStack;

    public GuiEnchantment(InventoryPlayer inventory, World world, int x, int y, int z, String title) {
        super(new ContainerEnchantment(inventory, world, x, y, z));
        this.container = (ContainerEnchantment) this.inventorySlots;
        this.title = title;
    }

    /** For a stand-in of the game's own window ({@code ModernViews1710}). After the public one: a mixin that names only {@code <init>} means the first. */
    protected GuiEnchantment(ContainerEnchantment view, String title) {
        super(view);
        this.container = view;
        this.title = title;
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        fontRendererObj.drawString(title == null ? I18n.format("container.enchant") : title, 12, 5, 4210752);
        fontRendererObj.drawString(I18n.format("container.inventory"), 8, ySize - 96 + 2, 4210752);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        func_147068_g();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        Minecraft mc = Minecraft.getMinecraft();
        for (int i = 0; i < 3; ++i) {
            if (over(i, mouseX, mouseY) && container.enchantItem(Minecraft.mcc$get$thePlayer(mc), i)) mc.playerController.sendEnchantPacket(container.windowId, i);
        }
    }

    private boolean over(int offer, int mouseX, int mouseY) {
        int x = mouseX - ((width - xSize) / 2 + 60), y = mouseY - ((height - ySize) / 2 + 14 + 19 * offer);
        return x >= 0 && y >= 0 && x < 108 && y < 19;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GuiGraphicsExtractor gui = RenderContext.gui();
        if (gui == null) return;
        int left = (width - xSize) / 2, top = (height - ySize) / 2;
        gui.blit(BACKGROUND, left, top, 0, 0, xSize, ySize);
        // the modern table has two slots (item, lapis) where 1.7.10 had one between them
        gui.fill(left + 14, top + 46, left + 52, top + 64, 0xFFC6C6C6);
        gui.blit(BACKGROUND, left + 24, top + 46, 14, 46, 18, 18);
        renderBook(gui, left, top, partialTicks);
        var player = net.minecraft.client.Minecraft.getInstance().player;
        var font = net.minecraft.client.Minecraft.getInstance().font;
        EnchantmentNameParts.instance.reseedRandomGenerator(container.nameSeed);
        for (int i = 0; i < 3; ++i) {
            String words = EnchantmentNameParts.instance.generateNewRandomName();
            int x = left + 60, y = top + 14 + 19 * i, level = container.enchantLevels[i];
            if (level == 0) {
                gui.blitSprite(SLOT_DISABLED, x, y, 108, 19);
                continue;
            }
            boolean affordable = player != null && (player.experienceLevel >= level || player.getAbilities().instabuild);
            boolean hovered = affordable && over(i, mouseX, mouseY);
            gui.blitSprite(affordable ? hovered ? SLOT_HOVERED : SLOT : SLOT_DISABLED, x, y, 108, 19);
            int wordColor = affordable ? hovered ? 16777088 : 6839882 : (6839882 & 16711422) >> 1;
            gui.drawWordWrap(font, Component.literal(words).withStyle(s -> s.withFont(GALACTIC)), x + 2, y + 2, 104, wordColor);
            String cost = Integer.toString(level);
            gui.drawString(font, cost, x + 106 - font.width(cost), y + 9, affordable ? 8453920 : 4226832);
        }
    }

    private void renderBook(GuiGraphicsExtractor gui, int left, int top, float partialTicks) {
        if (book == null) book = new BookModel(net.minecraft.client.Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.BOOK));
        float opened = Mth.lerp(partialTicks, oldOpen, open), flipped = Mth.lerp(partialTicks, oldFlip, flip);
        com.mojang.blaze3d.platform.Lighting.setupForEntityInInventory();
        var pose = gui.pose();
        pose.pushPose();
        pose.translate(left + 33.0F, top + 31.0F, 100.0F);
        pose.scale(-40.0F, 40.0F, 40.0F);
        pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(25.0F));
        pose.translate((1.0F - opened) * 0.2F, (1.0F - opened) * 0.1F, (1.0F - opened) * 0.25F);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-(1.0F - opened) * 90.0F - 90.0F));
        pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(180.0F));
        book.setupAnim(0.0F, Mth.clamp(Mth.frac(flipped + 0.25F) * 1.6F - 0.3F, 0.0F, 1.0F), Mth.clamp(Mth.frac(flipped + 0.75F) * 1.6F - 0.3F, 0.0F, 1.0F), opened);
        book.renderToBuffer(pose, gui.bufferSource().getBuffer(book.renderType(BOOK)), 15728880, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        gui.flush();
        pose.popPose();
        com.mojang.blaze3d.platform.Lighting.setupFor3DItems();
    }

    /** One tick of the book: it turns its pages when the item changes and stays open while there is an offer. */
    public void func_147068_g() {
        ItemStack stack = container.getSlot(0).getStack();
        if (!ItemStack.areItemStacksEqual(stack, lastStack)) {
            lastStack = stack;
            do {
                flipTarget += random.nextInt(4) - random.nextInt(4);
            } while (flip <= flipTarget + 1.0F && flip >= flipTarget - 1.0F);
        }
        oldFlip = flip;
        oldOpen = open;
        boolean offers = container.enchantLevels[0] != 0 || container.enchantLevels[1] != 0 || container.enchantLevels[2] != 0;
        open = Mth.clamp(open + (offers ? 0.2F : -0.2F), 0.0F, 1.0F);
        flipSpeed += (Mth.clamp((flipTarget - flip) * 0.4F, -0.2F, 0.2F) - flipSpeed) * 0.9F;
        flip += flipSpeed;
    }
}
