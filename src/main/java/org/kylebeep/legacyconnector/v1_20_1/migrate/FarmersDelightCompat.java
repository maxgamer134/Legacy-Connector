package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.RecipeWrapper;

/**
 * Farmer's Delight 1.20.1 to 1.21.1 (the library is bridged: its 1.21.1 build is loaded, wiki Bridges). Stand-ins for the classes the 1.21.1 build dropped
 * ({@code lib-classes.tsv}).
 */
public final class FarmersDelightCompat {
    private FarmersDelightCompat() {}

    /** The sound of a cutting recipe, given by its id in 1.20.1 (empty: the board's own sound). */
    public static Optional<SoundEvent> sound(String id) {
        ResourceLocation key = id == null || id.isEmpty() ? null : ResourceLocation.tryParse(id);
        return key == null ? Optional.empty() : BuiltInRegistries.SOUND_EVENT.getOptional(key);
    }

    /** {@code getSoundEventID()}, from what {@code getSoundEvent()} answers. */
    public static Object soundId(Optional<?> sound) {
        return sound.map(s -> BuiltInRegistries.SOUND_EVENT.getKey((SoundEvent) s)).map(ResourceLocation::toString).orElse("");
    }

    /** The inventory {@code rollResults} got as a third argument: the board's, which earlier builds did not hand over. */
    public static RecipeWrapper noInventory() {
        return new RecipeWrapper(new ItemStackHandler(1));
    }

    /** {@code KelpRollItem}: a food that takes twice as long to eat (64 ticks); 1.21.1's kelp roll is a plain item with a food component. */
    public static class KelpRollItem extends Item {
        public KelpRollItem(Item.Properties properties) {
            super(properties);
        }

        @Override
        public int getUseDuration(ItemStack stack, LivingEntity entity) {
            return 64;
        }
    }
}
