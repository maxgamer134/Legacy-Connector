package org.kylebeep.legacyconnector.core.scripts;

import java.util.Locale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;

/**
 * A script's item name ({@code mod:name}, metadata) as a modern item id, looked up the way the script's own version names items
 * (legacy names, subtypes by metadata), then among modern ids (a legacy script may name a modern mod's item, or a modern version's id
 * that core/ModernNames gave a legacy item).
 */
final class ItemLookup {
    private ItemLookup() {}

    static String modernId(String name, int meta, String version) {
        String full = name.indexOf(':') < 0 ? "minecraft:" + name : name;
        int m = Math.max(0, meta);
        try {
            if (version.startsWith("1.7")) {
                var item = org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.byName(full);
                if (item != null) {
                    var modern = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, m).mcc$modern();
                    if (!modern.isEmpty() && !modern.is(Items.BARRIER)) return BuiltInRegistries.ITEM.getKey(modern.getItem()).toString();
                }
            } else if (version.startsWith("1.12")) {
                var item = legacyconnector.v1_12_2.net.minecraft.item.Item.getByNameOrId(full);
                if (item != null) {
                    var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modern(item, m);
                    if (modern != null && modern != Items.AIR) return BuiltInRegistries.ITEM.getKey(modern).toString();
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // not a legacy name: try the modern registry
        }
        Identifier id = Identifier.tryParse(full.toLowerCase(Locale.ROOT));
        return id == null ? null : LegacyScripts.registered(id);
    }
}
