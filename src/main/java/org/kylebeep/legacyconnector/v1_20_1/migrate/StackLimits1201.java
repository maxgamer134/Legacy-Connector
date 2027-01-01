package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.Supplier;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

/**
 * How many items a container, a slot or an item handler takes that says nothing itself: 64 in 1.20.1 and before, 99 in 1.21.1 ({@code Container} and
 * NeoForge's {@code ItemStackHandler}). A mod's own container gets the 64 as a method of its class (mc-defaults.tsv); these answer a mod's question to one of
 * the game, which keeps its 99 for everybody else. A 99 that a mod's own class wrote stays, except behind one of NeoForge's combining wrappers, whose answer
 * does not say where it comes from.
 */
public final class StackLimits1201 {
    private StackLimits1201() {}

    private static final int OLD = 64;
    private static final int NEW = Item.ABSOLUTE_MAX_STACK_SIZE;

    private static final ClassValue<Boolean> CONTAINERS_OWN = own("getMaxStackSize", () -> new Class<?>[0]);
    private static final ClassValue<Boolean> SLOTS_OWN_FOR_A_STACK = own("getMaxStackSize", () -> new Class<?>[] {ItemStack.class});
    private static final ClassValue<Boolean> HANDLERS_OWN = own("getSlotLimit", () -> new Class<?>[] {int.class});

    /** Whether the item's class is a mod's that answers {@code getMaxStackSize(stack)} itself. */
    static boolean itemAnswers(net.minecraft.world.item.Item item) {
        return SLOTS_OWN_FOR_A_STACK.get(item.getClass());
    }

    /** Whether a class that is neither the game's nor NeoForge's answers. The parameters are named on first use: this class may be loaded before the game's may. */
    private static ClassValue<Boolean> own(String name, Supplier<Class<?>[]> params) {
        return new ClassValue<>() {
            @Override
            protected Boolean computeValue(Class<?> type) {
                return OwnMethods1201.nearest(type, StackLimits1201::ofAMod, name, int.class, params.get()) != null;
            }
        };
    }

    private static boolean ofAMod(Class<?> c) {
        return OwnMethods1201.belowTheGame(c) && !c.getName().startsWith("net.neoforged.");
    }

    /** What the default of the game or of NeoForge was. */
    public static int above(int limit) {
        return limit == NEW ? OLD : limit;
    }

    public static int ofContainer(Container container) {
        int limit = container.getMaxStackSize();
        return limit != NEW || CONTAINERS_OWN.get(container.getClass()) ? limit : OLD;
    }

    public static int ofSlot(Slot slot) {
        int limit = slot.getMaxStackSize();
        if (limit != NEW || CONTAINERS_OWN.get(slot.getClass())) return limit;
        return slot instanceof SlotItemHandler of ? ofHandler(of.getItemHandler(), of.getSlotIndex()) : ofContainer(slot.container);
    }

    /** With a stack: an empty one stacked to 64 too ({@link MiddleCompat#stackMaxStackSize}), so an empty hand did not make the slot's limit 1. */
    public static int ofSlot(Slot slot, ItemStack stack) {
        int limit = slot.getMaxStackSize(stack);
        if (limit != NEW && !stack.isEmpty() || SLOTS_OWN_FOR_A_STACK.get(slot.getClass())) return limit;
        return Math.min(ofSlot(slot), MiddleCompat.stackMaxStackSize(stack));
    }

    public static int ofHandler(IItemHandler handler, int slot) {
        int limit = handler.getSlotLimit(slot);
        if (limit != NEW || HANDLERS_OWN.get(handler.getClass())) return limit;
        return handler instanceof InvWrapper of ? ofContainer(of.getInv()) : OLD;
    }

    /** The method a mod's container gets ({@code Container.getMaxStackSize()} had this body). */
    public static int containerDefault(Object container) {
        return OLD;
    }

    /** The method a mod's item handler gets ({@code ItemStackHandler.getSlotLimit(slot)} had this body). */
    public static int handlerDefault(Object handler, int slot) {
        return OLD;
    }
}
