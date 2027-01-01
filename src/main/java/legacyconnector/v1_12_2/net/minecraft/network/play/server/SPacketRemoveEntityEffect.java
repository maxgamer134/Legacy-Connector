package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;

/** A potion effect ending on an entity. */
public class SPacketRemoveEntityEffect implements Packet<INetHandlerPlayClient> {
    private int entityId;
    private legacyconnector.v1_12_2.net.minecraft.potion.Potion effectId;

    public SPacketRemoveEntityEffect() {
    }

    public SPacketRemoveEntityEffect(int entityIdIn, legacyconnector.v1_12_2.net.minecraft.potion.Potion potionIn) {
        this.entityId = entityIdIn;
        this.effectId = potionIn;
    }

    /** The entity of this packet in the given world, null when it is not there. */
    public legacyconnector.v1_12_2.net.minecraft.entity.Entity getEntity(legacyconnector.v1_12_2.net.minecraft.world.World worldIn) {
        return worldIn.getEntityByID(entityId);
    }

    public legacyconnector.v1_12_2.net.minecraft.potion.Potion getPotion() {
        return effectId;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        entityId = buf.readVarInt();
        effectId = legacyconnector.v1_12_2.net.minecraft.potion.Potion.getPotionById(buf.readUnsignedByte());
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeVarInt(entityId);
        buf.writeByte(legacyconnector.v1_12_2.net.minecraft.potion.Potion.getIdFromPotion(effectId));
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleRemoveEntityEffect(this);
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        var modern = effectId == null ? null : effectId.mcc$modern();
        return modern == null ? null : new net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket(entityId, modern);
    }
}
