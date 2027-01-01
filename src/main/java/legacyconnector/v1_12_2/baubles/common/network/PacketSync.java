package legacyconnector.v1_12_2.baubles.common.network;

import io.netty.buffer.ByteBuf;
import legacyconnector.v1_12_2.baubles.api.BaublesApi;
import legacyconnector.v1_12_2.baubles.api.cap.IBaublesItemHandler;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.ByteBufUtils;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** Baubles' "this slot of this player now holds that" message (server to client), written to the client's copy of that player's slots. */
public class PacketSync implements IMessage {
    int playerId;
    byte slot;
    ItemStack bauble;

    public PacketSync() {
    }

    /** Before Minecraft 1.12 the message took the stack out of the slot itself. */
    public PacketSync(EntityPlayer p, int slot) {
        this(p, slot, BaublesApi.getBaublesHandler(p).getStackInSlot(slot));
    }

    public PacketSync(EntityPlayer p, int slot, ItemStack bauble) {
        this.slot = (byte) slot;
        this.bauble = bauble;
        this.playerId = p.getEntityId();
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(playerId);
        buffer.writeByte(slot);
        ByteBufUtils.writeItemStack(buffer, bauble);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        playerId = buffer.readInt();
        slot = buffer.readByte();
        bauble = ByteBufUtils.readItemStack(buffer);
    }

    public static class Handler implements IMessageHandler<PacketSync, IMessage> {
        @Override
        public IMessage onMessage(PacketSync message, MessageContext ctx) {
            Client.run(() -> {
                EntityPlayer player = Client.player(message.playerId);
                IBaublesItemHandler baubles = player == null ? null : BaublesApi.getBaublesHandler(player);
                if (baubles != null && message.slot >= 0 && message.slot < baubles.getSlots()) baubles.setStackInSlot(message.slot, message.bauble);
            });
            return null;
        }
    }

    /** Apart, so that a server never loads the client's classes. */
    static final class Client {
        static void run(Runnable task) {
            net.minecraft.client.Minecraft.getInstance().execute(task);
        }

        static EntityPlayer self() {
            var player = net.minecraft.client.Minecraft.getInstance().player;
            return player == null ? null : player(player.getId()); // by its number: passing the client's own class on would load it on a server
        }

        static EntityPlayer player(int id) {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            var entity = level == null ? null : level.getEntity(id);
            return entity != null && EntityBridge1122.wrap(entity) instanceof EntityPlayer p ? p : null;
        }
    }
}
