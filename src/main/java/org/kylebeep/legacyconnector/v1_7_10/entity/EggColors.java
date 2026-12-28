package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/** The two colours of a mob's egg: a mod with an egg item of its own (The Lord of the Rings) keeps them there, one kind of the item per mob. */
final class EggColors {
    private static Map<String, int[]> own;

    private EggColors() {}

    /** The colours of the mod's own egg named after the mob ("Spawn Gondor Soldier"), or null. Client only: the item tints itself while drawing. */
    static synchronized int[] of(String mob) {
        if (own == null) own = net.neoforged.fml.loading.FMLEnvironment.getDist().isClient() ? collect() : Map.of();
        int[] found = own.get(mob);
        if (found != null) return found;
        for (var e : own.entrySet()) if (e.getKey().endsWith(" " + mob)) return e.getValue();
        return null;
    }

    private static Map<String, int[]> collect() {
        Map<String, int[]> out = new HashMap<>();
        try {
            for (Object o : new ArrayList<>(Item.itemRegistry.getKeys())) {
                if (!(Item.itemRegistry.getObject(o) instanceof Item item) || item == Items.spawn_egg || item.getClass().getName().startsWith("legacyconnector.")) continue;
                collect(item, out);
            }
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("reading the colours of mods' own spawn eggs", null, e);
        }
        return out;
    }

    /** An item drawn as the vanilla egg is one. */
    private static void collect(Item item, Map<String, int[]> out) {
        try {
            var icon = item.getIconFromDamageForRenderPass(0, 0);
            if (icon == null || icon.getIconName() == null || !icon.getIconName().endsWith("spawn_egg")) return;
            List<ItemStack> kinds = new ArrayList<>();
            item.getSubItems(item, item.getCreativeTab(), kinds);
            for (ItemStack kind : kinds) {
                out.putIfAbsent(kind.getDisplayName(), new int[] {item.getColorFromItemStack(kind, 0) & 0xFFFFFF, item.getColorFromItemStack(kind, 1) & 0xFFFFFF});
            }
        } catch (RuntimeException | LinkageError e) {
            // not an egg that can be asked
        }
    }

    /** Two colours that are always the same for the same mob. */
    static int[] made(String id) {
        int h = id.hashCode() * 0x9E3779B9;
        float hue = (h >>> 16) / 65536F, spots = hue + 0.35F + (h >>> 8 & 0xFF) / 850F;
        return new int[] {java.awt.Color.HSBtoRGB(hue, 0.45F, 0.7F) & 0xFFFFFF, java.awt.Color.HSBtoRGB(spots, 0.6F, 0.4F) & 0xFFFFFF};
    }
}
