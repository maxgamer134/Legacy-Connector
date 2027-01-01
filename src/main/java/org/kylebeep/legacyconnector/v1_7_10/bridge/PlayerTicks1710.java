package org.kylebeep.legacyconnector.v1_7_10.bridge;

import com.google.common.collect.MapMaker;
import java.lang.ref.WeakReference;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.kylebeep.legacyconnector.core.network.LegacyNetwork;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;

/**
 * The old mods' player tick on the server ({@code PlayerTickEvent} START and END, {@code Item.onArmorTick}) follows the client's ticks, as it did up to 1.8
 * (see {@link PacedTicks}). Only these wait: the player's own tick, today's events and every other mod stay in the server's tick.
 * <p>
 * The server asks a client to tell it of its ticks as soon as an old mod wants one; the client then sends an empty message at the end of each tick of its
 * player, where 1.7.10 sent its movement packet. A client without the layer does not answer and is not waited for.
 */
final class PlayerTicks1710 {
    private static final String FAMILY = "1.7.10-player-ticks";
    private static final byte[] NOTHING = new byte[0];

    /** By connection, not by player: it goes on through death and a change of dimension, as the packets did. */
    private static final Map<ServerGamePacketListenerImpl, Paced> PACED = new MapMaker().weakKeys().makeMap();
    /** The server that asked this client for its ticks. */
    private static volatile WeakReference<Connection> asking = new WeakReference<>(null);
    private static Boolean armorTicks;

    private static final class Paced {
        final PacedTicks ticks = new PacedTicks();
        /** The old mods' tick around the player's own is on. */
        boolean around;
        /** By how many ticks it is behind the player's own. */
        int behind;
    }

    private PlayerTicks1710() {}

    static void install() {
        LegacyNetwork.registerReceiver(FAMILY, PlayerTicks1710::receive);
    }

    private static void receive(LegacyPayload payload, IPayloadContext context) {
        if (context.flow().isClientbound()) {
            asking = new WeakReference<>(context.connection());
            return;
        }
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || player.connection == null) return;
            Paced paced = PACED.get(player.connection);
            if (paced != null) paced.ticks.clientTick(); // only a client that was asked
        });
    }

    /** The client's player finished its tick, and the mods' END has been posted. */
    static void clientTicked(Player player) {
        Connection server = asking.get();
        if (server != null && player.isLocalPlayer()) Client.tell(server);
    }

    private static final class Client {
        static void tell(Connection server) {
            var listener = net.minecraft.client.Minecraft.getInstance().getConnection();
            if (listener != null && listener.getConnection() == server) PacketDistributor.sendToServer(new LegacyPayload(FAMILY, "", 0, NOTHING));
        }
    }

    /** Whether an old mod has an item that ticks while worn. Asked once, in the first tick of a player: the items are all there by then. */
    private static boolean armorTicks() {
        if (armorTicks == null) {
            boolean any = false;
            for (var item : BuiltInRegistries.ITEM) {
                if (item instanceof LegacyItemAdapter adapter && adapter.legacyItem() != null && ticksWorn(adapter.legacyItem().getClass())) {
                    any = true;
                    break;
                }
            }
            armorTicks = any;
        }
        return armorTicks;
    }

    private static boolean ticksWorn(Class<?> item) {
        try {
            return item.getMethod("onArmorTick", legacyconnector.v1_7_10.net.minecraft.world.World.class,
                    legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class)
                    .getDeclaringClass() != legacyconnector.v1_7_10.net.minecraft.item.Item.class;
        } catch (ReflectiveOperationException | LinkageError e) {
            return true; // not to be told: as if it did
        }
    }

    /**
     * The server's player starts its tick: the ticks that waited for the client are given now, the last one goes around the player's own.
     *
     * @param listened an old mod listens to the player tick
     * @return whether the old mods' tick starts here
     */
    static boolean begin(ServerPlayer player, boolean listened) {
        if (player.connection == null) return true;
        Paced paced = PACED.get(player.connection);
        if (paced == null) {
            // a fake player's connection leads nowhere
            if (!listened && !armorTicks() || !player.connection.getConnection().isConnected() || !player.connection.hasChannel(LegacyPayload.TYPE)) return true;
            PACED.put(player.connection, paced = new Paced());
            PacketDistributor.sendToPlayer(player, new LegacyPayload(FAMILY, "", 0, NOTHING));
        }
        int now = paced.ticks.serverTick();
        int left = paced.ticks.due();
        for (int i = now - 1; i > 0; i--) whole(player, left + i);
        paced.around = now > 0;
        paced.behind = left;
        return paced.around;
    }

    /** Whether the old mods' tick that started at the player's START ends here. */
    static boolean around(Player player) {
        Paced paced = paced(player);
        return paced == null || paced.around;
    }

    /** A message of an old mod from this player is next: the ticks its client had finished before come first, as their packets did. */
    static void beforeMessage(Player sender) {
        Paced paced = paced(sender);
        if (paced == null) return;
        int now = paced.ticks.beforeMessage();
        int left = paced.ticks.due();
        ServerPlayer player = (ServerPlayer) sender;
        if (player.isRemoved()) return;
        for (int i = now - 1; i >= 0; i--) whole(player, left + i);
    }

    private static Paced paced(Player player) {
        return player instanceof ServerPlayer sp && sp.connection != null ? PACED.get(sp.connection) : null;
    }

    private static void whole(ServerPlayer player, int behind) {
        at(player, behind, () -> EventBridge1710.wholePlayerTick(player));
    }

    /** Runs a part of the old mods' tick that is around the player's own. */
    static void inTick(Player player, Runnable part) {
        Paced paced = paced(player);
        at(player, paced == null ? 0 : paced.behind, part);
    }

    /**
     * {@code ticksExisted} went up by one in every player tick: a mod that acts every twentieth must neither miss one that waited nor see one twice. So the
     * mods see the number of the tick they get.
     */
    private static void at(Player player, int behind, Runnable part) {
        if (behind == 0) {
            part.run();
            return;
        }
        int shown = player.tickCount - behind;
        player.tickCount = shown;
        try {
            part.run();
        } finally {
            player.tickCount += behind; // and what a mod wrote stays
        }
    }
}
