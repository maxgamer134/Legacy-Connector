package org.kylebeep.legacyconnector.v1_14_4.curios;

import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CuriosCompat;

/** Curios 1.x's {@code CuriosCapability}: a curio attached to a stack is filed under the same key as a 1.20.1 mod's. */
public final class CuriosCapability1144 {
    public static final Capability<Curio1144> ITEM = item();
    public static final ResourceLocation ID_ITEM = ResourceLocation.fromNamespaceAndPath("curios", "item");
    public static final ResourceLocation ID_INVENTORY = ResourceLocation.fromNamespaceAndPath("curios", "inventory");

    private CuriosCapability1144() {}

    @SuppressWarnings("unchecked")
    private static Capability<Curio1144> item() {
        return (Capability<Curio1144>) (Capability<?>) CuriosCompat.itemCapability();
    }
}
