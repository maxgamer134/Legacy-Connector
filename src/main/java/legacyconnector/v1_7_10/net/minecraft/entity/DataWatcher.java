package legacyconnector.v1_7_10.net.minecraft.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost;

/**
 * 1.7.10 DataWatcher: typed values by id that the server syncs to clients. Values a mod adds live here; for a legacy
 * entity backed by a host, every change is pushed to the host's single synced compound, which clients read back.
 * The vanilla slots (0 flags, 1 air, 6 health, an item entity's 10: its stack) read and write the modern entity's real state.
 */
public class DataWatcher {
    public Entity field_151511_a;
    private final Map<Integer, WatchableObject> watched = new TreeMap<>();
    private boolean isBlank = true;
    private boolean objectChanged;

    public DataWatcher(Entity owner) {
        this.field_151511_a = owner;
    }

    /** The data type number of each value class (Forge-era mods read it to add their own). */
    public static final java.util.HashMap dataTypes = new java.util.HashMap();

    static {
        dataTypes.put(Byte.class, 0);
        dataTypes.put(Short.class, 1);
        dataTypes.put(Integer.class, 2);
        dataTypes.put(Float.class, 3);
        dataTypes.put(String.class, 4);
        dataTypes.put(ItemStack.class, 5);
        dataTypes.put(ChunkCoordinates.class, 6);
    }

    /** Phantom: redirected to {@link #mcc$get$watchedObjects} (the live table of the watched values by id). */
    @Deprecated
    public Map watchedObjects;

    public static Map mcc$get$watchedObjects(DataWatcher w) {
        return w.watched;
    }

    public void addObject(int id, Object value) {
        int type = typeOf(value);
        if (type < 0) throw new IllegalArgumentException("Unknown data type: " + (value == null ? "null" : value.getClass()));
        if (id > 31) throw new IllegalArgumentException("Data value id is too big with " + id + "! (Max is 31)");
        // 1.7.10 living entities register slot 7 (the potion colour, never read here); 1.5.2 and 1.6.4 mods that extend EntityLiving use it for their own data
        // (Mystcraft's linkbook entity), so their registration replaces the shim's instead of failing the construction.
        if (watched.containsKey(id) && id != 7 && !soft.remove(id)) {
            // The real game threw here. In this layer a slot the shim registers for the version it emulates may be one the mod's version never had
            // (a 1.6.4 EntityZombie subclass adding 12 to 14 itself; Railcraft's carts adding 20), and a mod must not fail to construct over it: its value replaces the shim's.
            if (DUPLICATES.add(field_151511_a == null ? "?" : field_151511_a.getClass().getName() + "#" + id)) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/DataWatcher").warn("{} registers data watcher id {} twice; the later value replaces the earlier one",
                        field_151511_a == null ? "?" : field_151511_a.getClass().getName(), id);
            }
        }
        // the shim's living entities have registered theirs by now: the slot is the mod's from here on, not the health, name or potion effects
        if (id >= 6 && id <= 11 && watched.containsKey(id)) taken |= 1 << id;
        watched.put(id, new WatchableObject(type, id, value));
        isBlank = false;
        mcc$added(id);
    }

    /** Whether the entity has registered its own values: what comes later is a mod's. */
    private boolean mcc$ownDone;
    /** The ids (a bit each) of a game's entity that a client seeing it anew needs, and those changed since they were last sent. */
    private int mcc$foreign, mcc$unsent;
    /** The ids added since the last sending: they go with the next change, as a new value of 1.7.10 did. */
    private int mcc$new;

    /** The entity is made; mods may add to it now. */
    public void mcc$ownDone() {
        mcc$ownDone = true;
    }

    private void mcc$added(int id) {
        if (!mcc$ownDone || id < 0) return;
        mcc$foreign |= 1 << id;
        mcc$new |= 1 << id;
        // nobody else would send a player its own: the game's changes, which took a new value along, go another way today
        if (modern() instanceof net.minecraft.server.level.ServerPlayer player) {
            mcc$unsent |= 1 << id;
            org.kylebeep.legacyconnector.core.ForeignData.changed(player);
        }
    }

    /** Server: the values of a game's entity changed since the last call, null when there are none. */
    public CompoundTag mcc$takeUnsent() {
        if (mcc$unsent == 0) return null;
        int ids = mcc$unsent | mcc$new;
        mcc$unsent = mcc$new = 0;
        return mcc$some(ids);
    }

    /** Server: the values of a game's entity that its own data does not hold, null when there are none. */
    public CompoundTag mcc$foreignValues() {
        return mcc$some(mcc$foreign);
    }

    private CompoundTag mcc$some(int ids) {
        if (ids == 0) return null;
        CompoundTag tag = mcc$toTag();
        for (String key : List.copyOf(tag.getAllKeys())) {
            int id = Integer.parseInt(key);
            if (id < 0 || (ids & 1 << id) == 0) tag.remove(key);
        }
        return tag.isEmpty() ? null : tag;
    }

    /** Client: values of a game's entity from the server; one that was not added here is left out, as 1.7.10 did. */
    public void mcc$receive(CompoundTag tag) {
        for (String key : List.copyOf(tag.getAllKeys())) {
            if (!key.equals("0") && !watched.containsKey(Integer.parseInt(key))) tag.remove(key);
        }
        mcc$fromTag(tag);
    }

    /** The slots 6 to 11 (a bit each) a mod's own class registered over the shim's: what a living entity of its game version did not have there. */
    private int taken;

    /** Whether the slot is one of a living entity's own, which the modern entity holds and syncs. */
    private boolean living(int id) {
        return (taken & 1 << id) == 0;
    }

    /**
     * A slot the shim registers for 1.7.10 behaviour that older versions never had (the minecart's display tile, ids 20 to 22): a 1.4.7 to 1.6.4 mod's
     * subclass that uses the same id for its own data replaces it instead of failing with "Duplicate id value" (Railcraft's carts).
     */
    public void mcc$addSoftObject(int id, Object value) {
        addObject(id, value);
        soft.add(id);
    }

    private static final java.util.Set<String> DUPLICATES = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final java.util.Set<Integer> soft = new java.util.HashSet<>();

    public void addObjectByDataType(int id, int type) {
        WatchableObject o = new WatchableObject(type, id, null);
        watched.put(id, o);
        isBlank = false;
        mcc$added(id);
    }

    public byte getWatchableObjectByte(int id) {
        if (id == 0) {
            var m = modern();
            if (m != null) return (byte) (mcc$flags(m) | mcc$ownFlags());
        }
        if (id == 11 && living(id) && modern() instanceof net.minecraft.world.entity.Mob mob) return (byte) (mob.isCustomNameVisible() ? 1 : 0);
        // 1.7.10 EntityLivingBase.updatePotionEffects kept slot 8 at 1 while every active effect was ambient (beacon)
        if (id == 8 && living(id) && modern() instanceof LivingEntity l && l.level() != null) {
            var active = l.getActiveEffects();
            if (active.isEmpty()) return 0;
            for (var e : active) if (!e.isAmbient()) return 0;
            return 1;
        }
        Object v = value(id);
        return v instanceof Number n ? n.byteValue() : 0;
    }

    public short getWatchableObjectShort(int id) {
        if (id == 1) {
            var m = modern();
            if (m != null) return (short) field_151511_a.mcc$readAir();
        }
        Object v = value(id);
        return v instanceof Number n ? n.shortValue() : 0;
    }

    public int getWatchableObjectInt(int id) {
        // 1.7.10 EntityLivingBase.updatePotionEffects kept slot 7 at the average colour of the active effects (0 without any);
        // clients and mods (frozen-ice overlays, potion particles) read it
        if (id == 7 && living(id) && modern() instanceof LivingEntity l && l.level() != null) {
            float r = 0, g = 0, b = 0, total = 0;
            for (var e : l.getActiveEffects()) {
                int color = e.getEffect().value().getColor();
                for (int i = 0; i <= e.getAmplifier(); i++) {
                    r += (color >> 16 & 255) / 255.0F;
                    g += (color >> 8 & 255) / 255.0F;
                    b += (color & 255) / 255.0F;
                    total++;
                }
            }
            return total == 0 ? 0 : (int) (r / total * 255.0F) << 16 | (int) (g / total * 255.0F) << 8 | (int) (b / total * 255.0F);
        }
        Object v = value(id);
        return v instanceof Number n ? n.intValue() : 0;
    }

    public float getWatchableObjectFloat(int id) {
        if (id == 6 && living(id) && modern() instanceof LivingEntity l) return l.getHealth();
        Object v = value(id);
        return v instanceof Number n ? n.floatValue() : 0.0F;
    }

    public String getWatchableObjectString(int id) {
        if (id == 10 && living(id) && modern() instanceof net.minecraft.world.entity.Mob mob) return mob.getCustomName() == null ? "" : mob.getCustomName().getString();
        Object v = value(id);
        return v instanceof String s ? s : "";
    }

    /** EntityItem's slot 10, its stack: the modern item entity holds and syncs it (mods' copies of the item tick read it from here). */
    private EntityItem mcc$itemSlot(int id) {
        return id == 10 && field_151511_a instanceof EntityItem item ? item : null;
    }

    public ItemStack getWatchableObjectItemStack(int id) {
        var item = mcc$itemSlot(id);
        if (item != null) return item.mcc$watchedStack();
        Object v = value(id);
        return v instanceof ItemStack s ? s : null;
    }

    public ChunkCoordinates mcc$getCoordinates(int id) {
        Object v = value(id);
        return v instanceof ChunkCoordinates c ? c : null;
    }

    public void updateObject(int id, Object value) {
        var item = mcc$itemSlot(id);
        if (item != null && (value == null || value instanceof ItemStack)) {
            item.mcc$watch((ItemStack) value);
            return;
        }
        var m = modern();
        if (m != null) {
            if (id == 0 && value instanceof Number n) {
                mcc$setFlags(m, n.byteValue());
                mcc$setOwnFlags(n.byteValue());
                return;
            }
            if (id == 1 && value instanceof Number n) {
                field_151511_a.mcc$writeAir(n.intValue());
                return;
            }
            if (id == 6 && living(id) && value instanceof Number n && m instanceof LivingEntity l) {
                l.setHealth(n.floatValue());
                return;
            }
            // EntityLiving's own slots: 10 is the custom name, 11 whether it always renders (Witchery's coven witches write their generated
            // names with updateObject(10, name), and read them back through hasCustomNameTag)
            if (id == 10 && living(id) && value instanceof String str && m instanceof net.minecraft.world.entity.Mob) {
                m.setCustomName(str.isEmpty() ? null : net.minecraft.network.chat.Component.literal(str));
                return;
            }
            if (id == 11 && living(id) && value instanceof Number n && m instanceof net.minecraft.world.entity.Mob) {
                m.setCustomNameVisible(n.byteValue() != 0);
                return;
            }
            if (field_151511_a.mcc$holdValue(id, value)) return;
        }
        WatchableObject o = watched.get(id);
        if (o == null) {
            return; // never added: vanilla would throw; ignoring keeps the id free for a later addObject
        } else if (java.util.Objects.equals(o.object, value)) {
            return;
        } else {
            o.object = value;
            // 1.7.10 told the entity about its own change too, on either side (a backported shulker sizes its box there)
            if (field_151511_a != null) field_151511_a.func_145781_i(id);
        }
        o.watched = true;
        objectChanged = true;
        mcc$push(id);
    }

    public void setObjectWatched(int id) {
        var item = mcc$itemSlot(id);
        if (item != null) {
            item.mcc$resend();
            return;
        }
        WatchableObject o = watched.get(id);
        if (o != null) {
            o.watched = true;
            objectChanged = true;
            mcc$push(id);
        }
    }

    public boolean hasChanges() {
        return objectChanged;
    }

    public List<WatchableObject> getChanged() {
        if (!objectChanged) return null; // new entries alone are no change: they go with the entity
        List<WatchableObject> out = new ArrayList<>();
        for (WatchableObject o : watched.values()) {
            if (o.watched) {
                o.watched = false;
                out.add(o);
            }
        }
        objectChanged = false;
        return out.isEmpty() ? null : out;
    }

    public List<WatchableObject> getAllWatched() {
        return new ArrayList<>(watched.values());
    }

    public void updateWatchedObjectsFromList(List<WatchableObject> list) {
        if (list == null) return;
        for (WatchableObject o : list) {
            WatchableObject mine = watched.get(o.dataValueId);
            if (mine != null) mine.object = o.object;
        }
        objectChanged = true; // 1.7.10 marked a list from the server as a change
    }

    public boolean getIsBlank() {
        return isBlank;
    }

    public void func_111144_e() {
        objectChanged = false;
    }

    // ------------------------------------------------------------------ sync with the host

    private Object value(int id) {
        Object held = field_151511_a == null ? null : field_151511_a.mcc$heldValue(id);
        if (held != null) return held;
        WatchableObject o = watched.get(id);
        return o == null ? null : o.object;
    }

    private net.minecraft.world.entity.Entity modern() {
        return field_151511_a == null ? null : field_151511_a.mcc$entity;
    }

    private void mcc$push(int id) {
        var m = modern();
        if (m != null && !(m instanceof LegacyHost) && id >= 0) {
            mcc$unsent |= 1 << id;
            mcc$foreign |= 1 << id;
            org.kylebeep.legacyconnector.core.ForeignData.changed(m);
            return;
        }
        if (field_151511_a != null && field_151511_a.mcc$entity instanceof LegacyHost host && host.mcc$legacy() == field_151511_a && !field_151511_a.mcc$entity.level().isClientSide()) {
            host.mcc$syncWatcher(mcc$toTag());
        }
    }

    /** Mod-owned values (vanilla slots are synced by the modern entity itself). */
    public CompoundTag mcc$toTag() {
        CompoundTag tag = new CompoundTag();
        if (ownFlags || mcc$ownFlags() != 0) tag.putByte("0", (byte) mcc$ownFlags());
        for (WatchableObject o : watched.values()) {
            // slot 6 is the health of living entities only: a thrown potion, a balloon or a chair has data of its own there
            if (o.dataValueId == 0 || o.dataValueId == 1 || o.object == null && o.objectType != 5 || o.dataValueId == 6 && field_151511_a instanceof EntityLivingBase && living(6)) continue;
            String key = Integer.toString(o.dataValueId);
            switch (o.objectType) {
                case 0 -> tag.putByte(key, ((Number) o.object).byteValue());
                case 1 -> tag.putShort(key, ((Number) o.object).shortValue());
                case 2 -> tag.putInt(key, ((Number) o.object).intValue());
                case 3 -> tag.putFloat(key, ((Number) o.object).floatValue());
                case 4 -> tag.putString(key, (String) o.object);
                case 5 -> {
                    NBTTagCompound stack = new NBTTagCompound(); // empty: no stack, which the old packet told the clients too
                    if (o.object != null) ((ItemStack) o.object).writeToNBT(stack);
                    tag.put(key, stack.mcc$modern());
                }
                case 6 -> {
                    ChunkCoordinates c = (ChunkCoordinates) o.object;
                    tag.putIntArray(key, new int[] {c.posX, c.posY, c.posZ});
                }
                default -> {
                }
            }
        }
        return tag;
    }

    /** Client: apply values received from the server. */
    public void mcc$fromTag(CompoundTag tag) {
        for (String key : tag.getAllKeys()) {
            int id;
            try {
                id = Integer.parseInt(key);
            } catch (NumberFormatException e) {
                continue;
            }
            Tag t = tag.get(key);
            Object value = switch (t.getId()) {
                case Tag.TAG_BYTE -> tag.getByte(key);
                case Tag.TAG_SHORT -> tag.getShort(key);
                case Tag.TAG_INT -> tag.getInt(key);
                case Tag.TAG_FLOAT -> tag.getFloat(key);
                case Tag.TAG_STRING -> tag.getString(key);
                case Tag.TAG_COMPOUND -> ItemStack.loadItemStackFromNBT(new NBTTagCompound(tag.getCompound(key)));
                case Tag.TAG_INT_ARRAY -> {
                    int[] a = tag.getIntArray(key);
                    yield a.length == 3 ? new ChunkCoordinates(a[0], a[1], a[2]) : null;
                }
                default -> null;
            };
            WatchableObject o = watched.get(id);
            if (value == null && !(t instanceof CompoundTag none && none.isEmpty() && o != null && o.objectType == 5)) continue;
            if (o != null && java.util.Objects.equals(o.object, value)) continue;
            if (o == null) watched.put(id, new WatchableObject(typeOf(value), id, value));
            else o.object = value;
            // 1.7.10's client set the changed flag when values came from the server: entities poll it in onUpdate and reload their own
            // state from the watcher (Thermal Dynamics' duct transport reads its direction and path there; without it the rider was never
            // carried along the duct on the client, only moved by the server's position updates, and never turned to face it)
            objectChanged = true;
            // 1.7.10 told the entity about each value the server changed (minecarts and command carts react to it)
            if (field_151511_a != null) {
                try {
                    field_151511_a.func_145781_i(id);
                } catch (RuntimeException | LinkageError e) {
                    // a mod's reaction to a value must not stop the others from being applied
                }
            }
        }
    }

    /** The slot {@code id} (null when it was never added). */
    public WatchableObject getWatchedObject(int id) {
        return watched.get(id);
    }

    /** The bits of slot 0 the game gave no meaning: a mod's entity keeps something of its own there (a cart: whether it holds its chunks). */
    private static final int OWN_FLAGS = 1 << 2 | 1 << 6 | 1 << 7;

    private int mcc$ownFlags() {
        return value(0) instanceof Number n ? n.byteValue() & OWN_FLAGS : 0;
    }

    private void mcc$setOwnFlags(byte flags) {
        int own = flags & OWN_FLAGS;
        if (own == mcc$ownFlags()) return;
        WatchableObject o = watched.get(0);
        if (o == null) watched.put(0, o = new WatchableObject(0, 0, (byte) 0));
        o.object = (byte) own;
        ownFlags = true;
        if (field_151511_a != null) field_151511_a.func_145781_i(0);
        o.watched = true;
        objectChanged = true;
        mcc$push(0);
    }

    /** Whether a bit of {@link #OWN_FLAGS} was ever set, so that taking it back reaches the clients too. */
    private boolean ownFlags;

    private static byte mcc$flags(net.minecraft.world.entity.Entity m) {
        int f = 0;
        if (m.isOnFire()) f |= 1;
        if (m.isShiftKeyDown()) f |= 2;
        if (m.isSprinting()) f |= 8;
        if (m instanceof LivingEntity l && l.isUsingItem()) f |= 16;
        if (m.isInvisible()) f |= 32;
        return (byte) f;
    }

    private static void mcc$setFlags(net.minecraft.world.entity.Entity m, byte f) {
        m.setShiftKeyDown((f & 2) != 0);
        m.setSprinting((f & 8) != 0);
        m.setInvisible((f & 32) != 0);
    }

    static int typeOf(Object value) {
        if (value instanceof Byte) return 0;
        if (value instanceof Short) return 1;
        if (value instanceof Integer) return 2;
        if (value instanceof Float) return 3;
        if (value instanceof String) return 4;
        if (value instanceof ItemStack) return 5;
        if (value instanceof ChunkCoordinates) return 6;
        return -1;
    }

    public static class WatchableObject {
        private final int objectType;
        private final int dataValueId;
        private Object object;
        private boolean watched;

        public WatchableObject(int type, int id, Object object) {
            this.objectType = type;
            this.dataValueId = id;
            this.object = object;
            this.watched = true;
        }

        public int getDataValueId() {
            return dataValueId;
        }

        public void setObject(Object object) {
            this.object = object;
        }

        public Object getObject() {
            return object;
        }

        public int getObjectType() {
            return objectType;
        }

        public boolean isWatched() {
            return watched;
        }

        public void setWatched(boolean watched) {
            this.watched = watched;
        }
    }
}
