package legacyconnector.v1_21_1.net.minecraft.client.renderer.item;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** An item model property that is kept between 0 and 1. */
public interface ClampedItemPropertyFunction extends ItemPropertyFunction {
    @Override
    default float call(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed) {
        return Mth.clamp(unclampedCall(stack, level, entity, seed), 0.0f, 1.0f);
    }

    float unclampedCall(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed);
}
