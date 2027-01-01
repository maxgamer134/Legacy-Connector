package orefixture.net.minecraftforge.oredict;

import java.util.ArrayList;
import java.util.List;
import orefixture.net.minecraft.item.ItemStack;

public class OreDictionary {
    public static List<ItemStack> getOres(String name) {
        return new ArrayList<>();
    }

    public static boolean doesOreNameExist(String name) {
        return false;
    }

    public static String[] getOreNames() {
        return new String[0];
    }

    public static void registerOre(String name, orefixture.net.minecraft.item.ItemStack stack) {}
}
