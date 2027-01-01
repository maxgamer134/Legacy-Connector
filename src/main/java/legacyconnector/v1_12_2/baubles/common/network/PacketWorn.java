package legacyconnector.v1_12_2.baubles.common.network;

import io.netty.buffer.ByteBuf;
import legacyconnector.v1_12_2.baubles.api.BaublesApi;
import legacyconnector.v1_12_2.baubles.api.IBauble;
import legacyconnector.v1_12_2.baubles.api.cap.BaublesCapabilities;
import legacyconnector.v1_12_2.baubles.api.cap.IBaublesItemHandler;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.ByteBufUtils;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * The layer's own: "you have put this bauble on" or "taken it off" (server to the wearer). Baubles' window called the bauble on both sides, on the
 * client from its slot; Curios' window calls it on the server only. Nobody else is told, as {@link PacketSync} calls no bauble in Baubles either.
 */
public class PacketWorn implements IMessage {
    byte slot;
    boolean on;
    ItemStack bauble;

    public PacketWorn() {
    }

    public PacketWorn(int slot, boolean on, ItemStack bauble) {
        this.slot = (byte) slot;
        this.on = on;
        this.bauble = bauble;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeByte(slot);
        buffer.writeBoolean(on);
        ByteBufUtils.writeItemStack(buffer, bauble);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        slot = buffer.readByte();
        on = buffer.readBoolean();
        bauble = ByteBufUtils.readItemStack(buffer);
    }

    /** Calls the bauble. One that was put on is called with the slot's own stack, which it may change. */
    static void apply(PacketWorn message, EntityPlayer player, IBaublesItemHandler baubles) {
        if (message.slot < 0 || message.slot >= baubles.getSlots() || message.bauble.isEmpty()) return;
        ItemStack stack = message.bauble;
        if (message.on) {
            // Curios' own message may still be on its way
            if (!ItemStack.areItemStacksEqual(baubles.getStackInSlot(message.slot), stack)) baubles.setStackInSlot(message.slot, stack);
            stack = baubles.getStackInSlot(message.slot);
        }
        IBauble bauble = baubles.isEventBlocked() ? null : BaublesCapabilities.mcc$bauble(stack);
        if (bauble == null) return;
        if (message.on) bauble.onEquipped(stack, player);
        else bauble.onUnequipped(stack, player);
    }

    public static class Handler implements IMessageHandler<PacketWorn, IMessage> {
        @Override
        public IMessage onMessage(PacketWorn message, MessageContext ctx) {
            PacketSync.Client.run(() -> {
                EntityPlayer player = PacketSync.Client.self();
                if (player != null) apply(message, player, BaublesApi.getBaublesHandler(player));
            });
            return null;
        }
    }
}
