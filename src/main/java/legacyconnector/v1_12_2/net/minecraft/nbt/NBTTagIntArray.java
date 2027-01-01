package legacyconnector.v1_12_2.net.minecraft.nbt;

import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.Tag;

public class NBTTagIntArray extends NBTBase {
    private final int[] data;

    public NBTTagIntArray(int[] data) {
        this.data = data;
    }

    @Override
    public byte getId() {
        return 11;
    }

    @Override
    public NBTBase copy() {
        return new NBTTagIntArray(data.clone());
    }

    @Override
    public Tag mcc$modern() {
        // the array itself, as in the game: a mod may go on writing into the array it handed over
        return new IntArrayTag(data);
    }

    public int[] getIntArray() {
        return data;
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
