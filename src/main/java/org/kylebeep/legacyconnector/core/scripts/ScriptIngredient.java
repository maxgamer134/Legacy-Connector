package org.kylebeep.legacyconnector.core.scripts;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.Optional;
import java.util.stream.Stream;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * {@code legacyconnector:script}: an ingredient of a legacy script that a plain item or tag cannot say. {@code base}: the ingredient it
 * narrows (CraftTweaker's {@code onlyDamaged}, {@code onlyDamageAtLeast/AtMost/Between}: {@code min_damage}, {@code max_damage}); or
 * {@code fluid} and {@code amount}: any container holding at least that much of the fluid (a liquid used as an ingredient, which
 * CraftTweaker and MineTweaker matched by what the container held: buckets, mod tanks and cells). {@code nbt}: legacy data the stack's
 * custom data must contain (SNBT), as CraftTweaker matched an ingredient's tag. {@code conditions}: script conditions ({@code only},
 * {@code condition}) by their {@code ScriptFunctions} key, each of which the stack must pass; a side that did not run the scripts lets the
 * stack through (the server, which crafts, ran them).
 */
public record ScriptIngredient(Optional<Ingredient> base, Optional<Identifier> fluid, int amount, int minDamage, int maxDamage,
                               Optional<String> nbt, java.util.List<String> conditions) implements ICustomIngredient {
    public static final MapCodec<ScriptIngredient> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Ingredient.CODEC_NONEMPTY.optionalFieldOf("base").forGetter(ScriptIngredient::base),
            Identifier.CODEC.optionalFieldOf("fluid").forGetter(ScriptIngredient::fluid),
            Codec.INT.optionalFieldOf("amount", 1).forGetter(ScriptIngredient::amount),
            Codec.INT.optionalFieldOf("min_damage", -1).forGetter(ScriptIngredient::minDamage),
            Codec.INT.optionalFieldOf("max_damage", -1).forGetter(ScriptIngredient::maxDamage),
            Codec.STRING.optionalFieldOf("nbt").forGetter(ScriptIngredient::nbt),
            Codec.STRING.listOf().optionalFieldOf("conditions", java.util.List.of()).forGetter(ScriptIngredient::conditions))
            .apply(i, ScriptIngredient::new));
    public static final DeferredRegister<IngredientType<?>> REGISTER = DeferredRegister.create(NeoForgeRegistries.Keys.INGREDIENT_TYPES, "legacyconnector");
    public static final DeferredHolder<IngredientType<?>, IngredientType<ScriptIngredient>> TYPE =
            REGISTER.register("script", () -> new IngredientType<>(CODEC));

    @Override
    public boolean test(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (base.isPresent() && !base.get().test(stack)) return false;
        if (fluid.isPresent()) {
            Fluid wanted = fluidValue();
            var held = FluidUtil.getFluidContained(stack);
            if (wanted == Fluids.EMPTY || held.isEmpty() || !held.get().getFluid().isSame(wanted) || held.get().getAmount() < amount) return false;
        }
        if (nbt.isPresent()) {
            // a legacy tag matched as "contains": every key it names is in the stack's custom data (lists as subsets), other keys may be there too
            CompoundTag wanted = parsed();
            CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            if (wanted == null || data == null || !NbtUtils.compareNbt(wanted, data.copyTag(), true)) return false;
        }
        int damage = stack.isDamageableItem() ? stack.getDamageValue() : 0;
        if (minDamage >= 0 && damage < minDamage) return false;
        if (maxDamage >= 0 && damage > maxDamage) return false;
        if (!conditions.isEmpty()) {
            ScriptFunctions.Runner runner = ScriptFunctions.runner();
            if (runner != null) {
                for (String key : conditions) {
                    try {
                        if (!runner.condition(key, stack)) return false;
                    } catch (ScriptFunctions.Unknown e) {
                        // not this side's script, or it failed: the condition does not narrow
                    }
                }
            }
        }
        return true;
    }

    private CompoundTag parsed() {
        try {
            return TagParser.parseCompoundFully(nbt.get());
        } catch (CommandSyntaxException e) {
            return null;
        }
    }

    private Fluid fluidValue() {
        return fluid.map(BuiltInRegistries.FLUID::getValue).orElse(Fluids.EMPTY);
    }

    @Override
    public Stream<ItemStack> items() {
        if (base.isPresent()) {
            CompoundTag data = nbt.isPresent() ? parsed() : null;
            return Arrays.stream(base.get().getItems()).map(s -> {
                if (data == null || data.isEmpty()) return s;
                ItemStack copy = s.copy();
                CustomData.update(DataComponents.CUSTOM_DATA, copy, t -> t.merge(data));
                return copy;
            });
        }
        Fluid f = fluidValue();
        // the fluid's bucket stands for its containers in recipe viewers
        if (f != Fluids.EMPTY && f.getBucket() != Items.AIR) return Stream.of(new ItemStack(f.getBucket()));
        return Stream.empty();
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    @Override
    public IngredientType<?> getType() {
        return TYPE.get();
    }
}
