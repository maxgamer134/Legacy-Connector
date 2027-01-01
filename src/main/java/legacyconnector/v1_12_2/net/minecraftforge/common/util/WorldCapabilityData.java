package legacyconnector.v1_12_2.net.minecraftforge.common.util;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProvider;
import legacyconnector.v1_12_2.net.minecraft.world.storage.WorldSavedData;

/**
 * Forge 1.12.2's saved data of a world's capabilities, found under {@link #ID} in the world's own storage. The layer keeps them in a file of its own
 * ({@code WorldCapabilities1122}); the one in the storage shows what is saved there.
 */
public class WorldCapabilityData extends WorldSavedData {
    public static final String ID = "capabilities";
    private INBTSerializable<NBTTagCompound> serializable;
    private NBTTagCompound capNBT;

    public WorldCapabilityData(String name) {
        super(name);
    }

    public WorldCapabilityData(INBTSerializable<NBTTagCompound> serializable) {
        super(ID);
        this.serializable = serializable;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        capNBT = nbt;
        if (serializable != null) {
            serializable.deserializeNBT(capNBT);
            capNBT = null;
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        return serializable != null ? serializable.serializeNBT() : nbt;
    }

    @Override
    public boolean isDirty() {
        return true;
    }

    public void setCapabilities(WorldProvider provider, INBTSerializable<NBTTagCompound> capabilities) {
        serializable = capabilities;
        if (capNBT != null && serializable != null) {
            serializable.deserializeNBT(capNBT);
            capNBT = null;
        }
    }
}
