package legacyconnector.v1_12_2.compat.botania;

import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;

/**
 * 1.12.2's handler of the corporea request key. An add-on puts its own answer to "which stack of the item list is the mouse on" here; the hosted older
 * version finds that stack itself, so the answer is kept and not asked.
 */
public final class CorporeaInputHandler {
    public static Supplier<ItemStack> jeiPanelSupplier = () -> ItemStack.EMPTY;

    private CorporeaInputHandler() {}
}
