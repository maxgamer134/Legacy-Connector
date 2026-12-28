package legacyconnector.v1_12_2.net.minecraft.network.play.client;

import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayServer;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;

/** The client uses the item in a hand on a block face at a hit point (0-1 inside the block); sent as the game's use-item-on packet. */
public class CPacketPlayerTryUseItemOnBlock implements Packet<INetHandlerPlayServer> {
    private BlockPos position;
    private EnumFacing placedBlockDirection;
    private EnumHand hand;
    private float facingX;
    private float facingY;
    private float facingZ;
    private legacyconnector.v1_12_2.net.minecraft.item.ItemStack mcc$stack;

    public CPacketPlayerTryUseItemOnBlock() {
    }

    public CPacketPlayerTryUseItemOnBlock(BlockPos posIn, EnumFacing placedBlockDirectionIn, EnumHand handIn, float facingXIn, float facingYIn, float facingZIn) {
        this.position = posIn;
        this.placedBlockDirection = placedBlockDirectionIn;
        this.hand = handIn;
        this.facingX = facingXIn;
        this.facingY = facingYIn;
        this.facingZ = facingZIn;
        this.mcc$stack = mcc$held(handIn);
    }

    /** What the client's player holds; the 1.8 constructors sent that stack along, the server never used it for more than a comparison. */
    private static legacyconnector.v1_12_2.net.minecraft.item.ItemStack mcc$held(EnumHand hand) {
        if (!net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) return legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
        return ClientLook.held(hand);
    }

    /** 1.8: a copy of the stack the player held when the packet was made. */
    public legacyconnector.v1_12_2.net.minecraft.item.ItemStack getStack() {
        return mcc$stack == null ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY : mcc$stack;
    }

    /** 1.8: the use of the stack in the air, which is a packet of its own since 1.9 ({@link CPacketPlayerTryUseItem}). */
    public CPacketPlayerTryUseItemOnBlock(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        this(new BlockPos(-1, -1, -1), 255, stack, 0.0F, 0.0F, 0.0F);
    }

    /** 1.8: the side by its number (255 for none, the use in the air), the hit point in the block. */
    public CPacketPlayerTryUseItemOnBlock(BlockPos posIn, int side, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack, float facingXIn, float facingYIn, float facingZIn) {
        this.position = posIn;
        this.placedBlockDirection = side == 255 ? null : EnumFacing.byIndex(side);
        this.hand = EnumHand.MAIN_HAND;
        this.mcc$stack = stack == null ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY : stack.copy();
        this.facingX = facingXIn;
        this.facingY = facingYIn;
        this.facingZ = facingZIn;
    }

    public BlockPos getPos() {
        return position;
    }

    public EnumFacing getDirection() {
        return placedBlockDirection;
    }

    public EnumHand getHand() {
        return hand;
    }

    public float getFacingX() {
        return facingX;
    }

    public float getFacingY() {
        return facingY;
    }

    public float getFacingZ() {
        return facingZ;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        position = BlockPos.fromLong(buf.readLong());
        int side = buf.readVarInt();
        placedBlockDirection = side == 255 ? null : EnumFacing.byIndex(side);
        hand = buf.readVarInt() == 1 ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND;
        facingX = buf.readFloat();
        facingY = buf.readFloat();
        facingZ = buf.readFloat();
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeLong(position.toLong());
        buf.writeVarInt(placedBlockDirection == null ? 255 : placedBlockDirection.getIndex());
        buf.writeVarInt(hand == EnumHand.OFF_HAND ? 1 : 0);
        buf.writeFloat(facingX);
        buf.writeFloat(facingY);
        buf.writeFloat(facingZ);
    }

    @Override
    public void processPacket(INetHandlerPlayServer handler) {
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        if (position == null) return null;
        if (placedBlockDirection == null) return new CPacketPlayerTryUseItem(hand == null ? EnumHand.MAIN_HAND : hand).mcc$modern();
        var pos = position.mcc$modern();
        var hit = new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(pos.getX() + facingX, pos.getY() + facingY, pos.getZ() + facingZ),
                placedBlockDirection.mcc$modern(), pos, false);
        return new net.minecraft.network.protocol.game.ServerboundUseItemOnPacket(hand == null ? net.minecraft.world.InteractionHand.MAIN_HAND : hand.mcc$modern(), hit, 0);
    }

    /** The client player's yaw and pitch (the modern use packets carry them), or zero on a server. */
    static float[] mcc$look() {
        if (!net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) return new float[2];
        return ClientLook.look();
    }

    private static final class ClientLook {
        static legacyconnector.v1_12_2.net.minecraft.item.ItemStack held(EnumHand hand) {
            var game = net.minecraft.client.Minecraft.getInstance();
            if (game == null || game.player == null) return legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
            var held = game.player.getItemInHand(hand == EnumHand.OFF_HAND ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND);
            return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(held);
        }

        static float[] look() {
            var p = net.minecraft.client.Minecraft.getInstance().player;
            return p == null ? new float[2] : new float[] {p.getYRot(), p.getXRot()};
        }
    }
}
