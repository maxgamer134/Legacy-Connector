package legacyconnector.v1_12_2.baubles.common.network;

import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.NetworkRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side;

/**
 * Baubles' network channel, which mods open the baubles screen and sync a changed bauble through. The layer calls {@link #init} on both sides
 * while the mods load (as Baubles did in its preInit), so a message a mod sends is known where it arrives.
 */
public class PacketHandler {
    public static final SimpleNetworkWrapper INSTANCE = NetworkRegistry.INSTANCE.newSimpleChannel("baubles");

    private static volatile boolean mcc$open;

    public static void init() {
        INSTANCE.registerMessage(PacketOpenBaublesInventory.class, PacketOpenBaublesInventory.class, 0, Side.SERVER);
        INSTANCE.registerMessage(PacketOpenNormalInventory.class, PacketOpenNormalInventory.class, 1, Side.SERVER);
        INSTANCE.registerMessage(PacketSync.Handler.class, PacketSync.class, 2, Side.CLIENT);
        INSTANCE.registerMessage(PacketWorn.Handler.class, PacketWorn.class, 3, Side.CLIENT);
        mcc$open = true;
    }

    /** Whether the messages are known on both sides. */
    public static boolean mcc$isOpen() {
        return mcc$open;
    }
}
