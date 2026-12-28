package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;

/** Opens a container screen by its gui name ({@code minecraft:chest}, {@code minecraft:anvil}, {@code EntityHorse}, ...). */
public class SPacketOpenWindow implements Packet<INetHandlerPlayClient> {
    private int windowId;
    private String inventoryType;
    private ITextComponent windowTitle;
    private int slotCount;
    private int entityId;

    public SPacketOpenWindow() {
    }

    public SPacketOpenWindow(int windowIdIn, String guiId, ITextComponent titleIn) {
        this(windowIdIn, guiId, titleIn, 0);
    }

    public SPacketOpenWindow(int windowIdIn, String guiId, ITextComponent titleIn, int slotCountIn) {
        windowId = windowIdIn;
        inventoryType = guiId;
        windowTitle = titleIn;
        slotCount = slotCountIn;
    }

    public SPacketOpenWindow(int windowIdIn, String guiId, ITextComponent titleIn, int slotCountIn, int entityIdIn) {
        this(windowIdIn, guiId, titleIn, slotCountIn);
        entityId = entityIdIn;
    }

    public int getWindowId() {
        return windowId;
    }

    public String getGuiId() {
        return inventoryType;
    }

    public ITextComponent getWindowTitle() {
        return windowTitle;
    }

    public int getSlotCount() {
        return slotCount;
    }

    public int getEntityId() {
        return entityId;
    }

    public boolean hasSlots() {
        return slotCount > 0;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        windowId = buf.readUnsignedByte();
        inventoryType = buf.readString(32);
        windowTitle = buf.readTextComponent();
        slotCount = buf.readUnsignedByte();
        if (inventoryType.equals("EntityHorse")) entityId = buf.readInt();
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeByte(windowId);
        buf.writeString(inventoryType);
        buf.writeTextComponent(windowTitle);
        buf.writeByte(slotCount);
        if (inventoryType.equals("EntityHorse")) buf.writeInt(entityId);
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleOpenWindow(this);
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        if (inventoryType == null) return null;
        if (inventoryType.equals("EntityHorse")) {
            // 1.12.2 counts the slots (2, or 2 + 3 per column with a chest); the modern packet counts the chest's columns
            return new net.minecraft.network.protocol.game.ClientboundMountScreenOpenPacket(windowId, Math.max(0, slotCount - 2) / 3, entityId);
        }
        var type = mcc$menuType();
        var title = windowTitle == null ? net.minecraft.network.chat.Component.empty() : windowTitle.mcc$modern();
        return type == null ? null : new net.minecraft.network.protocol.game.ClientboundOpenScreenPacket(windowId, type, title);
    }

    /** The screen 1.12.2's client opens for this name; null for a name without slots that it does not know (it opens nothing). */
    private net.minecraft.world.inventory.MenuType<?> mcc$menuType() {
        if (inventoryType.equals("minecraft:villager")) return net.minecraft.world.inventory.MenuType.MERCHANT;
        if (!hasSlots() && !inventoryType.equals("minecraft:container")) {
            return switch (inventoryType) {
                case "minecraft:crafting_table" -> net.minecraft.world.inventory.MenuType.CRAFTING;
                case "minecraft:enchanting_table" -> net.minecraft.world.inventory.MenuType.ENCHANTMENT;
                case "minecraft:anvil" -> net.minecraft.world.inventory.MenuType.ANVIL;
                default -> null;
            };
        }
        return switch (inventoryType) {
            case "minecraft:hopper" -> net.minecraft.world.inventory.MenuType.HOPPER;
            case "minecraft:furnace" -> net.minecraft.world.inventory.MenuType.FURNACE;
            case "minecraft:brewing_stand" -> net.minecraft.world.inventory.MenuType.BREWING_STAND;
            case "minecraft:beacon" -> net.minecraft.world.inventory.MenuType.BEACON;
            case "minecraft:dispenser", "minecraft:dropper" -> net.minecraft.world.inventory.MenuType.GENERIC_3x3;
            case "minecraft:shulker_box" -> net.minecraft.world.inventory.MenuType.SHULKER_BOX;
            // any other name opens the chest screen; the modern one exists for 1 to 6 rows
            default -> switch (Math.max(1, Math.min(6, slotCount / 9))) {
                case 1 -> net.minecraft.world.inventory.MenuType.GENERIC_9x1;
                case 2 -> net.minecraft.world.inventory.MenuType.GENERIC_9x2;
                case 3 -> net.minecraft.world.inventory.MenuType.GENERIC_9x3;
                case 4 -> net.minecraft.world.inventory.MenuType.GENERIC_9x4;
                case 5 -> net.minecraft.world.inventory.MenuType.GENERIC_9x5;
                default -> net.minecraft.world.inventory.MenuType.GENERIC_9x6;
            };
        };
    }
}
