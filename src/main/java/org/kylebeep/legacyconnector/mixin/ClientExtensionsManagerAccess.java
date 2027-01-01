package org.kylebeep.legacyconnector.mixin;

import java.util.Map;
import net.neoforged.neoforge.client.extensions.common.ClientExtensionsManager;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The client extensions NeoForge looks up per fluid type ({@code IClientFluidTypeExtensions.of}), for {@code DispatcherFluids1165}, and per item
 * ({@code IClientItemExtensions.of}), for {@code Client1165}.
 */
@Mixin(ClientExtensionsManager.class)
public interface ClientExtensionsManagerAccess {
    @Accessor("FLUID_TYPE_EXTENSIONS")
    static Map<FluidType, IClientFluidTypeExtensions> legacyconnector$fluidTypeExtensions() {
        throw new AssertionError();
    }

    /** The client item extensions ({@code IClientItemExtensions.of}), for an item renderer a 1.16 mod gives at client setup ({@code Client1165}). */
    @Accessor("ITEM_EXTENSIONS")
    static Map<net.minecraft.world.item.Item, net.neoforged.neoforge.client.extensions.common.IClientItemExtensions> legacyconnector$itemExtensions() {
        throw new AssertionError();
    }

    @Accessor("BLOCK_EXTENSIONS")
    static Map<net.minecraft.world.level.block.Block, net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions> legacyconnector$blockExtensions() {
        throw new AssertionError();
    }

    @Accessor("MOB_EFFECT_EXTENSIONS")
    static Map<net.minecraft.world.effect.MobEffect, net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions> legacyconnector$mobEffectExtensions() {
        throw new AssertionError();
    }
}
