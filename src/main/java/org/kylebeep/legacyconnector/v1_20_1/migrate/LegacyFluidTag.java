package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * The tag of a Forge fluid stack (1.14.4 to 1.20.1): {@code FluidName}, {@code Amount} and, when the stack has one, {@code Tag}, written into the tag the
 * caller gives. Mods pass the tag of their block entity itself, so 1.21.1's {@code id} and {@code amount} cannot stand in: the game writes the block
 * entity's own {@code id} over the fluid's right afterwards, and the fluid was gone after every save. Mods also read {@code FluidName} themselves.
 * <p>
 * Data components beyond the custom data ({@code Tag}) did not exist then; a stack that has some keeps them under a key of the layer's own.
 * Reading also takes 1.21.1's form, which earlier builds of the layer wrote.
 */
public final class LegacyFluidTag {
    private static final String COMPONENTS = "legacyconnector:components";

    /**
     * Whether a tank's class leaves the method to NeoForge's own. A translated mod's override of Forge's one-argument method has a bridge in this shape
     * ({@code mc-bridges.tsv}), so it is found here and asked, as Forge's virtual call did.
     */
    private static final ClassValue<Boolean> PLAIN_READ = plain("readFromNBT"), PLAIN_WRITE = plain("writeToNBT");

    private static ClassValue<Boolean> plain(String method) {
        return new ClassValue<>() {
            @Override
            protected Boolean computeValue(Class<?> type) {
                for (Class<?> c = type; c != null && c != FluidTank.class; c = c.getSuperclass()) {
                    try {
                        Declared.method(c, method, HolderLookup.Provider.class, CompoundTag.class);
                        return false;
                    } catch (NoSuchMethodException next) {
                        // asks the parent
                    } catch (LinkageError unreadable) {
                        return false;
                    }
                }
                return true;
            }
        };
    }

    private LegacyFluidTag() {}

    public static boolean plainRead(FluidTank tank) {
        return PLAIN_READ.get(tank.getClass());
    }

    public static boolean plainWrite(FluidTank tank) {
        return PLAIN_WRITE.get(tank.getClass());
    }

    private static final class StoredFluid {
        static final MethodHandle GET;

        static {
            try {
                Field f = Declared.field(FluidTank.class, "fluid");
                f.setAccessible(true);
                GET = MethodHandles.lookup().unreflectGetter(f);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    /** The fluid a tank holds. Forge's {@code writeToNBT} read the field: a tank that shows another one in {@code getFluid()} saves what it has. */
    public static FluidStack stored(FluidTank tank) {
        try {
            return (FluidStack) StoredFluid.GET.invokeExact(tank);
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    /** The stack of a tank's tag: in the tag itself, or under {@code Fluid} (NeoForge's form, which earlier builds of the layer saved). */
    public static FluidStack readTank(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag != null && org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "Fluid", Tag.TAG_COMPOUND) && !org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "FluidName", Tag.TAG_STRING)) {
            return FluidStack.parseOptional(registries, tag.getCompoundOrEmpty("Fluid"));
        }
        return read(tag, registries);
    }

    /** {@code stack.writeToNBT(tag)}; an empty stack is written as {@code minecraft:empty}, which clears what the tag said before. */
    public static CompoundTag write(FluidStack stack, CompoundTag tag, HolderLookup.Provider registries) {
        tag.remove(COMPONENTS); // what an earlier stack left in a tag the mod keeps
        tag.putString("FluidName", BuiltInRegistries.FLUID.getKey(stack.getFluid()).toString());
        tag.putInt("Amount", stack.getAmount());
        if (stack.isEmpty()) return tag;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data != null) tag.put("Tag", data.copyTag());
        DataComponentPatch others = stack.getComponentsPatch().forget(type -> type == DataComponents.CUSTOM_DATA);
        if (!others.isEmpty()) {
            DataComponentPatch.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), others).ifSuccess(t -> tag.put(COMPONENTS, t));
        }
        return tag;
    }

    /** {@code FluidStack.loadFluidStackFromNBT(tag)}: silently empty for a tag that holds no fluid. */
    public static FluidStack read(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag == null) return FluidStack.EMPTY;
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "FluidName", Tag.TAG_STRING)) {
            // the id of a block entity's own tag is no fluid
            return org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "amount", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER) && fluid(tag.getStringOr("id", "")) != Fluids.EMPTY ? FluidStack.parseOptional(registries, tag) : FluidStack.EMPTY;
        }
        Fluid fluid = fluid(tag.getStringOr("FluidName", ""));
        int amount = tag.getIntOr("Amount", 0);
        if (fluid == Fluids.EMPTY || amount <= 0) return FluidStack.EMPTY;
        FluidStack stack = new FluidStack(fluid, amount);
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(tag, COMPONENTS, Tag.TAG_COMPOUND)) {
            DataComponentPatch.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag.get(COMPONENTS)).ifSuccess(stack::applyComponents);
        }
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "Tag", Tag.TAG_COMPOUND)) stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag.getCompoundOrEmpty("Tag")));
        return stack;
    }

    private static Fluid fluid(String name) {
        Identifier id = name.isEmpty() ? null : Identifier.tryParse(name);
        return id == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.getOptional(id).orElse(Fluids.EMPTY);
    }
}
