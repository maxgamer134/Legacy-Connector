package legacyconnector.v1_7_10.net.minecraft.nbt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.junit.jupiter.api.Test;

/** Tags of any type, as mods read them through 1.7.10's private method. */
class ReadAnyTag1710Test {
    private static DataInputStream written(NBTBase tag) throws IOException {
        var bytes = new ByteArrayOutputStream();
        CompressedStreamTools.writeTag(tag, new DataOutputStream(bytes));
        return new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
    }

    @Test
    void whatWasWrittenIsRead() throws IOException {
        assertEquals("tea", assertInstanceOf(NBTTagString.class, CompressedStreamTools.func_152455_a(written(new NBTTagString("tea")), 0, NBTSizeTracker.INFINITE)).getString());
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("cups", 7);
        assertEquals(tag, CompressedStreamTools.func_152455_a(written(tag), 0, new NBTSizeTracker(4096)));
        assertInstanceOf(NBTTagEnd.class, CompressedStreamTools.func_152455_a(new DataInputStream(new ByteArrayInputStream(new byte[1])), 0, null));
    }

    @Test
    void theLimitHolds() {
        assertThrows(Exception.class, () -> CompressedStreamTools.func_152455_a(written(new NBTTagIntArray(new int[1000])), 0, new NBTSizeTracker(64)));
    }
}
