package org.kylepitcock.legacyconnector.compat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.world.item.ItemStack;

/**
 * Items that spend stored energy instead of durability while they have some (energy tools, as Redstone Arsenal's flux tools did). A
 * payer answers true when it took the energy for {@code amount} durability points; the item is then not damaged. Asked from
 * {@code ItemStack.hurtAndBreak}, so every source of tool wear goes through it.
 */
public final class EnergyDurability {
    public interface Payer {
        boolean pay(ItemStack stack, int amount);
    }

    private static final List<Payer> PAYERS = new CopyOnWriteArrayList<>();

    private EnergyDurability() {}

    public static void register(Payer payer) {
        PAYERS.add(payer);
    }

    public static boolean pay(ItemStack stack, int amount) {
        if (PAYERS.isEmpty() || amount <= 0 || stack.isEmpty()) return false;
        for (Payer p : PAYERS) {
            try {
                if (p.pay(stack, amount)) return true;
            } catch (RuntimeException | LinkageError ignored) {
                // a payer that fails leaves the durability to the item
            }
        }
        return false;
    }
}
