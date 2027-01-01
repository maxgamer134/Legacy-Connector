package legacyconnector.v1_12_2.net.minecraft.item;

import legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.storage.MapData;

/**
 * 1.12.2 filled map: its metadata is the map id. Data a mod stored itself ({@code World.setData("map_<id>", ...)}) comes first; else the map's data is
 * the modern map's ({@code MapItemSavedData}), read into a legacy {@link MapData} view. New maps, biome previews (explorer maps) and drawing are the modern map item's. A mod's own map item works as in 1.12.2: held,
 * it tracks the players, draws the terrain into its {@link #getMapData data} and makes the packet that carries it to the holder.
 */
public class ItemMap extends ItemMapBase {
    protected ItemMap() {
        setHasSubtypes(true);
    }

    private static net.minecraft.world.item.ItemStack modern(ItemStack stack) {
        var m = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModernLive(stack);
        if (m.isEmpty() || m.get(net.minecraft.core.component.DataComponents.MAP_ID) == null) {
            m = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FILLED_MAP);
            m.set(net.minecraft.core.component.DataComponents.MAP_ID, new net.minecraft.world.level.saveddata.maps.MapId(stack.mcc$rawDamage()));
        }
        return m;
    }

    /** A new filled map centred on a position (the modern map item makes and registers its data). */
    public static ItemStack setupNewMap(World worldIn, double worldX, double worldZ, byte scale, boolean trackingPosition, boolean unlimitedTracking) {
        var level = worldIn == null ? null : worldIn.mcc$level();
        if (level == null) return ItemStack.EMPTY;
        var made = net.minecraft.world.item.MapItem.create(level, (int) Math.floor(worldX), (int) Math.floor(worldZ), scale, trackingPosition, unlimitedTracking);
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(made);
    }

    /** What a mod stored under {@code map_<mapId>} in the world's saved data ({@code World.setData}), or null. */
    private static MapData mcc$own(int mapId, World worldIn) {
        return worldIn.loadData(MapData.class, "map_" + mapId) instanceof MapData data ? data : null;
    }

    /** The data of map {@code mapId} (null when there is no such map). */
    public static MapData loadMapData(int mapId, World worldIn) {
        if (worldIn == null) return null;
        // 1.12.2 read this from the world's saved data, where mods put their own
        MapData own = mcc$own(mapId, worldIn);
        if (own != null) return own;
        var level = worldIn.mcc$level();
        if (level == null) return null;
        var id = new net.minecraft.world.level.saveddata.maps.MapId(mapId);
        var data = net.minecraft.world.item.MapItem.getSavedData(id, level);
        return data == null ? null : MapData.mcc$of(id.key(), data, level.isClientSide());
    }

    /** The data of the map a stack shows (null when the map has none yet). */
    public MapData getMapData(ItemStack stack, World worldIn) {
        if (worldIn == null || stack == null || stack.isEmpty()) return null;
        // a mod's map: what is stored under its number is the map's data (the game's own map keeps the modern map's)
        if (mcc$vanillaModern == null) {
            MapData own = mcc$own(stack.getMetadata(), worldIn);
            if (own != null) return own;
        }
        var level = worldIn.mcc$level();
        if (level == null) return null;
        var m = modern(stack);
        var data = net.minecraft.world.item.MapItem.getSavedData(m, level);
        if (data == null && mcc$vanillaModern == null && level instanceof net.minecraft.server.level.ServerLevel server) {
            // 1.12.2 made the map of a stack that had none: scale 3, around the spawn point
            var spawn = server.getSharedSpawnPos();
            data = net.minecraft.world.level.saveddata.maps.MapItemSavedData.createFresh(spawn.getX(), spawn.getZ(), (byte) 3, false, false, server.dimension());
            var made = new net.minecraft.world.level.saveddata.maps.MapId(worldIn.getUniqueDataId("map"));
            server.setMapData(made, data);
            stack.setItemDamage(made.id());
            return MapData.mcc$of(made.key(), data);
        }
        if (data == null) return mcc$own(stack.getMetadata(), worldIn);
        var id = m.get(net.minecraft.core.component.DataComponents.MAP_ID);
        String name = id == null ? "map_" + stack.mcc$rawDamage() : id.key();
        // what the mods have the map with already, which may be a class of their own
        MapData known = level instanceof net.minecraft.server.level.ServerLevel server
                ? legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage.mcc$of(server.getServer().overworld()).mcc$showing(name, data) : null;
        return known != null ? known : MapData.mcc$of(name, data, level.isClientSide());
    }

    /** Draws the biomes of the map's area into it (explorer maps): the modern map item's preview. */
    public static void renderBiomePreviewMap(World worldIn, ItemStack map) {
        if (worldIn == null || !(worldIn.mcc$level() instanceof net.minecraft.server.level.ServerLevel level) || map == null || map.isEmpty()) return;
        net.minecraft.world.item.MapItem.renderBiomePreviewMap(level, modern(map));
    }

    /** Redraws the part of the map around an entity holding it (the modern map item's drawing). */
    public void updateMapData(World worldIn, legacyconnector.v1_12_2.net.minecraft.entity.Entity viewer, MapData data) {
        var level = worldIn == null ? null : worldIn.mcc$level();
        if (level == null || viewer == null || viewer.mcc$entity == null || data == null) return;
        if (data.mcc$live == null) {
            // the mod's own data, whatever its name: the terrain goes into it
            org.kylebeep.legacyconnector.v1_12_2.bridge.Maps1122.scan(level, viewer.mcc$entity, data);
            return;
        }
        ((net.minecraft.world.item.MapItem) net.minecraft.world.item.Items.FILLED_MAP).update(level, viewer.mcc$entity, data.mcc$live);
    }

    /** A map stack tracked by its holder (the modern map item ticks the tracking itself). */
    @Override
    public void onUpdate(ItemStack stack, World worldIn, legacyconnector.v1_12_2.net.minecraft.entity.Entity entityIn, int itemSlot, boolean isSelected) {
        var level = worldIn == null ? null : worldIn.mcc$level();
        if (level == null || entityIn == null || entityIn.mcc$entity == null) return;
        if (mcc$vanillaModern == null) {
            if (level.isClientSide) return;
            MapData data = getMapData(stack, worldIn);
            if (data == null) return;
            var player = entityIn instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer p ? p : null;
            if (player != null && data.mcc$live == null) data.updateVisiblePlayers(player, stack);
            if (isSelected || player != null && mcc$same(player.getHeldItemOffhand(), stack)) updateMapData(worldIn, entityIn, data);
            return;
        }
        if (stack.mcc$backing() != null) return;
        net.minecraft.world.item.Items.FILLED_MAP.inventoryTick(modern(stack), level, entityIn.mcc$entity, itemSlot, isSelected);
    }

    private static boolean mcc$same(ItemStack a, ItemStack b) {
        return a == b || a != null && b != null && a.mcc$backing() != null && a.mcc$backing() == b.mcc$backing();
    }

    /** What changed on a mod's map since the player was last told, or null (the modern map item sends the vanilla map itself). */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.network.Packet<?> createMapDataPacket(ItemStack stack, World worldIn,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        if (mcc$vanillaModern != null || stack == null || stack.isEmpty()) return null;
        MapData data = getMapData(stack, worldIn);
        if (data == null) return null;
        return data.mcc$live != null ? org.kylebeep.legacyconnector.v1_12_2.bridge.Maps1122.livePacket(data, stack, player) : data.getMapPacket(stack, worldIn, player);
    }

    /** Advanced tooltips name the scale of a mod's map (the game's own map has its own lines). */
    @Override
    public void addInformation(ItemStack stack, World worldIn, java.util.List<String> tooltip,
            legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag flagIn) {
        if (mcc$vanillaModern != null) {
            super.addInformation(stack, worldIn, tooltip, flagIn);
            return;
        }
        if (!flagIn.isAdvanced()) return;
        MapData data = worldIn == null ? null : getMapData(stack, worldIn);
        if (data != null) {
            tooltip.add(I18n.translateToLocalFormatted("filled_map.scale", 1 << MapData.mcc$get$scale(data)));
            tooltip.add(I18n.translateToLocalFormatted("filled_map.level", MapData.mcc$get$scale(data), 4));
        } else {
            tooltip.add(I18n.translateToLocal("filled_map.unknown"));
        }
    }

    /** A map crafted to another scale, or with player markers, gets data of its own (the recipe leaves a tag that says which). */
    @Override
    public void onCreated(ItemStack stack, World worldIn, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer playerIn) {
        var tag = stack.getTagCompound();
        if (tag == null) return;
        if (tag.hasKey("map_scale_direction", 99)) {
            scaleMap(stack, worldIn, tag.getInteger("map_scale_direction"));
            tag.removeTag("map_scale_direction");
        } else if (tag.getBoolean("map_tracking_position")) {
            enableMapTracking(stack, worldIn);
            tag.removeTag("map_tracking_position");
        }
    }

    /** Gives a map new data that many steps larger (or smaller) around the same place. */
    protected static void scaleMap(ItemStack stack, World worldIn, int scale) {
        MapData own = mcc$setByMod(stack, worldIn);
        if (own != null) {
            MapData made = mcc$renumber(stack, worldIn);
            MapData.mcc$set$scale(made, (byte) Math.max(0, Math.min(4, MapData.mcc$get$scale(own) + scale)));
            MapData.mcc$set$trackingPosition(made, MapData.mcc$get$trackingPosition(own));
            made.calculateMapCenter(MapData.mcc$get$xCenter(own), MapData.mcc$get$zCenter(own), MapData.mcc$get$scale(made));
            MapData.mcc$set$dimension(made, MapData.mcc$get$dimension(own));
            made.markDirty();
            worldIn.setData(made.mapName, made);
            return;
        }
        var old = mcc$modernData(stack, worldIn);
        if (old == null) return;
        byte size = (byte) Math.max(0, Math.min(4, old.scale + scale));
        mcc$renumber(stack, worldIn, net.minecraft.world.level.saveddata.maps.MapItemSavedData.createFresh(old.centerX, old.centerZ, size,
                old.trackingPosition, false, old.dimension));
    }

    /** Gives a map new data of the same place and scale that shows the players. */
    protected static void enableMapTracking(ItemStack stack, World worldIn) {
        MapData own = mcc$setByMod(stack, worldIn);
        if (own != null) {
            MapData made = mcc$renumber(stack, worldIn);
            MapData.mcc$set$trackingPosition(made, true);
            MapData.mcc$set$xCenter(made, MapData.mcc$get$xCenter(own));
            MapData.mcc$set$zCenter(made, MapData.mcc$get$zCenter(own));
            MapData.mcc$set$scale(made, MapData.mcc$get$scale(own));
            MapData.mcc$set$dimension(made, MapData.mcc$get$dimension(own));
            made.markDirty();
            worldIn.setData(made.mapName, made);
            return;
        }
        var old = mcc$modernData(stack, worldIn);
        if (old == null) return;
        // the centre lies on the grid of its scale, so the game's factory gives the same one back
        mcc$renumber(stack, worldIn, net.minecraft.world.level.saveddata.maps.MapItemSavedData.createFresh(old.centerX, old.centerZ, old.scale, true, false,
                old.dimension));
    }

    private static net.minecraft.world.level.saveddata.maps.MapItemSavedData mcc$modernData(ItemStack stack, World worldIn) {
        var level = worldIn == null ? null : worldIn.mcc$level();
        return level instanceof net.minecraft.server.level.ServerLevel ? net.minecraft.world.item.MapItem.getSavedData(modern(stack), level) : null;
    }

    /** The mod's own data of this map, or null: for the game's own item only when there is no modern map of the number, as {@link #getMapData} shows it. */
    private static MapData mcc$setByMod(ItemStack stack, World worldIn) {
        return stack.getItem().mcc$vanillaModern == null || mcc$modernData(stack, worldIn) == null ? mcc$own(stack.getMetadata(), worldIn) : null;
    }

    /** Empty data of a mod's under a number of its own, which the stack has from now on. */
    private static MapData mcc$renumber(ItemStack stack, World worldIn) {
        stack.setItemDamage(worldIn.getUniqueDataId("map"));
        return new MapData("map_" + stack.getMetadata());
    }

    private static void mcc$renumber(ItemStack stack, World worldIn, net.minecraft.world.level.saveddata.maps.MapItemSavedData data) {
        var server = (net.minecraft.server.level.ServerLevel) worldIn.mcc$level();
        var id = server.getFreeMapId();
        server.setMapData(id, data);
        stack.setItemDamage(id.id());
    }

    /** The colour of the map's markings on its icon: the stack's own, else the usual brown. */
    public static int getColor(ItemStack stack) {
        var display = stack.getSubCompound("display");
        return display != null && display.hasKey("MapColor", 99) ? 0xFF000000 | display.getInteger("MapColor") & 0xFFFFFF : -12173266;
    }
}
