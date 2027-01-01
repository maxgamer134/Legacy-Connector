package legacyconnector.v1_7_10.net.minecraft.nbt;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.Test;

/** An array tag put into a compound keeps the mod's array: Paint This puts the palette's tag in first and writes the dyes into the array after. */
class SharedArrayTagTest {
    @Test void laterWritesReachTheCompound() {
        NBTTagCompound tag = new NBTTagCompound();
        byte[] bytes = new byte[2];
        int[] ints = new int[2];
        tag.setTag("bytes", new NBTTagByteArray(bytes));
        tag.setTag("ints", new NBTTagIntArray(ints));
        bytes[1] = 5;
        ints[1] = 7;
        assertArrayEquals(new byte[] {0, 5}, tag.getByteArray("bytes"));
        assertArrayEquals(new int[] {0, 7}, tag.getIntArray("ints"));
        tag.getByteArray("bytes")[0] = 3;
        assertArrayEquals(new byte[] {3, 5}, tag.getByteArray("bytes"));
    }

    @Test void aCopyIsItsOwn() {
        NBTTagCompound tag = new NBTTagCompound();
        byte[] bytes = new byte[2];
        tag.setTag("bytes", new NBTTagByteArray(bytes));
        NBTTagCompound copy = (NBTTagCompound) tag.copy();
        bytes[1] = 5;
        assertArrayEquals(new byte[2], copy.getByteArray("bytes"));
    }

    @Test void aListReadsWhatItWrote() throws java.io.IOException {
        NBTTagList list = new NBTTagList(), read = new NBTTagList();
        list.appendTag(new NBTTagString("a"));
        list.appendTag(new NBTTagString("b"));
        read.appendTag(new NBTTagString("before"));
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        list.write(new java.io.DataOutputStream(bytes));
        read.load(new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray())));
        assertArrayEquals(new String[] {"a", "b"}, new String[] {read.getStringTagAt(0), read.getStringTagAt(1)});
        org.junit.jupiter.api.Assertions.assertEquals(2, read.tagCount());
    }
}
