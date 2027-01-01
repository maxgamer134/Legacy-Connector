package legacyconnector.v1_12_2.net.minecraft.nbt;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

@com.google.gson.annotations.JsonAdapter(org.kylebeep.legacyconnector.v1_12_2.bridge.LegacyGson1122.ListAdapter.class)
public class NBTTagList extends NBTBase implements Iterable<NBTBase> {
    private final ListTag mcc$list;

    /** Phantom field: accesses are redirected to {@link #mcc$get$tagList} (mods read the tags directly). */
    @Deprecated
    public java.util.List tagList;

    /** The tags as legacy wrappers, in the ArrayList 1.12.2 kept (mods cast it); every change goes to the list. */
    public static java.util.List mcc$get$tagList(NBTTagList list) {
        ListTag backing = list.mcc$list;
        return new org.kylebeep.legacyconnector.core.ArrayListView<>(new java.util.AbstractList<NBTBase>() {
            @Override
            public NBTBase get(int index) {
                return NBTBase.mcc$wrap(backing.get(index), list);
            }

            @Override
            public int size() {
                return backing.size();
            }

            @Override
            public NBTBase set(int index, NBTBase value) {
                NBTBase old = get(index);
                backing.set(index, taken(value));
                list.mcc$markDirty();
                return old;
            }

            @Override
            public void add(int index, NBTBase value) {
                backing.add(index, taken(value));
                list.mcc$markDirty();
            }

            @Override
            public NBTBase remove(int index) {
                NBTBase old = get(index);
                backing.remove(index);
                list.mcc$markDirty();
                return old;
            }

            @Override
            public void clear() {
                backing.clear();
                list.mcc$markDirty();
            }

            /** What the mod goes on writing into a tag it put here is a change of this list. */
            private Tag taken(NBTBase value) {
                if (value instanceof NBTTagCompound || value instanceof NBTTagList) value.mcc$attach(list);
                return value.mcc$modern();
            }
        });
    }

    /** A mod puts a list of its own in the field: its tags become this list's. */
    public static void mcc$set$tagList(NBTTagList list, java.util.List tags) {
        java.util.List<NBTBase> taken = tags == null ? java.util.List.of() : new java.util.ArrayList<>(tags);
        java.util.List<NBTBase> view = mcc$get$tagList(list);
        view.clear();
        view.addAll(taken);
    }

    public NBTTagList() {
        this(new ListTag());
    }

    public NBTTagList(ListTag list) {
        this.mcc$list = list;
    }

    @Override
    public ListTag mcc$modern() {
        return mcc$list;
    }

    @Override
    public byte getId() {
        return 9;
    }

    public void appendTag(NBTBase tag) {
        if (mcc$list.isEmpty() || mcc$list.getElementType() == tag.getId()) {
            mcc$list.add(tag.mcc$modern());
            if (tag instanceof NBTTagCompound || tag instanceof NBTTagList) tag.mcc$attach(this);
            mcc$markDirty();
        }
        // 1.12.2 logged "Adding mismatching tag types to tag list" and dropped the tag.
    }

    public void setTag(int index, NBTBase tag) {
        mcc$list.set(index, tag.mcc$modern());
        mcc$markDirty();
    }

    public NBTBase removeTag(int index) {
        Tag removed = mcc$list.remove(index);
        mcc$markDirty();
        return NBTBase.mcc$wrap(removed, null);
    }

    public NBTTagCompound getCompoundTagAt(int index) {
        if (index >= 0 && index < mcc$list.size() && mcc$list.get(index) instanceof CompoundTag c) {
            NBTTagCompound view = new NBTTagCompound(c);
            view.mcc$attach(this);
            return view;
        }
        return new NBTTagCompound();
    }

    public int[] getIntArrayAt(int index) {
        return index >= 0 && index < mcc$list.size() && mcc$list.get(index) instanceof IntArrayTag t ? t.getAsIntArray() : new int[0];
    }

    public double getDoubleAt(int index) {
        return index >= 0 && index < mcc$list.size() && mcc$list.get(index) instanceof net.minecraft.nbt.DoubleTag n ? n.getAsDouble() : 0;
    }

    public float getFloatAt(int index) {
        return index >= 0 && index < mcc$list.size() && mcc$list.get(index) instanceof net.minecraft.nbt.FloatTag n ? n.getAsFloat() : 0;
    }

    public String getStringTagAt(int index) {
        return index >= 0 && index < mcc$list.size() ? org.kylebeep.legacyconnector.compat.jdk.LegacyClassNames.saved(mcc$list.get(index).getAsString()) : "";
    }

    public int tagCount() {
        return mcc$list.size();
    }

    public int getTagType() {
        return mcc$list.getElementType();
    }

    @Override
    public NBTTagList copy() {
        return new NBTTagList(mcc$list.copy());
    }

    /** The tag at {@code index} (a live view for compounds and lists), or an end tag when out of range. */
    public NBTBase get(int index) {
        if (index >= 0 && index < mcc$list.size()) {
            NBTBase tag = NBTBase.mcc$wrap(mcc$list.get(index), this);
            if (tag != null) return tag;
        }
        return new NBTTagEnd();
    }

    public void set(int index, NBTBase tag) {
        if (index >= 0 && index < mcc$list.size() && mcc$list.getElementType() == tag.getId()) {
            mcc$list.set(index, tag.mcc$modern());
            if (tag instanceof NBTTagCompound || tag instanceof NBTTagList) tag.mcc$attach(this);
            mcc$markDirty();
        }
    }

    public int getIntAt(int index) {
        return index >= 0 && index < mcc$list.size() && mcc$list.get(index) instanceof net.minecraft.nbt.IntTag t ? t.getAsInt() : 0;
    }

    @Override
    public boolean isEmpty() {
        return mcc$list.isEmpty();
    }

    @Override
    public java.util.Iterator<NBTBase> iterator() {
        return mcc$get$tagList(this).iterator();
    }

    /** Declared so mods' calls link here (Forge's NBTTagList is Iterable). */
    @Override
    public void forEach(java.util.function.Consumer<? super NBTBase> action) {
        for (NBTBase tag : this) action.accept(tag);
    }

    @Override
    public java.util.Spliterator<NBTBase> spliterator() {
        return mcc$get$tagList(this).spliterator();
    }
}
