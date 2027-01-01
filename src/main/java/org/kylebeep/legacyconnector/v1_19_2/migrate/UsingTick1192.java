package org.kylebeep.legacyconnector.v1_19_2.migrate;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Implemented by a mod item class that overrides Forge's {@code IForgeItem.onUsingTick} (1.13.2 to 1.19.2; its default did nothing). Forge asked it every
 * tick of a use right before the game's own {@code onUseTick}, which an item may have as well ({@code LivingEntityUsingTick1192Mixin}).
 */
public interface UsingTick1192 {
    void onUsingTick(ItemStack stack, LivingEntity entity, int count);

    /** {@code item.onUsingTick(stack, entity, count)} on any item: its own, else Forge's default. */
    static void tick(Object item, ItemStack stack, LivingEntity entity, int count) {
        if (item instanceof UsingTick1192 own) own.onUsingTick(stack, entity, count);
    }
}
