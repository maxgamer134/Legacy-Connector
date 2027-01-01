package legacyconnector.v1_12_2.net.minecraft.network.datasync;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;

/**
 * An entity's synchronized values (health, flags, mod data) by key. Kept on the legacy entity; a mod's own entity sends them through its host,
 * one of the game's through {@link org.kylebeep.legacyconnector.core.ForeignData}.
 */
public class EntityDataManager {
    private static final Map<Class<? extends Entity>, Integer> NEXT_ID_MAP = new HashMap<>();
    private final Entity entity;
    private final Map<Integer, DataEntry<?>> entries = new LinkedHashMap<>();
    private boolean empty = true;
    private boolean dirty;
    private boolean mcc$ownDone, mcc$foreign;

    /** The entity is made; mods may add to it now. */
    public void mcc$ownDone() {
        mcc$ownDone = true;
    }

    /** Whether one of the game's entities holds something here that its own data does not: a value a mod added, or one that changed. */
    public boolean mcc$foreign() {
        return mcc$foreign;
    }

    private void mcc$changed() {
        if (entity == null || entity.mcc$entity == null || entity.mcc$entity instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122) return;
        mcc$foreign = true;
        org.kylebeep.legacyconnector.core.ForeignData.changed(entity.mcc$entity);
    }

    public EntityDataManager(Entity entity) {
        this.entity = entity;
    }

    /** A new key for the class: the next id after its own last key or its nearest superclass's (ids are unique along a hierarchy). */
    public static synchronized <T> DataParameter<T> createKey(Class<? extends Entity> clazz, DataSerializer<T> serializer) {
        int id;
        if (NEXT_ID_MAP.containsKey(clazz)) {
            id = NEXT_ID_MAP.get(clazz) + 1;
        } else {
            id = 0;
            for (Class<?> c = clazz.getSuperclass(); c != null && c != Object.class; c = c.getSuperclass()) {
                Integer last = NEXT_ID_MAP.get(c);
                if (last != null) {
                    id = last + 1;
                    break;
                }
            }
            // the vanilla keys of the classes above (Entity has 6, EntityLivingBase 5 more, ...) are not created here: start after them
            if (id == 0) id = vanillaKeyCount(clazz);
        }
        if (id > 254) throw new IllegalArgumentException("Data value id is too big with " + id + "! (Max is 254)");
        NEXT_ID_MAP.put(clazz, id);
        return serializer.createKey(id);
    }

    /** How many data keys vanilla 1.12.2 declares on the classes above a mod entity class. */
    private static int vanillaKeyCount(Class<?> clazz) {
        int n = 6; // Entity: flags, air, custom name, name visible, silent, no gravity
        for (Class<?> c = clazz; c != null; c = c.getSuperclass()) {
            String name = c.getName();
            if (name.endsWith(".net.minecraft.entity.EntityLivingBase")) n += 5;
            else if (name.endsWith(".net.minecraft.entity.EntityLiving")) n += 1;
            else if (name.endsWith(".net.minecraft.entity.EntityAgeable")) n += 1;
            else if (name.endsWith(".net.minecraft.entity.passive.EntityTameable")) n += 2;
            else if (name.endsWith(".net.minecraft.entity.player.EntityPlayer")) n += 6;
            else if (name.endsWith(".net.minecraft.entity.item.EntityItem") || name.endsWith(".net.minecraft.entity.projectile.EntityArrow")
                    || name.endsWith(".net.minecraft.entity.projectile.EntityPotion") || name.endsWith(".net.minecraft.entity.item.EntityFallingBlock")) n += 1;
        }
        return n;
    }

    @SuppressWarnings("unchecked")
    public synchronized <T> void register(DataParameter<T> key, T value) {
        if (key instanceof org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122<T> v && v.handles(entity)) return;
        int id = key.getId();
        if (id > 254) throw new IllegalArgumentException("Data value id is too big with " + id + "! (Max is 254)");
        DataEntry<?> existing = entries.get(id);
        // an entry made by an early read or write of a key not registered yet (a mod's own virtual method called from a superclass's
        // entityInit): the registration that follows supplies its default, vanilla's order of registration is not reproduced exactly
        if (existing != null && !existing.placeholder) throw new IllegalArgumentException("Duplicate id value for " + id + "!");
        if (existing != null && existing.getValue() != null) value = (T) existing.getValue();
        entries.put(id, new DataEntry<>(key, value));
        empty = false;
        if (mcc$ownDone) mcc$foreign = true;
    }

    /** The zero value of a serializer's type, null for types without an obvious one. */
    @SuppressWarnings("unchecked")
    private static <T> T defaultValue(DataSerializer<T> s) {
        Object v = null;
        if (s == DataSerializers.BYTE) v = (byte) 0;
        else if (s == DataSerializers.VARINT) v = 0;
        else if (s == DataSerializers.FLOAT) v = 0f;
        else if (s == DataSerializers.STRING) v = "";
        else if (s == DataSerializers.BOOLEAN) v = false;
        else if (s == DataSerializers.ITEM_STACK) v = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
        else if (s == DataSerializers.OPTIONAL_BLOCK_POS || s == DataSerializers.OPTIONAL_UNIQUE_ID || s == DataSerializers.OPTIONAL_BLOCK_STATE) v = com.google.common.base.Optional.absent(); // Guava's, as the serializers and 1.12 mods use
        return (T) v;
    }

    @SuppressWarnings("unchecked")
    private <T> DataEntry<T> getEntry(DataParameter<T> key) {
        DataEntry<?> e = entries.get(key.getId());
        if (e == null) {
            // vanilla threw for unregistered keys; a mod reading a vanilla key the layer never registered gets a fresh entry
            // read before the key's registration (a mod's superclass entityInit calling an overridable method that reads a subclass's key, as
            // happens when it sizes the entity from its type): answer the type's default, the registration that follows replaces the entry
            e = new DataEntry<>(key, defaultValue(key.getSerializer()));
            e.placeholder = true;
            entries.put(key.getId(), e);
        }
        return (DataEntry<T>) e;
    }

    public synchronized <T> T get(DataParameter<T> key) {
        if (key instanceof org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122<T> v && v.handles(entity)) return v.read(entity);
        return getEntry(key).getValue();
    }

    /** A changed value is announced to its entity on the side that set it, as the game did ({@code notifyDataManagerChange}). */
    public <T> void set(DataParameter<T> key, T value) {
        if (key instanceof org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122<T> v && v.handles(entity)) {
            T before = v.games() ? v.read(entity) : null;
            if (v.games() && java.util.Objects.equals(before, value)) return;
            v.write(entity, value);
            if (v.games() && !java.util.Objects.equals(before, v.read(entity))) entity.notifyDataManagerChange(key);
            return;
        }
        DataEntry<T> e;
        synchronized (this) {
            e = getEntry(key);
            if (java.util.Objects.equals(value, e.getValue())) return;
            e.setValue(value);
        }
        if (entity != null) entity.notifyDataManagerChange(key); // outside the lock: a mod's code
        synchronized (this) {
            e.setDirty(true);
            dirty = true;
        }
        mcc$changed();
    }

    public synchronized <T> void setDirty(DataParameter<T> key) {
        if (key instanceof org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122<T> v && v.handles(entity)) {
            if (entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem item) item.mcc$resend();
            else v.resend(entity);
            return;
        }
        getEntry(key).setDirty(true);
        dirty = true;
        mcc$changed();
    }

    /** Removes the value kept here for {@code key} and returns it (null when there is none): the modern entity holds it from now on. */
    @SuppressWarnings("unchecked")
    public synchronized <T> T mcc$take(DataParameter<T> key) {
        DataEntry<?> e = entries.remove(key.getId());
        empty = entries.isEmpty();
        return e == null ? null : (T) e.getValue();
    }

    public boolean isDirty() {
        return dirty;
    }

    public static void writeEntries(List<DataEntry<?>> entries, PacketBuffer buf) throws IOException {
        if (entries != null) for (DataEntry<?> e : entries) writeEntry(buf, e);
        buf.writeByte(255);
    }

    public synchronized List<DataEntry<?>> getDirty() {
        List<DataEntry<?>> out = null;
        if (dirty) {
            for (DataEntry<?> e : entries.values()) {
                if (e.isDirty()) {
                    e.setDirty(false);
                    if (out == null) out = new ArrayList<>();
                    out.add(e.copy());
                }
            }
        }
        dirty = false;
        return out;
    }

    /** The changed entries like {@link #getDirty}, but their marks stay. */
    public synchronized List<DataEntry<?>> mcc$peekDirty() {
        if (!dirty) return null;
        List<DataEntry<?>> out = null;
        for (DataEntry<?> e : entries.values()) {
            if (!e.isDirty()) continue;
            if (out == null) out = new ArrayList<>();
            out.add(e.copy());
        }
        return out;
    }

    public synchronized void writeEntries(PacketBuffer buf) throws IOException {
        for (DataEntry<?> e : entries.values()) writeEntry(buf, e);
        buf.writeByte(255);
    }

    public synchronized List<DataEntry<?>> getAll() {
        List<DataEntry<?>> out = null;
        for (DataEntry<?> e : entries.values()) {
            if (out == null) out = new ArrayList<>();
            out.add(e.copy());
        }
        return out;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void writeEntry(PacketBuffer buf, DataEntry<?> entry) {
        DataParameter key = entry.getKey();
        int id = DataSerializers.getSerializerId(key.getSerializer());
        if (id < 0) throw new io.netty.handler.codec.EncoderException("Unknown serializer type " + key.getSerializer());
        buf.writeByte(key.getId());
        buf.writeVarInt(id);
        key.getSerializer().write(buf, entry.getValue());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static List<DataEntry<?>> readEntries(PacketBuffer buf) throws IOException {
        List<DataEntry<?>> out = null;
        int id;
        while ((id = buf.readUnsignedByte()) != 255) {
            if (out == null) out = new ArrayList<>();
            int type = buf.readVarInt();
            DataSerializer serializer = DataSerializers.getSerializer(type);
            if (serializer == null) throw new io.netty.handler.codec.DecoderException("Unknown serializer type " + type);
            out.add(new DataEntry(serializer.createKey(id), serializer.read(buf)));
        }
        return out;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public void setEntryValues(List<DataEntry<?>> list) {
        mcc$putValues(list);
        if (entity == null) return;
        for (DataEntry<?> e : list) if (mcc$entry(e.getKey()) != null) entity.notifyDataManagerChange(e.getKey()); // outside the lock: a mod's code
    }

    /** The values alone, for who tells the entity of each. */
    public synchronized void mcc$putValues(List<DataEntry<?>> list) {
        for (DataEntry<?> e : list) {
            DataEntry existing = entries.get(e.getKey().getId());
            if (existing != null) setEntryValue(existing, e);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    protected <T> void setEntryValue(DataEntry<T> target, DataEntry<?> source) {
        target.setValue((T) source.getValue());
    }

    /** The key the entity registered under the number of a received one: mods compare it with {@code ==}, which held while both sides ran in one game. */
    public synchronized DataParameter<?> mcc$registered(DataParameter<?> received) {
        DataEntry<?> entry = entries.get(received.getId());
        return entry == null ? received : entry.getKey();
    }

    public boolean isEmpty() {
        return empty;
    }

    public synchronized void setClean() {
        dirty = false;
        for (DataEntry<?> e : entries.values()) e.setDirty(false);
    }

    /** The entry of a key itself (1.8's watched objects are these). */
    public synchronized <T> DataEntry<T> mcc$entry(DataParameter<T> key) {
        return getEntry(key);
    }

    /** 1.8: nothing counts as changed until the next change; the marks of the entries stay. */
    public synchronized void mcc$forget() {
        dirty = false;
    }

    /** Dirty only while an entry is (after marks were taken away one by one). */
    public synchronized void mcc$settle() {
        boolean any = false;
        for (DataEntry<?> e : entries.values()) any |= e.isDirty();
        dirty = any;
    }

    private boolean mcc$received;

    /**
     * Server: the entries changed since the last call become sent, each with a revision of its own; returns (id, revision) of every entry. 1.12 sent and
     * announced only the changed entries: a client asks {@link #mcc$changedSince} which of the values it receives are new.
     */
    public synchronized int[] mcc$markSent() {
        int[] out = new int[entries.size() * 2];
        int i = 0;
        for (DataEntry<?> e : entries.values()) {
            if (e.isDirty()) {
                e.mcc$revision++;
                e.setDirty(false);
            }
            out[i++] = e.getKey().getId();
            out[i++] = e.mcc$revision;
        }
        dirty = false;
        return out;
    }

    /** Server: (id, revision) of every entry, without marking anything sent. */
    public synchronized int[] mcc$revisions() {
        int[] out = new int[entries.size() * 2];
        int i = 0;
        for (DataEntry<?> e : entries.values()) {
            out[i++] = e.getKey().getId();
            out[i++] = e.mcc$revision;
        }
        return out;
    }

    /**
     * Client: the ids whose revision differs from the one last received (all of them the first time, or when the server sent no revisions), which
     * are taken as received.
     */
    public synchronized java.util.Set<Integer> mcc$changedSince(int[] revisions) {
        java.util.Set<Integer> out = new java.util.HashSet<>();
        boolean all = !mcc$received || revisions == null;
        mcc$received = true;
        if (revisions == null) return null;
        for (int i = 0; i + 1 < revisions.length; i += 2) {
            DataEntry<?> e = entries.get(revisions[i]);
            if (e == null) {
                out.add(revisions[i]);
                continue;
            }
            if (all || e.mcc$revision != revisions[i + 1]) out.add(revisions[i]);
            e.mcc$revision = revisions[i + 1];
        }
        return out;
    }

    public Entity mcc$entity() {
        return entity;
    }

    /** One value: its key, the value and whether it changed since the last sync. */
    public static class DataEntry<T> {
        private final DataParameter<T> key;
        private T value;
        private boolean dirty;
        /** How often the server sent a change of this value. */
        int mcc$revision;
        /** Made by a read or write of a key that was not registered yet. */
        boolean placeholder;

        public DataEntry(DataParameter<T> key, T value) {
            this.key = key;
            this.value = value;
            this.dirty = true;
        }

        public DataParameter<T> getKey() {
            return key;
        }

        public void setValue(T value) {
            this.value = value;
        }

        public T getValue() {
            return value;
        }

        public boolean isDirty() {
            return dirty;
        }

        public void setDirty(boolean dirty) {
            this.dirty = dirty;
        }

        public DataEntry<T> copy() {
            return new DataEntry<>(key, key.getSerializer() == null || value == null ? value : key.getSerializer().copyValue(value));
        }
    }
}
