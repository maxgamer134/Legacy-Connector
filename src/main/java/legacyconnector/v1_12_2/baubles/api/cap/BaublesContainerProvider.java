package legacyconnector.v1_12_2.baubles.api.cap;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.INBTSerializable;

/** Baubles: a container as the capability of whatever it is attached to. */
public class BaublesContainerProvider implements INBTSerializable<NBTTagCompound>, ICapabilityProvider {
    private final BaublesContainer container;

    public BaublesContainerProvider(BaublesContainer container) {
        this.container = container;
    }

    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        return capability == BaublesCapabilities.CAPABILITY_BAUBLES;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
        return capability == BaublesCapabilities.CAPABILITY_BAUBLES ? (T) container : null;
    }

    @Override
    public NBTTagCompound serializeNBT() {
        return container.serializeNBT();
    }

    @Override
    public void deserializeNBT(NBTTagCompound nbt) {
        container.deserializeNBT(nbt);
    }
}
