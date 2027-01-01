package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityManager;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityToken;
import mekanism.api.energy.IStrictEnergyHandler;
import mekanism.common.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.capabilities.ItemCapability;

/** The capability of {@code IStrictEnergyHandler}: the interface kept its name in 10.7, so 1.20.1's capability is 10.7's keys and needs no view. */
public final class EnergyCapability implements Supplier<Capability<IStrictEnergyHandler>> {
    @Override
    public Capability<IStrictEnergyHandler> get() {
        BlockCapability<IStrictEnergyHandler, ?> block = Capabilities.STRICT_ENERGY.block();
        EntityCapability<IStrictEnergyHandler, ?> entity = Capabilities.STRICT_ENERGY.entity();
        ItemCapability<IStrictEnergyHandler, ?> item = Capabilities.STRICT_ENERGY.item();
        return new Capability<>("mekanism/api/energy/IStrictEnergyHandler", block, entity, item);
    }

    /** {@code Capabilities.STRICT_ENERGY} of 10.4. */
    public static Capability<IStrictEnergyHandler> strictEnergy() {
        return CapabilityManager.get(new CapabilityToken<IStrictEnergyHandler>() {});
    }
}
