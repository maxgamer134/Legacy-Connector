package legacyconnector.v1_12_2.net.minecraft.nbt;

import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.Tag;

public class NBTTagDouble extends NBTPrimitive {
    private final double data;

    public NBTTagDouble(double data) {
        this.data = data;
    }

    @Override
    public byte getId() {
        return 6;
    }

    @Override
    public NBTTagDouble copy() {
        return new NBTTagDouble(data);
    }

    @Override
    public Tag mcc$modern() {
        return DoubleTag.valueOf(data);
    }

    @Override
    public long getLong() {
        return (long) Math.floor(data);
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
