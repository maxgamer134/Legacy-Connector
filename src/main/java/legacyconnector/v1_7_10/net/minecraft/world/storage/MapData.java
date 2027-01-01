package legacyconnector.v1_7_10.net.minecraft.world.storage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.WorldSavedData;

/**
 * A map's saved data in the 1.7.10 format (centre, dimension, scale, 128x128 colour ids), as mods' own map items store it
 * (they subclass it and call {@code super.readFromNBT/writeToNBT}). Vanilla maps are the modern ones.
 */
public class MapData extends WorldSavedData {
    // read and written through the accessors below: those of a modern map are the map's own
    private int mcc$xCenter;
    private int mcc$zCenter;
    /** Forge widened it to an int (dimension ids above 127). */
    private int mcc$dimension;
    private byte mcc$scale;
    public byte[] colors = new byte[16384];
    public List playersArrayList = new ArrayList();
    public Map playersHashMap = new HashMap();
    public Map playersVisibleOnMap = new LinkedHashMap();

    /** The modern map this is a view of; null for a map a mod keeps itself. */
    public net.minecraft.world.level.saveddata.maps.MapItemSavedData mcc$live;

    public MapData(String name) {
        super(name);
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
        return d.mcc$live == null ? d.mcc$dimension : legacyconnector.v1_7_10.net.minecraft.world.WorldProvider.dimensionId(d.mcc$live.dimension);
    }

    public static void mcc$set$dimension(MapData d, int v) {
        d.mcc$dimension = v;
        if (d.mcc$live != null) d.mcc$live.dimension = org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.anyLevelKey(v);
    }

    public static byte mcc$get$scale(MapData d) {
        return d.mcc$live == null ? d.mcc$scale : d.mcc$live.scale;
    }

    public static void mcc$set$scale(MapData d, byte v) {
        d.mcc$scale = v;
        if (d.mcc$live != null) d.mcc$live.scale = v;
    }

    /** The markers of a modern map. */
    private static final class Markers extends org.kylebeep.legacyconnector.core.LiveMapMarkers<MapCoord> {
        /** 1.7.10 named a marker by its place in the picture of markers; the game's types are in the same order. */
        private static final List<net.minecraft.core.Holder<net.minecraft.world.level.saveddata.maps.MapDecorationType>> TYPES = List.of(
                net.minecraft.world.level.saveddata.maps.MapDecorationTypes.PLAYER, net.minecraft.world.level.saveddata.maps.MapDecorationTypes.FRAME,
                net.minecraft.world.level.saveddata.maps.MapDecorationTypes.RED_MARKER, net.minecraft.world.level.saveddata.maps.MapDecorationTypes.BLUE_MARKER,
                net.minecraft.world.level.saveddata.maps.MapDecorationTypes.TARGET_X, net.minecraft.world.level.saveddata.maps.MapDecorationTypes.TARGET_POINT,
                net.minecraft.world.level.saveddata.maps.MapDecorationTypes.PLAYER_OFF_MAP, net.minecraft.world.level.saveddata.maps.MapDecorationTypes.PLAYER_OFF_LIMITS);
        private final MapData of;

        Markers(MapData of, net.minecraft.world.level.saveddata.maps.MapItemSavedData map) {
            super(map);
            this.of = of;
        }

        @Override
        protected MapCoord old(net.minecraft.world.level.saveddata.maps.MapDecoration marker) {
            return of.new MapCoord((byte) Math.max(0, TYPES.indexOf(marker.type())), marker.x(), marker.y(), marker.rot());
        }

        @Override
        protected net.minecraft.world.level.saveddata.maps.MapDecoration today(MapCoord marker, java.util.Optional<net.minecraft.network.chat.Component> name) {
            int type = marker.iconSize & 255;
            return new net.minecraft.world.level.saveddata.maps.MapDecoration(TYPES.get(type < TYPES.size() ? type : 0), marker.centerX, marker.centerZ, marker.iconRotation, name);
        }
    }

    /** Makes this show {@code modern}: the place, scale, colours and markers are that map's, read and written. What a mod's class adds stays as it is. */
    public void mcc$bind(net.minecraft.world.level.saveddata.maps.MapItemSavedData modern) {
        mcc$live = modern;
        colors = modern.colors;
        playersVisibleOnMap = new Markers(this, modern);
        mcc$told = null;
    }

    /** A map of the game's with what this has, which this shows from then on. */
    public net.minecraft.world.level.saveddata.maps.MapItemSavedData mcc$join() {
        var made = new net.minecraft.world.level.saveddata.maps.MapItemSavedData(mcc$get$xCenter(this), mcc$get$zCenter(this), (byte) Math.max(0, Math.min(4, mcc$get$scale(this))),
                true, false, false, org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.anyLevelKey(mcc$get$dimension(this)));
        if (colors != null && colors.length == made.colors.length) made.colors = mcc$live == null ? colors : colors.clone();
        Map<?, ?> marked = playersVisibleOnMap;
        mcc$bind(made);
        if (marked != null) marked.forEach((id, marker) -> playersVisibleOnMap.put(id, marker));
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

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        // saved by vanilla as a byte, by Forge as an int
        mcc$set$dimension(this, tag.getTagId("dimension") == 1 ? tag.getByte("dimension") : tag.getInteger("dimension"));
        mcc$set$xCenter(this, tag.getInteger("xCenter"));
        mcc$set$zCenter(this, tag.getInteger("zCenter"));
        mcc$set$scale(this, (byte) Math.max(0, Math.min(4, tag.getByte("scale"))));
        int width = tag.getShort("width");
        int height = tag.getShort("height");
        byte[] saved = tag.getByteArray("colors");
        if (width == 128 && height == 128 && saved.length == 16384) {
            colors = saved;
            return;
        }
        colors = new byte[16384];
        int offX = (128 - width) / 2;
        int offZ = (128 - height) / 2;
        for (int z = 0; z < height; z++) {
            int mz = z + offZ;
            if (mz < 0 || mz >= 128) continue;
            for (int x = 0; x < width; x++) {
                int mx = x + offX;
                int from = x + z * width;
                if (mx >= 0 && mx < 128 && from < saved.length) colors[mx + mz * 128] = saved[from];
            }
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        tag.setInteger("dimension", mcc$get$dimension(this));
        tag.setInteger("xCenter", mcc$get$xCenter(this));
        tag.setInteger("zCenter", mcc$get$zCenter(this));
        tag.setByte("scale", mcc$get$scale(this));
        tag.setShort("width", (short) 128);
        tag.setShort("height", (short) 128);
        tag.setByteArray("colors", colors);
    }

    /** A column of the map changed: saved with the map, and queued for every player's next update packet. */
    public void setColumnDirty(int x, int minZ, int maxZ) {
        if (mcc$live != null && x >= 0 && x < 128) {
            super.markDirty();
            for (int z = Math.max(0, minZ); z <= maxZ && z < 128; z++) mcc$paint(x, z);
        } else {
            markDirty();
        }
        mcc$tellHolders(x, minZ, maxZ);
    }

    /** The holders this keeps itself, those of a mod's own map item, get the column with their next packets. */
    public void mcc$tellHolders(int x, int minZ, int maxZ) {
        for (Object o : playersArrayList) {
            MapInfo info = (MapInfo) o;
            if (info.field_76209_b[x] < 0 || info.field_76209_b[x] > minZ) info.field_76209_b[x] = minZ;
            if (info.field_76210_c[x] < 0 || info.field_76210_c[x] < maxZ) info.field_76210_c[x] = maxZ;
        }
    }

    /** The tracking record of a player holding this map (created on first use). */
    @SuppressWarnings("unchecked")
    public MapInfo func_82568_a(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        MapInfo info = (MapInfo) playersHashMap.get(player);
        if (info == null) {
            info = new MapInfo(player);
            playersHashMap.put(player, info);
            playersArrayList.add(info);
        }
        return info;
    }

    /** Updates the player markers: every player carrying the map in this dimension, players who dropped it leave. */
    @SuppressWarnings("unchecked")
    public void updateVisiblePlayers(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        func_82568_a(player);
        if (!player.inventory.hasItemStack(stack)) playersVisibleOnMap.remove(player.getCommandSenderName());
        for (int i = 0; i < playersArrayList.size(); i++) {
            MapInfo info = (MapInfo) playersArrayList.get(i);
            var holder = info.entityplayerObj;
            boolean onFrame = stack != null && stack.isOnItemFrame();
            if (!legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$isDead(holder) && (holder == player || holder.inventory.hasItemStack(stack) || onFrame)) {
                if (!onFrame && legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$dimension(holder) == mcc$get$dimension(this)) {
                    mcc$marker(0, legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$worldObj(holder), holder.getCommandSenderName(), holder.mcc$x(), holder.mcc$z(),
                            legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$rotationYaw(holder));
                }
            } else {
                playersHashMap.remove(holder);
                playersArrayList.remove(info);
                i--;
            }
        }
    }

    /** Places (or moves) a marker; off the map it becomes a small edge marker, far off it is dropped. In the nether it spins. */
    @SuppressWarnings("unchecked")
    private void mcc$marker(int type, legacyconnector.v1_7_10.net.minecraft.world.World world, String name, double x, double z, double rotation) {
        int step = 1 << mcc$get$scale(this);
        float fx = (float) (x - mcc$get$xCenter(this)) / step;
        float fz = (float) (z - mcc$get$zCenter(this)) / step;
        byte px = (byte) (int) (fx * 2.0F + 0.5D);
        byte pz = (byte) (int) (fz * 2.0F + 0.5D);
        final byte edge = 63;
        byte rot;
        if (fx >= -edge && fz >= -edge && fx <= edge && fz <= edge) {
            rotation += rotation < 0.0D ? -8.0D : 8.0D;
            rot = (byte) (int) (rotation * 16.0D / 360.0D);
            if (mcc$get$dimension(this) < 0 && world != null) {
                int k = (int) (world.getWorldInfo().getWorldTime() / 10L);
                rot = (byte) (k * k * 34187121 + k * 121 >> 15 & 15);
            }
        } else {
            if (Math.abs(fx) >= 320.0F || Math.abs(fz) >= 320.0F) {
                playersVisibleOnMap.remove(name);
                return;
            }
            type = 6;
            rot = 0;
            if (fx <= -edge) px = (byte) (edge * 2 + 2.5D);
            if (fz <= -edge) pz = (byte) (edge * 2 + 2.5D);
            if (fx >= edge) px = (byte) (edge * 2 + 1);
            if (fz >= edge) pz = (byte) (edge * 2 + 1);
        }
        playersVisibleOnMap.put(name, new MapCoord((byte) type, px, pz, rot));
    }

    /** The next update packet for the player (scale, markers or a changed colour column), or null when nothing changed. */
    public byte[] getUpdatePacketData(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, legacyconnector.v1_7_10.net.minecraft.world.World world,
            legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        MapInfo info = (MapInfo) playersHashMap.get(player);
        return info == null ? null : info.getPlayersOnMap(stack);
    }

    /** Applies an update packet on the client: 0 a colour column, 1 the markers, 2 the scale. */
    @SuppressWarnings("unchecked")
    public void updateMPMapData(byte[] data) {
        if (data == null || data.length == 0) return;
        if (data[0] == 0 && data.length >= 3) {
            int x = data[1] & 255;
            int z = data[2] & 255;
            for (int k = 0; k < data.length - 3; k++) {
                int at = (k + z) * 128 + x;
                if (at >= 0 && at < colors.length) colors[at] = data[k + 3];
            }
            markDirty();
        } else if (data[0] == 1) {
            playersVisibleOnMap.clear();
            for (int i = 0; i < (data.length - 1) / 3; i++) {
                byte size = (byte) (data[i * 3 + 1] >> 4);
                byte cx = data[i * 3 + 2];
                byte cz = data[i * 3 + 3];
                byte rot = (byte) (data[i * 3 + 1] & 15);
                playersVisibleOnMap.put("icon-" + i, new MapCoord(size, cx, cz, rot));
            }
        } else if (data[0] == 2 && data.length >= 2) {
            mcc$set$scale(this, data[1]);
        }
    }

    /** A marker on the map: icon type, position (-128..127 from the centre in half pixels) and rotation (0..15). */
    public class MapCoord {
        public byte iconSize;
        public byte centerX;
        public byte centerZ;
        public byte iconRotation;

        public MapCoord(byte iconSize, byte centerX, byte centerZ, byte iconRotation) {
            this.iconSize = iconSize;
            this.centerX = centerX;
            this.centerZ = centerZ;
            this.iconRotation = iconRotation;
        }
    }

    /** What one player was last sent of this map: the dirty column ranges and the markers. */
    public class MapInfo {
        public final legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer entityplayerObj;
        public int[] field_76209_b = new int[128];
        public int[] field_76210_c = new int[128];
        private int currentRandomNumber;
        private int ticksUntilPlayerLocationMapUpdate;
        private byte[] lastPlayerLocationOnMap;
        /** How many ticks the player has held the map (updates are sent every few). */
        public int field_82569_d;
        private boolean field_82570_i;

        public MapInfo(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
            this.entityplayerObj = player;
            for (int i = 0; i < 128; i++) {
                field_76209_b[i] = 0;
                field_76210_c[i] = 127;
            }
        }

        public byte[] getPlayersOnMap(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
            if (!field_82570_i) {
                field_82570_i = true;
                return new byte[] {2, mcc$get$scale(MapData.this)};
            }
            if (--ticksUntilPlayerLocationMapUpdate < 0) {
                ticksUntilPlayerLocationMapUpdate = 4;
                byte[] markers = new byte[playersVisibleOnMap.size() * 3 + 1];
                markers[0] = 1;
                int i = 0;
                for (Object o : playersVisibleOnMap.values()) {
                    MapCoord c = (MapCoord) o;
                    markers[i * 3 + 1] = (byte) (c.iconSize << 4 | c.iconRotation & 15);
                    markers[i * 3 + 2] = c.centerX;
                    markers[i * 3 + 3] = c.centerZ;
                    i++;
                }
                boolean same = stack == null || !stack.isOnItemFrame();
                if (lastPlayerLocationOnMap != null && lastPlayerLocationOnMap.length == markers.length) {
                    for (int j = 0; j < markers.length; j++) {
                        if (markers[j] != lastPlayerLocationOnMap[j]) {
                            same = false;
                            break;
                        }
                    }
                } else {
                    same = false;
                }
                if (!same) {
                    lastPlayerLocationOnMap = markers;
                    return markers;
                }
            }
            int x = currentRandomNumber++ * 11 % 128;
            if (field_76209_b[x] >= 0) {
                int length = field_76210_c[x] - field_76209_b[x] + 1;
                int z = field_76209_b[x];
                byte[] column = new byte[length + 3];
                column[0] = 0;
                column[1] = (byte) x;
                column[2] = (byte) z;
                for (int k = 0; k < column.length - 3; k++) column[k + 3] = colors[(k + z) * 128 + x];
                field_76210_c[x] = -1;
                field_76209_b[x] = -1;
                return column;
            }
            return null;
        }
    }
}
