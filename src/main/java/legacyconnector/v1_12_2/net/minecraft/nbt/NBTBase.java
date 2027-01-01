package legacyconnector.v1_12_2.net.minecraft.nbt;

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
    public static final String[] NBTTypes = {"END", "BYTE", "SHORT", "INT", "LONG", "FLOAT", "DOUBLE", "BYTE[]", "STRING", "LIST", "COMPOUND", "INT[]", "LONG[]"};

    /**
     * The {@link Link} of the compound or list this one is in. A tag does not reference the tag it is in: a mod that keeps a part of a tag would keep
     * all of it, which 1.12's tags, knowing no parent, did not.
     */
    private transient volatile Link mcc$up;
    private transient volatile Link mcc$own;
    private static final java.util.concurrent.atomic.AtomicReferenceFieldUpdater<NBTBase, Link> MCC$OWN =
            java.util.concurrent.atomic.AtomicReferenceFieldUpdater.newUpdater(NBTBase.class, Link.class, "mcc$own");

    /** What the tags in a compound or list reach it by: the write count and what hangs on it, not the tag. */
    private static final class Link {
        volatile Link up;
        /** Writes to the tags below; the tag's own are in {@link NBTBase#mcc$writes}. */
        int writes;
        Runnable onChange;
        Object owner;
    }

    public abstract byte getId();

    public abstract NBTBase copy();

    /** The 1.12 name of {@link #NBTTypes}. */
    public static final String[] NBT_TYPES = NBTTypes;

    public static String getTypeName(int id) {
        return switch (id) {
            case 0 -> "TAG_End";
            case 1 -> "TAG_Byte";
            case 2 -> "TAG_Short";
            case 3 -> "TAG_Int";
            case 4 -> "TAG_Long";
            case 5 -> "TAG_Float";
            case 6 -> "TAG_Double";
            case 7 -> "TAG_Byte_Array";
            case 8 -> "TAG_String";
            case 9 -> "TAG_List";
            case 10 -> "TAG_Compound";
            case 11 -> "TAG_Int_Array";
            case 12 -> "TAG_Long_Array";
            case 99 -> "Any Numeric Tag";
            default -> "UNKNOWN";
        };
    }

    /** Overridden by compounds, lists and arrays. */
    public boolean isEmpty() {
        return false;
    }

    protected static NBTBase create(byte id) {
        return createNewByType(id);
    }

    public abstract Tag mcc$modern();

    protected String getString() {
        return mcc$modern().getAsString();
    }

    @Override
    public String toString() {
        return text(mcc$modern());
    }

    /** 1.12.2's text form: strings always in double quotes, entries in the order the compound holds them (the modern form sorts them and chooses its quotes). */
    private static String text(Tag tag) {
        if (tag instanceof StringTag s) return NBTTagString.quoteAndEscape(s.getAsString());
        if (tag instanceof CompoundTag c) {
            StringBuilder out = new StringBuilder("{");
            for (String key : c.getAllKeys()) {
                if (out.length() > 1) out.append(',');
                out.append(plainKey(key) ? key : NBTTagString.quoteAndEscape(key)).append(':').append(text(c.get(key)));
            }
            return out.append('}').toString();
        }
        if (tag instanceof ListTag l) {
            StringBuilder out = new StringBuilder("[");
            for (int i = 0; i < l.size(); i++) out.append(i == 0 ? "" : ",").append(text(l.get(i)));
            return out.append(']').toString();
        }
        return tag.toString();
    }

    private static boolean plainKey(String key) {
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '.' || c == '_' || c == '+' || c == '-')) return false;
        }
        return !key.isEmpty();
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof NBTBase other)) return false;
        Tag mine = mcc$modern(), others = other.mcc$modern();
        return mine.equals(others) || org.kylebeep.legacyconnector.compat.jdk.SavedNameKeys.alike(mine, others);
    }

    @Override
    public int hashCode() {
        return hash(org.kylebeep.legacyconnector.compat.jdk.SavedNameKeys.plain(mcc$modern())); // equal tags, equal hashes
    }

    /** The hash of the old tags, which has the kind of the tag in it. */
    private static int hash(Tag tag) {
        int content = 0;
        if (tag instanceof CompoundTag c) {
            for (String key : c.getAllKeys()) content += key.hashCode() ^ hash(c.get(key));
        } else if (tag instanceof ListTag l) {
            content = 1;
            for (int i = 0; i < l.size(); i++) content = 31 * content + hash(l.get(i));
        } else {
            content = tag.hashCode();
        }
        return tag.getId() ^ content;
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
            case 12 -> new NBTTagLongArray(new long[0]);
            default -> null;
        };
    }

    private transient int mcc$writes;

    /** How often something was written to this tag or a tag in it, so a reader can tell that nothing was without comparing the tags. */
    public final int mcc$writes() {
        Link own = mcc$own;
        return own == null ? mcc$writes : mcc$writes + own.writes;
    }

    /** Called by mutators; walks to the root and fires its change listener. */
    protected void mcc$markDirty() {
        mcc$writes++;
        Link own = mcc$own;
        if (own != null && own.onChange != null) own.onChange.run();
        for (Link l = mcc$up; l != null; l = l.up) {
            l.writes++;
            if (l.onChange != null) l.onChange.run();
        }
    }

    public void mcc$setChangeListener(Runnable listener) {
        mcc$own().onChange = listener;
    }

    /**
     * The live item stack view this is the tag of. In 1.12.2 the tag was the stack's own, so a mod may keep the tag, or a part of it, and change it
     * later: as long as it is held, so is the view the change is read from (view and stack are collected together, {@code LegacyViewHolder}).
     */
    public final void mcc$ownedBy(Object view) {
        mcc$own().owner = view;
    }

    /** Made on the first tag put into this one, or for a listener or an owner; two threads may ask at once. */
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
        else if (tag instanceof LongArrayTag l) out = new NBTTagLongArray(l.getAsLongArray());
        else return null;
        if (parent != null && (out instanceof NBTTagCompound || out instanceof NBTTagList)) out.mcc$attach(parent);
        return out;
    }


    /** 1.12.2's name of {@link #isEmpty} (the snapshot mappings renamed it). */
    public boolean hasNoTags() {
        return isEmpty();
    }

    /** {@link #getTypeName} under the name of the stable mappings. */
    public static String getTagTypeName(int id) {
        return getTypeName(id);
    }
}
