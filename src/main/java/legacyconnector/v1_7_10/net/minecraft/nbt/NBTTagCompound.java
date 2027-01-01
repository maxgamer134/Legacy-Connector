package legacyconnector.v1_7_10.net.minecraft.nbt;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

@com.google.gson.annotations.JsonAdapter(org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyGson1710.CompoundAdapter.class)
public class NBTTagCompound extends NBTBase {
    private final CompoundTag mcc$tag;
    /** Child views handed out, so repeated getCompoundTag(key) calls return the same object like in 1.7.10. */
    private final Map<String, NBTBase> mcc$children = new HashMap<>();

    /** Number tags of a mod's own class, which answers itself (Gadomancy puts one in a golem's save); the tag that stands for each in {@link #mcc$tag}. */
    private Map<String, Own> mcc$own;

    private record Own(NBTPrimitive value, Tag tag) {}

    /** The mod's tag under {@code key}, null when there is none or something else took its place. */
    private NBTPrimitive mcc$own(String key) {
        if (mcc$own == null) return null;
        Own own = mcc$own.get(key);
        return own != null && own.tag() == mcc$tag.get(key) ? own.value() : null;
    }

    /** Something else is written under {@code key}: an equal number can be the very same modern tag. */
    private void mcc$drop(String key) {
        if (mcc$own != null) mcc$own.remove(key);
    }

    public NBTTagCompound() {
        this(new CompoundTag());
    }

    public NBTTagCompound(CompoundTag tag) {
        this.mcc$tag = tag;
    }

    /** The key an entry is under: that of an earlier build where a mod asks by the name of a class of the game ({@code SavedNameKeys}). */
    private String mcc$key(String key) {
        return org.kylebeep.legacyconnector.compat.jdk.SavedNameKeys.stored(mcc$tag, key, org.kylebeep.legacyconnector.compat.jdk.LegacyPrefixes.API_1710);
    }

    /** After a write or a removal. */
    private void mcc$replaced(String key) {
        org.kylebeep.legacyconnector.compat.jdk.SavedNameKeys.replaced(mcc$tag, key, org.kylebeep.legacyconnector.compat.jdk.LegacyPrefixes.API_1710);
    }

    private Set<String> mcc$names() {
        Set<String> names = org.kylebeep.legacyconnector.compat.jdk.SavedNameKeys.names(mcc$tag, org.kylebeep.legacyconnector.compat.jdk.LegacyPrefixes.API_1710);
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

    public Set<String> getKeySet() {
        Set<String> names = mcc$names(), keys = mcc$tag.getAllKeys();
        return names == keys || names.equals(keys) ? keys : mcc$get$tagMap(this).keySet(); // live, too
    }

    /** Phantom field: accesses are redirected to {@link #mcc$get$tagMap} (mods made it public to walk or edit the tags). */
    @Deprecated
    public Map tagMap;

    /** The tags by name, in the HashMap 1.7.10 kept (mods cast it); every change goes to the compound. */
    public static Map mcc$get$tagMap(NBTTagCompound c) {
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
                                        c.setTag(key, value);
                                        return super.setValue(value);
                                    }
                                };
                            }

                            @Override
                            public void remove() {
                                if (last == null) throw new IllegalStateException();
                                c.removeTag(last);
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
                c.setTag(key, value);
                return old;
            }

            @Override
            public NBTBase remove(Object key) {
                NBTBase old = get(key);
                if (old != null) c.removeTag((String) key);
                return old;
            }
        });
    }

    /** A mod puts a map of its own in the field: its tags become this compound's. */
    public static void mcc$set$tagMap(NBTTagCompound c, Map map) {
        Map<String, NBTBase> taken = map == null ? Map.of() : new java.util.LinkedHashMap<>(map); // it may be this compound's own view
        for (String key : new java.util.ArrayList<>(c.mcc$tag.getAllKeys())) c.removeTag(key);
        for (Map.Entry<String, NBTBase> e : taken.entrySet()) c.setTag(e.getKey(), e.getValue());
    }

    public void setTag(String key, NBTBase value) {
        if (value == null) return; // legacy stored null and failed later when writing the tag
        mcc$children.remove(key);
        mcc$drop(key);
        Tag plain = value.mcc$modern();
        mcc$tag.put(key, plain);
        if (value instanceof NBTPrimitive number && !value.getClass().getPackageName().equals(NBTTagCompound.class.getPackageName())) {
            if (mcc$own == null) mcc$own = new HashMap<>();
            mcc$own.put(key, new Own(number, plain));
        }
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
        mcc$drop(key);
        mcc$tag.putByte(key, value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setShort(String key, short value) {
        mcc$drop(key);
        mcc$tag.putShort(key, value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setInteger(String key, int value) {
        mcc$drop(key);
        mcc$tag.putInt(key, value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setLong(String key, long value) {
        mcc$drop(key);
        mcc$tag.putLong(key, value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setFloat(String key, float value) {
        mcc$drop(key);
        mcc$tag.putFloat(key, value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setDouble(String key, double value) {
        mcc$drop(key);
        mcc$tag.putDouble(key, value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setString(String key, String value) {
        // a null string was storable in 1.7.10 (an unset owner name); the modern tag rejects it, which crashed the server on the next sync
        mcc$tag.putString(key, value == null ? "" : value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    /** A null array was storable in 1.7.10; the modern tags cannot write one (the chunk save fails), so it becomes empty. */
    public void setByteArray(String key, byte[] value) {
        mcc$tag.putByteArray(key, value == null ? new byte[0] : value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setIntArray(String key, int[] value) {
        mcc$tag.putIntArray(key, value == null ? new int[0] : value);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public void setBoolean(String key, boolean value) {
        setByte(key, (byte) (value ? 1 : 0));
    }

    public NBTBase getTag(String name) {
        String key = mcc$key(name);
        NBTPrimitive own = mcc$own(key);
        if (own != null) return own;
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
        NBTPrimitive own = mcc$own(mcc$key(key));
        return own != null ? own.getByte() : mcc$tag.getByte(mcc$key(key));
    }

    public short getShort(String key) {
        NBTPrimitive own = mcc$own(mcc$key(key));
        return own != null ? own.getShort() : mcc$tag.getShort(mcc$key(key));
    }

    public int getInteger(String key) {
        NBTPrimitive own = mcc$own(mcc$key(key));
        return own != null ? own.getInt() : mcc$tag.getInt(mcc$key(key));
    }

    public long getLong(String key) {
        NBTPrimitive own = mcc$own(mcc$key(key));
        return own != null ? own.getLong() : mcc$tag.getLong(mcc$key(key));
    }

    public float getFloat(String key) {
        NBTPrimitive own = mcc$own(mcc$key(key));
        return own != null ? own.getFloat() : mcc$tag.getFloat(mcc$key(key));
    }

    public double getDouble(String key) {
        NBTPrimitive own = mcc$own(mcc$key(key));
        return own != null ? own.getDouble() : mcc$tag.getDouble(mcc$key(key));
    }

    public String getString(String key) {
        // a tag of another kind gives its text, as in 1.7.10 ("17L")
        Tag tag = mcc$tag.get(mcc$key(key));
        return tag == null ? "" : tag instanceof net.minecraft.nbt.StringTag ? org.kylebeep.legacyconnector.compat.jdk.LegacyClassNames.saved(tag.getAsString()) : NBTBase.mcc$text(tag);
    }

    public byte[] getByteArray(String key) {
        return mcc$tag.get(mcc$key(key)) instanceof ByteArrayTag b ? b.getAsByteArray() : new byte[0];
    }

    public int[] getIntArray(String key) {
        return mcc$tag.get(mcc$key(key)) instanceof IntArrayTag i ? i.getAsIntArray() : new int[0];
    }

    /** Returns a live view; a missing key yields a detached empty compound, as in 1.7.10. */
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
        mcc$drop(key);
        mcc$children.remove(key);
        mcc$tag.remove(key);
        mcc$replaced(key);
        mcc$markDirty();
    }

    public boolean hasNoTags() {
        return mcc$tag.isEmpty();
    }

    @Override
    public NBTBase copy() {
        return new NBTTagCompound(mcc$tag.copy());
    }

    /** Private in the game, mods open it: one entry of a compound: the tag's type, then, but for an end tag, its name and its data. */
    public static void writeEntry(String name, NBTBase data, java.io.DataOutput output) throws java.io.IOException {
        output.writeByte(data.getId());
        if (data.getId() == 0) return;
        output.writeUTF(name);
        data.write(output);
    }

    // Members125 batch 3

    /** 1.2.5 {@code NBTBase.write(output)}: the payload of the compound (its entries and the end marker, without the tag id and name). */
    public void write(java.io.DataOutput output) throws java.io.IOException {
        mcc$tag.write(output);
    }

    /** 1.2.5 {@code NBTBase.load(input)}: replaces the entries with the payload read from {@code input}. */
    public void load(java.io.DataInput input) throws java.io.IOException {
        CompoundTag read = CompoundTag.TYPE.load(input, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
        for (String key : new java.util.ArrayList<>(mcc$tag.getAllKeys())) mcc$tag.remove(key);
        mcc$children.clear();
        mcc$tag.merge(read);
    }
}
