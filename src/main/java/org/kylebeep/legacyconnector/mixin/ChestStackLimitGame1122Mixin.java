package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.Container;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Coremod hook sites (generic, {@code CoremodSitesGame1122.CHEST_STACK_LIMIT/CART_STACK_LIMIT}): 1.12.2 coremods answered the stack limit of chests and
 * container minecarts ({@code TileEntityChest/EntityMinecartContainer.getInventoryStackLimit}, the constant 64). The game's chests and container minecarts
 * take {@code Container.getMaxStackSize}'s default; this gives them the method, which answers that default (asked from the interface, so another mod's
 * change of it is kept) unless such a hook is there.
 */
@CoremodHook
@Mixin({ChestBlockEntity.class, AbstractMinecartContainer.class})
public abstract class ChestStackLimitGame1122Mixin implements Container {
    /** Container.getMaxStackSize, merged into the targets (neither declares it). */
    @Override
    public int getMaxStackSize() {
        // without a legacy hook the answer is whatever Container's default says: other mods change that default (a raised stack limit), and a
        // constant here hid it, so chests cut stacks to 99 and the rest of the stack was lost (issue 683)
        int inherited = Container.super.getMaxStackSize();
        if (!CoremodSitesGame1122.CHEST_STACK_LIMIT.listed() && !CoremodSitesGame1122.CART_STACK_LIMIT.listed()) return inherited;
        return CoremodSitesGame1122.containerStackLimit(this, inherited);
    }
}
