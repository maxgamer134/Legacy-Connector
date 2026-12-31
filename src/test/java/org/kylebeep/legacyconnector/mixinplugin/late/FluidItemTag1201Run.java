package org.kylebeep.legacyconnector.mixinplugin.late;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStackSimple;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyComponents;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/** An old mod's fluid item, through its handler and through its tag; the handlers are what the class path gives. */
public final class FluidItemTag1201Run {
    private FluidItemTag1201Run() {}

    private interface Case {
        String run() throws Exception;
    }

    private static void line(String name, Case c) {
        String answer;
        try {
            answer = c.run();
        } catch (Exception | LinkageError e) {
            answer = e.toString();
            e.printStackTrace(System.out);
        }
        System.out.println("FLUID " + name + ": " + answer);
    }

    private static FluidHandlerItemStack tank(ItemStack stack) {
        return new FluidHandlerItemStack(LegacyComponents.fluidContent(stack), stack, 1000);
    }

    private static ItemStack filled(int amount) {
        ItemStack stack = new ItemStack(Items.STICK);
        tank(stack).fill(new FluidStack(Fluids.WATER, amount), FluidAction.EXECUTE);
        return stack;
    }

    private static String told(FluidStack f) {
        return f.isEmpty() ? "none 0" : BuiltInRegistries.FLUID.getKey(f.getFluid()).getPath() + " " + f.getAmount();
    }

    private static String handler(ItemStack stack) {
        return told(tank(stack).getFluidInTank(0));
    }

    private static String tag(ItemStack stack) {
        CompoundTag tag = ItemStackNbt.getTag(stack);
        return tag == null || !tag.contains("Fluid") ? "-" : tag.getCompound("Fluid").getString("FluidName") + " " + tag.getCompound("Fluid").getInt("Amount");
    }

    private static CompoundTag lava(int amount) {
        CompoundTag fluid = new CompoundTag();
        fluid.putString("FluidName", "minecraft:lava");
        fluid.putInt("Amount", amount);
        return fluid;
    }

    public static void main(String[] args) {
        GameForTests.boot();
        DataComponentType<SimpleFluidContent> type = DataComponentType.<SimpleFluidContent>builder().persistent(SimpleFluidContent.CODEC).build();
        TestComponents.register(LegacyComponents.FLUID_CONTENT, type);
        line("filled", () -> {
            ItemStack stack = filled(750);
            return "handler " + handler(stack) + " tag " + tag(stack) + " handler " + handler(stack);
        });
        line("written", () -> {
            ItemStack stack = new ItemStack(Items.STICK);
            FluidHandlerItemStack tank = tank(stack);
            ItemStackNbt.getOrCreateTag(stack).put("Fluid", lava(400));
            String answer = told(tank.getFluidInTank(0));
            ItemStackNbt.getOrCreateTag(stack).getCompound("Fluid").putInt("Amount", 150);
            return answer + ", then " + tank.getFluidInTank(0).getAmount() + " in the same tag, other handler " + tank(stack).getFluidInTank(0).getAmount();
        });
        line("removed", () -> {
            ItemStack stack = filled(750);
            FluidHandlerItemStack tank = tank(stack);
            ItemStackNbt.getOrCreateTag(stack).remove("Fluid");
            return told(tank.getFluidInTank(0)) + " tag " + tag(stack);
        });
        line("emptied", () -> {
            ItemStack stack = filled(750);
            ItemStackNbt.getOrCreateTag(stack).putInt("own", 3);
            tank(stack).drain(1000, FluidAction.EXECUTE);
            CompoundTag tag = ItemStackNbt.getTag(stack);
            return handler(stack) + " key " + tag.contains("Fluid") + " own " + tag.getInt("own");
        });
        line("never filled", () -> {
            ItemStack stack = new ItemStack(Items.STICK);
            return handler(stack) + " tag " + ItemStackNbt.getTag(stack);
        });
        line("held", () -> {
            ItemStack stack = filled(750);
            CompoundTag held = ItemStackNbt.getOrCreateTag(stack);
            int before = held.getCompound("Fluid").getInt("Amount");
            tank(stack).drain(500, FluidAction.EXECUTE);
            return held.getCompound("Fluid").getInt("Amount") + " of " + before;
        });
        line("copied", () -> {
            ItemStack stack = filled(750), copy = stack.copy();
            ItemStackNbt.unshareCopy(stack, copy);
            tank(copy).drain(250, FluidAction.EXECUTE);
            return "first " + tank(stack).getFluidInTank(0).getAmount() + " copy " + tank(copy).getFluidInTank(0).getAmount();
        });
        line("saved", () -> {
            ItemStack stack = filled(750);
            ItemStackNbt.getOrCreateTag(stack).putInt("mark", 5);
            ItemStack again = ItemStack.parse(MigrateContext.provider(), stack.save(MigrateContext.provider())).orElseThrow();
            return "handler " + handler(again) + " tag " + tag(again) + " mark " + ItemStackNbt.getTag(again).getInt("mark");
        });
        line("old form", () -> {
            CompoundTag saved = ItemStackNbt.save(filled(750), new CompoundTag());
            CompoundTag fluid = saved.getCompound("tag").getCompound("Fluid");
            return "tag " + (fluid.isEmpty() ? "-" : fluid.getString("FluidName") + " " + fluid.getInt("Amount")) + ", read again " + handler(ItemStackNbt.of(saved));
        });
        line("simple", () -> {
            ItemStack stack = new ItemStack(Items.STICK);
            var bottle = new FluidHandlerItemStackSimple(LegacyComponents.fluidContent(stack), stack, 1000);
            bottle.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
            String answer = "tag " + tag(stack);
            ItemStackNbt.getOrCreateTag(stack).remove("Fluid");
            return answer + " handler " + told(bottle.getFluidInTank(0)).split(" ")[0] + " after removal";
        });
        line("earlier", () -> {
            ItemStack stack = new ItemStack(Items.STICK);
            stack.set(LegacyComponents.FLUID_CONTENT, SimpleFluidContent.copyOf(new FluidStack(Fluids.LAVA, 200)));
            return "tag " + tag(stack) + " component " + stack.has(LegacyComponents.FLUID_CONTENT);
        });
        line("modern", () -> {
            DataComponentType<SimpleFluidContent> own = DataComponentType.<SimpleFluidContent>builder().persistent(SimpleFluidContent.CODEC).build();
            ItemStack stack = new ItemStack(Items.STICK);
            var tank = new FluidHandlerItemStack(() -> own, stack, 1000);
            tank.fill(new FluidStack(Fluids.WATER, 300), FluidAction.EXECUTE);
            return "handler " + told(tank.getFluidInTank(0)) + " tag " + tag(stack) + " component " + stack.has(own);
        });
        System.out.flush();
        System.exit(0);
    }
}
