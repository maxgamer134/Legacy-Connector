package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.IFuelHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameRegistry;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.neoforged.neoforge.event.furnace.FurnaceFuelBurnTimeEvent;

/** Legacy IFuelHandlers answer NeoForge's burn time event for any item, legacy or modern. */
public final class FuelBridge {
    private FuelBridge() {}

    public static void register(IFuelHandler handler) {
        GameRegistry.mcc$fuelHandlers().add(handler);
    }

    public static int burnTime(ItemStack stack) {
        if (stack == null) return 0;
        int best = 0;
        for (IFuelHandler h : List.copyOf(GameRegistry.mcc$fuelHandlers())) {
            try {
                best = Math.max(best, h.getBurnTime(stack));
            } catch (RuntimeException | LinkageError e) {
                // Recipe viewers ask the burn time of every item of the game, including modern-only ones the handler never saw in its
                // own version (a 1.6.4 handler indexing Block.blocksList with an ItemBlock's id outside its range): not fuel for it.
                if (FAILED.add(h.getClass())) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/Fuel").warn(
                            "Legacy fuel handler {} failed for {} (logged once; such items count as no fuel for it)", h.getClass().getName(), stack, e);
                }
            }
        }
        return best;
    }

    private static final java.util.Set<Class<?>> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public static void onBurnTime(FurnaceFuelBurnTimeEvent event) {
        if (event.getItemStack().isEmpty()) return;
        int time = answer(event.getItemStack(), event.getBurnTime());
        if (time != event.getBurnTime()) event.setBurnTime(time);
    }

    /** The handlers were asked last: for what the furnace's own table does not name. A mod's own item asked them itself. */
    static int withHandlers(net.minecraft.world.item.ItemStack stack, int time) {
        if (stack.getItem() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder) return time;
        if (legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace.mcc$usualBurnTime(stack) > 0) return time;
        int t = burnTime(ItemStack.mcc$wrap(stack));
        return t > 0 ? t : time;
    }

    /** The burn time while mods load, when the present event bus tells nobody: the handlers and the old event are asked here. */
    public static int whileLoading(net.minecraft.world.item.ItemStack stack, int time) {
        return answer(stack, time);
    }

    /** The mods' event first; then the table and the handlers, when no mod decided it. */
    private static int answer(net.minecraft.world.item.ItemStack stack, int time) {
        int told = ForgeEvents1710.fuel(stack);
        if (told >= 0) return told;
        return GameRegistry.mcc$fuelHandlers().isEmpty() ? time : withHandlers(stack, time);
    }
}
