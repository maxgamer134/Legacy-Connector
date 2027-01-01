package legacyconnector.v1_7_10.net.minecraft.nbt;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import org.junit.jupiter.api.Test;

/** The tag writer mods look up by its name and call for tags that are no compounds. */
class WriteTag1710Test {
    @Test
    void aTagIsWrittenWithItsIdAndAnEmptyName() throws Exception {
        var bytes = new ByteArrayOutputStream();
        var write = CompressedStreamTools.class.getDeclaredMethod("writeTag", NBTBase.class, DataOutput.class);
        write.setAccessible(true);
        write.invoke(null, new NBTTagString("seed"), new DataOutputStream(bytes));
        var in = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        assertEquals(8, in.readByte());
        assertEquals("", in.readUTF());
        assertEquals("seed", in.readUTF());
        assertEquals(0, in.available());

        bytes.reset();
        write.invoke(null, new NBTTagEnd(), new DataOutputStream(bytes));
        assertEquals(1, bytes.size());
    }

    /** A mod that writes a whole file by it reads it back as a file with a name: type, name, data. */
    @Test
    void anEntryIsWrittenWithItsName() throws Exception {
        var tag = new NBTTagCompound();
        tag.setString("Materials", "Alpha");
        tag.setByteArray("Blocks", new byte[] {1, 0, 4});
        var bytes = new ByteArrayOutputStream();
        NBTTagCompound.writeEntry("Schematic", tag, new DataOutputStream(bytes));
        var in = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        assertEquals(10, in.readByte());
        assertEquals("Schematic", in.readUTF());
        assertEquals(tag, CompressedStreamTools.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))));

        bytes.reset();
        NBTTagCompound.writeEntry("end", new NBTTagEnd(), new DataOutputStream(bytes));
        assertEquals(1, bytes.size());
    }

    @Test
    void everyTagWritesItsData() throws Exception {
        var bytes = new ByteArrayOutputStream();
        var write = NBTBase.class.getDeclaredMethod("write", DataOutput.class);
        write.invoke(new NBTTagInt(7), new DataOutputStream(bytes));
        write.invoke(new NBTTagByteArray(new byte[] {5, 6}), new DataOutputStream(bytes));
        var in = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        assertEquals(7, in.readInt());
        assertEquals(2, in.readInt());
        assertEquals(5, in.readByte());
        assertEquals(6, in.readByte());
        assertEquals(0, in.available());
    }
}
