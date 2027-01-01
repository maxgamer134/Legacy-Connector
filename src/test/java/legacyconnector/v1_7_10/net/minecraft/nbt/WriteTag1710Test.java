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
}
