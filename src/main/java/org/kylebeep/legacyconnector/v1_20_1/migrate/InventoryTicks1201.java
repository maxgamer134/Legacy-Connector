package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge's {@code IForgeItem.onInventoryTick(stack, level, player, slot, selected)}: the one thing Forge 1.20.1's inventory asked for every stack a
 * player carries, with the slot counted over the whole inventory. Its default asked {@code inventoryTick}, so an override without super replaces that.
 * 1.21.1 has no such method: a hosted item's override is found by its signature and called where the game ticks the stack
 * ({@code InventoryOwnTick1201Mixin}).
 * <p>
 * So is {@code IForgeItem.onArmorTick(stack, level, player)}, which {@code Inventory.tick} asked for the four worn pieces: up to 1.19.2 after all stacks
 * had ticked ({@link #afterTick}), in 1.20.1 from the default of {@code onInventoryTick}, just before the piece's own tick.
 */
public final class InventoryTicks1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Items");
    private static final AtomicInteger FAILURES = new AtomicInteger();

    private static final ClassValue<Optional<Method>> OVERRIDE = new ClassValue<>() {
        @Override
        protected Optional<Method> computeValue(Class<?> type) {
            return Optional.ofNullable(ShareTags1201.hosted(type, void.class, "onInventoryTick", ItemStack.class, Level.class, Player.class, int.class, int.class));
        }
    };

    private static final ClassValue<Optional<Method>> ARMOR = new ClassValue<>() {
        @Override
        protected Optional<Method> computeValue(Class<?> type) {
            return Optional.ofNullable(ShareTags1201.hosted(type, void.class, "onArmorTick", ItemStack.class, Level.class, Player.class));
        }
    };

    private InventoryTicks1201() {}

    /** The version a class's mod was written for when it is not 1.20.1, else the empty string. Replaced by tests, whose classes are no mod's. */
    static java.util.function.Function<Class<?>, String> writtenFor = org.kylebeep.legacyconnector.util.LegacyCallers::sourceVersion;

    /** Whether the class's mod had its armour tick after the whole inventory (to 1.19.2), not at the piece's own slot (1.20.1). */
    private static final ClassValue<Boolean> AFTER_ALL = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            String version = writtenFor.apply(type);
            return !version.isEmpty() && !version.startsWith("1.20");
        }
    };

    /** The end of {@code Inventory.tick}: the worn pieces of mods for 1.16.5 to 1.19.2, whose Forge asked them there. */
    public static void afterTick(Inventory inventory) {
        for (ItemStack stack : inventory.armor) {
            if (stack.isEmpty()) continue;
            Class<?> type = stack.getItem().getClass();
            if (ARMOR.get(type).isPresent() && AFTER_ALL.get(type)) onArmorTick(stack.getItem(), stack, inventory.player.level(), inventory.player);
        }
    }

    /**
     * Whether the item's own {@code onInventoryTick} stood for the game's tick of the stack in {@code slot}; it reaches {@code inventoryTick} and
     * {@code onArmorTick} only by calling super ({@link #superOnInventoryTick}). Any other worn piece gets its armour tick here.
     */
    public static boolean ownTick(Inventory inventory, ItemStack stack, Level level, int slot) {
        Class<?> type = stack.getItem().getClass();
        if (OVERRIDE.get(type).isEmpty()) {
            // Forge 1.20.1's default: the armour tick of a worn piece, then the stack's own
            if (ARMOR.get(type).isPresent() && !AFTER_ALL.get(type)) wornTick(stack.getItem(), stack, level, inventory.player, slot);
            return false;
        }
        onInventoryTick(stack.getItem(), stack, level, inventory.player, slot, inventory.selected);
        return true;
    }

    /** {@code stack.onInventoryTick(level, player, slot, selected)}: Forge's stack asked its item. */
    public static void stackOnInventoryTick(ItemStack stack, Level level, Player player, int slot, int selected) {
        onInventoryTick(stack.getItem(), stack, level, player, slot, selected);
    }

    /** {@code item.onInventoryTick(...)}: the item's own, else Forge's default. */
    public static void onInventoryTick(Item item, ItemStack stack, Level level, Player player, int slot, int selected) {
        Method own = OVERRIDE.get(item.getClass()).orElse(null);
        if (own == null) {
            superOnInventoryTick(item, stack, level, player, slot, selected);
            return;
        }
        try {
            own.invoke(item, stack, level, player, slot, selected);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Throwable cause = e instanceof java.lang.reflect.InvocationTargetException && e.getCause() != null ? e.getCause() : e;
            if (FAILURES.getAndIncrement() < 5) LOG.warn("onInventoryTick of {} failed: {}", item.getClass().getName(), cause.toString());
        }
    }

    /** {@code super.onInventoryTick(...)}: Forge's default, the armour tick for a worn piece and then the stack's {@code inventoryTick}. */
    public static void superOnInventoryTick(Item item, ItemStack stack, Level level, Player player, int slot, int selected) {
        if (player == null) return;
        wornTick(item, stack, level, player, slot);
        // 1.21.1's slot number: a mod's own inventoryTick turns it back itself (core.CompartmentSlots)
        stack.inventoryTick(level, player, slot, slot == selected);
    }

    private static void wornTick(Item item, ItemStack stack, Level level, Player player, int slot) {
        Inventory inventory = player.getInventory();
        int first = inventory.items.size();
        if (slot >= first && slot < first + inventory.armor.size()) onArmorTick(item, stack, level, player);
    }

    /** {@code item.onArmorTick(stack, level, player)}: the item's own, else nothing. */
    public static void onArmorTick(Item item, ItemStack stack, Level level, Player player) {
        Method own = ARMOR.get(item.getClass()).orElse(null);
        if (own == null) return;
        try {
            own.invoke(item, stack, level, player);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Throwable cause = e instanceof java.lang.reflect.InvocationTargetException && e.getCause() != null ? e.getCause() : e;
            if (FAILURES.getAndIncrement() < 5) LOG.warn("onArmorTick of {} failed: {}", item.getClass().getName(), cause.toString());
        }
    }

    /** {@code super.onArmorTick(...)}: Forge's default did nothing. */
    public static void superOnArmorTick(Item item, ItemStack stack, Level level, Player player) {}

    /** {@code stack.onArmorTick(level, player)}. */
    public static void onArmorTick(ItemStack stack, Level level, Player player) {
        onArmorTick(stack.getItem(), stack, level, player);
    }
}
