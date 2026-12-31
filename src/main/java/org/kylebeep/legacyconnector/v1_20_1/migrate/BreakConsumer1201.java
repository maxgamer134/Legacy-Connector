package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.Consumer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The last parameter of {@code damageItem(stack, amount, entity, onBroken)}, the item's say in its own wear. Forge (1.14 to 1.20.1) gave a
 * {@code Consumer} of the entity, NeoForge 1.21.1 gives one of the broken item; the erased method is the same, so the game calls a mod's override
 * directly. An override that keeps its own durability calls {@code onBroken.accept(entity)} when the item breaks, which the game's callback (an entity's
 * break animation, told the item) refused with a {@code ClassCastException}.
 *
 * <p>Such an override may also empty the stack (it puts another item in its place). The old {@code ItemStack.hurt} left an emptied stack alone; 1.21.1 goes on
 * with it, finds its damage 0 at its maximum 0 and would tell the callback a second time, of air.
 */
public final class BreakConsumer1201 {
    private BreakConsumer1201() {}

    /** The game's callback, told the item of {@code stack} whatever a mod tells it. The item is read now: the override may empty the stack first. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Consumer<Item> of(ItemStack stack, Consumer<Item> onBreak) {
        if (onBreak == null) return null;
        Item item = stack.getItem();
        Consumer<Object> any = new Consumer<>() {
            private boolean entity;

            @Override
            public void accept(Object told) {
                if (entity && told == Items.AIR) return;
                entity |= !(told instanceof Item);
                ((Consumer) onBreak).accept(told instanceof Item ? told : item);
            }
        };
        return (Consumer) any;
    }
}
