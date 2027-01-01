package legacyconnector.v1_12_2.net.minecraft.world.storage;

import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;

/**
 * 1.12.2 map data (a map item's centre, scale, dimension, colours and icons), saved like other world data. A view of a modern map
 * ({@link #mcc$of}) is that map: its place, scale, colours and icons are the map's, read and written. Target icons added to a map stack ({@link #addTargetDecoration}) go into
 * the stack's legacy NBT and its modern map decorations.
 */
public class MapData extends WorldSavedData {
    // read and written through the accessors below: those of a modern map are the map's own
    private int mcc$xCenter;
    private int mcc$zCenter;
    /** The map's dimension id (Forge widened 1.12's byte to an int). */
    private int mcc$dimension;
    private boolean mcc$trackingPosition;
    /** Shows a player's copy of a map: 1.12.2 sent whether the map follows its players with it, the game does not and has false there. */
    private boolean mcc$client;
    private boolean mcc$unlimitedTracking;
    private byte mcc$scale;
    public byte[] colors = new byte[16384];
    public Map<String, MapDecoration> mapDecorations = new LinkedHashMap<>();
    public java.util.List<Object> playersArrayList = new java.util.ArrayList<>();
    private final Map<legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer, MapInfo> playersHashMap = new java.util.HashMap<>();

    /** The modern map this is a view of; null for a map a mod keeps itself. */
    public net.minecraft.world.level.saveddata.maps.MapItemSavedData mcc$live;

    public MapData(String mapName) {
        super(mapName);
    }

    public static int mcc$get$xCenter(MapData d) {
        return d.mcc$live == null ? d.mcc$xCenter : d.mcc$live.centerX;
    }

    public static void mcc$set$xCenter(MapData d, int v) {
        d.mcc$xCenter = v;
        if (d.mcc$live != null) d.mcc$live.centerX = v;
    }

    public static int mcc$get$zCenter(MapData d) {
        return d.mcc$live == null ? d.mcc$zCenter : d.mcc$live.centerZ;
    }

    public static void mcc$set$zCenter(MapData d, int v) {
        d.mcc$zCenter = v;
        if (d.mcc$live != null) d.mcc$live.centerZ = v;
    }

    public static int mcc$get$dimension(MapData d) {
        return d.mcc$live == null ? d.mcc$dimension : legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.mcc$idOf(d.mcc$live.dimension);
    }

    public static void mcc$set$dimension(MapData d, int v) {
        d.mcc$dimension = v;
        if (d.mcc$live != null) d.mcc$live.dimension = org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.anyLevelKey(v);
    }

    public static boolean mcc$get$trackingPosition(MapData d) {
        return d.mcc$live == null || d.mcc$client ? d.mcc$trackingPosition : d.mcc$live.trackingPosition;
    }

    public static void mcc$set$trackingPosition(MapData d, boolean v) {
        d.mcc$trackingPosition = v;
        if (d.mcc$live != null) d.mcc$live.trackingPosition = v;
    }

    public static boolean mcc$get$unlimitedTracking(MapData d) {
        return d.mcc$live == null ? d.mcc$unlimitedTracking : d.mcc$live.unlimitedTracking;
    }

    public static void mcc$set$unlimitedTracking(MapData d, boolean v) {
        d.mcc$unlimitedTracking = v;
        if (d.mcc$live != null) d.mcc$live.unlimitedTracking = v;
    }

    public static byte mcc$get$scale(MapData d) {
        return d.mcc$live == null ? d.mcc$scale : d.mcc$live.scale;
    }

    public static void mcc$set$scale(MapData d, byte v) {
        d.mcc$scale = v;
        if (d.mcc$live != null) d.mcc$live.scale = v;
    }

    /** A legacy view of a modern map: its icons as they are now, all else the map's own: what a mod writes is on the map. */
    public static MapData mcc$of(String name, net.minecraft.world.level.saveddata.maps.MapItemSavedData modern) {
        MapData d = new MapData(name);
        if (modern == null) return d;
        d.mcc$bind(modern);
        return d;
    }

    /** The same for a map of that world's side. A player's copy is taken to follow its players, as every map of the game's item does. */
    public static MapData mcc$of(String name, net.minecraft.world.level.saveddata.maps.MapItemSavedData modern, boolean client) {
        MapData d = mcc$of(name, modern);
        d.mcc$client = client;
        if (client) d.mcc$trackingPosition = true;
        return d;
    }

    /** The markers of a modern map. */
    private static final class Markers extends org.kylebeep.legacyconnector.core.LiveMapMarkers<MapDecoration> {
        Markers(net.minecraft.world.level.saveddata.maps.MapItemSavedData map) {
            super(map);
        }

        @Override
        protected MapDecoration old(net.minecraft.world.level.saveddata.maps.MapDecoration marker) {
            MapDecoration.Type type = MapDecoration.Type.PLAYER;
            for (MapDecoration.Type t : MapDecoration.Type.values()) if (t.mcc$modern().equals(marker.type())) type = t;
            return new MapDecoration(type, marker.x(), marker.y(), marker.rot());
        }

        @Override
        protected net.minecraft.world.level.saveddata.maps.MapDecoration today(MapDecoration marker, java.util.Optional<net.minecraft.network.chat.Component> name) {
            return new net.minecraft.world.level.saveddata.maps.MapDecoration(marker.getType().mcc$modern(), marker.getX(), marker.getY(), marker.getRotation(), name);
        }
    }

    /** Makes this show {@code modern}: the place, scale, colours and markers are that map's, read and written. What a mod's class adds stays as it is. */
    public void mcc$bind(net.minecraft.world.level.saveddata.maps.MapItemSavedData modern) {
        mcc$live = modern;
        colors = modern.colors;
        mapDecorations = new Markers(modern);
        mcc$told = null;
    }

    /** A map of the game's with what this has, which this shows from then on. */
    public net.minecraft.world.level.saveddata.maps.MapItemSavedData mcc$join() {
        var made = new net.minecraft.world.level.saveddata.maps.MapItemSavedData(mcc$get$xCenter(this), mcc$get$zCenter(this), (byte) Math.max(0, Math.min(4, mcc$get$scale(this))),
                mcc$get$trackingPosition(this), mcc$get$unlimitedTracking(this), false, org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.anyLevelKey(mcc$get$dimension(this)));
        if (colors != null && colors.length == made.colors.length) made.colors = mcc$live == null ? colors : colors.clone();
        Map<String, MapDecoration> marked = mapDecorations;
        mcc$bind(made);
        if (marked != null) marked.forEach(mapDecorations::put);
        return made;
    }

    /** A map of the game's from saved data. */
    public static net.minecraft.world.level.saveddata.maps.MapItemSavedData mcc$made(String name, net.minecraft.nbt.CompoundTag saved) {
        MapData data = new MapData(name);
        data.readFromNBT(new NBTTagCompound(saved.copy()));
        return data.mcc$join();
    }

    /** What the players who hold the map have been told of its colours; null before the first time. */
    private byte[] mcc$told;

    private void mcc$paint(int x, int y) {
        if (colors == null || colors.length != mcc$live.colors.length) return;
        mcc$live.colors = colors;
        mcc$live.setColor(x, y, colors[x + y * 128]);
        if (mcc$told != null) mcc$told[x + y * 128] = colors[x + y * 128];
    }

    @Override
    public void markDirty() {
        super.markDirty();
        if (mcc$live != null) mcc$told = org.kylebeep.legacyconnector.core.StoredMaps.tell(mcc$live, colors, mcc$told);
    }

    public void calculateMapCenter(double x, double z, int mapScale) {
        int i = 128 * (1 << mapScale);
        int j = (int) Math.floor((x + 64.0D) / (double) i);
        int k = (int) Math.floor((z + 64.0D) / (double) i);
        mcc$set$xCenter(this, j * i + i / 2 - 64);
        mcc$set$zCenter(this, k * i + i / 2 - 64);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        mcc$set$dimension(this, nbt.getInteger("dimension"));
        mcc$set$xCenter(this, nbt.getInteger("xCenter"));
        mcc$set$zCenter(this, nbt.getInteger("zCenter"));
        mcc$set$scale(this, (byte) Math.max(0, Math.min(4, nbt.getByte("scale"))));
        mcc$set$trackingPosition(this, !nbt.hasKey("trackingPosition", 1) || nbt.getBoolean("trackingPosition"));
        mcc$set$unlimitedTracking(this, nbt.getBoolean("unlimitedTracking"));
        byte[] c = nbt.getByteArray("colors");
        if (c.length == 16384) this.colors = c;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        compound.setInteger("dimension", mcc$get$dimension(this));
        compound.setInteger("xCenter", mcc$get$xCenter(this));
        compound.setInteger("zCenter", mcc$get$zCenter(this));
        compound.setByte("scale", mcc$get$scale(this));
        compound.setShort("width", (short) 128);
        compound.setShort("height", (short) 128);
        compound.setByteArray("colors", this.colors);
        compound.setBoolean("trackingPosition", mcc$get$trackingPosition(this));
        compound.setBoolean("unlimitedTracking", mcc$get$unlimitedTracking(this));
        return compound;
    }

    public void updateMapData(int x, int y) {
        // the players that hold the game's map are told by the game
        if (mcc$live != null && x >= 0 && x < 128 && y >= 0 && y < 128) {
            super.markDirty();
            mcc$paint(x, y);
        } else {
            markDirty();
        }
        for (Object o : playersArrayList) if (o instanceof MapInfo info) info.update(x, y);
    }

    /** Adds a target icon (treasure X, monument, mansion...) at a world position to a map stack. */
    public static void addTargetDecoration(ItemStack map, BlockPos target, String decorationName, MapDecoration.Type type) {
        if (map == null || map.isEmpty() || target == null || type == null) return;
        NBTTagList list = map.hasTagCompound() && map.getTagCompound().hasKey("Decorations", 9) ? map.getTagCompound().getTagList("Decorations", 10) : new NBTTagList();
        NBTTagCompound c = new NBTTagCompound();
        c.setByte("type", type.getIcon());
        c.setString("id", decorationName);
        c.setDouble("x", (double) target.getX());
        c.setDouble("z", (double) target.getZ());
        c.setDouble("rot", 180.0D);
        list.appendTag(c);
        map.setTagInfo("Decorations", list);
        try {
            var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModernLive(map);
            if (!modern.isEmpty()) {
                net.minecraft.world.level.saveddata.maps.MapItemSavedData.addTargetDecoration(modern, target.mcc$modern(), decorationName, type.mcc$modern());
            }
        } catch (RuntimeException | LinkageError e) {
            // the legacy NBT keeps the icon
        }
    }

    /** The map number of this data ({@code map_N}), or 0. */
    private int mcc$mapId() {
        try {
            return mapName != null && mapName.startsWith("map_") ? Integer.parseInt(mapName.substring(4)) : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** The tracking state of a player holding this map (made on first use). */
    public MapInfo getMapInfo(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        MapInfo info = playersHashMap.get(player);
        if (info == null) {
            info = new MapInfo(player);
            playersHashMap.put(player, info);
            playersArrayList.add(info);
        }
        return info;
    }

    /**
     * Updates the player icons: players that left or no longer carry the map are dropped, and the holder's icon (with its heading) is
     * placed where it stands, or at the map's edge when it is outside and the map tracks without limit.
     */
    public void updateVisiblePlayers(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, ItemStack mapStack) {
        if (player == null) return;
        if (!playersHashMap.containsKey(player)) getMapInfo(player);
        for (var it = playersArrayList.iterator(); it.hasNext(); ) {
            if (!(it.next() instanceof MapInfo info)) continue;
            var p = info.player;
            String name = p.getName();
            boolean holds = p.mcc$player() != null && !p.mcc$player().isRemoved() && (mapStack == null || p == player /* it ticks the map */ || legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(p).hasItemStack(mapStack) || mapStack.isOnItemFrame());
            if (!holds) {
                playersHashMap.remove(p);
                it.remove();
                mapDecorations.remove(name);
            } else if (mcc$get$trackingPosition(this) && (mapStack == null || !mapStack.isOnItemFrame()) && p.mcc$player().level() != null
                    && legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.mcc$idOf(p.mcc$player().level().dimension()) == mcc$get$dimension(this)) {
                updateDecorations(MapDecoration.Type.PLAYER, name, p.mcc$player().getX(), p.mcc$player().getZ(), p.mcc$player().getYRot());
            }
        }
        if (mapStack == null) return;
        if (mapStack.isOnItemFrame() && mcc$get$trackingPosition(this)) {
            var frame = mapStack.getItemFrame();
            BlockPos pos = frame.getHangingPosition();
            var facing = legacyconnector.v1_12_2.net.minecraft.entity.EntityHanging.mcc$get$facingDirection(frame);
            updateDecorations(MapDecoration.Type.FRAME, "frame-" + frame.getEntityId(), pos.getX(), pos.getZ(), facing == null ? 0.0D : facing.getHorizontalIndex() * 90);
        } else if (player.mcc$player() != null) {
            mcc$dropFrames(player.mcc$player().level());
        }
        if (mapStack.hasTagCompound() && mapStack.getTagCompound().hasKey("Decorations", 9)) {
            NBTTagList list = mapStack.getTagCompound().getTagList("Decorations", 10);
            for (int i = 0; i < list.tagCount(); ++i) {
                NBTTagCompound c = list.getCompoundTagAt(i);
                if (!mapDecorations.containsKey(c.getString("id"))) {
                    updateDecorations(MapDecoration.Type.byIcon(c.getByte("type")), c.getString("id"), c.getDouble("x"), c.getDouble("z"), c.getDouble("rot"));
                }
            }
        }
    }

    /** Takes off the markers of item frames that are gone or empty (1.12's frame did it itself when its map was taken out). */
    private void mcc$dropFrames(net.minecraft.world.level.Level level) {
        if (level == null || mapDecorations.isEmpty() || legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.mcc$idOf(level.dimension()) != mcc$get$dimension(this)) return;
        mapDecorations.entrySet().removeIf(e -> {
            if (e.getValue() == null || e.getValue().getType() != MapDecoration.Type.FRAME || !e.getKey().startsWith("frame-")) return false;
            try {
                return !(level.getEntity(Integer.parseInt(e.getKey().substring(6))) instanceof net.minecraft.world.entity.decoration.ItemFrame f) || f.getItem().isEmpty();
            } catch (NumberFormatException x) {
                return false; // a mod's own marker
            }
        });
    }

    private void updateDecorations(MapDecoration.Type type, String name, double worldX, double worldZ, double rotation) {
        int i = 1 << mcc$get$scale(this);
        float f = (float) (worldX - mcc$get$xCenter(this)) / i;
        float f1 = (float) (worldZ - mcc$get$zCenter(this)) / i;
        byte b0 = (byte) ((int) (f * 2.0F + 0.5D));
        byte b1 = (byte) ((int) (f1 * 2.0F + 0.5D));
        byte b2;
        if (f >= -63.0F && f1 >= -63.0F && f <= 63.0F && f1 <= 63.0F) {
            rotation = rotation + (rotation < 0.0D ? -8.0D : 8.0D);
            b2 = (byte) ((int) (rotation * 16.0D / 360.0D));
        } else {
            if (type != MapDecoration.Type.PLAYER || !mcc$get$unlimitedTracking(this) && (Math.abs(f) >= 320.0F || Math.abs(f1) >= 320.0F)) {
                mapDecorations.remove(name);
                return;
            }
            type = Math.abs(f) < 320.0F && Math.abs(f1) < 320.0F ? MapDecoration.Type.PLAYER_OFF_MAP : MapDecoration.Type.PLAYER_OFF_LIMITS;
            b2 = 0;
            if (f <= -63.0F) b0 = -128;
            if (f1 <= -63.0F) b1 = -128;
            if (f >= 63.0F) b0 = 127;
            if (f1 >= 63.0F) b1 = 127;
        }
        mapDecorations.put(name, new MapDecoration(type, b0, b1, b2));
    }

    /** The update packet for a player holding the map (null when nothing changed for it). */
    public legacyconnector.v1_12_2.net.minecraft.network.Packet<?> getMapPacket(ItemStack mapStack, legacyconnector.v1_12_2.net.minecraft.world.World worldIn,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        MapInfo info = playersHashMap.get(player);
        return info == null ? null : info.getPacket(mapStack);
    }

    /** One player's view of the map: which rectangle of colours changed since it was last sent. */
    public class MapInfo {
        public final legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player;
        private boolean isDirty = true;
        private int minX;
        private int minY;
        private int maxX = 127;
        private int maxY = 127;
        private int tick;
        public int step;

        public MapInfo(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
            this.player = player;
        }

        public legacyconnector.v1_12_2.net.minecraft.network.Packet<?> getPacket(ItemStack stack) {
            int id = stack == null || stack.isEmpty() ? mcc$mapId() : stack.mcc$rawDamage();
            if (isDirty) {
                isDirty = false;
                return new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketMaps(id, mcc$get$scale(MapData.this), mcc$get$trackingPosition(MapData.this), mapDecorations.values(),
                        colors, minX, minY, maxX + 1 - minX, maxY + 1 - minY);
            }
            return tick++ % 5 == 0 ? new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketMaps(id, mcc$get$scale(MapData.this), mcc$get$trackingPosition(MapData.this),
                    mapDecorations.values(), colors, 0, 0, 0, 0) : null;
        }

        public void update(int x, int y) {
            if (isDirty) {
                minX = Math.min(minX, x);
                minY = Math.min(minY, y);
                maxX = Math.max(maxX, x);
                maxY = Math.max(maxY, y);
            } else {
                isDirty = true;
                minX = x;
                minY = y;
                maxX = x;
                maxY = y;
            }
        }
    }
}
