package org.kylebeep.legacyconnector.compat.mekanism;

import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.BoundCapability;

/** Mekanism 10.4's {@code IPigmentHandler} (1.20.1); 10.7 has one handler for the four kinds of chemicals. See {@link ChemicalCapabilities}. */
@BoundCapability(ChemicalCapabilities.Pigment.class)
public interface IPigmentHandler extends KindHandler {
}
