package legacyconnector.v1_7_10.net.minecraft.nbt;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

@com.google.gson.annotations.JsonAdapter(org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyGson1710.ListAdapter.class)
public class NBTTagList extends NBTBase {
    private final ListTag mcc$list;

    /** Phantom field: accesses are redirected to {@link #mcc$get$tagList} (mods read the tags directly). */
    @Deprecated
    public java.util.List tagList;

    /** The tags as legacy wrappers, in the ArrayList 1.7.10 kept (mods cast it); every change goes to the list. */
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
        // 1.7.10 logged "Adding mismatching tag types to tag list" and dropped the tag.
    }

    public void setTag(int index, NBTBase tag) {
        // 1.7.10 logged an index outside the list and a tag of another kind, and left the list alone
        if (index < 0 || index >= mcc$list.size() || mcc$list.getElementType() != tag.getId()) return;
        mcc$list.set(index, tag.mcc$modern());
        if (tag instanceof NBTTagCompound || tag instanceof NBTTagList) tag.mcc$attach(this);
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
        if (index < 0 || index >= mcc$list.size()) return "";
        Tag tag = mcc$list.get(index);
        return tag instanceof net.minecraft.nbt.StringTag ? org.kylebeep.legacyconnector.compat.jdk.LegacyClassNames.saved(tag.getAsString()) : NBTBase.mcc$text(tag);
    }

    public int tagCount() {
        return mcc$list.size();
    }

    public int getTagType() {
        return mcc$list.getElementType();
    }

    @Override
    public NBTBase copy() {
        return new NBTTagList(mcc$list.copy());
    }

    /** Up to 1.6.4 {@code NBTBase.load(input)}: replaces the elements with the payload read from {@code input}. */
    public void load(java.io.DataInput input) throws java.io.IOException {
        ListTag read = ListTag.TYPE.load(input, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
        mcc$list.clear();
        mcc$list.addAll(read);
        mcc$markDirty();
    }
}
