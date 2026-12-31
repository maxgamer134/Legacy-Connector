package org.kylebeep.legacyconnector.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;

/** Burn times while the present game has none yet: its fuels are data, read when a world opens. */
public final class OldFuels {
    private OldFuels() {}

    /** Whether the present game's fuels are not read yet. */
    public static boolean loading() {
        return BuiltInRegistries.ITEM.getDataMap(NeoForgeDataMaps.FURNACE_FUELS).isEmpty();
    }

    /** The table of 1.12.2's {@code TileEntityFurnace.getItemBurnTime} for the game's own items; 0 for what is no fuel. */
    public static int of1122(Item item) {
        var key = BuiltInRegistries.ITEM.getKey(item);
        if (!"minecraft".equals(key.getNamespace())) return 0;
        String path = key.getPath();
        switch (path) {
            case "coal", "charcoal": return 1600;
            case "coal_block": return 16000;
            case "lava_bucket": return 20000;
            case "blaze_rod": return 2400;
            case "stick", "bowl": return 100;
            case "ladder", "bow", "fishing_rod": return 300;
            case "iron_door": return 0;
            default: break;
        }
        if (path.startsWith("wooden_")) return 200;
        if (path.endsWith("_wool") || path.endsWith("_sapling")) return 100;
        if (path.endsWith("_carpet")) return 67;
        if (path.endsWith("_boat")) return 400;
        boolean wood = item instanceof BlockItem block && block.getBlock().defaultBlockState().getSoundType() == SoundType.WOOD;
        if (!wood) return 0;
        if (path.endsWith("_slab")) return 150;
        if (path.endsWith("_button")) return 100;
        if (path.endsWith("_door") || path.endsWith("_sign")) return 200;
        return 300;
    }
}
