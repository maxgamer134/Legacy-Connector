package legacyconnector.v1_7_10.net.minecraft.nbt;

import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/**
 * Legacy NBT objects are views over modern {@link Tag}s. Compound and list views know the {@code Link} of the one they are in, so that a
 * mutation anywhere in a tree marks the root dirty; owners (item stacks) use that to write changes back into
 * immutable modern data components.
 */
public abstract class NBTBase {
    public static final String[] NBTTypes = {"END", "BYTE", "SHORT", "INT", "LONG", "FLOAT", "DOUBLE", "BYTE[]", "STRING", "LIST", "COMPOUND", "INT[]"};

    /**
     * The {@link Link} of the compound or list this one is in. A tag does not reference the tag it is in: a mod that keeps a part of a tag would keep
     * all of it, which 1.7.10's tags, knowing no parent, did not.
     */
    private transient volatile Link mcc$up;
    private transient volatile Link mcc$own;
    private static final java.util.concurrent.atomic.AtomicReferenceFieldUpdater<NBTBase, Link> MCC$OWN =
            java.util.concurrent.atomic.AtomicReferenceFieldUpdater.newUpdater(NBTBase.class, Link.class, "mcc$own");
    /** The key this tag was last read under (1.6.4 tags carried their name; see the 1.6.4 forward helper {@code getName}). */
    public String mcc$name = "";

    /** What the tags in a compound or list reach it by: what hangs on it, not the tag. */
    private static final class Link {
        volatile Link up;
        Runnable onChange;
    }

    public abstract byte getId();

    public abstract NBTBase copy();

    public abstract Tag mcc$modern();

    /** The data of the tag, without its type and name. Not open in the game, mods look it up by its name. */
    public void write(java.io.DataOutput output) throws java.io.IOException {
        mcc$modern().write(output);
    }

    protected String getString() {
        return toString();
    }

    /**
     * The text 1.7.10 gave a tag, which its own reader ({@link JsonToNBT}) and mods read again: no quotes around names or in strings, a list's elements
     * with their numbers, a comma after the last one. The modern spelling is another, and the tooltip of an item written with it could not be read.
     */
    @Override
    public String toString() {
        return mcc$text(mcc$modern());
    }

    static String mcc$text(Tag tag) {
        if (tag instanceof CompoundTag compound) {
            StringBuilder out = new StringBuilder("{");
            for (String key : compound.getAllKeys()) {
                // the layer's own names in an item's tag (ItemBridge.writeLegacyNBT): the text could not be read with a colon in a name, the number says the item
                if (!key.startsWith("mcc:")) out.append(key).append(':').append(mcc$text(compound.get(key))).append(',');
            }
            return out.append('}').toString();
        }
        if (tag instanceof ListTag list) {
            StringBuilder out = new StringBuilder("[");
            for (int i = 0; i < list.size(); i++) out.append(i).append(':').append(mcc$text(list.get(i))).append(',');
            return out.append(']').toString();
        }
        if (tag instanceof StringTag) return '"' + tag.getAsString() + '"';
        if (tag instanceof ByteArrayTag bytes) return "[" + bytes.size() + " bytes]";
        if (tag instanceof IntArrayTag ints) {
            StringBuilder out = new StringBuilder("[");
            for (int i : ints.getAsIntArray()) out.append(i).append(',');
            return out.append(']').toString();
        }
        return tag.toString(); // numbers are written as they were
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof NBTBase other)) return false;
        Tag mine = mcc$modern(), others = other.mcc$modern();
        return mine.equals(others) || org.kylebeep.legacyconnector.compat.jdk.SavedNameKeys.alike(mine, others);
    }

    @Override
    public int hashCode() {
        return mcc$hash(org.kylebeep.legacyconnector.compat.jdk.SavedNameKeys.plain(mcc$modern())); // equal tags, equal hashes
    }

    /** 1.7.10's: the kind of a tag is a part of it. */
    private static int mcc$hash(Tag tag) {
        int content;
        if (tag instanceof CompoundTag compound) {
            content = 0;
            for (String key : compound.getAllKeys()) content += key.hashCode() ^ mcc$hash(compound.get(key));
        } else if (tag instanceof ListTag list) {
            content = 1;
            for (Tag element : list) content = 31 * content + mcc$hash(element);
        } else {
            content = tag.hashCode();
        }
        return content ^ tag.getId();
    }

    public static NBTBase createNewByType(byte id) {
        return switch (id) {
            case 1 -> new NBTTagByte((byte) 0);
            case 2 -> new NBTTagShort((short) 0);
            case 3 -> new NBTTagInt(0);
            case 4 -> new NBTTagLong(0);
            case 5 -> new NBTTagFloat(0);
            case 6 -> new NBTTagDouble(0);
            case 7 -> new NBTTagByteArray(new byte[0]);
            case 8 -> new NBTTagString("");
            case 9 -> new NBTTagList();
            case 10 -> new NBTTagCompound();
            case 11 -> new NBTTagIntArray(new int[0]);
            default -> null;
        };
    }

    /** Called by mutators; walks to the root and fires its change listener. */
    protected void mcc$markDirty() {
        Link own = mcc$own;
        if (own != null && own.onChange != null) own.onChange.run();
        for (Link l = mcc$up; l != null; l = l.up) if (l.onChange != null) l.onChange.run();
    }

    public void mcc$setChangeListener(Runnable listener) {
        mcc$own().onChange = listener;
    }

    /** Made on the first tag put into this one, or for a listener; two threads may ask at once. */
    private Link mcc$own() {
        Link own = mcc$own;
        if (own == null) {
            Link made = new Link();
            own = MCC$OWN.compareAndSet(this, null, made) ? made : mcc$own;
            // read again after publishing: the tag may have been put somewhere by another thread meanwhile
            Link up;
            do {
                own.up = up = mcc$up;
            } while (up != mcc$up);
        }
        return own;
    }

    /** This compound or list is in {@code parent} from now on: what is written here is told there too. */
    void mcc$attach(NBTBase parent) {
        Link up = parent.mcc$own();
        mcc$up = up;
        Link own = mcc$own;
        if (own != null) own.up = up;
    }

    /** Wraps a modern tag. Compounds and lists become live views; primitives are copied (they are immutable). */
    public static NBTBase mcc$wrap(Tag tag, NBTBase parent) {
        NBTBase out;
        if (tag instanceof CompoundTag c) out = new NBTTagCompound(c);
        else if (tag instanceof ListTag l) out = new NBTTagList(l);
        else if (tag instanceof ByteTag b) out = new NBTTagByte(b.getAsByte());
        else if (tag instanceof ShortTag s) out = new NBTTagShort(s.getAsShort());
        else if (tag instanceof IntTag i) out = new NBTTagInt(i.getAsInt());
        else if (tag instanceof LongTag l) out = new NBTTagLong(l.getAsLong());
        else if (tag instanceof FloatTag f) out = new NBTTagFloat(f.getAsFloat());
        else if (tag instanceof DoubleTag d) out = new NBTTagDouble(d.getAsDouble());
        else if (tag instanceof ByteArrayTag b) out = new NBTTagByteArray(b.getAsByteArray());
        else if (tag instanceof StringTag s) out = new NBTTagString(s.getAsString());
        else if (tag instanceof IntArrayTag i) out = new NBTTagIntArray(i.getAsIntArray());
        else if (tag instanceof LongArrayTag l) out = new NBTTagIntArray(java.util.Arrays.stream(l.getAsLongArray()).mapToInt(v -> (int) v).toArray());
        else return null;
        if (parent != null && (out instanceof NBTTagCompound || out instanceof NBTTagList)) out.mcc$attach(parent);
        return out;
    }

    public abstract static class NBTPrimitive extends NBTBase {
        public abstract long getLong();

        public abstract int getInt();

        public abstract short getShort();

        public abstract byte getByte();

        public abstract double getDouble();

        public abstract float getFloat();
    }
}
