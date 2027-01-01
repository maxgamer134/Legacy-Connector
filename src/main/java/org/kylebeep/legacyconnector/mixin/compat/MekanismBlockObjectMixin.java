package org.kylebeep.legacyconnector.mixin.compat;

import mekanism.api.providers.IBlockProvider;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** PACK COMPAT (Mekanism): 10.4's registry object was an {@code IBlockProvider} itself, and add-ons pass and store it as one; 10.7's only holds the thing. */
@Pseudo
@Mixin(targets = "mekanism.common.registration.impl.BlockRegistryObject", remap = false)
public abstract class MekanismBlockObjectMixin implements IBlockProvider {
    @Override
    public Block getBlock() {
        return (Block) ((DeferredHolder<?, ?>) (Object) this).value();
    }
}
