package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.event.furnace.FurnaceFuelBurnTimeEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry;

/** What 1.12.2 mods say about a stack's burn time, in Forge's order: the item itself, the event, the fuel handlers. */
public final class Fuel1122 {
    private Fuel1122() {}

    /** Whether any mod listens. */
    static boolean asked() {
        return GameRegistry.mcc$hasFuelHandlers() || EventBridge1122.wants(FurnaceFuelBurnTimeEvent.class);
    }

    /** The burn time by the mods, or {@code usual} when none of them names one. */
    public static int answer(ItemStack stack, int usual) {
        if (!asked() || stack == null || stack.isEmpty()) return usual;
        try {
            int own = stack.getItem().getItemBurnTime(stack);
            if (EventBridge1122.wants(FurnaceFuelBurnTimeEvent.class)) {
                var event = new FurnaceFuelBurnTimeEvent(stack, own);
                EventBridge1122.post(event);
                if (event.isCanceled()) {
                    own = event.getBurnTime();
                    if (own >= 0) return own;
                }
            }
            if (own < 0 && GameRegistry.mcc$hasFuelHandlers()) {
                var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(Stacks1122.toModern(stack).getItem());
                int t = GameRegistry.mcc$fuelValue(stack, usual > 0, "minecraft".equals(item.getNamespace()));
                if (t > 0) return t;
            }
        } catch (RuntimeException | LinkageError e) {
            // a handler that cannot answer for an item it never saw (a modern-only item): nothing said by it
        }
        return usual;
    }
}
