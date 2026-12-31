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
 * So is {@code IForgeItem.onArmorTick(stack, level, player)}, which Forge asked each tick for the four worn pieces: up to 1.19.2 from the player's
 * inventory, in 1.20.1 from the default of {@code onInventoryTick}.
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

    public static void tick(Player player) {
        if (player.level().isClientSide && !player.isLocalPlayer()) return; // a client ticks only its own player's inventory
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) continue;
            // an own onInventoryTick had its turn in the inventory's tick (ownTick) and asks the armour tick by its super call
            if (OVERRIDE.get(stack.getItem().getClass()).isEmpty()) wornTick(stack.getItem(), stack, player.level(), player, slot);
        }
    }

    /**
     * Whether the item's own {@code onInventoryTick} stood for the game's tick of the stack in {@code slot}; it reaches {@code inventoryTick} and
     * {@code onArmorTick} only by calling super ({@link #superOnInventoryTick}).
     */
    public static boolean ownTick(Inventory inventory, ItemStack stack, Level level, int slot) {
        if (OVERRIDE.get(stack.getItem().getClass()).isEmpty()) return false;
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
