package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.util.OwnMethods;
import org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201;

/**
 * Forge 1.20.1 asked the item whether a stack takes damage ({@code ItemStack.isDamageableItem()}: {@code getItem().isDamageable(stack)} and not
 * unbreakable), so a mod could give durability by the stack-sensitive hooks alone ({@code isDamageable(ItemStack)}, {@code getMaxDamage(ItemStack)}) without a
 * durability in its item properties. 1.21.1 decides by the {@code max_damage} and {@code damage} components only, so such an item never wore down and had no
 * durability bar. A stack whose item class from a translated 1.20.1 mod declares {@code isDamageable(ItemStack)} is answered the 1.20.1 way, as is one
 * whose class overrides {@code canBeDepleted()} (the default {@code isDamageable(stack)} asked it; {@link LegacyDepletable}); every other
 * item keeps 1.21.1's rule. Damage itself is the {@code damage} component either way (NeoForge's {@code getDamage}/{@code setDamage}), the maximum the
 * item's own {@code getMaxDamage(stack)}.
 */
public final class LegacyDurability1201 {
    private LegacyDurability1201() {
    }

    private static final ClassValue<Boolean> DECLARES = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            Class<?> owner = declaredBy(type);
            return owner != null && LoadGuard1201.translatedModOf(owner) != null;
        }
    };

    /**
     * The item class {@code type} or a super class of it below {@code Item} whose {@code isDamageable(ItemStack)} answers for {@code type}, or null. Only that
     * method is resolved: {@code getMethod} loads the types of every public method, and an armor class whose {@code getArmorModel} names the client's
     * {@code HumanoidModel} then answered "none" on a dedicated server (Redstone Arsenal's flux armor, which takes no damage, wore down there).
     */
    static Class<?> declaredBy(Class<?> type) {
        OwnMethods.Found found = OwnMethods.find(type, "isDamageable", MethodType.methodType(boolean.class, ItemStack.class));
        Class<?> owner = found == null ? null : found.declaredBy();
        return owner == null || owner == Item.class || owner.isInterface() ? null : owner;
    }

    /** Whether the item's class is a translated 1.20.1 mod's that declares {@code isDamageable(ItemStack)} (its durability comes from the item). */
    public static boolean declares(Item item) {
        return item != null && DECLARES.get(item.getClass());
    }

    /** The 1.20.1 answer of {@code stack.isDamageableItem()} for an item of a translated mod that declares {@code isDamageable(ItemStack)}, else null. */
    public static Boolean isDamageableItem(ItemStack stack) {
        return stack.isEmpty() ? null : answerOf(stack.getItem(), stack);
    }

    static Boolean answerOf(Item item, ItemStack stack) {
        if (DECLARES.get(item.getClass())) return ask(item::isDamageable, stack);
        // Forge 1.20.1's default isDamageable(stack) was canBeDepleted(): an override answering false made the item unbreakable, one answering true gave
        // it durability without any in its properties (Tinkers' Construct: the stack's tag holds it, damageItem(stack, ...) takes it)
        if (item instanceof LegacyDepletable depletable) return ask(s -> depletable.canBeDepleted(), stack);
        return null;
    }

    /** True while this thread is asking an item; a nested question gets 1.21.1's answer. */
    private static final ThreadLocal<Boolean> ASKING = ThreadLocal.withInitial(() -> false);

    /**
     * The item's own answer, asked once per thread at a time: an item that reads its stack's tag inside {@code isDamageable(stack)} reaches
     * {@code getTag}, which asks {@code isDamageableItem} again (a 1.20.1 tag existed for a damageable stack); that nested question is answered
     * by the components (null), as the item's hook did not recurse in 1.20.1 either.
     */
    static Boolean ask(java.util.function.Predicate<ItemStack> isDamageable, ItemStack stack) {
        if (ASKING.get()) return null;
        ASKING.set(true);
        try {
            return isDamageable.test(stack) && !stack.has(DataComponents.UNBREAKABLE);
        } finally {
            ASKING.set(false);
        }
    }
}
