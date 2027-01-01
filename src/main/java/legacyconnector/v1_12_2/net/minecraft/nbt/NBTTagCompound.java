package legacyconnector.v1_12_2.net.minecraft.nbt;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

@com.google.gson.annotations.JsonAdapter(org.kylebeep.legacyconnector.v1_12_2.bridge.LegacyGson1122.CompoundAdapter.class)
public class NBTTagCompound extends NBTBase {
    private final CompoundTag mcc$tag;
    /** Child views handed out, so repeated getCompoundTag(key) calls return the same object like in 1.12.2. */
    private final Map<String, NBTBase> mcc$children = new HashMap<>();

    public NBTTagCompound() {
        this(new CompoundTag());
    }

    public NBTTagCompound(CompoundTag tag) {
        this.mcc$tag = tag;
    }

    /** Reuses an entity's persistent-data view while the modern capability keeps the same backing compound. */
    public static NBTTagCompound mcc$wrapPersistentData(CompoundTag tag, NBTTagCompound previous) {
        return previous != null && previous.mcc$tag == tag ? previous : new NBTTagCompound(tag);
    }

    /** The key an entry is under: that of an earlier build where a mod asks by the name of a class of the game ({@code SavedNameKeys}). */
    private String mcc$key(String key) {
        return org.kylebeep.legacyconnector.compat.jdk.SavedNameKeys.stored(mcc$tag, key, org.kylebeep.legacyconnector.compat.jdk.LegacyPrefixes.API_1122);
    }

    /** After a write or a removal. */
    private void mcc$replaced(String key) {
        org.kylebeep.legacyconnector.compat.jdk.SavedNameKeys.replaced(mcc$tag, key, org.kylebeep.legacyconnector.compat.jdk.LegacyPrefixes.API_1122);
    }

    private Set<String> mcc$names() {
        Set<String> names = org.kylebeep.legacyconnector.compat.jdk.SavedNameKeys.names(mcc$tag, org.kylebeep.legacyconnector.compat.jdk.LegacyPrefixes.API_1122);
        return names == null ? mcc$tag.getAllKeys() : names;
    }

    @Override
    public CompoundTag mcc$modern() {
        return mcc$tag;
    }

    @Override
    public byte getId() {
        return 10;
    }

    /** 1.12's private tag reader: the payload of a tag of type {@code id} (the key and depth are only for the legacy size tracker). */
    public static NBTBase readNBT(byte id, String key, java.io.DataInput input, int depth, NBTSizeTracker sizeTracker) throws java.io.IOException {
        if (id == 0) return new NBTTagEnd();
        var type = net.minecraft.nbt.TagTypes.getType(id);
        var accounter = sizeTracker == null ? net.minecraft.nbt.NbtAccounter.unlimitedHeap() : sizeTracker.mcc$accounter();
        return NBTBase.mcc$wrap(type.load(input, accounter), null);
    }

    /** Private in the game: one entry of a compound: the tag's type, then, but for an end tag, its name and its data. */
    public static void writeEntry(String name, NBTBase data, java.io.DataOutput output) throws java.io.IOException {
        output.writeByte(data.getId());
        if (data.getId() == 0) return;
        output.writeUTF(name);
        data.mcc$modern().write(output);
    }

    /** Phantom field: 1.12's private {@code tagMap} (mods read it reflectively-by-name); accesses go through {@link #mcc$get$tagMap}. */
    @Deprecated
    public Map<String, NBTBase> tagMap;

    /** 1.12's equals compared the tag maps, a place coremods replaced (CoremodSitesGame1122b.TAG_MAPS_EQUAL). */
    @Override
    public boolean equals(Object o) {
        if (super.equals(o)) return true;
        if (!(o instanceof NBTTagCompound other) || !org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.TAG_MAPS_EQUAL.listed()) return false;
        Boolean hooked = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.tagMapsEqual(mcc$get$tagMap(this), mcc$get$tagMap(other));
        return hooked != null && hooked;
    }

    @Override
    public int hashCode() {
        return super.hashCode();
    }

    /** The tags by name, in the HashMap 1.12.2 kept (mods cast it); every change goes to the compound. */
    public static Map<String, NBTBase> mcc$get$tagMap(NBTTagCompound c) {
        return new org.kylebeep.legacyconnector.core.HashMapView<>(new java.util.AbstractMap<String, NBTBase>() {
            @Override
            public Set<Map.Entry<String, NBTBase>> entrySet() {
                return new java.util.AbstractSet<>() {
                    @Override
                    public int size() {
                        return c.mcc$names().size();
                    }

                    @Override
                    public java.util.Iterator<Map.Entry<String, NBTBase>> iterator() {
                        java.util.Iterator<String> keys = new java.util.ArrayList<>(c.mcc$names()).iterator();
                        return new java.util.Iterator<>() {
                            private String last;

                            @Override
                            public boolean hasNext() {
                                return keys.hasNext();
                            }

                            @Override
                            public Map.Entry<String, NBTBase> next() {
                                String key = last = keys.next();
                                return new java.util.AbstractMap.SimpleEntry<>(key, c.getTag(key)) {
                                    @Override
                                    public NBTBase setValue(NBTBase value) {
                                        c.mcc$putTag(key, value);
                                        return super.setValue(value);
                                    }
                                };
                            }

                            @Override
                            public void remove() {
                                if (last == null) throw new IllegalStateException();
                                c.mcc$dropTag(last);
                                last = null;
                            }
                        };
                    }
                };
            }

            @Override
            public NBTBase get(Object key) {
                return containsKey(key) ? c.getTag((String) key) : null;
            }

            @Override
            public boolean containsKey(Object key) {
                return key instanceof String k && c.mcc$tag.contains(c.mcc$key(k));
            }

            @Override
            public NBTBase put(String key, NBTBase value) {
                NBTBase old = get(key);
                c.mcc$putTag(key, value);
                return old;
            }

            @Override
            public NBTBase remove(Object key) {
                NBTBase old = get(key);
                if (old != null) c.mcc$dropTag((String) key);
                return old;
            }
        });
    }

    public static void mcc$set$tagMap(NBTTagCompound c, Map<String, NBTBase> map) {
        Map<String, NBTBase> taken = map == null ? Map.of() : new java.util.LinkedHashMap<>(map); // it may be this compound's own view
        for (String key : new java.util.ArrayList<>(c.getKeySet())) c.mcc$dropTag(key);
        for (Map.Entry<String, NBTBase> e : taken.entrySet()) c.mcc$putTag(e.getKey(), e.getValue());
    }

    public Set<String> getKeySet() {
        Set<String> names = mcc$names(), keys = mcc$tag.getAllKeys();
        return names == keys || names.equals(keys) ? keys : mcc$get$tagMap(this).keySet(); // live, too
    }

    public void setTag(String key, NBTBase value) {
        mcc$putTag(key, value);
    }

    /** What 1.12's {@code tagMap.put} did, without the subclass's setTag override (a subclass that stores through its tagMap would recurse). */
    public final void mcc$putTag(String key, NBTBase value) {
        if (value == null) return; // legacy stored null and failed later when writing the tag
        mcc$children.remove(key);
        mcc$tag.put(key, value.mcc$modern());
        if (value instanceof NBTTagCompound || value instanceof NBTTagList) {
            // Keep the caller's object live: legacy code often mutates a tag after inserting it.
            Tag inserted = mcc$tag.get(key);
            NBTBase view = NBTBase.mcc$wrap(inserted, this);
            mcc$children.put(key, view);
            value.mcc$attach(this);
            if (value instanceof NBTTagCompound c && inserted instanceof CompoundTag) {
                mcc$children.put(key, c);
                mcc$tag.put(key, c.mcc$tag);
            } else if (value instanceof NBTTagList l && inserted instanceof ListTag) {
                mcc$children.put(key, l);
                mcc$tag.put(key, l.mcc$modern());
            }
        }
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setByte(String key, byte value) {
        mcc$tag.putByte(key, value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setShort(String key, short value) {
        mcc$tag.putShort(key, value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setInteger(String key, int value) {
        mcc$tag.putInt(key, value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setLong(String key, long value) {
        mcc$tag.putLong(key, value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setFloat(String key, float value) {
        mcc$tag.putFloat(key, value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setDouble(String key, double value) {
        mcc$tag.putDouble(key, value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setString(String key, String value) {
        mcc$tag.putString(key, value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setByteArray(String key, byte[] value) {
        mcc$tag.putByteArray(key, value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setIntArray(String key, int[] value) {
        mcc$tag.putIntArray(key, value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setBoolean(String key, boolean value) {
        setByte(key, (byte) (value ? 1 : 0));
    }

    public NBTBase getTag(String name) {
        String key = mcc$key(name);
        NBTBase child = mcc$children.get(key);
        if (child != null && mcc$tag.get(key) == child.mcc$modern()) return child;
        Tag tag = mcc$tag.get(key);
        if (tag == null) return null;
        NBTBase view = NBTBase.mcc$wrap(tag, this);
        if (view instanceof NBTTagCompound || view instanceof NBTTagList) mcc$children.put(key, view);
        return view;
    }

    public byte getTagId(String key) {
        Tag tag = mcc$tag.get(mcc$key(key));
        return tag == null ? 0 : tag.getId();
    }

    public boolean hasKey(String key) {
        return mcc$tag.contains(mcc$key(key));
    }

    public boolean hasKey(String key, int type) {
        return mcc$tag.contains(mcc$key(key), type);
    }

    public byte getByte(String key) {
        return mcc$tag.getByte(mcc$key(key));
    }

    public short getShort(String key) {
        return mcc$tag.getShort(mcc$key(key));
    }

    public int getInteger(String key) {
        return mcc$tag.getInt(mcc$key(key));
    }

    public long getLong(String key) {
        return mcc$tag.getLong(mcc$key(key));
    }

    public float getFloat(String key) {
        return mcc$tag.getFloat(mcc$key(key));
    }

    public double getDouble(String key) {
        return mcc$tag.getDouble(mcc$key(key));
    }

    public String getString(String key) {
        return org.kylebeep.legacyconnector.compat.jdk.LegacyClassNames.saved(mcc$tag.getString(mcc$key(key)));
    }

    public byte[] getByteArray(String key) {
        return mcc$tag.get(mcc$key(key)) instanceof ByteArrayTag b ? b.getAsByteArray() : new byte[0];
    }

    public int[] getIntArray(String key) {
        return mcc$tag.get(mcc$key(key)) instanceof IntArrayTag i ? i.getAsIntArray() : new int[0];
    }

    /** Returns a live view; a missing key yields a detached empty compound, as in 1.12.2. */
    public NBTTagCompound getCompoundTag(String key) {
        NBTBase tag = getTag(key);
        return tag instanceof NBTTagCompound c ? c : new NBTTagCompound();
    }

    public NBTTagList getTagList(String key, int type) {
        NBTBase tag = getTag(key);
        if (tag instanceof NBTTagList list && (list.tagCount() == 0 || list.getTagType() == type)) return list;
        return new NBTTagList();
    }

    public boolean getBoolean(String key) {
        return getByte(key) != 0;
    }

    public void removeTag(String key) {
        mcc$dropTag(key);
    }

    /** What 1.12's {@code tagMap.remove} did, without the subclass's removeTag override. */
    public final void mcc$dropTag(String key) {
        mcc$children.remove(key);
        mcc$tag.remove(key);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public boolean hasNoTags() {
        return mcc$tag.isEmpty();
    }

    /** {@link #hasNoTags} under the name later 1.12 mappings gave it. */
    public boolean isEmpty() {
        return hasNoTags();
    }

    @Override
    public NBTTagCompound copy() {
        return new NBTTagCompound(mcc$tag.copy());
    }

    public int getSize() {
        return mcc$names().size();
    }

    public void setUniqueId(String key, java.util.UUID value) {
        if (value == null) return; // 1.12 threw a NullPointerException here (Galacticraft's laser turret without an owner); an unset id reads back as absent
        setLong(key + "Most", value.getMostSignificantBits());
        setLong(key + "Least", value.getLeastSignificantBits());
    }

    public java.util.UUID getUniqueId(String key) {
        return new java.util.UUID(getLong(key + "Most"), getLong(key + "Least"));
    }

    public boolean hasUniqueId(String key) {
        return hasKey(key + "Most", 4) && hasKey(key + "Least", 4);
    }

    public void merge(NBTTagCompound other) {
        for (String key : other.getKeySet()) {
            NBTBase value = other.getTag(key);
            if (value instanceof NBTTagCompound inner && hasKey(key, 10)) {
                getCompoundTag(key).merge(inner);
            } else {
                setTag(key, value.copy());
            }
        }
    }
}
