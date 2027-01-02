package org.kylebeep.legacyconnector.mixinplugin.late;

import io.netty.buffer.Unpooled;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.ByteBufUtils;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.kylebeep.legacyconnector.core.data.CompatComponents;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registered1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import testmod1122.OwnWear1122;

/** Worn tools in the hands of a 1.7.10 mod that keeps, sends and changes them in its own form. Part of {@link OwnWear1122Run}'s JVM. */
final class StoredWear1122 {
    private StoredWear1122() {}

    private static net.minecraft.world.item.Item tool;

    static void print() throws Exception {
        var legacy = new OwnWear1122.MaximumInTag();
        tool = Registry.register(BuiltInRegistries.ITEM, ResourceLocation.parse("testmod1122:stored_wear"), new Legacy1122Item(legacy, 0, Registered1122.properties(legacy)));
        say("untouched", tool(37));
        say("saved", back(saved(tool(37))));
        var buffer = new PacketBuffer(Unpooled.buffer());
        buffer.writeItemStackToBuffer(ItemStack.mcc$wrap(tool(37)));
        say("sent", ItemStack.mcc$toModern(buffer.readItemStackFromBuffer()));
        var sent = Unpooled.buffer();
        ByteBufUtils.writeItemStack(sent, ItemStack.mcc$wrap(tool(37)));
        say("sent by FML", ItemStack.mcc$toModern(ByteBufUtils.readItemStack(sent)));
        say("recorded", ItemStack.mcc$toModern(recorded(37)));
        say("any", ItemStack.mcc$toModern(recorded(Short.MAX_VALUE)));
        var filled = new ItemStack(ItemStack.mcc$wrap(tool(0)).getItem(), 1, 37);
        filled.setTagCompound(new NBTTagCompound());
        filled.getTagCompound().setInteger("Max", 100);
        say("filled", ItemStack.mcc$toModern(filled));
        say("untagged", ItemStack.mcc$toModern(new ItemStack(ItemStack.mcc$wrap(tool(0)).getItem(), 1, 37)));
        var turned = ItemStack.mcc$wrap(tool(37));
        turned.setItem(turned.getItem());
        say("turned", ItemStack.mcc$toModern(turned));
        var less = saved(tool(37));
        less.setShort("Damage", (short) 5);
        say("repaired", back(less));

        var wrong = tool(0);
        wrong.set(CompatComponents.legacyMeta(), 37);
        say("healed", wrong.copy());
        wrong = tool(41);
        wrong.set(CompatComponents.legacyMeta(), 37);
        say("used since", wrong.copy());

        say("own saved", back(saved(own(7))));
        say("own new", back(saved(own(0))));
        var mended = saved(own(7));
        mended.setShort("Damage", (short) 0);
        say("own repaired", back(mended));
        var earlier = saved(own(7));
        if (!earlier.mcc$modern().getCompound("tag").getCompound("mcc:components").contains("minecraft:damage")) throw new IllegalStateException("" + earlier);
        earlier.mcc$modern().getCompound("tag").getCompound("mcc:components").remove("minecraft:damage");
        say("own saved by earlier versions", back(earlier));
        say("own in 1.12.2", Stacks1122.toModern(Stacks1122.fromModern(own(7))));
    }

    private static net.minecraft.world.item.ItemStack tool(int damage) {
        var stack = new net.minecraft.world.item.ItemStack(tool);
        var tag = new CompoundTag();
        tag.putInt("Max", 100);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        if (damage > 0) stack.setDamageValue(damage);
        return stack;
    }

    /** A stick with a durability of its own. */
    private static net.minecraft.world.item.ItemStack own(int damage) {
        var stack = new net.minecraft.world.item.ItemStack(Items.STICK);
        stack.set(DataComponents.MAX_STACK_SIZE, 1);
        stack.set(DataComponents.MAX_DAMAGE, 50);
        stack.set(DataComponents.DAMAGE, damage);
        return stack;
    }

    private static ItemStack recorded(int damage) {
        var view = ItemStack.mcc$wrap(tool(0));
        var stack = new ItemStack(view.getItem(), 1, damage);
        stack.setTagCompound((NBTTagCompound) view.getTagCompound().copy());
        return stack;
    }

    private static NBTTagCompound saved(net.minecraft.world.item.ItemStack stack) {
        return ItemStack.mcc$wrap(stack).writeToNBT(new NBTTagCompound());
    }

    private static net.minecraft.world.item.ItemStack back(NBTTagCompound nbt) {
        return ItemStack.mcc$toModern(ItemStack.loadItemStackFromNBT(nbt));
    }

    private static void say(String how, net.minecraft.world.item.ItemStack stack) {
        System.out.println("wear " + how + " " + stack.getDamageValue() + "+" + stack.get(CompatComponents.legacyMeta()) + " max=" + (stack.isDamageableItem() ? stack.getMaxDamage() : 0));
    }
}
