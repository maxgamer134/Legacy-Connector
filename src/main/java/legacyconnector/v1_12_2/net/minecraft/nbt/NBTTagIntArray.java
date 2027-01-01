package legacyconnector.v1_12_2.net.minecraft.nbt;

import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.Tag;

public class NBTTagIntArray extends NBTBase {
    /** The original's field: editors of saved data read and set it by reflection. */
    private int[] intArray;

    public NBTTagIntArray(int[] data) {
        this.intArray = data;
    }

    @Override
    public byte getId() {
        return 11;
    }

    @Override
    public NBTBase copy() {
        return new NBTTagIntArray(intArray.clone());
    }

    @Override
    public Tag mcc$modern() {
        // the array itself, as in the game: a mod may go on writing into the array it handed over
        return new IntArrayTag(intArray);
    }

    public int[] getIntArray() {
        return intArray;
    }


    public NBTTagIntArray(java.util.List<Integer> values) {
        this(mcc$ints(values));
    }

    private static int[] mcc$ints(java.util.List<Integer> values) {
        int[] out = new int[values.size()];
        for (int i = 0; i < out.length; i++) {
            Integer v = values.get(i);
            out[i] = v == null ? 0 : v;
        }
        return out;
    }
}
