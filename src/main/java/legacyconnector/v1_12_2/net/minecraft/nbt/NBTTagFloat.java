package legacyconnector.v1_12_2.net.minecraft.nbt;

import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.Tag;

public class NBTTagFloat extends NBTPrimitive {
    private final float data;

    public NBTTagFloat(float data) {
        this.data = data;
    }

    @Override
    public byte getId() {
        return 5;
    }

    @Override
    public NBTTagFloat copy() {
        return new NBTTagFloat(data);
    }

    @Override
    public Tag mcc$modern() {
        return FloatTag.valueOf(data);
    }

    @Override
    public long getLong() {
        return (long) data;
    }

    @Override
    public int getInt() {
        return legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(data);
    }

    @Override
    public short getShort() {
        return (short) (legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(data) & 65535);
    }

    @Override
    public byte getByte() {
        return (byte) (legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(data) & 255);
    }

    @Override
    public double getDouble() {
        return (double) data;
    }

    @Override
    public float getFloat() {
        return (float) data;
    }
}
