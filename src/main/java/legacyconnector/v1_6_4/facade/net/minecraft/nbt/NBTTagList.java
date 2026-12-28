package legacyconnector.v1_6_4.facade.net.minecraft.nbt;

/** Facade of the 1.7.10 shim's {@code NBTTagList} for 1.4.7 to 1.6.4 mods. See {@code Hierarchy.facadeOf}. Never instantiated. */
public final class NBTTagList {
    private NBTTagList() {}

    /** {@code write(out)}: a byte with the type of the entries (1 for an empty list), their number as an int, then the bare data of each. */
    public static void write(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList self, java.io.DataOutput out) throws java.io.IOException {
        net.minecraft.nbt.ListTag list = self.mcc$modern();
        out.writeByte(list.isEmpty() ? 1 : org.kylebeep.legacyconnector.core.OldNbt.elementType(list));
        out.writeInt(list.size());
        for (net.minecraft.nbt.Tag tag : list) tag.write(out);
    }

    /** {@code load(in)}: replaces the entries by the ones {@link #write} wrote. */
    public static void load(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList self, java.io.DataInput in) throws java.io.IOException {
        byte type = in.readByte();
        int count = in.readInt();
        net.minecraft.nbt.ListTag list = self.mcc$modern();
        while (!list.isEmpty()) self.removeTag(list.size() - 1);
        for (int i = 0; i < count; i++) {
            // an entry of type 0 (end) has no data and the modern list takes none; no list the game wrote holds one
            if (type == 0) continue;
            net.minecraft.nbt.Tag tag = net.minecraft.nbt.TagTypes.getType(type).load(in, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            self.appendTag(legacyconnector.v1_7_10.net.minecraft.nbt.NBTBase.mcc$wrap(tag, null));
        }
    }
}
