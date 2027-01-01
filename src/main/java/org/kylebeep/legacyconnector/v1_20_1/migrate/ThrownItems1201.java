package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.Supplier;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * The stack of a thrown item up to 1.20.1 (read from 1.20.1's {@code ThrowableItemProjectile}): the entity's data started empty, {@code getItem()} made a
 * stack of {@code getDefaultItem()} whenever it was, and an empty one was not saved. 1.21.1 asks {@code getDefaultItem()} once, inside the constructor of the
 * super class: a mod's class that answers from a field of its own (Thermal's grenades) or from its entity data (Quark's parrot egg) has none yet, so
 * the entity could not even be made. Classes of translated mods keep the old order ({@code ThrownItemLegacyDefault1201Mixin}); all others keep 1.21.1's.
 */
public final class ThrownItems1201 {
    private ThrownItems1201() {
    }

    /** What the mixin gives every thrown item. */
    public interface Holder {
        /** The stack in the entity's data. */
        ItemStack legacyconnector$storedItem();

        Item legacyconnector$defaultItem();
    }

    private static final ClassValue<Boolean> LEGACY = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return LegacyCallers.fromTranslatedJar(type);
        }
    };

    /** Whether the entity's class is a translated mod's. */
    public static boolean legacy(Object projectile) {
        return LEGACY.get(projectile.getClass());
    }

    /**
     * {@code getItemRaw()}: the stack in the entity's data. 1.20.1's {@code setItem} left out a plain stack of the default item, so that one is answered as
     * empty, as is the default 1.21.1 puts there itself.
     */
    public static ItemStack rawItem(ThrowableItemProjectile projectile) {
        Holder holder = (Holder) projectile;
        return raw(holder.legacyconnector$storedItem(), holder::legacyconnector$defaultItem);
    }

    static ItemStack raw(ItemStack stored, Supplier<Item> defaultItem) {
        if (stored.isEmpty() || !stored.isComponentsPatchEmpty()) return stored;
        return isDefault(stored, defaultItem.get()) ? ItemStack.EMPTY : stored;
    }

    /** What {@code setItem} of 1.16.5 to 1.20.1 left out: a stack of the default item with no data of its own. */
    public static boolean isDefault(ItemStack stack, Item defaultItem) {
        return defaultItem != null && stack.is(defaultItem) && stack.isComponentsPatchEmpty();
    }
}
