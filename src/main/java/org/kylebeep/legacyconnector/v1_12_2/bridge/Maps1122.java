package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemMap;
import legacyconnector.v1_12_2.net.minecraft.item.ItemMapBase;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.network.INetHandler;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.storage.MapData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockItem;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;

/**
 * Map items of 1.12.2 mods (subclasses of {@code ItemMap} that keep their own {@link MapData}). The modern game knows a map by its map id component and
 * asks only its own map item for updates; the server's part of 1.12.2's handling is here: the packets to the holder and to those who see it in a frame.
 */
public final class Maps1122 {
    private Maps1122() {}

    /** The mod's map item behind a modern stack, or null. */
    public static ItemMap mapItem(net.minecraft.world.item.ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        Item legacy = stack.getItem() instanceof Legacy1122Item i ? i.legacy() : stack.getItem() instanceof Legacy1122BlockItem b ? b.legacy() : null;
        return legacy instanceof ItemMap map ? map : null;
    }

    /** 1.12.2's {@code EntityPlayerMP.onUpdateEntity}: every map in the inventory sends its holder what changed. */
    public static void send(ItemMapBase map, ItemStack stack, World world, ServerPlayer player) {
        if (player.connection == null || stack == null || stack.isEmpty() || !(EntityBridge1122.wrap(player) instanceof EntityPlayer legacy)) return;
        Packet<?> packet = map.createMapDataPacket(stack, world, legacy);
        var modern = packet == null ? null : packet.mcc$modern();
        if (modern != null) player.connection.send(modern);
    }

    /** 1.12.2's {@code EntityTrackerEntry}: a map in an item frame is sent to the players of the level (every ten ticks). */
    public static void frame(net.minecraft.world.entity.decoration.ItemFrame frame, ServerLevel level) {
        ItemMap map = mapItem(frame.getItem());
        if (map == null) return;
        try {
            ItemStack stack = Stacks1122.view(frame.getItem());
            World world = WorldBridge1122.wrap(level);
            MapData data = map.getMapData(stack, world);
            if (data == null) return;
            for (ServerPlayer player : level.players()) {
                if (data.mcc$live == null && EntityBridge1122.wrap(player) instanceof EntityPlayer legacy) data.updateVisiblePlayers(legacy, stack);
                send(map, stack, world, player);
            }
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("map in an item frame", map, e);
        }
    }

    /** The update of a map whose data is the modern game's, for a mod's item that shows one. */
    public static Packet<?> livePacket(MapData data, ItemStack stack, EntityPlayer player) {
        if (player == null || player.mcc$player() == null) return null;
        data.mcc$live.getHoldingPlayer(player.mcc$player());
        var modern = data.mcc$live.getUpdatePacket(new MapId(stack.mcc$rawDamage()), player.mcc$player());
        return modern == null ? null : new Packet<INetHandler>() {
            @Override
            public void readPacketData(PacketBuffer buf) {
            }

            @Override
            public void writePacketData(PacketBuffer buf) {
            }

            @Override
            public void processPacket(INetHandler handler) {
            }

            @Override
            public net.minecraft.network.protocol.Packet<?> mcc$modern() {
                return modern;
            }
        };
    }

    /** Modern maps standing in for mods' map data while the terrain is drawn (the scan keeps each player's progress in them). */
    private static final Map<MapData, MapItemSavedData> SCRATCH = Collections.synchronizedMap(new WeakHashMap<>());

    static {
        // weak keys do not free them: a modern map knows its players, they their world, and that the mods' map data
        org.kylebeep.legacyconnector.core.WorldStateReset.onWorldLeft(SCRATCH::clear);
    }

    /** Draws the terrain around the holder into a mod's map, a few columns a tick, with the modern map item's scan. */
    public static void scan(Level level, Entity viewer, MapData data) {
        if (level.isClientSide || !(viewer instanceof net.minecraft.world.entity.player.Player)
                || legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.mcc$idOf(level.dimension()) != MapData.mcc$get$dimension(data)
                || !(net.minecraft.world.item.Items.FILLED_MAP instanceof net.minecraft.world.item.MapItem item)) return;
        MapItemSavedData modern = SCRATCH.get(data);
        if (modern == null || modern.centerX != MapData.mcc$get$xCenter(data) || modern.centerZ != MapData.mcc$get$zCenter(data) || modern.scale != MapData.mcc$get$scale(data) || modern.dimension != level.dimension()) {
            modern = make(data, level);
            if (modern == null) return;
            SCRATCH.put(data, modern);
        }
        System.arraycopy(data.colors, 0, modern.colors, 0, data.colors.length);
        item.update(level, viewer, modern);
        for (int i = 0; i < data.colors.length; i++) {
            if (data.colors[i] == modern.colors[i]) continue;
            data.colors[i] = modern.colors[i];
            data.updateMapData(i & 127, i >> 7);
        }
    }

    /** A modern map with exactly this centre (the public factory snaps it to the modern grid). */
    private static MapItemSavedData make(MapData data, Level level) {
        try {
            var c = MapItemSavedData.class.getDeclaredConstructor(int.class, int.class, byte.class, boolean.class, boolean.class, boolean.class,
                    net.minecraft.resources.ResourceKey.class);
            c.setAccessible(true);
            return c.newInstance(MapData.mcc$get$xCenter(data), MapData.mcc$get$zCenter(data), (byte) Math.max(0, Math.min(4, MapData.mcc$get$scale(data))), false, false, false, level.dimension());
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
