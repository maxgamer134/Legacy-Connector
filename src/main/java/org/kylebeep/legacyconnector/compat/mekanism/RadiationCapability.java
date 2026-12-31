package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityManager;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityToken;
import mekanism.api.radiation.capability.IRadiationShielding;
import mekanism.common.capabilities.Capabilities;

/** The capability of {@code IRadiationShielding}: the interface kept its name in 10.7, where only items have it. */
public final class RadiationCapability implements Supplier<Capability<IRadiationShielding>> {
    @Override
    public Capability<IRadiationShielding> get() {
        return new Capability<>("mekanism/api/radiation/capability/IRadiationShielding", null, null, Capabilities.RADIATION_SHIELDING);
    }

    /** {@code Capabilities.RADIATION_SHIELDING} of 10.4. */
    public static Capability<IRadiationShielding> shielding() {
        return CapabilityManager.get(new CapabilityToken<IRadiationShielding>() {});
    }
}
