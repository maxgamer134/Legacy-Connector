package org.kylebeep.legacyconnector.mixinplugin.late;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.kylebeep.legacyconnector.core.data.CompatComponents;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/** Two legacy views of one modern stack, the number set through the second and read through both. Part of {@link OwnWear1122Run}'s JVM. */
final class StackNumbers1122 {
    private StackNumbers1122() {}

    private static final class Two {
        final ItemStack stack;
        final legacyconnector.v1_12_2.net.minecraft.item.ItemStack first, second;

        Two(ItemStack stack) {
            this.stack = stack;
            first = Stacks1122.view(stack);
            first.getMetadata();
            second = Stacks1122.fromModern(stack);
            second.mcc$bind(stack);
            if (first == second || first.mcc$backing() != stack) throw new IllegalStateException("not two views");
        }

        void set(String name, int number) {
            second.setItemDamage(number);
            System.out.println("number " + name + " first=" + first.getMetadata() + "/" + first.getItemDamage() + " second=" + second.getMetadata()
                    + " copy=" + first.copy().getMetadata() + " saved=" + first.writeToNBT(new NBTTagCompound()).getShort("Damage")
                    + " equal=" + first.isItemEqual(second) + " " + BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()
                    + "+" + stack.get(CompatComponents.LEGACY_META.get()) + " x" + stack.getCount());
        }
    }

    static void print() {
        var legacy = new Item();
        legacy.setHasSubtypes(true);
        var tool = new Two(new ItemStack(Holder.direct(new Legacy1122Item(legacy, 0, new net.minecraft.world.item.Item.Properties())), 1));
        tool.set("on", 1);
        tool.set("off", 0);
        // no stack of today is of every subtype: the view it was set on keeps it, the real stack and its other views do not change
        tool.set("any", Short.MAX_VALUE);

        var wool = new ItemStack(Items.WHITE_WOOL, 5);
        wool.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("named"));
        var wools = new Two(wool);
        wools.set("wool", 14);
        System.out.println("number wool name=" + wool.getHoverName().getString());
        wools.set("wool any", Short.MAX_VALUE);
        // a log lying on its side is no item of today
        new Two(new ItemStack(Items.OAK_LOG)).set("log", 4);
        new Two(new ItemStack(Items.OAK_LOG)).set("birch", 2);
        var map = new Two(new ItemStack(Items.FILLED_MAP));
        map.set("map", 7);
        System.out.println("number map id=" + map.stack.get(DataComponents.MAP_ID).id());
        new Two(new ItemStack(Items.IRON_HOE)).set("hoe", 3);
    }
}
