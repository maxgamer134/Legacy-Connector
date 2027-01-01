package legacyconnector.v1_7_10.net.minecraft.nbt;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataOutput;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.kylebeep.legacyconnector.core.network.PeerNbt;

/** NBT file/stream IO (the format did not change between 1.7.10 and 1.21). */
public class CompressedStreamTools {
    public static NBTTagCompound readCompressed(InputStream in) throws IOException {
        return new NBTTagCompound(org.kylebeep.legacyconnector.v1_7_10.bridge.PlayerTags1710.give(NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap())));
    }

    public static void writeCompressed(NBTTagCompound tag, OutputStream out) throws IOException {
        NbtIo.writeCompressed(org.kylebeep.legacyconnector.v1_7_10.bridge.PlayerTags1710.take(tag.mcc$modern()), out);
    }

    public static byte[] compress(NBTTagCompound tag) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeCompressed(tag, out);
        return out.toByteArray();
    }

    public static NBTTagCompound decompress(byte[] data) throws IOException {
        return readCompressed(new ByteArrayInputStream(data));
    }

    public static NBTTagCompound read(DataInput in) throws IOException {
        return new NBTTagCompound(org.kylebeep.legacyconnector.v1_7_10.bridge.PlayerTags1710.give(NbtIo.read(in)));
    }

    /** A tag of any type as {@link #writeTag} writes it, its name dropped; {@code depth} is how deep it lies. Private in 1.7.10, mods reach it by reflection. */
    public static NBTBase func_152455_a(DataInput in, int depth, NBTSizeTracker tracker) throws IOException {
        var tag = PeerNbt.readAny(in, tracker == null ? bytes -> {} : bytes -> tracker.func_152450_a(bytes * 8L), tracker == null ? 0 : tracker.mcc$max());
        return tag.getId() == 0 ? new NBTTagEnd() : NBTBase.mcc$wrap(tag, null);
    }

    /** A tag of any type: its id and, unless it is the end tag, an empty name and the payload. Private in 1.7.10, mods reach it by reflection. */
    public static void writeTag(NBTBase tag, DataOutput out) throws IOException {
        out.writeByte(tag.getId());
        if (tag.getId() == 0) return;
        out.writeUTF("");
        tag.mcc$modern().write(out);
    }

    public static void write(NBTTagCompound tag, DataOutput out) throws IOException {
        NbtIo.write(org.kylebeep.legacyconnector.v1_7_10.bridge.PlayerTags1710.take(tag.mcc$modern()), out);
    }

    /**
     * An uncompressed NBT file, as 1.7.10's read(File) read it (write(File) and safeWrite write that form); a gzipped file, which
     * earlier versions of this layer wrote here, is still read.
     */
    public static NBTTagCompound read(File file) throws IOException {
        if (!file.exists()) return null;
        try (InputStream raw = new java.io.BufferedInputStream(new FileInputStream(file))) {
            raw.mark(2);
            int b0 = raw.read(), b1 = raw.read();
            raw.reset();
            if (b0 == 0x1f && b1 == 0x8b) return readCompressed(raw);
            return read((DataInput) new java.io.DataInputStream(raw));
        }
    }

    public static void safeWrite(NBTTagCompound tag, File file) throws IOException {
        File tmp = new File(file.getAbsolutePath() + "_tmp");
        if (tmp.exists()) tmp.delete();
        write(tag, tmp);
        if (file.exists()) file.delete();
        if (file.exists()) throw new IOException("Failed to delete " + file);
        tmp.renameTo(file);
    }

    public static NBTTagCompound decompress(byte[] data, NBTSizeTracker tracker) throws IOException {
        if (tracker == null) return decompress(data);
        return new NBTTagCompound(PeerNbt.readCompressed(data, bytes -> tracker.func_152450_a(bytes * 8L), tracker.mcc$max()));
    }

    /** The bytes read are charged to the tracker, which refuses a tag over its limit. */
    public static NBTTagCompound read(DataInput in, NBTSizeTracker tracker) throws IOException {
        if (tracker == null) return read(in);
        return new NBTTagCompound(PeerNbt.read(in, bytes -> tracker.func_152450_a(bytes * 8L), tracker.mcc$max()));
    }

    /** 1.7.10's MCP mappings never named this one, so mods call it by its SRG name (DragonAPI's NBT files). */
    public static NBTTagCompound func_152456_a(DataInput in, NBTSizeTracker tracker) throws IOException {
        return read(in, tracker);
    }

    public static NBTTagCompound readFromFile(File file, NBTSizeTracker tracker) throws IOException {
        return read(file);
    }

    public static NBTTagCompound read(java.io.DataInputStream in) throws IOException {
        return read((DataInput) in);
    }

    /** The whole tag is made before the file is opened, which empties it: what stops the making leaves the old file as it is. */
    public static void write(NBTTagCompound tag, File file) throws IOException {
        ByteArrayOutputStream whole = new ByteArrayOutputStream();
        write(tag, (DataOutput) new java.io.DataOutputStream(whole));
        try (OutputStream out = new FileOutputStream(file)) {
            whole.writeTo(out);
        }
    }
}
