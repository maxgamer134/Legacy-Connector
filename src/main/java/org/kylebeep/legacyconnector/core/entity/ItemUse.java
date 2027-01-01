package org.kylebeep.legacyconnector.core.entity;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/**
 * The steps of an item use the game keeps to itself. The old game's players took them in methods a mod's own player could call: the players behind
 * machines are never ticked by the game, so they count the use down themselves and end it (CoFH's activators, Integrated Tunnels).
 */
public final class ItemUse {
    private ItemUse() {}

    private static final Method COMPLETE = ObfuscationReflectionHelper.findMethod(LivingEntity.class, "completeUsingItem");
    private static final Method STEP = ObfuscationReflectionHelper.findMethod(LivingEntity.class, "updatingUsingItem");
    private static final Method EFFECTS = ObfuscationReflectionHelper.findMethod(LivingEntity.class, "triggerItemUseEffects", ItemStack.class, int.class);

    private static final Field USED = ObfuscationReflectionHelper.findField(LivingEntity.class, "useItem");

    /** Ends the use now: the food is eaten, the potion drunk, what is left goes into the hand. Nothing without a use in progress. */
    public static void complete(LivingEntity entity) {
        if (entity == null || !entity.isUsingItem()) return;
        var held = entity.getItemInHand(entity.getUsedItemHand());
        // the game ends the use of that very stack only; the hand may hold an equal one by now, which the old game did not mind
        if (held != entity.getUseItem() && ItemStack.isSameItemSameComponents(held, entity.getUseItem())) using(entity, held);
        call(COMPLETE, entity);
    }

    /** Makes the stack the one in use, with the use going on. */
    public static void using(LivingEntity entity, ItemStack stack) {
        try {
            if (entity.isUsingItem()) USED.set(entity, stack);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** One tick of the use, which ends it when its time is up. */
    public static void step(LivingEntity entity) {
        if (entity != null) call(STEP, entity);
    }

    /** The sound and the crumbs of eating or drinking the stack. */
    public static void effects(LivingEntity entity, ItemStack stack, int crumbs) {
        if (entity != null && stack != null && !stack.isEmpty() && entity.isUsingItem()) call(EFFECTS, entity, stack, crumbs);
    }

    private static void call(Method method, LivingEntity entity, Object... args) {
        try {
            method.invoke(entity, args);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
