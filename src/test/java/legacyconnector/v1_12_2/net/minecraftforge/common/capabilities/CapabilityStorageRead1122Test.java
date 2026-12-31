package legacyconnector.v1_12_2.net.minecraftforge.common.capabilities;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTBase;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import org.junit.jupiter.api.Test;

/** {@code Capability.readNBT} hands the capability, instance, side and tag to the mod's storage. */
class CapabilityStorageRead1122Test {
    @Test
    void readNbtReachesTheModsStorage() {
        var seen = new Object[4];
        var storage = new Capability.IStorage<Object>() {
            @Override public NBTBase writeNBT(Capability<Object> capability, Object instance, EnumFacing side) {
                return null;
            }

            @Override public void readNBT(Capability<Object> capability, Object instance, EnumFacing side, NBTBase nbt) {
                seen[0] = capability;
                seen[1] = instance;
                seen[2] = side;
                seen[3] = nbt;
            }
        };
        var capability = new Capability<Object>("answers", storage, Object::new);
        var instance = new Object();
        var tag = new NBTTagCompound();

        capability.readNBT(instance, EnumFacing.UP, tag);

        assertArrayEquals(new Object[] {capability, instance, EnumFacing.UP, tag}, seen);
    }
}
