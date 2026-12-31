package legacyconnector.v1_7_10.mcp.mobius.waila.api;

import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/** Draws in the world at the block the player looks at. */
public interface IWailaBlockDecorator {
    void decorateBlock(ItemStack stack, IWailaDataAccessor accessor, IWailaConfigHandler config);
}
