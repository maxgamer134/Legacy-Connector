package legacyconnector.v1_6_4.facade.net.minecraftforge.oredict;

import java.util.ArrayList;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/** Facade of the 1.7.10 shim's {@code OreDictionary} for older mods: the stacks of the things their game had. See {@code Hierarchy.facadeOf}. */
public final class OreDictionary {
    private OreDictionary() {}

    /** {@code getOres(name)} without what the mod's release did not have yet, while mods load. */
    public static ArrayList<ItemStack> mcc$legacy$getOres(String name) {
        return ofTheTime(legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOres(name));
    }

    public static ArrayList<ItemStack> mcc$legacy$getOres(Integer id) {
        return ofTheTime(legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOres(id));
    }

    private static ArrayList<ItemStack> ofTheTime(ArrayList<ItemStack> ores) {
        String space = Ids.lacking();
        return space == null ? ores : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.mcc$ofTheTime(ores, Ids.newest(space), () -> Ids.leavesOut(space), s -> Ids.lacks(space, s));
    }
}
