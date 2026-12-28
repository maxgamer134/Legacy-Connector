package org.kylebeep.legacyconnector.compat.kubejs;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/**
 * Script values as the legacy MineTweaker 3 / CraftTweaker 4 API's values (the shims under {@code legacyconnector.v1_7_10.minetweaker}
 * and {@code legacyconnector.v1_12_2.crafttweaker}) and back, for {@code mods.*} add-on handlers. Each version's side is its own class,
 * loaded only when a script of that version calls a handler.
 */
final class ShimArgs {
    private ShimArgs() {}

    /** {@code v} as {@code to} (null: the version's item, ore or liquid type), or {@link JavaMembers#FAIL}. */
    static Object toShim(Z z, Object v, Class<?> to) {
        try {
            String n = to == null ? "legacyconnector.v" + z.version().replace('.', '_') + "." : to.getName();
            Object r;
            if (n.startsWith("legacyconnector.v1_7_10.")) r = V1710.to(z, v, to);
            else if (n.startsWith("legacyconnector.v1_12_2.")) r = V1122.to(z, v, to);
            else r = JavaMembers.FAIL;
            if (r == JavaMembers.FAIL && v instanceof ZItem i && i.tag != null) z.changes().loss("data tag passed to a mods.* handler");
            return r;
        } catch (RuntimeException | LinkageError e) {
            return JavaMembers.FAIL;
        }
    }

    /** A legacy API value as a script value: items, ore entries and liquids; anything else as it is. */
    static Object fromShim(Z z, Object r) {
        try {
            String n = r.getClass().getName();
            if (n.startsWith("legacyconnector.v1_7_10.")) return V1710.from(z, r);
            if (n.startsWith("legacyconnector.v1_12_2.")) return V1122.from(z, r);
        } catch (RuntimeException | LinkageError e) {
            // keep the Java object
        }
        return r;
    }

    private static net.minecraft.world.item.ItemStack modernStack(Z z, ZItem i) {
        String id = i.modernId(z);
        if (id == null) return null;
        var item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
        return new net.minecraft.world.item.ItemStack(item, Math.max(1, i.amount));
    }

    private static ZItem fromModern(Z z, net.minecraft.world.item.ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        return ZItem.of(z.version(), BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), 0).withAmount(stack.getCount());
    }

    private static final int WILDCARD = 32767;

    /** MineTweaker 3 on 1.7.10. */
    private static final class V1710 {
        static Object to(Z z, Object v, Class<?> to) {
            Class<?> type = to == null ? Object.class : to;
            if (v instanceof ZItem i) {
                if (type == legacyconnector.v1_7_10.minetweaker.api.item.WeightedItemStack.class) {
                    var s = stack(z, i);
                    return s == null ? JavaMembers.FAIL : new legacyconnector.v1_7_10.minetweaker.api.item.WeightedItemStack(s, 1f);
                }
                if (type == legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class) {
                    var s = stack(z, i);
                    return s == null ? JavaMembers.FAIL : legacyconnector.v1_7_10.minetweaker.api.minecraft.MineTweakerMC.getItemStack(s);
                }
                if (type.isAssignableFrom(legacyconnector.v1_7_10.minetweaker.api.item.IItemStack.class)) {
                    var s = stack(z, i);
                    return s == null ? JavaMembers.FAIL : s;
                }
                return JavaMembers.FAIL;
            }
            if (v instanceof ZItem.Weighted w && type == legacyconnector.v1_7_10.minetweaker.api.item.WeightedItemStack.class) {
                var s = stack(z, w.item());
                return s == null ? JavaMembers.FAIL : new legacyconnector.v1_7_10.minetweaker.api.item.WeightedItemStack(s, w.chance());
            }
            if (v instanceof ZOre o && type.isAssignableFrom(legacyconnector.v1_7_10.minetweaker.api.oredict.IOreDictEntry.class)) {
                var entry = legacyconnector.v1_7_10.minetweaker.api.minecraft.MineTweakerMC.getOreDict(o.name());
                if (o.amount() > 1) {
                    Object amounted = entry.amount(o.amount());
                    if (type.isInstance(amounted)) return amounted;
                }
                return entry;
            }
            if (v instanceof ZOr or && type.isAssignableFrom(legacyconnector.v1_7_10.minetweaker.api.item.IIngredient.class)) {
                legacyconnector.v1_7_10.minetweaker.api.item.IIngredient acc = null;
                for (Object o : or.options()) {
                    Object x = to(z, o, legacyconnector.v1_7_10.minetweaker.api.item.IIngredient.class);
                    if (x == JavaMembers.FAIL) return JavaMembers.FAIL;
                    var ing = (legacyconnector.v1_7_10.minetweaker.api.item.IIngredient) x;
                    acc = acc == null ? ing : new legacyconnector.v1_7_10.minetweaker.api.item.IngredientOr(acc, ing);
                }
                return acc == null ? JavaMembers.FAIL : acc;
            }
            if (v instanceof ZLiquid l && type.isAssignableFrom(legacyconnector.v1_7_10.minetweaker.api.liquid.ILiquidStack.class)) {
                var fluid = legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry.getFluid(l.name());
                if (fluid == null) return JavaMembers.FAIL;
                return new legacyconnector.v1_7_10.minetweaker.mc1710.liquid.MCLiquidStack(
                        new legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack(fluid, l.amount()));
            }
            return JavaMembers.FAIL;
        }

        static legacyconnector.v1_7_10.minetweaker.api.item.IItemStack stack(Z z, ZItem i) {
            String full = i.name.indexOf(':') < 0 ? "minecraft:" + i.name : i.name;
            var item = org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.byName(full);
            if (item != null) {
                var legacy = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, Math.max(1, i.amount), i.meta < 0 ? WILDCARD : i.meta);
                return legacyconnector.v1_7_10.minetweaker.api.minecraft.MineTweakerMC.getIItemStack(legacy);
            }
            var modern = modernStack(z, i);
            return modern == null ? null : legacyconnector.v1_7_10.minetweaker.api.minecraft.MineTweakerMC.fromModern(modern);
        }

        static Object from(Z z, Object r) {
            if (r instanceof legacyconnector.v1_7_10.minetweaker.api.item.IItemStack s) {
                return fromModern(z, legacyconnector.v1_7_10.minetweaker.api.minecraft.MineTweakerMC.toModern(s));
            }
            if (r instanceof legacyconnector.v1_7_10.minetweaker.api.oredict.IOreDictEntry e) return new ZOre(e.getName(), Math.max(1, e.getAmount()));
            if (r instanceof legacyconnector.v1_7_10.minetweaker.api.liquid.ILiquidStack l) return new ZLiquid(l.getName(), l.getAmount());
            return r;
        }
    }

    /** CraftTweaker 4 on 1.12.2. */
    private static final class V1122 {
        static Object to(Z z, Object v, Class<?> to) {
            Class<?> type = to == null ? Object.class : to;
            if (v instanceof ZItem i) {
                if (type == legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class) {
                    var s = stack(z, i);
                    return s == null ? JavaMembers.FAIL : legacyconnector.v1_12_2.crafttweaker.api.minecraft.CraftTweakerMC.getItemStack(s);
                }
                if (type.isAssignableFrom(legacyconnector.v1_12_2.crafttweaker.api.item.IItemStack.class)) {
                    var s = stack(z, i);
                    return s == null ? JavaMembers.FAIL : s;
                }
                return JavaMembers.FAIL;
            }
            if (v instanceof ZOre o && type.isAssignableFrom(legacyconnector.v1_12_2.crafttweaker.api.oredict.IOreDictEntry.class)) {
                var entry = legacyconnector.v1_12_2.crafttweaker.api.minecraft.CraftTweakerMC.getOreDict(o.name());
                if (o.amount() > 1) {
                    Object amounted = entry.amount(o.amount());
                    if (type.isInstance(amounted)) return amounted;
                }
                return entry;
            }
            if (v instanceof ZOr or && or.options().size() == 1) return to(z, or.options().get(0), to);
            if (v instanceof ZOr or && !or.options().isEmpty() && type.isAssignableFrom(legacyconnector.v1_12_2.crafttweaker.api.item.IngredientOr.class)) {
                var elements = new legacyconnector.v1_12_2.crafttweaker.api.item.IIngredient[or.options().size()];
                for (int i = 0; i < elements.length; i++) {
                    Object x = to(z, or.options().get(i), legacyconnector.v1_12_2.crafttweaker.api.item.IIngredient.class);
                    if (x == JavaMembers.FAIL) return JavaMembers.FAIL;
                    elements[i] = (legacyconnector.v1_12_2.crafttweaker.api.item.IIngredient) x;
                }
                return new legacyconnector.v1_12_2.crafttweaker.api.item.IngredientOr(elements);
            }
            if (v instanceof ZLiquid l && type.isAssignableFrom(legacyconnector.v1_12_2.crafttweaker.api.liquid.ILiquidStack.class)) {
                var fluid = legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry.getFluidStack(l.name(), l.amount());
                return fluid == null ? JavaMembers.FAIL : legacyconnector.v1_12_2.crafttweaker.api.minecraft.CraftTweakerMC.getILiquidStack(fluid);
            }
            return JavaMembers.FAIL;
        }

        static legacyconnector.v1_12_2.crafttweaker.api.item.IItemStack stack(Z z, ZItem i) {
            String full = i.name.indexOf(':') < 0 ? "minecraft:" + i.name : i.name;
            var item = legacyconnector.v1_12_2.net.minecraft.item.Item.getByNameOrId(full);
            if (item != null) {
                var legacy = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(item, Math.max(1, i.amount), i.meta < 0 ? WILDCARD : i.meta);
                return legacyconnector.v1_12_2.crafttweaker.api.minecraft.CraftTweakerMC.getIItemStack(legacy);
            }
            var modern = modernStack(z, i);
            return modern == null ? null : legacyconnector.v1_12_2.crafttweaker.api.minecraft.CraftTweakerMC.fromModern(modern);
        }

        static Object from(Z z, Object r) {
            if (r instanceof legacyconnector.v1_12_2.crafttweaker.api.item.IItemStack s) {
                return fromModern(z, legacyconnector.v1_12_2.crafttweaker.api.minecraft.CraftTweakerMC.toModern(s));
            }
            if (r instanceof legacyconnector.v1_12_2.crafttweaker.api.oredict.IOreDictEntry e) return new ZOre(e.getName(), Math.max(1, e.getAmount()));
            if (r instanceof legacyconnector.v1_12_2.crafttweaker.api.liquid.ILiquidStack l) return new ZLiquid(l.getName(), l.getAmount());
            return r;
        }
    }
}
