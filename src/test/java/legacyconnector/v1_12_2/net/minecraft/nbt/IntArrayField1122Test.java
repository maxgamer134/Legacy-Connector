package legacyconnector.v1_12_2.net.minecraft.nbt;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraft.nbt.IntArrayTag;
import org.junit.jupiter.api.Test;

/** An editor of saved data sets the numbers of a tag through the original's private field. */
class IntArrayField1122Test {
    @Test
    void theNumbersAreReadAndSetByEitherName() {
        for (String name : new String[] {"intArray", "field_74749_a"}) {
            var tag = new NBTTagIntArray(new int[] {1, 2});
            assertArrayEquals(new int[] {1, 2}, (int[]) ReflectionHelper.getPrivateValue(NBTTagIntArray.class, tag, name));
            ReflectionHelper.setPrivateValue(NBTTagIntArray.class, tag, new int[] {3, 4, 5}, name);
            assertArrayEquals(new int[] {3, 4, 5}, tag.getIntArray());
            assertArrayEquals(new int[] {3, 4, 5}, ((IntArrayTag) tag.mcc$modern()).getAsIntArray());
        }
    }
}
