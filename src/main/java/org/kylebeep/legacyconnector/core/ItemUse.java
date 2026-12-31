package org.kylebeep.legacyconnector.core;

import java.lang.reflect.Field;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/** An item use a mod starts with a length of its own ({@code setItemInUse(stack, ticks)}): the game only knows the item's length. */
public final class ItemUse {
    /** Found on first use: the helper itself loads no class of the game. */
    private static final class Left {
        static final Field TICKS = ObfuscationReflectionHelper.findField(LivingEntity.class, "useItemRemaining");
    }

    /** The length of the use a mod starts on this thread; told says that the event had it. */
    private static final class Asked {
        final int ticks;
        boolean told;

        Asked(int ticks) {
            this.ticks = ticks;
        }
    }

    private static final ThreadLocal<Asked> ASKED = new ThreadLocal<>();

    /** Registered with the first such use, before every handler of a mod. */
    private static final class Listener {
        static {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, false,
                    net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start.class, ItemUse::modsLength);
        }

        static void ready() {}
    }

    private ItemUse() {}

    static void modsLength(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start event) {
        Asked asked = ASKED.get();
        if (asked == null) return;
        event.setDuration(asked.ticks);
        asked.told = true;
    }

    /** As the old method: nothing for the stack already in use, another stack takes its place, and handlers of the start get the mod's length and may change it. */
    public static void start(LivingEntity who, InteractionHand hand, int ticks) {
        ItemStack stack = who.getItemInHand(hand);
        if (ticks <= 0 || stack.isEmpty()) return;
        if (who.isUsingItem()) {
            if (who.getUseItem() == stack) return;
            who.stopUsingItem();
        }
        int own = stack.getUseDuration(who);
        Listener.ready();
        Asked asked = new Asked(ticks);
        ASKED.set(asked);
        try {
            who.startUsingItem(hand);
        } finally {
            ASKED.remove();
        }
        if (asked.told || own == ticks || !who.isUsingItem()) return;
        try {
            Left.TICKS.setInt(who, who.getUseItemRemainingTicks() + ticks - own);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
