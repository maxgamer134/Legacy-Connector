package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;

/**
 * Where Forge's {@code FluidHandlerItemStack} and {@code FluidHandlerItemStackSimple} (up to 1.20.1) kept an item's fluid: the key {@code Fluid} of the stack's
 * tag. Stacks of an original world have it there, and mods read and write the key themselves. NeoForge's handlers keep a component instead; those of
 * hosted mods ({@link LegacyComponents#fluidContent}) work on the tag. What earlier builds of the layer put into the component is newer and moves over.
 */
public final class ItemFluidTag1201 {
    private static final String KEY = "Fluid";

    private ItemFluidTag1201() {}

    /** Whether a handler with this component type is one of a hosted mod. */
    public static boolean legacy(Supplier<?> componentType) {
        return componentType == (Object) LegacyComponents.FLUID_CONTENT;
    }

    /** Moves the fluid an earlier build of the layer put into the component to the tag; asked when a handler is made and when a mod asks for the tag. */
    public static void adopt(ItemStack container) {
        SimpleFluidContent kept = takeComponent(container);
        if (kept == null) return;
        if (kept.isEmpty()) ItemStackNbt.removeTagKey(container, KEY);
        else write(container, kept.copy());
    }

    private static SimpleFluidContent takeComponent(ItemStack container) {
        if (container == null || container.isComponentsPatchEmpty() || container.isEmpty() || !LegacyComponents.FLUID_CONTENT.isBound()) return null;
        return container.get(LegacyComponents.FLUID_CONTENT) == null ? null : container.remove(LegacyComponents.FLUID_CONTENT);
    }

    private static void write(ItemStack container, FluidStack fluid) {
        ItemStackNbt.addTagElement(container, KEY, LegacyFluidTag.write(fluid, new CompoundTag(), MigrateContext.provider()));
    }

    /** {@code getFluid()}. */
    public static FluidStack get(ItemStack container) {
        adopt(container);
        CustomData data = container.get(DataComponents.CUSTOM_DATA);
        Tag fluid = data == null ? null : data.getUnsafe().get(KEY);
        return fluid instanceof CompoundTag tag ? LegacyFluidTag.read(tag, MigrateContext.provider()) : FluidStack.EMPTY;
    }

    /** {@code setFluid(FluidStack)}. */
    public static void set(ItemStack container, FluidStack fluid) {
        takeComponent(container);
        write(container, fluid);
    }

    /** {@code setContainerToEmpty()}. */
    public static void clear(ItemStack container) {
        takeComponent(container);
        ItemStackNbt.removeTagKey(container, KEY);
    }
}
