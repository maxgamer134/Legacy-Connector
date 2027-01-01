package org.kylebeep.legacyconnector.mixinplugin.late;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.kylebeep.legacyconnector.GameForTests;

/** A 1.7.10 player's inventory whose world is left, beside a mod that asks {@code Inventory.setItem} for the player. */
public final class LeftInventoryRun {
    private LeftInventoryRun() {}

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        InventoryPlayer old = new InventoryPlayer(null);
        Field field = InventoryPlayer.class.getDeclaredField("mcc$inv");
        field.setAccessible(true);
        Inventory before = (Inventory) field.get(old);
        before.items.set(3, new ItemStack(Items.DIAMOND, 7));
        before.armor.set(3, new ItemStack(Items.IRON_HELMET));
        before.offhand.set(0, new ItemStack(Items.SHIELD));
        before.selected = 3;
        String hook;
        try {
            before.setItem(0, ItemStack.EMPTY);
            hook = "silent";
        } catch (NullPointerException e) {
            hook = "asks";
        }
        Method left = InventoryPlayer.class.getDeclaredMethod("mcc$left");
        left.setAccessible(true);
        String how = "left";
        try {
            left.invoke(old);
        } catch (java.lang.reflect.InvocationTargetException e) {
            how = e.getCause().getClass().getSimpleName();
        }
        Inventory after = (Inventory) field.get(old);
        System.out.println("LEFT hook " + hook + " " + how + " own " + (after != before) + " " + after.items.get(3) + ", " + after.armor.get(3) + ", "
                + after.offhand.get(0) + " selected " + after.selected);
        System.out.flush();
        System.exit(0);
    }
}
