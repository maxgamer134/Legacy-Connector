package testmod152;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent;
import legacyconnector.v1_7_10.net.minecraftforge.common.ChestGenHooks;
import legacyconnector.v1_7_10.net.minecraftforge.common.DungeonHooks;

/** Calls a mod of 1.4.7 to 1.6.4 makes; loaded as a class of such a mod. */
public class DungeonCaller implements java.util.function.Function<Object[], Object> {
    @Override
    public Object apply(Object[] a) {
        return switch ((String) a[0]) {
            case "addItem" -> {
                ChestGenHooks.addItem((String) a[1], new WeightedRandomChestContent((ItemStack) a[2], 1, 1, (int) a[3]));
                yield null;
            }
            case "infoAddItem" -> {
                ChestGenHooks.getInfo((String) a[1]).addItem(new WeightedRandomChestContent((ItemStack) a[2], 1, 1, (int) a[3]));
                yield null;
            }
            case "addDungeonLoot" -> {
                DungeonHooks.addDungeonLoot((ItemStack) a[1], (int) a[2]);
                yield null;
            }
            case "getItems" -> ChestGenHooks.getItems((String) a[1], new Random(1));
            default -> throw new IllegalArgumentException((String) a[0]);
        };
    }
}
