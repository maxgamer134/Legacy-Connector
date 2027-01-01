package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponentPredicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.DataComponentFluidIngredient;
import net.neoforged.neoforge.fluids.crafting.FluidIngredientType;

/**
 * A fluid with the {@code nbt} a 1.20.1 recipe asks for. The stack's tag had to hold it at every depth and could hold more
 * ({@code stack.getOrCreateTag().copy().merge(nbt).equals(stack.getTag())}). NeoForge's ingredient, whose fields this one has, lets other components be but
 * compares each one it names as a whole, so a fluid with one more key in its custom data, or a potion with effects of its own beside its kind, was refused.
 */
public final class OldFluidData1201 extends DataComponentFluidIngredient {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("legacyconnector", "old_fluid_data");

    /** Built when it is registered: translated code reaches this class, so its static initialiser makes nothing of the game's. */
    public static final class Type {
        private Type() {}

        public static final MapCodec<OldFluidData1201> CODEC = DataComponentFluidIngredient.CODEC.xmap(d -> new OldFluidData1201(d.fluids(), d.components()), d -> d);
        public static final FluidIngredientType<OldFluidData1201> TYPE = new FluidIngredientType<>(CODEC);
    }

    public OldFluidData1201(HolderSet<Fluid> fluids, DataComponentPredicate components) {
        super(fluids, components, false);
    }

    /** The fluid of {@code stack} with the components it has beyond the fluid's own. */
    public static OldFluidData1201 of(FluidStack stack) {
        var asked = DataComponentPredicate.builder();
        for (var e : stack.getComponentsPatch().entrySet()) e.getValue().ifPresent(value -> expect(asked, e.getKey(), value));
        return new OldFluidData1201(HolderSet.direct(stack.getFluidHolder()), asked.build());
    }

    @SuppressWarnings("unchecked")
    private static <T> void expect(DataComponentPredicate.Builder asked, net.minecraft.core.component.DataComponentType<T> type, Object value) {
        asked.expect(type, (T) value);
    }

    @Override
    public boolean test(FluidStack stack) {
        if (!fluids().contains(stack.getFluidHolder())) return false;
        for (var e : components().asPatch().entrySet()) {
            if (e.getValue().isPresent() && !holds(stack.get(e.getKey()), e.getValue().get())) return false;
        }
        return true;
    }

    private static boolean holds(Object has, Object asked) {
        if (asked.equals(has)) return true;
        if (has instanceof CustomData h && asked instanceof CustomData a) {
            CompoundTag tag = h.copyTag();
            return tag.copy().merge(a.copyTag()).equals(tag);
        }
        return has instanceof PotionContents h && asked instanceof PotionContents a && in(a.potion(), h.potion()) && in(a.customColor(), h.customColor())
                && (a.customEffects().isEmpty() || a.customEffects().equals(h.customEffects()));
    }

    private static boolean in(Optional<?> asked, Optional<?> has) {
        return asked.isEmpty() || asked.equals(has);
    }

    @Override
    public FluidIngredientType<?> getType() {
        return Type.TYPE;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof OldFluidData1201 && super.equals(o);
    }

    @Override
    public int hashCode() {
        return 31 * super.hashCode() + 1;
    }
}
