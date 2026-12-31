package legacyconnector.v1_12_2.net.minecraft.util;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;

/** One entry of a spawner's spawn list: an entity (its saved data, with its id) and a weight. */
public class WeightedSpawnerEntity extends WeightedRandom.Item {
    private final NBTTagCompound nbt;

    public WeightedSpawnerEntity() {
        super(1);
        this.nbt = new NBTTagCompound();
        this.nbt.setString("id", "minecraft:pig");
    }

    public WeightedSpawnerEntity(NBTTagCompound nbtIn) {
        this(nbtIn.hasKey("Weight", 99) ? nbtIn.getInteger("Weight") : 1, nbtIn.getCompoundTag("Entity"));
    }

    public WeightedSpawnerEntity(int itemWeightIn, NBTTagCompound nbtIn) {
        super(itemWeightIn);
        this.nbt = nbtIn;
    }

    /** An entity without an id is a pig, and an id without a namespace is the game's: both are written into the entry's own data. */
    public NBTTagCompound toCompoundTag() {
        if (!nbt.hasKey("id", 8)) nbt.setString("id", "minecraft:pig");
        else if (!nbt.getString("id").contains(":")) nbt.setString("id", new ResourceLocation(nbt.getString("id")).toString());
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("Entity", nbt);
        tag.setInteger("Weight", itemWeight);
        return tag;
    }

    public NBTTagCompound getNbt() {
        return nbt;
    }
}
