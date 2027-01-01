package legacyconnector.v1_7_10.net.minecraft.item;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.network.Packet;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraft.world.storage.MapData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * The filled map. The vanilla map's data is the modern map ({@code map_<damage>}, the damage being the map id): mods get a
 * {@link MapData} view whose colour array is the modern map's own. A mod's map item that keeps its own {@link MapData} is drawn
 * by the modern map renderer's terrain scan ({@link #updateMapData}).
 */
public class ItemMap extends legacyconnector.v1_7_10.net.minecraft.item.ItemMapBase {
    public ItemMap(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected ItemMap() {
        super();
        setHasSubtypes(true);
    }

    private static final Map<MapItemSavedData, MapData> VIEWS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** Modern maps standing in for mods' legacy map data while it is drawn (the scan keeps per-player progress in them). */
    private static final Map<MapData, MapItemSavedData> SCRATCH = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    static {
        // weak keys free neither: a view holds its map; and a map knows its players, they their world, and that the mods' map data
        org.kylebeep.legacyconnector.core.WorldStateReset.onWorldLeft(VIEWS::clear);
        org.kylebeep.legacyconnector.core.WorldStateReset.onWorldLeft(SCRATCH::clear);
    }

    /** A view of a modern map: its centre, scale, dimension, colours and markers are the map's own, read and written. */
    public static MapData mcc$view(int id, MapItemSavedData modern) {
        if (modern == null) return null;
        synchronized (VIEWS) {
            MapData view = VIEWS.get(modern);
            if (view == null || view.colors != modern.colors) {
                view = new MapData("map_" + id);
                view.mcc$bind(modern);
                VIEWS.put(modern, view);
            }
            return view;
        }
    }

    /** What the mods have the map with already, which may be a class of their own, else a view of it. */
    private static MapData mcc$known(int id, Level level, MapItemSavedData modern) {
        MapData known = modern == null || !(level instanceof net.minecraft.server.level.ServerLevel server) ? null
                : World.mcc$storage(server.getServer().overworld().getDataStorage()).mcc$showing("map_" + id, modern);
        return known != null ? known : mcc$view(id, modern);
    }

    /** {@code func_150912_a}: the data of map {@code id} ("map_" + id), or null. */
    public static MapData loadMapData(int id, World world) {
        Level level = world == null ? null : world.mcc$fullLevel();
        if (level != null) {
            MapData view = mcc$known(id, level, level.getMapData(new MapId(id)));
            if (view != null) return view;
        }
        return world == null ? null : (MapData) world.loadItemData(MapData.class, "map_" + id);
    }

    /**
     * The data of the map on this stack. A vanilla map without data gets a new map on the server (scale 3, centred near the
     * spawn point, as 1.7.10 did); a mod's map keeps 1.7.10's own {@code map_<damage>} data.
     */
    public MapData getMapData(ItemStack stack, World world) {
        if (stack == null || world == null) return null;
        Level level = world.mcc$fullLevel();
        if (mcc$vanilla != null && level != null) {
            var modernStack = stack.mcc$modern();
            MapId id = modernStack.get(net.minecraft.core.component.DataComponents.MAP_ID);
            MapItemSavedData data = id == null ? null : level.getMapData(id);
            // a mod's own data under this number (World.setItemData("map_<n>"))
            if (data == null && world.loadItemData(MapData.class, "map_" + stack.getItemDamage()) instanceof MapData own) return own;
            if (data == null && !world.isRemote && level instanceof net.minecraft.server.level.ServerLevel server) {
                byte scale = 3;
                int size = 128 * (1 << scale);
                var spawn = server.getSharedSpawnPos();
                int x = Math.round((float) spawn.getX() / size) * size;
                int z = Math.round((float) spawn.getZ() / size) * size;
                data = mcc$newModern(x, z, scale, server.dimension());
                id = server.getFreeMapId();
                server.setMapData(id, data);
                modernStack.set(net.minecraft.core.component.DataComponents.MAP_ID, id);
            }
            return id == null ? null : mcc$known(id.id(), level, data);
        }
        String name = "map_" + stack.getItemDamage();
        MapData data = (MapData) world.loadItemData(MapData.class, name);
        if (data == null && !world.isRemote) {
            stack.setItemDamage(world.getUniqueDataId("map"));
            name = "map_" + stack.getItemDamage();
            data = new MapData(name);
            MapData.mcc$set$scale(data, (byte) 3);
            int size = 128 * (1 << MapData.mcc$get$scale(data));
            MapData.mcc$set$xCenter(data, Math.round((float) world.getWorldInfo().getSpawnX() / size) * size);
            MapData.mcc$set$zCenter(data, Math.round((float) world.getWorldInfo().getSpawnZ() / size) * size);
            MapData.mcc$set$dimension(data, World.mcc$get$provider(world).dimensionId);
            data.markDirty();
            world.setItemData(name, data);
        }
        return data;
    }

    /** A modern map with exactly this centre (the public factory snaps centres to the modern grid). */
    private static MapItemSavedData mcc$newModern(int x, int z, byte scale, net.minecraft.resources.ResourceKey<Level> dimension) {
        try {
            var c = MapItemSavedData.class.getDeclaredConstructor(int.class, int.class, byte.class, boolean.class, boolean.class, boolean.class,
                    net.minecraft.resources.ResourceKey.class);
            c.setAccessible(true);
            return c.newInstance(x, z, scale, true, false, false, dimension);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return MapItemSavedData.createFresh(x, z, scale, true, false, dimension);
        }
    }

    /**
     * Draws the terrain around the entity into the map, a few columns per call, as a held map does every tick. The modern map's
     * scan does the work: on a vanilla map's data directly, on a mod's data through a modern map sharing its colours.
     */
    public void updateMapData(World world, Entity entity, MapData data) {
        if (world == null || entity == null || data == null || entity.mcc$entity == null) return;
        Level level = world.mcc$liveLevel();
        if (level == null || level.isClientSide) return;
        MapItemSavedData modern;
        if (data.mcc$live != null) {
            modern = data.mcc$live;
        } else {
            if (WorldProvider.dimensionId(level.dimension()) != MapData.mcc$get$dimension(data)) return;
            synchronized (SCRATCH) {
                modern = SCRATCH.get(data);
                if (modern == null || modern.centerX != MapData.mcc$get$xCenter(data) || modern.centerZ != MapData.mcc$get$zCenter(data) || modern.scale != MapData.mcc$get$scale(data)
                        || modern.dimension != level.dimension()) {
                    modern = mcc$newModern(MapData.mcc$get$xCenter(data), MapData.mcc$get$zCenter(data), (byte) Math.max(0, Math.min(4, MapData.mcc$get$scale(data))), level.dimension());
                    SCRATCH.put(data, modern);
                }
            }
            modern.colors = data.colors;
        }
        if (net.minecraft.world.item.Items.FILLED_MAP instanceof net.minecraft.world.item.MapItem map) {
            boolean dirty = modern.isDirty();
            // the game tells those who hold its own item; the holders of a mod's get their packets from the data
            byte[] before = data.mcc$live == null || data.playersArrayList.isEmpty() ? null : modern.colors.clone();
            map.update(level, entity.mcc$entity, modern);
            if (data.mcc$live == null && modern.isDirty() && !dirty) data.markDirty();
            for (int x = 0; before != null && x < 128; x++) {
                int first = -1, last = -1;
                for (int z = 0; z < 128; z++) {
                    if (before[x + z * 128] == modern.colors[x + z * 128]) continue;
                    if (first < 0) first = z;
                    last = z;
                }
                if (first >= 0) data.mcc$tellHolders(x, first, last);
            }
        }
    }

    /** A mod's map draws itself while held, as 1.7.10's map did (the vanilla map is updated by the modern game). */
    @Override
    public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean isCurrentItem) {
        super.onUpdate(stack, world, entity, slot, isCurrentItem);
        if (mcc$vanilla != null || world == null || world.isRemote) return;
        MapData data = getMapData(stack, world);
        if (data == null) return;
        if (entity instanceof EntityPlayer player) data.updateVisiblePlayers(player, stack);
        if (isCurrentItem) updateMapData(world, entity, data);
    }

    /** The packet that sends the player what it does not know of the map yet (null when it is up to date). A mod's map puts it into its own message. */
    @Override
    public Packet createMapDataPacket(ItemStack stack, World world, EntityPlayer player) {
        if (mcc$vanilla == null && stack != null && player != null && world != null) {
            MapData own = getMapData(stack, world);
            byte[] update = own == null ? null : own.getUpdatePacketData(stack, world, player);
            return update == null ? null : new legacyconnector.v1_7_10.net.minecraft.network.play.server.S34PacketMaps(stack.getItemDamage(), update);
        }
        if (mcc$vanilla == null || stack == null || player == null || !(player.mcc$entity instanceof net.minecraft.world.entity.player.Player p)) return null;
        Level level = world == null ? null : world.mcc$fullLevel();
        if (level == null) return null;
        MapId id = stack.mcc$modern().get(net.minecraft.core.component.DataComponents.MAP_ID);
        MapItemSavedData data = id == null ? null : level.getMapData(id);
        if (data == null) return null;
        data.tickCarriedBy(p, stack.mcc$modern());
        net.minecraft.network.protocol.Packet<?> modern = data.getUpdatePacket(id, p);
        return modern == null ? null : new ModernPacket(modern);
    }

    /** A modern packet handed to legacy code, sent as it is. */
    private static final class ModernPacket extends Packet {
        private final net.minecraft.network.protocol.Packet<?> modern;

        ModernPacket(net.minecraft.network.protocol.Packet<?> modern) {
            this.modern = modern;
        }

        @Override
        public void mcc$send(net.minecraft.server.level.ServerPlayer player) {
            player.connection.send(modern);
        }
    }

    /** Advanced tooltips name the scale of the map. */
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, java.util.List list, boolean advanced) {
        if (mcc$vanilla != null) {
            super.addInformation(stack, player, list, advanced);
            return;
        }
        MapData data = getMapData(stack, Entity.mcc$get$worldObj(player));
        if (!advanced) return;
        if (data == null) {
            list.add("Unknown map");
        } else {
            list.add("Scaling at 1:" + (1 << MapData.mcc$get$scale(data)));
            list.add("(Level " + MapData.mcc$get$scale(data) + "/" + 4 + ")");
        }
    }

    /** A map crafted to a larger scale (the recipe marks it with "map_is_scaling") gets data of its own, one step larger around the same centre. */
    @Override
    public void onCreated(ItemStack stack, World world, EntityPlayer player) {
        if (!stack.hasTagCompound() || !stack.getTagCompound().getBoolean("map_is_scaling")) return;
        MapData old = getMapData(stack, world);
        Level level = world.mcc$fullLevel();
        if (mcc$vanilla != null) {
            if (old == null || !(level instanceof net.minecraft.server.level.ServerLevel server)) return;
            MapId id = server.getFreeMapId();
            server.setMapData(id, mcc$newModern(MapData.mcc$get$xCenter(old), MapData.mcc$get$zCenter(old), (byte) Math.min(MapData.mcc$get$scale(old) + 1, 4), server.dimension()));
            stack.mcc$modern().set(net.minecraft.core.component.DataComponents.MAP_ID, id);
            return;
        }
        if (old == null) return; // the client does not know the map yet: the server numbers the new one
        stack.setItemDamage(world.getUniqueDataId("map"));
        MapData data = new MapData("map_" + stack.getItemDamage());
        MapData.mcc$set$scale(data, (byte) Math.min(MapData.mcc$get$scale(old) + 1, 4));
        MapData.mcc$set$xCenter(data, MapData.mcc$get$xCenter(old));
        MapData.mcc$set$zCenter(data, MapData.mcc$get$zCenter(old));
        MapData.mcc$set$dimension(data, MapData.mcc$get$dimension(old));
        data.markDirty();
        world.setItemData("map_" + stack.getItemDamage(), data);
    }
}
