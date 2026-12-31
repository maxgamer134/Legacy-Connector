package legacyconnector.v1_7_10.baubles.common.network;

import legacyconnector.v1_7_10.cpw.mods.fml.common.network.NetworkRegistry;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.IMessage;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.world.WorldServer;

/**
 * Baubles' network channel, which mods that change a bauble themselves send its messages through. The layer calls {@link #init} on both sides
 * while the mods load (as Baubles did in its preInit), so a message a mod sends is known where it arrives.
 */
public class PacketHandler {
    private static volatile boolean mcc$open;

    public static final SimpleNetworkWrapper INSTANCE = NetworkRegistry.INSTANCE.newSimpleChannel("baubles");

    public static void init() {
        INSTANCE.registerMessage(PacketOpenBaublesInventory.class, PacketOpenBaublesInventory.class, 0, Side.SERVER);
        INSTANCE.registerMessage(PacketOpenNormalInventory.class, PacketOpenNormalInventory.class, 1, Side.SERVER);
        INSTANCE.registerMessage(PacketSyncBauble.class, PacketSyncBauble.class, 2, Side.CLIENT);
        INSTANCE.registerMessage(PacketSyncAllBauble.class, PacketSyncAllBauble.class, 3, Side.CLIENT);
        mcc$open = true;
    }

    /** Whether the messages are known on both sides; they are not without Curios. */
    public static boolean mcc$isOpen() {
        return mcc$open;
    }

    /** Baubles Expanded: to everyone who sees the player, and with {@code self} to him. Only a server knows who that is. */
    public static void sendToTracking(IMessage message, EntityPlayer player, boolean self) {
        if (!mcc$open || !(EntityPlayer.mcc$get$worldObj(player) instanceof WorldServer world)) return;
        var packet = INSTANCE.getPacketFrom(message);
        if (self) world.getEntityTracker().func_151248_b(player, packet);
        else world.getEntityTracker().sendToAllTrackingEntity(player, packet);
    }
}
